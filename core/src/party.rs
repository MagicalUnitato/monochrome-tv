use crate::account::{Account, Profile, ACCOUNT_BASE};
use crate::connect::{num, open_socket, parse_one, track_json, Socket};
use crate::error::{CoreError, Result};
use crate::json::{str_of, Obj};
use crate::links::{self, LinkTarget};
use crate::messages::CoreMessage;
use crate::models::Track;
use crate::rt::{now_ms, run, spawn};
use crate::store::JsonFile;
use futures::{SinkExt, StreamExt};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::collections::{HashMap, VecDeque};
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::Duration;
use tokio::sync::mpsc;
use tokio::time::Instant;
use tokio_tungstenite::tungstenite::Message;

const HOST_SYNC: Duration = Duration::from_secs(2);
const HEARTBEAT: Duration = Duration::from_secs(30);
const REPLY_TIMEOUT: Duration = Duration::from_secs(10);
const SILENCE: Duration = Duration::from_secs(70);
const GIVE_UP_MS: i64 = 30 * 60_000;
const RETURN_MS: i64 = 30 * 60_000;
const TYPING_THROTTLE_MS: i64 = 1500;
const TYPING_WINDOW_MS: i64 = 3000;
const MAX_MESSAGES: usize = 100;
const MAX_CHAT: usize = 500;
const MAX_NAME: usize = 40;
const QUEUE_AHEAD: usize = 100;
const PLAYING_DRIFT: f64 = 1.2;
const PAUSED_DRIFT: f64 = 0.5;
const SKEW_MS: i64 = 1000;
const SETTLE_MS: i64 = 4000;
const END_GUARD: f64 = 1.5;
const GONE: &str = "Party not found.";

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct PartyMember {
    pub id: String,
    pub name: String,
    pub avatar_url: Option<String>,
    pub is_host: bool,
    pub is_self: bool,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct PartyMessage {
    pub id: String,
    pub sender: String,
    pub avatar_url: Option<String>,
    pub parts: Vec<PartyChatPart>,
    pub mine: bool,
    pub continued: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Enum)]
