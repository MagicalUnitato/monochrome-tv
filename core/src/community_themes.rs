use crate::account::Account;
use crate::error::{CoreError, Result};
use crate::http::{enc, enc_component};
use crate::json::{long_of, obj_of, str_of, Obj};
use crate::messages::CoreMessage;
use crate::rt::{run, run_ok};
use crate::theme_spec::{revalidate, validate, ThemeSpec};
use serde_json::{json, Value};
use std::sync::Arc;

const PER_PAGE: u32 = 24;

#[derive(Debug, Clone, Copy, PartialEq, uniffi::Enum)]
pub enum CommunitySort {
    Popular,
    Newest,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct CommunityTheme {
    pub id: String,
    pub name: String,
    pub author: String,
    pub description: String,
    pub installs: u64,
    pub spec: ThemeSpec,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct CommunityThemePage {
    pub items: Vec<CommunityTheme>,
    pub page: u32,
    pub more: bool,
}

fn clean(o: &Obj, key: &str) -> Option<String> {
    str_of(o, key).map(|s| s.trim().to_string()).filter(|s| !s.is_empty())
}

fn parse_theme(o: &Obj) -> Option<CommunityTheme> {
    let id = clean(o, "id")?;
    let raw = o.get("spec").filter(|v| v.is_object())?;
    let spec = validate(raw);
    let user = obj_of(o, "expand").and_then(|e| obj_of(e, "author"));
    let author = Some(spec.author.clone())
        .filter(|s| !s.is_empty())
        .or_else(|| user.and_then(|u| clean(u, "display_name").or_else(|| clean(u, "displayName"))))
        .or_else(|| user.and_then(|u| clean(u, "username")))
        .unwrap_or_default();
    let name = clean(o, "name").map(|n| n.chars().take(40).collect()).unwrap_or_else(|| spec.name.clone());
    Some(CommunityTheme {
        id,
        name,
        author,
        description: clean(o, "description").unwrap_or_default().chars().take(280).collect(),
        installs: long_of(o, "installs").unwrap_or(0).max(0) as u64,
        spec,
    })
}

pub(crate) fn parse_page(v: Option<&Value>, requested: u32) -> CommunityThemePage {
    let Some(o) = v.and_then(Value::as_object) else { return CommunityThemePage { items: vec![], page: requested, more: false } };
    let items: Vec<CommunityTheme> = o.get("items").and_then(Value::as_array).map(|a| a.iter().filter_map(Value::as_object).filter_map(parse_theme).collect()).unwrap_or_default();
    let page = long_of(o, "page").map(|p| p.max(1) as u32).unwrap_or(requested);
    let total = long_of(o, "totalPages").unwrap_or(0).max(0) as u32;
    CommunityThemePage { items, page, more: page < total }
}

impl Account {
    async fn community_inner(&self, query: String, sort: CommunitySort, page: u32, mine: bool) -> Result<CommunityThemePage> {
        if mine && self.bearer().is_none() {
            return Ok(CommunityThemePage { items: vec![], page: 1, more: false });
        }
        let page = page.max(1);
        let mut path = format!("/api/themes?perPage={PER_PAGE}&page={page}");
        let q = query.trim();
        if !q.is_empty() {
            path.push_str(&format!("&q={}", enc(q)));
        }
        if sort == CommunitySort::Popular {
            path.push_str("&sort=popular");
        }
        if mine {
            path.push_str("&mine=1");
        }
        let res = self.request("GET", &path, None, mine).await?;
        Ok(parse_page(res.as_ref(), page))
    }

    async fn publish_inner(&self, spec: ThemeSpec, description: String) -> Result<()> {
        if self.bearer().is_none() {
            return Err(CoreError::msg(CoreMessage::SessionExpired));
        }
        let spec = serde_json::to_value(revalidate(&spec))?;
        let description: String = description.trim().chars().take(280).collect();
        self.request("POST", "/api/themes", Some(json!({"spec": spec, "description": description})), true).await?;
        Ok(())
    }

    async fn unpublish_inner(&self, id: String) -> Result<()> {
        self.request("DELETE", &format!("/api/themes/{}", enc_component(&id)), None, true).await?;
        Ok(())
    }
}

#[uniffi::export]
impl Account {
    pub async fn community_themes(self: Arc<Self>, query: String, sort: CommunitySort, page: u32, mine: bool) -> Result<CommunityThemePage> {
        run(async move { self.community_inner(query, sort, page, mine).await }).await
    }

    pub async fn publish_theme(self: Arc<Self>, spec: ThemeSpec, description: String) -> Result<()> {
        run(async move { self.publish_inner(spec, description).await }).await
    }

    pub async fn unpublish_theme(self: Arc<Self>, id: String) -> Result<()> {
        run(async move { self.unpublish_inner(id).await }).await
    }

    pub async fn count_theme_install(self: Arc<Self>, id: String) {
        run_ok(async move {
            let _ = self.request("POST", &format!("/api/themes/{}/install", enc_component(&id)), None, false).await;
        })
        .await
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_page() {
        let v = json!({
            "page": 1, "perPage": 24, "totalItems": 30, "totalPages": 2,
            "items": [
                {"id": "a1", "author": "u1", "name": "Dusk", "description": " warm ", "installs": 12, "created": "2026-12-01",
                 "spec": {"v": 1, "name": "Dusk", "author": "", "scheme": "dark", "colors": {"background": "#101010", "onAccent": "#000000", "accent": "#ffcc00"}},
                 "expand": {"author": {"username": "kai", "display_name": "Kai"}}},
                {"id": "b2", "name": "Bare", "installs": -3, "spec": {"name": "Bare", "author": "Someone"}, "expand": {"author": {"username": "zed"}}},
                {"id": "c3", "spec": {"name": "NoUser"}, "expand": {"author": {"username": "zed", "display_name": " "}}},
                {"id": "", "spec": {}},
                {"id": "d4", "spec": "MT1.bad"}
            ]
        });
        let p = parse_page(Some(&v), 1);
        assert!(p.more);
        assert_eq!(p.items.len(), 3);
        let a = &p.items[0];
        assert_eq!((a.id.as_str(), a.name.as_str(), a.author.as_str(), a.description.as_str(), a.installs), ("a1", "Dusk", "Kai", "warm", 12));
        assert_eq!(a.spec.colors.background, "#101010");
        assert_eq!(a.spec.colors.on_accent, "#000000");
        assert_eq!((p.items[1].author.as_str(), p.items[1].installs), ("Someone", 0));
        assert_eq!(p.items[2].author, "zed");
        let last = parse_page(Some(&json!({"page": 2, "totalPages": 2, "items": []})), 2);
        assert!(!last.more && last.items.is_empty());
        assert!(!parse_page(None, 1).more);
    }

    #[test]
    fn publish_body_uses_camel_case() {
        let v = serde_json::to_value(revalidate(&crate::theme_spec::theme_default())).unwrap();
        assert!(v["colors"].get("onAccent").is_some());
        assert_eq!(validate(&v), crate::theme_spec::theme_default());
    }
}