pub enum PartyChatPart {
    Text { text: String },
    Link { url: String },
    Image { url: String },
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct PartyRequest {
    pub id: String,
    pub track: Track,
    pub requested_by: String,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct PartyState {
    pub id: String,
    pub name: String,
    pub link: String,
    pub is_host: bool,
    pub connected: bool,
    pub host_name: Option<String>,
    pub track: Option<Track>,
    pub playing: bool,
    pub held: bool,
    pub members: Vec<PartyMember>,
    pub messages: Vec<PartyMessage>,
    pub requests: Vec<PartyRequest>,
    pub typing: Vec<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct PartyPlayback {
    pub track: Option<Track>,
    pub queue: Vec<Track>,
    pub index: u32,
    pub position: f64,
    pub duration: f64,
    pub playing: bool,
    pub buffering: bool,
    pub failed: bool,
}

#[derive(Debug, Clone, PartialEq, uniffi::Enum)]
pub enum PartyAction {
    Load { track: Track, position: f64, play: bool },
    Pause,
    Resume,
    Seek { position: f64 },
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Enum)]
pub enum PartyPrompt {
    None,
    Confirm,
    Nickname { suggested: String },
}

#[uniffi::export(with_foreign)]
pub trait PartyListener: Send + Sync {
    fn on_party(&self, state: Option<PartyState>, revision: u64);
    fn on_party_ended(&self);
    fn on_party_sync(&self);
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
struct Seat {
    member_id: String,
    host_token: Option<String>,
    at: i64,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
struct Saved {
    nickname: Option<String>,
    members: HashMap<String, String>,
    seats: HashMap<String, Seat>,
    current: Option<String>,
}

#[derive(Debug, Clone)]
struct Member {
    id: String,
    name: String,
    avatar: Option<String>,
    host: bool,
    typing_until: i64,
    typing_seen: i64,
}

#[derive(Debug, Clone)]
struct Chat {
    id: String,
    member: Option<String>,
    sender: String,
    content: String,
}

#[derive(Debug, Clone, Default)]
struct Playhead {
    track: Option<Track>,
    playing: bool,
    time: f64,
    stamp: i64,
    received: i64,
}

#[derive(Debug, Default)]
struct Follow {
    offset: Option<i64>,
    held: bool,
    want: bool,
    seen: bool,
    settle: i64,
    lead: f64,
    seeked: i64,
}

enum Out {
    Text(String),
    Leave(String),
}

struct Live {
    generation: u64,
    id: String,
    name: String,
    member_id: String,
    host_token: Option<String>,
    is_host: bool,
    connected: bool,
    head: Playhead,
    members: Vec<Member>,
    messages: VecDeque<Chat>,
    requests: Vec<PartyRequest>,
    tx: Option<mpsc::UnboundedSender<Out>>,
    follow: Follow,
    clock: i64,
    queue: Option<Vec<String>>,
    typed: i64,
}

#[derive(Default)]
struct Inner {
    live: Option<Live>,
    generation: u64,
    revision: u64,
    last: Option<PartyState>,
}

type Who = Box<dyn Fn() -> (Option<String>, Option<Profile>) + Send + Sync>;

#[derive(uniffi::Object)]
pub struct Party {
    base: String,
    who: Who,
    saved: JsonFile<Saved>,
    inner: Mutex<Inner>,
    emitting: Mutex<()>,
    listener: Mutex<Option<Arc<dyn PartyListener>>>,
    wake: tokio::sync::Notify,
}

fn hex(bytes: usize) -> String {
    (0..bytes).map(|_| format!("{:02x}", rand::random::<u8>())).collect()
}

fn clip(s: &str, max: usize) -> String {
    s.trim().chars().take(max).collect::<String>().trim().to_string()
}

fn profile_name(p: &Option<Profile>) -> Option<String> {
    let p = p.as_ref()?;
    [&p.display_name, &p.username].into_iter().flatten().map(|s| s.trim()).find(|s| !s.is_empty()).map(String::from)
}

fn picture(url: Option<String>) -> Option<String> {
    let url = url.filter(|u| u.starts_with("https://") || u.starts_with("http://"))?;
    Some(if url.contains("api.dicebear.com/") { url.replacen("/svg?", "/png?", 1) } else { url })
}

fn chat_parts(content: &str) -> Vec<PartyChatPart> {
    let mut out: Vec<PartyChatPart> = Vec::new();
    let mut text = String::new();
    let mut rest = content;
    while !rest.is_empty() {
        let at = ["https://", "http://"].iter().filter_map(|p| rest.find(p)).min();
        let Some(at) = at else { break };
        let url = rest[at..].split(char::is_whitespace).next().unwrap_or("");
        text.push_str(&rest[..at]);
        rest = &rest[at + url.len()..];
        if url.ends_with("://") {
            text.push_str(url);
            continue;
        }
        if !text.trim().is_empty() {
            out.push(PartyChatPart::Text { text: std::mem::take(&mut text) });
        }
        text.clear();
        let path = url.split(['?', '#']).next().unwrap_or("").to_ascii_lowercase();
        let image = [".jpeg", ".jpg", ".gif", ".png", ".webp"].iter().any(|e| path.ends_with(e));
        out.push(if image { PartyChatPart::Image { url: url.into() } } else { PartyChatPart::Link { url: url.into() } });
    }
    text.push_str(rest);
    if !text.trim().is_empty() || out.is_empty() {
        out.push(PartyChatPart::Text { text });
    }
    out
}

fn party_id(input: &str) -> Option<String> {
    if let Some(LinkTarget::Party { id }) = links::parse(input) {
        return party_id(&id);
    }
    let id = input.trim().to_ascii_lowercase();
    ((6..=40).contains(&id.len()) && id.bytes().all(|b| b.is_ascii_alphanumeric())).then_some(id)
}

fn list(m: &Obj, key: &str) -> Option<Vec<Obj>> {
    Some(m.get(key)?.as_array()?.iter().filter_map(|v| v.as_object().cloned()).collect())
}

fn parse_head(p: &Obj, now: i64) -> Playhead {
    Playhead {
        track: p.get("current_track").and_then(parse_one),
        playing: p.get("is_playing").and_then(Value::as_bool).unwrap_or(false),
        time: num(p, "playback_time").max(0.0),
        stamp: num(p, "playback_timestamp") as i64,
        received: now,
    }
}

fn parse_chat(m: &Obj) -> Chat {
    Chat {
        id: str_of(m, "id").unwrap_or_else(|| hex(8)),
        member: str_of(m, "member_id").or_else(|| str_of(m, "sender_id")),
        sender: str_of(m, "sender_name").unwrap_or_default(),
        content: str_of(m, "content").unwrap_or_default(),
    }
}

fn parse_request(m: &Obj) -> Option<PartyRequest> {
    Some(PartyRequest { id: str_of(m, "id")?, track: m.get("track").and_then(parse_one)?, requested_by: str_of(m, "requested_by").unwrap_or_default() })
}

fn server_ms(p: &Obj) -> Option<i64> {
    chrono::NaiveDateTime::parse_from_str(&str_of(p, "updated")?, "%Y-%m-%d %H:%M:%S%.fZ").ok().map(|t| t.and_utc().timestamp_millis())
}

fn length(p: &PartyPlayback, track: &Track) -> f64 {
    if p.duration > 0.0 {
        p.duration
    } else {
        track.duration_ms as f64 / 1000.0
    }
}

impl Follow {
    fn expected(&self, head: &Playhead, now: i64) -> f64 {
        if !head.playing {
            return head.time;
        }
        let offset = self.offset.filter(|o| o.abs() > SKEW_MS).unwrap_or(0);
        head.time + (now - head.stamp - offset).max(0) as f64 / 1000.0
    }

    fn receive(&mut self, old: &Playhead, new: &Playhead) {
        let before = self.expected(old, new.received);
        let delay = new.received - new.stamp;
        self.offset = Some(self.offset.map_or(delay, |o| o.min(delay)));
        let same = old.track.as_ref().map(|t| &t.id) == new.track.as_ref().map(|t| &t.id);
        if !same || old.playing != new.playing || (self.expected(new, new.received) - before).abs() > PLAYING_DRIFT {
            self.settle = 0;
            self.lead = 0.0;
        }
    }

    fn step(&mut self, head: &Playhead, local: &PartyPlayback, now: i64) -> Vec<PartyAction> {
        let Some(target) = &head.track else {
            self.want = false;
            self.seen = false;
            return if local.playing { vec![PartyAction::Pause] } else { vec![] };
        };
        let expected = self.expected(head, now);
        let total = length(local, target);
        let over = total > 0.0 && expected >= total - END_GUARD;
        if local.track.as_ref().is_none_or(|t| t.id != target.id) {
            if !target.playable {
                self.want = false;
                self.seen = false;
                return if local.playing { vec![PartyAction::Pause] } else { vec![] };
            }
            let total = target.duration_ms as f64 / 1000.0;
            let position = if total > 0.0 { expected.min((total - 1.0).max(0.0)) } else { expected };
            self.want = head.playing && !self.held;
            self.seen = false;
            self.settle = now + SETTLE_MS;
            return vec![PartyAction::Load { track: target.clone(), position, play: self.want }];
        }
        if local.failed {
            return vec![];
        }
        let near_end = total > 0.0 && local.position >= total - END_GUARD;
        let mut fresh = false;
        if local.playing {
            fresh = self.held;
            self.held = false;
            self.seen = true;
            self.want = true;
        } else if self.seen && self.want && !near_end {
            self.held = true;
            self.seen = false;
        }
        if !head.playing {
            self.want = false;
            self.seen = false;
            let mut out = Vec::new();
            if local.playing {
                out.push(PartyAction::Pause);
            }
            if (local.position - head.time).abs() > PAUSED_DRIFT && now >= self.settle {
                self.settle = now + SETTLE_MS;
                out.push(PartyAction::Seek { position: head.time });
            }
            return out;
        }
        if self.held || over {
            return vec![];
        }
        let mut out = Vec::new();
        let behind = expected - local.position;
        let limit = if fresh || !local.playing { PAUSED_DRIFT } else { PLAYING_DRIFT };
        if behind.abs() > limit && (fresh || !local.playing || (!local.buffering && now >= self.settle)) {
            if behind > 0.0 && local.playing && !fresh && now - self.seeked < 20_000 {
                self.lead = (self.lead + behind).min(4.0);
            }
            self.seeked = now;
            self.settle = now + SETTLE_MS;
            out.push(PartyAction::Seek { position: if total > 0.0 { (expected + self.lead).min((total - 0.5).max(0.0)) } else { expected + self.lead } });
        }
        if !local.playing {
            self.want = true;
            out.push(PartyAction::Resume);
        }
        out
    }
}

impl Live {
    fn members(&mut self, list: Vec<Obj>, now: i64) {
        let old = std::mem::take(&mut self.members);
        self.members = list
            .into_iter()
            .filter_map(|m| {
                let id = str_of(&m, "id")?;
                let until = num(&m, "typing_until") as i64;
                let seen = match old.iter().find(|o| o.id == id) {
                    _ if until <= 0 => 0,
                    Some(o) if o.typing_until == until => o.typing_seen,
                    _ => now,
                };
                Some(Member {
                    name: str_of(&m, "name").unwrap_or_default(),
                    avatar: picture(str_of(&m, "avatar_url")),
                    host: m.get("is_host").and_then(Value::as_bool).unwrap_or(false),
                    typing_until: until,
                    typing_seen: seen,
                    id,
                })
            })
            .collect();
        self.members.sort_by_key(|m| !m.host);
    }

    fn party(&mut self, p: &Obj, now: i64) {
        if let Some(n) = str_of(p, "name") {
            self.name = n;
        }
        let head = parse_head(p, now);
        if self.is_host {
            if let Some(t) = server_ms(p) {
                let off = t - now;
                self.clock = if off.abs() > SKEW_MS + 500 { off } else { 0 };
            }
        } else {
            self.follow.receive(&self.head, &head);
        }
        self.head = head;
    }

    fn snapshot(&mut self, m: &Obj, now: i64) {
        if let Some(h) = m.get("isHost").and_then(Value::as_bool) {
            self.is_host = h;
        }
        if let Some(id) = str_of(m, "memberId") {
            self.member_id = id;
        }
        if let Some(l) = list(m, "members") {
            self.members(l, now);
        }
        if let Some(l) = list(m, "messages") {
            self.messages = l.iter().map(parse_chat).collect();
        }
        if let Some(l) = list(m, "requests") {
            self.requests = l.iter().filter_map(parse_request).collect();
        }
        if let Some(p) = m.get("party").and_then(Value::as_object) {
            self.party(p, now);
        }
    }

    fn state(&self, now: i64) -> PartyState {
        let avatar = |id: &Option<String>| id.as_ref().and_then(|id| self.members.iter().find(|m| &m.id == id)).and_then(|m| m.avatar.clone());
        let mut last: Option<String> = None;
        let messages = self
            .messages
            .iter()
            .map(|c| {
                let key = c.member.clone().unwrap_or_else(|| c.sender.clone());
                let continued = last.as_ref() == Some(&key);
                last = Some(key);
                PartyMessage {
                    id: c.id.clone(),
                    sender: c.sender.clone(),
                    avatar_url: avatar(&c.member),
                    parts: chat_parts(&c.content),
                    mine: c.member.as_ref() == Some(&self.member_id),
                    continued,
                }
            })
            .collect();
        PartyState {
            id: self.id.clone(),
            name: self.name.clone(),
            link: links::share("party", &self.id),
            is_host: self.is_host,
            connected: self.connected,
            host_name: self.members.iter().find(|m| m.host).map(|m| m.name.trim().to_string()).filter(|n| !n.is_empty()),
            track: self.head.track.clone(),
            playing: self.head.playing,
            held: self.follow.held,
            members: self
                .members
                .iter()
                .map(|m| PartyMember { id: m.id.clone(), name: m.name.clone(), avatar_url: m.avatar.clone(), is_host: m.host, is_self: m.id == self.member_id })
                .collect(),
            messages,
            requests: self.requests.clone(),
            typing: self
                .members
                .iter()
                .filter(|m| m.id != self.member_id && m.typing_until > 0 && now - m.typing_seen < TYPING_WINDOW_MS + 500)
                .map(|m| m.name.clone())
                .collect(),
        }
    }

    fn send(&self, kind: &str, payload: Value) -> bool {
        self.connected && self.tx.as_ref().is_some_and(|tx| tx.send(Out::Text(frame(kind, payload))).is_ok())
    }

    fn playback(&mut self, p: &PartyPlayback, now: i64) -> Value {
        let mut v = json!({
            "current_track": p.track.as_ref().map(track_json),
            "is_playing": p.track.is_some() && p.playing,
            "playback_time": p.position.max(0.0),
            "playback_timestamp": now + self.clock,
        });
        let window = queue_window(p);
        let ids: Vec<String> = window.iter().map(|t| t.id.clone()).collect();
        if self.queue.as_ref() != Some(&ids) {
            v["queue"] = window.iter().map(track_json).collect();
            self.queue = Some(ids);
        }
        self.head = Playhead { track: p.track.clone(), playing: p.track.is_some() && p.playing, time: p.position, stamp: now, received: now };
        v
    }
}

fn queue_window(p: &PartyPlayback) -> &[Track] {
    let start = (p.index as usize).min(p.queue.len());
    &p.queue[start..(start + QUEUE_AHEAD).min(p.queue.len())]
}

fn frame(kind: &str, payload: Value) -> String {
    json!({"type": kind, "payload": payload}).to_string()
}

fn failed() -> CoreError {
    CoreError::msg(CoreMessage::ConnectionFailed)
}

impl Party {
    pub(crate) fn new(path: PathBuf, account: Arc<Account>) -> Arc<Self> {
        Self::with(path, ACCOUNT_BASE.into(), Box::new(move || (account.user_id(), account.state().profile)))
    }

    fn with(path: PathBuf, base: String, who: Who) -> Arc<Self> {
        Arc::new(Party {
            base,
            who,
            saved: JsonFile::load(path),
            inner: Mutex::default(),
            emitting: Mutex::new(()),
            listener: Mutex::new(None),
            wake: tokio::sync::Notify::new(),
        })
    }

    fn listener(&self) -> Option<Arc<dyn PartyListener>> {
        self.listener.lock().unwrap().clone()
    }

    fn emit(&self) {
        let _order = self.emitting.lock().unwrap();
        let (state, rev) = {
            let mut i = self.inner.lock().unwrap();
            let state = i.live.as_ref().map(|l| l.state(now_ms()));
            if state == i.last {
                return;
            }
            i.last = state.clone();
            i.revision += 1;
            (state, i.revision)
        };
        if let Some(l) = self.listener() {
            l.on_party(state, rev);
        }
    }

    fn sync(&self) {
        if let Some(l) = self.listener() {
            l.on_party_sync();
        }
    }

    fn live<R>(&self, generation: u64, f: impl FnOnce(&mut Live) -> R) -> Option<R> {
        self.inner.lock().unwrap().live.as_mut().filter(|l| l.generation == generation).map(f)
    }

    fn member_id(&self, user: &Option<String>) -> String {
        let key = user.clone().unwrap_or_else(|| "guest".into());
        if let Some(id) = self.saved.read(|s| s.members.get(&key).cloned()) {
            return id;
        }
        let id = format!("member_{}", hex(9));
        self.saved.update(|s| {
            s.members.insert(key, id.clone());
            true
        });
        id
    }

    fn profile(&self) -> Value {
        let (user, profile) = (self.who)();
        let nickname = self.saved.read(|s| s.nickname.clone());
        match profile_name(&profile).filter(|_| user.is_some()) {
            Some(name) => json!({"name": name, "avatar_url": profile.and_then(|p| p.avatar_url)}),
            None => json!({"name": nickname.unwrap_or_default()}),
        }
    }

    async fn connect(&self, kind: &str, mut payload: Value) -> Result<(Socket, Obj)> {
        let (user, _) = (self.who)();
        payload["profile"] = self.profile();
        payload["userId"] = json!(user);
        let url = format!("{}/api/parties/ws", self.base.replacen("https://", "wss://", 1).replacen("http://", "ws://", 1));
        let mut ws = open_socket(&url).await.ok_or_else(failed)?;
        let id = "req_1";
        let request = json!({"type": kind, "payload": payload, "requestId": id}).to_string();
        let reply = tokio::time::timeout(REPLY_TIMEOUT, async {
            ws.send(Message::Text(request.into())).await.map_err(|_| failed())?;
            while let Some(msg) = ws.next().await {
                let Message::Text(t) = msg.map_err(|_| failed())? else { continue };
                let Ok(Value::Object(m)) = serde_json::from_str::<Value>(&t) else { continue };
                if str_of(&m, "requestId").as_deref() == Some(id) {
                    return Ok(m);
                }
            }
            Err(failed())
        })
        .await
        .map_err(|_| failed())??;
        if str_of(&reply, "type").as_deref() == Some("error") || !reply.get("party").is_some_and(Value::is_object) {
            return Err(CoreError::api(404, str_of(&reply, "error").unwrap_or_else(|| CoreMessage::RequestFailed.into())));
        }
        Ok((ws, reply))
    }

    fn enter(self: &Arc<Self>, ws: Socket, reply: &Obj, host_token: Option<String>) -> Result<String> {
        let id = reply.get("party").and_then(Value::as_object).and_then(|p| str_of(p, "id")).ok_or_else(failed)?;
        let now = now_ms();
        let generation = {
            let mut i = self.inner.lock().unwrap();
            i.generation += 1;
            let mut live = Live {
                generation: i.generation,
                id: id.clone(),
                name: String::new(),
                member_id: String::new(),
                host_token: host_token.clone(),
                is_host: host_token.is_some(),
                connected: false,
                head: Playhead::default(),
                members: vec![],
                messages: VecDeque::new(),
                requests: vec![],
                tx: None,
                follow: Follow::default(),
                clock: 0,
                queue: None,
                typed: 0,
            };
            live.snapshot(reply, now);
            let seat = Seat { member_id: live.member_id.clone(), host_token, at: now };
            self.saved.update(|s| {
                s.seats.retain(|_, v| now - v.at < 7 * 86_400_000);
                s.seats.insert(id.clone(), seat);
                s.current = Some(id.clone());
                true
            });
            i.live = Some(live);
            i.generation
        };
        spawn(self.clone().run(generation, ws));
        Ok(id)
    }

    fn quit(&self, end: bool) {
        let live = {
            let mut i = self.inner.lock().unwrap();
            i.generation += 1;
            i.live.take()
        };
        let Some(live) = live else { return };
        if let Some(tx) = &live.tx {
            let _ = tx.send(Out::Leave(frame("leave", json!({"end": end && live.is_host}))));
        }
        self.forget(&live.id);
        self.wake.notify_waiters();
        self.emit();
    }

    fn forget(&self, id: &str) {
        self.saved.update(|s| {
            let had = s.seats.remove(id).is_some();
            let current = s.current.as_deref() == Some(id);
            if current {
                s.current = None;
            }
            had || current
        });
    }

    fn end(&self, generation: u64) {
        let id = {
            let mut i = self.inner.lock().unwrap();
            if i.live.as_ref().is_none_or(|l| l.generation != generation) {
                return;
            }
            i.live.take().map(|l| l.id)
        };
        if let Some(id) = id {
            self.forget(&id);
        }
        self.emit();
        if let Some(l) = self.listener() {
            l.on_party_ended();
        }
    }

    fn handle(&self, generation: u64, m: &Obj) -> bool {
        let kind = str_of(m, "type").unwrap_or_default();
        if kind == "ended" {
            self.end(generation);
            return false;
        }
        let now = now_ms();
        let follow = self.live(generation, |l| match kind.as_str() {
            "party" => {
                let Some(p) = m.get("party").and_then(Value::as_object) else { return false };
                l.party(p, now);
                !l.is_host
            }
            "members" => {
                if let Some(list) = list(m, "members") {
                    l.members(list, now);
                }
                false
            }
            "message" => {
                if let Some(c) = m.get("message").and_then(Value::as_object) {
                    let chat = parse_chat(c);
                    if let Some(from) = l.members.iter_mut().find(|x| Some(&x.id) == chat.member.as_ref()) {
                        from.typing_until = 0;
                    }
                    if !l.messages.iter().any(|x| x.id == chat.id) {
                        l.messages.push_back(chat);
                    }
                    while l.messages.len() > MAX_MESSAGES {
                        l.messages.pop_front();
                    }
                }
                false
            }
            "requests" => {
                if let Some(list) = list(m, "requests") {
                    l.requests = list.iter().filter_map(parse_request).collect();
                }
                false
            }
            _ => false,
        });
        let Some(follow) = follow else { return false };
        self.emit();
        if follow {
            self.sync();
        }
        true
    }

    async fn pump(&self, generation: u64, ws: Socket) {
        let (mut sink, mut stream) = ws.split();
        let (tx, mut rx) = mpsc::unbounded_channel::<Out>();
        let ready = self.live(generation, |l| {
            l.tx = Some(tx);
            l.connected = true;
            l.queue = None;
        });
        if ready.is_none() {
            let _ = sink.send(Message::Text(frame("leave", json!({"end": false})).into())).await;
            let _ = sink.close().await;
            return;
        }
        self.emit();
        self.sync();
        let mut tick = tokio::time::interval(Duration::from_millis(500));
        let mut beat = tokio::time::interval(HEARTBEAT);
        beat.tick().await;
        let mut pushed = Instant::now();
        let mut heard = Instant::now();
        loop {
            tokio::select! {
                out = rx.recv() => match out {
                    Some(Out::Text(t)) => if sink.send(Message::Text(t.into())).await.is_err() { break },
                    Some(Out::Leave(t)) => {
                        let _ = sink.send(Message::Text(t.into())).await;
                        break;
                    }
                    None => break,
                },
                msg = stream.next() => {
                    heard = Instant::now();
                    match msg {
                        Some(Ok(Message::Text(t))) => {
                            if let Ok(Value::Object(m)) = serde_json::from_str::<Value>(&t) {
                                if !self.handle(generation, &m) { break }
                            }
                        }
                        Some(Ok(Message::Ping(p))) => { let _ = sink.send(Message::Pong(p)).await; }
                        Some(Ok(Message::Close(_))) | None | Some(Err(_)) => break,
                        _ => {}
                    }
                }
                _ = beat.tick() => {
                    if sink.send(Message::Text(frame("heartbeat", json!({})).into())).await.is_err() { break }
                }
                _ = tick.tick() => {
                    if heard.elapsed() > SILENCE { break }
                    self.emit();
                    if pushed.elapsed() >= HOST_SYNC {
                        pushed = Instant::now();
                        self.sync();
                    }
                }
            }
        }
        let _ = tokio::time::timeout(Duration::from_secs(2), sink.close()).await;
    }

    async fn run(self: Arc<Self>, generation: u64, ws: Socket) {
        let mut ws = Some(ws);
        let mut retry = 0u32;
        let mut lost = now_ms();
        loop {
            if let Some(ws) = ws.take() {
                self.pump(generation, ws).await;
                retry = 0;
                lost = now_ms();
            }
            let seat = self.live(generation, |l| {
                l.tx = None;
                l.connected = false;
                (l.id.clone(), l.member_id.clone(), l.host_token.clone())
            });
            let Some((id, member, token)) = seat else { return };
            self.emit();
            if now_ms() - lost > GIVE_UP_MS {
                return self.end(generation);
            }
            let delay = Duration::from_millis((500u64 << retry.min(5)).min(12_000) + rand::random::<u64>() % 400);
            retry += 1;
            tokio::select! {
                _ = tokio::time::sleep(delay) => {}
                _ = self.wake.notified() => {}
            }
            if self.live(generation, |_| ()).is_none() {
                return;
            }
            match self.connect("join", json!({"partyId": id, "memberId": member, "hostToken": token})).await {
                Ok((socket, reply)) => {
                    let now = now_ms();
                    self.live(generation, |l| {
                        l.follow.offset = None;
                        l.follow.settle = 0;
                        l.snapshot(&reply, now)
                    });
                    self.saved.update(|s| s.seats.get_mut(&id).map(|v| v.at = now).is_some());
                    ws = Some(socket);
                }
                Err(CoreError::Api { message, .. }) if message == GONE => return self.end(generation),
                Err(_) => {}
            }
        }
    }

    async fn create_inner(self: Arc<Self>, name: String, playback: PartyPlayback) -> Result<String> {
        let token = hex(24);
        let now = now_ms();
        let payload = json!({
            "name": clip(&name, 100),
            "hostToken": token,
            "memberId": self.member_id(&(self.who)().0),
            "playback": {
                "current_track": playback.track.as_ref().map(track_json),
                "is_playing": playback.track.is_some() && playback.playing,
                "playback_time": playback.position.max(0.0),
                "playback_timestamp": now,
                "queue": queue_window(&playback).iter().map(track_json).collect::<Vec<_>>(),
            },
        });
        let (ws, reply) = self.connect("create", payload).await?;
        self.quit(true);
        self.enter(ws, &reply, Some(token))
    }

    async fn join_inner(self: Arc<Self>, id: String, nickname: Option<String>) -> Result<String> {
        if self.current_id().as_ref() == Some(&id) {
            return Ok(id);
        }
        if let Some(n) = nickname {
            let n = clip(&n, MAX_NAME);
            self.saved.update(|s| {
                s.nickname = Some(n).filter(|n| !n.is_empty());
                true
            });
        }
        let seat = self.saved.read(|s| s.seats.get(&id).cloned());
        let token = seat.as_ref().and_then(|s| s.host_token.clone());
        let member = seat.map(|s| s.member_id).filter(|m| !m.is_empty()).unwrap_or_else(|| self.member_id(&(self.who)().0));
        match self.connect("join", json!({"partyId": id, "memberId": member, "hostToken": token})).await {
            Ok((ws, reply)) => {
                self.quit(true);
                self.enter(ws, &reply, token)
            }
            Err(e) => {
                if matches!(&e, CoreError::Api { message, .. } if message == GONE) {
                    self.forget(&id);
                }
                Err(e)
            }
        }
    }

    fn current_id(&self) -> Option<String> {
        self.inner.lock().unwrap().live.as_ref().map(|l| l.id.clone())
    }

    fn with_live<R>(&self, f: impl FnOnce(&mut Live) -> R) -> Option<R> {
        self.inner.lock().unwrap().live.as_mut().map(f)
    }
}

#[uniffi::export]
pub fn party_code(input: String) -> Option<String> {
    party_id(&input)
}

#[uniffi::export]
impl Party {
    pub fn set_listener(&self, listener: Arc<dyn PartyListener>) {
        *self.listener.lock().unwrap() = Some(listener);
    }

    pub fn owner_name(&self) -> Option<String> {
        let (user, profile) = (self.who)();
        profile_name(&profile).filter(|_| user.is_some())
    }

    pub fn prompt(&self, id: String) -> PartyPrompt {
        if self.current_id().as_ref() == Some(&id) || self.saved.read(|s| s.seats.contains_key(&id)) {
            return PartyPrompt::None;
        }
        if self.owner_name().is_some() {
            return PartyPrompt::Confirm;
        }
        PartyPrompt::Nickname { suggested: self.saved.read(|s| s.nickname.clone()).unwrap_or_default() }
    }

    pub fn returnable(&self) -> Option<String> {
        self.saved.read(|s| s.current.clone().filter(|id| s.seats.get(id).is_some_and(|v| now_ms() - v.at < RETURN_MS)))
    }

    pub async fn available(self: Arc<Self>) -> bool {
        let url = format!("{}/health", self.base);
        crate::rt::run_ok(async move {
            let Ok(client) = reqwest::Client::builder().timeout(Duration::from_secs(8)).build() else { return true };
            client.get(url).send().await.is_ok_and(|r| r.status().is_success())
        })
        .await
    }

    pub async fn create(self: Arc<Self>, name: String, playback: PartyPlayback) -> Result<String> {
        run(self.create_inner(name, playback)).await
    }

    pub async fn join(self: Arc<Self>, id: String, nickname: Option<String>) -> Result<String> {
        run(self.join_inner(id, nickname)).await
    }

    pub fn leave(&self) {
        self.quit(true);
    }

    pub fn reconnect(&self) {
        if self.with_live(|l| !l.connected).unwrap_or(false) {
            self.wake.notify_waiters();
        }
    }

    pub fn step(&self, playback: PartyPlayback) -> Vec<PartyAction> {
        let now = now_ms();
        let actions = self
            .with_live(|l| {
                if l.is_host {
                    if l.connected {
                        let v = l.playback(&playback, now);
                        l.send("playback", v);
                    }
                    return vec![];
                }
                l.follow.step(&l.head, &playback, now)
            })
            .unwrap_or_default();
        self.emit();
        actions
    }

    pub fn chat(&self, text: String) -> bool {
        let text = clip(&text, MAX_CHAT);
        if text.is_empty() {
            return false;
        }
        self.with_live(|l| {
            l.typed = 0;
            l.send("chat", json!({"content": text}))
        })
        .unwrap_or(false)
    }

    pub fn typing(&self, active: bool) {
        let now = now_ms();
        self.with_live(|l| {
            if active && now - l.typed >= TYPING_THROTTLE_MS {
                l.typed = now;
                l.send("typing", json!({"typing_until": now + TYPING_WINDOW_MS}));
            } else if !active && l.typed != 0 {
                l.typed = 0;
                l.send("typing", json!({"typing_until": 0}));
            }
        });
    }

    pub fn request(&self, track: Track) -> bool {
        self.with_live(|l| l.send("request", json!({"track": track_json(&track)}))).unwrap_or(false)
    }

    pub fn accept(&self, request_id: String) -> Option<Track> {
        let track = self
            .with_live(|l| {
                let at = l.requests.iter().position(|r| r.id == request_id).filter(|_| l.is_host)?;
                l.send("request:remove", json!({"requestId": request_id})).then(|| l.requests.remove(at).track)
            })
            .flatten();
        self.emit();
        track
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn song(id: &str) -> Track {
        parse_one(&json!({"id": id, "title": id, "duration": 200, "artist": {"id": "1", "name": "A"}})).unwrap()
    }

    fn local(id: Option<&str>, position: f64, playing: bool) -> PartyPlayback {
        PartyPlayback { track: id.map(song), queue: vec![], index: 0, position, duration: if id.is_some() { 200.0 } else { 0.0 }, playing, buffering: false, failed: false }
    }

    fn head(id: Option<&str>, time: f64, playing: bool, at: i64) -> Playhead {
        Playhead { track: id.map(song), playing, time, stamp: at, received: at }
    }

    const T: i64 = 1_700_000_000_000;

    #[test]
    fn guest_loads_at_the_live_position() {
        let mut f = Follow::default();
        let a = f.step(&head(Some("1"), 10.0, true, T), &local(None, 0.0, false), T + 3000);
        assert_eq!(a, vec![PartyAction::Load { track: song("1"), position: 13.0, play: true }]);
        let a = f.step(&head(Some("2"), 10.0, false, T), &local(Some("1"), 0.0, true), T + 3000);
        assert_eq!(a, vec![PartyAction::Load { track: song("2"), position: 10.0, play: false }]);
    }

    #[test]
    fn guest_corrects_drift_like_the_web() {
        let mut f = Follow::default();
        let h = head(Some("1"), 10.0, true, T);
        assert!(f.step(&h, &local(Some("1"), 10.0, true), T + 1000).is_empty());
        assert_eq!(f.step(&h, &local(Some("1"), 8.0, true), T + 1000), vec![PartyAction::Seek { position: 11.0 }]);
        assert!(f.step(&h, &local(Some("1"), 8.0, true), T + 2000).is_empty());
        let mut f = Follow::default();
        let mut slow = local(Some("1"), 2.0, true);
        slow.buffering = true;
        assert!(f.step(&h, &slow, T + 1000).is_empty());
    }

    #[test]
    fn guest_follows_pause_and_resume() {
        let mut f = Follow::default();
        assert!(f.step(&head(Some("1"), 10.0, true, T), &local(Some("1"), 10.0, true), T).is_empty());
        let paused = head(Some("1"), 20.0, false, T);
        assert_eq!(f.step(&paused, &local(Some("1"), 22.0, true), T), vec![PartyAction::Pause, PartyAction::Seek { position: 20.0 }]);
        assert!(f.step(&paused, &local(Some("1"), 20.0, false), T + 9000).is_empty());
        assert!(!f.held);
        let a = f.step(&head(Some("1"), 20.0, true, T + 10_000), &local(Some("1"), 20.0, false), T + 12_000);
        assert_eq!(a, vec![PartyAction::Seek { position: 22.0 }, PartyAction::Resume]);
        assert_eq!(f.step(&head(None, 0.0, false, T), &local(Some("1"), 20.0, true), T), vec![PartyAction::Pause]);
    }

    #[test]
    fn guest_pausing_stays_paused_until_play() {
        let mut f = Follow::default();
        let h = head(Some("1"), 10.0, true, T);
        assert!(f.step(&h, &local(Some("1"), 10.0, false), T).contains(&PartyAction::Resume));
        assert!(f.step(&h, &local(Some("1"), 10.0, true), T).is_empty());
        assert!(f.step(&h, &local(Some("1"), 11.0, false), T + 1000).is_empty());
        assert!(f.held);
        assert!(f.step(&h, &local(Some("1"), 11.0, false), T + 30_000).is_empty());
        let a = f.step(&head(Some("2"), 0.0, true, T + 40_000), &local(Some("1"), 11.0, false), T + 40_000);
        assert_eq!(a, vec![PartyAction::Load { track: song("2"), position: 0.0, play: false }]);
        let a = f.step(&head(Some("2"), 0.0, true, T + 40_000), &local(Some("2"), 0.0, true), T + 50_000);
        assert_eq!(a, vec![PartyAction::Seek { position: 10.0 }]);
        assert!(!f.held);
        assert!(f.step(&head(Some("2"), 0.0, true, T + 40_000), &local(Some("2"), 11.0, false), T + 51_000).is_empty());
        assert!(f.held);
    }

    #[test]
    fn guest_leaves_the_end_of_a_track_alone() {
        let mut f = Follow::default();
        let h = head(Some("1"), 150.0, true, T);
        assert!(f.step(&h, &local(Some("1"), 200.0, false), T + 60_000).is_empty());
        assert!(!f.held);
        let mut broken = local(Some("1"), 0.0, false);
        broken.failed = true;
        assert!(f.step(&h, &broken, T).is_empty());
    }

    #[test]
    fn wrong_host_clock_is_measured_out() {
        let mut f = Follow::default();
        let old = Playhead::default();
        let new = Playhead { received: T, ..head(Some("1"), 10.0, true, T - 60_000) };
        f.receive(&old, &new);
        assert_eq!(f.expected(&new, T + 1000), 11.0);
        let near = Playhead { received: T, ..head(Some("1"), 10.0, true, T - 300) };
        let mut f = Follow::default();
        f.receive(&old, &near);
        assert_eq!(f.expected(&near, T), 10.3);
    }

    #[test]
    fn codes_and_links() {
        assert_eq!(party_code(" ABC123def456ghi ".into()).as_deref(), Some("abc123def456ghi"));
        assert_eq!(party_code("https://monochrome.st/party/abc123def456ghi?x=1".into()).as_deref(), Some("abc123def456ghi"));
        assert_eq!(party_code("https://monochrome.st/album/123456".into()), None);
        assert_eq!(party_code("hi there friend".into()), None);
        assert_eq!(party_code("".into()), None);
    }

    #[test]
    fn chat_splits_links_and_images() {
        let text = |t: &str| PartyChatPart::Text { text: t.into() };
        assert_eq!(chat_parts("hello"), vec![text("hello")]);
        assert_eq!(
            chat_parts("see https://a.st/x.PNG?w=1 or https://b.st/y now"),
            vec![text("see "), PartyChatPart::Image { url: "https://a.st/x.PNG?w=1".into() }, text(" or "), PartyChatPart::Link { url: "https://b.st/y".into() }, text(" now")]
        );
        assert_eq!(chat_parts("https://"), vec![text("https://")]);
        assert_eq!(chat_parts("é http://é.st"), vec![text("é "), PartyChatPart::Link { url: "http://é.st".into() }]);
    }

    #[test]
    fn avatars_become_bitmaps() {
        assert_eq!(picture(Some("https://api.dicebear.com/9.x/identicon/svg?seed=A".into())).unwrap(), "https://api.dicebear.com/9.x/identicon/png?seed=A");
        assert_eq!(picture(Some("data:x".into())), None);
    }

    #[test]
    fn host_queue_starts_at_the_current_track() {
        let mut p = local(Some("5"), 0.0, true);
        p.queue = (0..300).map(|i| song(&i.to_string())).collect();
        p.index = 5;
        let w = queue_window(&p);
        assert_eq!((w.len(), w[0].id.as_str()), (QUEUE_AHEAD, "5"));
        p.index = 900;
        assert!(queue_window(&p).is_empty());
    }

    #[derive(Default)]
    struct Watch {
        state: Mutex<Option<PartyState>>,
        ended: Mutex<bool>,
    }

    impl PartyListener for Watch {
        fn on_party(&self, state: Option<PartyState>, _: u64) {
            *self.state.lock().unwrap() = state;
        }
        fn on_party_ended(&self) {
            *self.ended.lock().unwrap() = true;
        }
        fn on_party_sync(&self) {}
    }

    type Ws = tokio_tungstenite::WebSocketStream<tokio::net::TcpStream>;

    async fn accept(l: &tokio::net::TcpListener) -> Ws {
        tokio_tungstenite::accept_async(l.accept().await.unwrap().0).await.unwrap()
    }

    async fn read(ws: &mut Ws, kind: &str) -> Value {
        tokio::time::timeout(Duration::from_secs(5), async {
            loop {
                if let Message::Text(t) = ws.next().await.unwrap().unwrap() {
                    let v: Value = serde_json::from_str(&t).unwrap();
                    if v["type"] == kind {
                        return v;
                    }
                }
            }
        })
        .await
        .unwrap_or_else(|_| panic!("no {kind}"))
    }

    async fn write(ws: &mut Ws, v: Value) {
        ws.send(Message::Text(v.to_string().into())).await.unwrap();
    }

    async fn until(what: &str, f: impl Fn() -> bool) {
        for _ in 0..250 {
            if f() {
                return;
            }
            tokio::time::sleep(Duration::from_millis(20)).await;
        }
        panic!("timed out: {what}");
    }

    async fn setup() -> (tokio::net::TcpListener, Arc<Party>, Arc<Watch>) {
        let l = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let path = std::env::temp_dir().join(format!("party-{}.json", hex(8)));
        let party = Party::with(path, format!("http://{}", l.local_addr().unwrap()), Box::new(|| (None, None)));
        let watch = Arc::new(Watch::default());
        party.set_listener(watch.clone());
        (l, party, watch)
    }

    fn reply(kind: &str, req: &Value, host: bool, members: Value) -> Value {
        json!({"type": kind, "requestId": req["requestId"], "memberId": req["payload"]["memberId"], "isHost": host, "messages": [], "requests": [], "members": members,
            "party": {"id": "abc123def456ghi", "name": "P", "host": null, "updated": "2026-12-27 10:00:00.000Z", "current_track": {"id": "7", "title": "Song", "duration": 200}, "is_playing": true, "playback_time": 5.0, "playback_timestamp": now_ms(), "queue": []}})
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn hosts_over_the_wire() {
        let (l, party, watch) = setup().await;
        let mut now = local(Some("1"), 3.0, true);
        now.queue = vec![song("1"), song("2")];
        let task = tokio::spawn(party.clone().create("Mine".into(), now.clone()));
        let mut ws = accept(&l).await;
        let req = read(&mut ws, "create").await;
        let p = &req["payload"];
        assert_eq!(p["hostToken"].as_str().unwrap().len(), 48);
        assert_eq!((p["name"].as_str(), p["playback"]["queue"].as_array().unwrap().len()), (Some("Mine"), 2));
        write(&mut ws, reply("created", &req, true, json!([{"id": p["memberId"], "name": "Guest", "is_host": true}]))).await;
        assert_eq!(task.await.unwrap().unwrap(), "abc123def456ghi");
        until("connected", || watch.state.lock().unwrap().as_ref().is_some_and(|s| s.connected)).await;
        party.step(now.clone());
        let sent = read(&mut ws, "playback").await["payload"].clone();
        assert_eq!((sent["current_track"]["id"].to_string().trim_matches('"'), sent["is_playing"].as_bool(), sent["queue"].is_array()), ("1", Some(true), true));
        party.step(now);
        assert!(read(&mut ws, "playback").await["payload"].get("queue").is_none());
        write(&mut ws, json!({"type": "requests", "requests": [{"id": "r1", "track": {"id": "9", "title": "Nine"}, "requested_by": "Bo", "member_id": "m2"}]})).await;
        until("request", || watch.state.lock().unwrap().as_ref().is_some_and(|s| s.requests.len() == 1)).await;
        assert_eq!(party.accept("r1".into()).unwrap().id, "9");
        assert_eq!(read(&mut ws, "request:remove").await["payload"]["requestId"], "r1");
        party.leave();
        assert_eq!(read(&mut ws, "leave").await["payload"]["end"], true);
        assert!(watch.state.lock().unwrap().is_none() && party.returnable().is_none());
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn joins_chats_and_comes_back() {
        let (l, party, watch) = setup().await;
        assert_eq!(party.prompt("abc123def456ghi".into()), PartyPrompt::Nickname { suggested: "".into() });
        let task = tokio::spawn(party.clone().join("abc123def456ghi".into(), Some(" Ann ".into())));
        let mut ws = accept(&l).await;
        let req = read(&mut ws, "join").await;
        assert_eq!((req["payload"]["profile"]["name"].as_str(), req["payload"]["hostToken"].is_null()), (Some("Ann"), true));
        let me = req["payload"]["memberId"].clone();
        write(&mut ws, reply("joined", &req, false, json!([{"id": me, "name": "Ann"}, {"id": "h", "name": "Bo", "is_host": true}]))).await;
        task.await.unwrap().unwrap();
        until("connected", || watch.state.lock().unwrap().as_ref().is_some_and(|s| s.connected)).await;
        {
            let s = watch.state.lock().unwrap().clone().unwrap();
            assert_eq!((s.host_name.as_deref(), s.members[0].is_host, s.members[1].is_self, s.is_host), (Some("Bo"), true, true, false));
        }
        assert!(matches!(&party.step(local(None, 0.0, false))[..], [PartyAction::Load { play: true, .. }]));
        party.typing(true);
        assert!(read(&mut ws, "typing").await["payload"]["typing_until"].as_i64().unwrap() > now_ms());
        assert!(party.chat(" hi ".into()) && !party.chat("  ".into()));
        assert_eq!(read(&mut ws, "chat").await["payload"]["content"], "hi");
        for (i, who) in ["h", "h"].iter().enumerate() {
            write(&mut ws, json!({"type": "message", "message": {"id": i.to_string(), "member_id": who, "sender_name": "Bo", "content": "yo"}})).await;
        }
        until("chat", || watch.state.lock().unwrap().as_ref().is_some_and(|s| s.messages.len() == 2 && s.messages[1].continued && !s.messages[0].mine)).await;
        assert!(party.request(song("3")));
        assert_eq!(read(&mut ws, "request").await["payload"]["track"]["title"], "3");

        drop(ws);
        let mut ws = accept(&l).await;
        let again = read(&mut ws, "join").await;
        assert_eq!(again["payload"]["memberId"], me);
        write(&mut ws, reply("joined", &again, false, json!([{"id": me, "name": "Ann"}]))).await;
        until("back", || watch.state.lock().unwrap().as_ref().is_some_and(|s| s.connected && s.members.len() == 1)).await;
        assert_eq!(party.prompt("abc123def456ghi".into()), PartyPrompt::None);
        write(&mut ws, json!({"type": "ended"})).await;
        until("ended", || *watch.ended.lock().unwrap()).await;
        assert!(watch.state.lock().unwrap().is_none());
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn missing_party_is_an_error_and_ends_a_rejoin() {
        let (l, party, watch) = setup().await;
        let task = tokio::spawn(party.clone().join("nope00".into(), None));
        let mut ws = accept(&l).await;
        let req = read(&mut ws, "join").await;
        write(&mut ws, json!({"type": "error", "error": GONE, "requestId": req["requestId"]})).await;
        assert!(task.await.unwrap().unwrap_err().to_string().contains(GONE));
        assert!(party.current_id().is_none());

        let task = tokio::spawn(party.clone().join("abc123def456ghi".into(), None));
        let mut ws = accept(&l).await;
        let req = read(&mut ws, "join").await;
        write(&mut ws, reply("joined", &req, false, json!([]))).await;
        task.await.unwrap().unwrap();
        drop(ws);
        let mut ws = accept(&l).await;
        let req = read(&mut ws, "join").await;
        write(&mut ws, json!({"type": "error", "error": GONE, "requestId": req["requestId"]})).await;
        until("ended", || *watch.ended.lock().unwrap()).await;
    }
}
