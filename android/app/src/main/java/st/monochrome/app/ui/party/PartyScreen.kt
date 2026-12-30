package st.monochrome.app.ui.party

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import st.monochrome.app.R
import st.monochrome.app.data.artistLine
import st.monochrome.app.data.cover
import st.monochrome.app.ui.LocalMono
import st.monochrome.app.ui.LocalTv
import st.monochrome.app.ui.TvPage
import st.monochrome.app.ui.components.Artwork
import st.monochrome.app.ui.components.ConfirmDialog
import st.monochrome.app.ui.components.EqualizerBars
import st.monochrome.app.ui.components.FilterChip
import st.monochrome.app.ui.components.GlassAction
import st.monochrome.app.ui.components.GlassActions
import st.monochrome.app.ui.components.GlassPage
import st.monochrome.app.ui.components.GlassSheet
import st.monochrome.app.ui.components.GlassTop
import st.monochrome.app.ui.components.MessageState
import st.monochrome.app.ui.components.MonoTextField
import st.monochrome.app.ui.components.PillButton
import st.monochrome.app.ui.components.copyLink
import st.monochrome.app.ui.components.shareLink
import st.monochrome.app.ui.theme.Mono
import st.monochrome.app.ui.theme.headingCase
import st.monochrome.app.ui.tvAnchor
import st.monochrome.app.ui.tvFocusOutline
import st.monochrome.core.PartyChatPart
import st.monochrome.core.PartyMember
import st.monochrome.core.PartyMessage
import st.monochrome.core.PartyPrompt
import st.monochrome.core.PartyRequest
import st.monochrome.core.PartyState
import st.monochrome.core.partyCode

private const val NAME_MAX = 100
private const val NICK_MAX = 40
private const val CHAT_MAX = 500

@Composable
fun PartyScreen(contentPadding: PaddingValues) {
    val mono = LocalMono.current
    val state by mono.container.party.state.collectAsStateWithLifecycle()
    // A page each on TV, so the remote lands in the room, or back on the form, when a party starts or ends.
    when (val s = state) {
        null -> TvPage { Landing(contentPadding) }
        else -> TvPage { Room(s, contentPadding) }
    }
}

@Composable
private fun MainButton(text: String, busy: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = Modifier.fillMaxWidth().height(48.dp).tvAnchor(),
        colors = ButtonDefaults.buttonColors(
            containerColor = Mono.Text,
            contentColor = Mono.OnText,
            disabledContainerColor = Mono.Elevated,
            disabledContentColor = Mono.Muted,
        ),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Mono.Muted, strokeWidth = 2.dp)
        else Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = Mono.Muted)

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Mono.Surface).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    content = content,
)

@Composable
private fun Landing(contentPadding: PaddingValues) {
    val mono = LocalMono.current
    val party = mono.container.party
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val account by mono.container.account.user.collectAsStateWithLifecycle()
    val owner = remember(account) { party.ownerName }
    val fallback = owner?.let { stringResource(R.string.party_default_name, it) } ?: stringResource(R.string.party_default_name_guest)
    val back = remember { party.returnable }
    var available by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    var code by rememberSaveable { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(attempt) { available = party.available() }

    fun create() {
        if (busy) return
        busy = true
        scope.launch {
            try {
                party.create(name?.trim().orEmpty().ifEmpty { fallback })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mono.toast(mono.str(R.string.party_create_failed))
            } finally {
                busy = false
            }
        }
    }

    fun join() {
        val id = partyCode(code)
        wrong = id == null
        if (id != null) party.pending.value = id
    }

    GlassPage(stringResource(R.string.party_title), scrolled = { scroll.value > 90 }) {
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(scroll).padding(horizontal = 20.dp).padding(bottom = contentPadding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlassTop(tvTitle = false)
            Text(headingCase(stringResource(R.string.party_title)), style = MaterialTheme.typography.headlineLarge)
            Hint(stringResource(R.string.party_lede))
            if (!available) {
                MessageState(
                    stringResource(R.string.party_unavailable_title),
                    stringResource(R.string.party_unavailable),
                    icon = Icons.Rounded.CloudOff,
                    action = stringResource(R.string.action_retry),
                    onAction = { attempt++ },
                )
                return@Column
            }
            if (back != null) Panel {
                Text(stringResource(R.string.party_already_in), style = MaterialTheme.typography.bodyLarge)
                MainButton(stringResource(R.string.party_return)) { party.pending.value = back }
            }
            Panel {
                MonoTextField(
                    name ?: fallback, { name = it.take(NAME_MAX) }, stringResource(R.string.party_name_label),
                    Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                MainButton(stringResource(R.string.party_create), busy = busy, onClick = ::create)
                if (account == null) {
                    Hint(stringResource(R.string.party_guest_hint))
                    PillButton(stringResource(R.string.party_sign_in), onClick = mono.openLogin)
                }
            }
            Panel {
                Text(stringResource(R.string.party_code_title), style = MaterialTheme.typography.titleMedium)
                MonoTextField(
                    code, { code = it; wrong = false }, stringResource(R.string.party_code_field),
                    Modifier.fillMaxWidth(),
                    isError = wrong,
                    supportingText = if (wrong) stringResource(R.string.party_code_invalid) else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (code.isNotBlank()) join() }),
                )
                MainButton(stringResource(R.string.party_join_title), enabled = code.isNotBlank(), onClick = ::join)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinPartySheet(id: String, onJoined: () -> Unit, onDismiss: () -> Unit) {
    val mono = LocalMono.current
    val party = mono.container.party
    val scope = rememberCoroutineScope()
    val prompt = remember(id) { party.prompt(id) }
    var nickname by rememberSaveable(id) { mutableStateOf((prompt as? PartyPrompt.Nickname)?.suggested.orEmpty()) }
    var busy by remember { mutableStateOf(false) }

    suspend fun join() {
        if (busy) return
        busy = true
        try {
            if (party.state.value?.id != id) party.join(id, nickname.trim().takeIf { prompt is PartyPrompt.Nickname })
            onJoined()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            mono.toast(mono.str(R.string.party_join_failed))
            onDismiss()
        } finally {
            busy = false
        }
    }

    if (prompt is PartyPrompt.None) {
        LaunchedEffect(id) { join() }
        return
    }
    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.party_join_title), style = MaterialTheme.typography.titleLarge)
            if (prompt is PartyPrompt.Nickname) {
                Hint(stringResource(R.string.party_join_nickname_hint))
                MonoTextField(
                    nickname, { nickname = it.take(NICK_MAX) }, stringResource(R.string.party_nickname),
                    Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (nickname.isNotBlank()) scope.launch { join() } }),
                )
                MainButton(stringResource(R.string.party_join_guest), busy = busy, enabled = nickname.isNotBlank()) { scope.launch { join() } }
                PillButton(stringResource(R.string.party_sign_in)) {
                    onDismiss()
                    mono.openLogin()
                }
            } else {
                Hint(stringResource(R.string.party_join_confirm))
                MainButton(stringResource(R.string.party_join_title), busy = busy) { scope.launch { join() } }
            }
        }
    }
}

private enum class Section(val label: Int) { Chat(R.string.party_chat), Requests(R.string.party_requests), Listeners(R.string.party_listeners) }

@Composable
private fun Room(state: PartyState, contentPadding: PaddingValues) {
    val mono = LocalMono.current
    val party = mono.container.party
    val context = LocalContext.current
    var section by rememberSaveable { mutableStateOf(Section.Chat) }
    var ending by remember { mutableStateOf(false) }
    val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val bottom = maxOf(keyboard, contentPadding.calculateBottomPadding())
    val typing = keyboard > 0.dp

    GlassPage(
        state.name,
        actions = {
            GlassActions(
                GlassAction(Icons.Rounded.Share, stringResource(R.string.collab_send_link)) { shareLink(context, state.link) },
                GlassAction(Icons.AutoMirrored.Rounded.Logout, stringResource(R.string.party_leave)) { if (state.isHost) ending = true else party.leave() },
            )
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            GlassTop()
            AnimatedVisibility(!typing) { Header(state) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Section.entries.forEach { s ->
                    val on = s == section
                    val count = when (s) {
                        Section.Chat -> 0
                        Section.Requests -> state.requests.size
                        Section.Listeners -> state.members.size
                    }
                    // The plain focus ring is the same white as the selected tab.
                    if (LocalTv.current) FilterChip(stringResource(s.label) + if (count > 0) " $count" else "", on) { section = s }
                    else Row(
                        Modifier.clip(CircleShape).background(if (on) Mono.Text else Mono.Elevated)
                            .selectable(on, role = Role.Tab) { section = s }.padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        Text(
                            stringResource(s.label) + if (count > 0) " $count" else "",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (on) Mono.OnText else Mono.Text,
                            maxLines = 1,
                        )
                    }
                }
            }
            when (section) {
                Section.Chat -> Chat(state, bottom, Modifier.weight(1f))
                Section.Requests -> Requests(state, bottom, Modifier.weight(1f))
                Section.Listeners -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = bottom)) {
                    items(state.members, key = { it.id }) { MemberRow(it) }
                }
            }
        }
    }
    if (ending) ConfirmDialog(
        stringResource(R.string.party_end_title),
        stringResource(R.string.party_end_body),
        stringResource(R.string.party_end_confirm),
        onConfirm = {
            ending = false
            party.leave()
        },
        onDismiss = { ending = false },
        destructive = true,
    )
}

@Composable
private fun Header(state: PartyState) {
    val mono = LocalMono.current
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val host = stringResource(R.string.party_hosted_by, state.hostName ?: stringResource(R.string.party_unknown_host))
        Hint(host + " · " + pluralStringResource(R.plurals.party_listening, state.members.size, state.members.size))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Mono.Surface).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val track = state.track
            if (track == null) Box(Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)).background(Mono.Elevated), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, tint = Mono.Muted)
            } else Artwork(track.cover, Modifier.size(56.dp), radius = 6.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(track?.title ?: stringResource(R.string.party_nothing), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (track != null) Text(track.artistLine, style = MaterialTheme.typography.bodyMedium, color = Mono.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val status = when {
                    !state.connected -> R.string.party_reconnecting
                    track == null -> if (state.isHost) R.string.party_host_hint else R.string.party_guest_wait
                    state.held -> R.string.party_held
                    !state.playing -> R.string.party_paused
                    else -> R.string.party_now_playing
                }
                Text(stringResource(status), style = MaterialTheme.typography.bodySmall, color = Mono.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (track != null && state.connected && state.playing && !state.held) {
                Spacer(Modifier.width(10.dp))
                EqualizerBars(true, Mono.Text)
            }
        }
        Row(
            Modifier.clip(CircleShape).background(Mono.Surface).clickable {
                copyLink(context, state.link)
                mono.toast(mono.str(R.string.menu_link_copied))
            }.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.party_code, state.id), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Rounded.ContentCopy, stringResource(R.string.collab_copy_link), tint = Mono.Muted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun Avatar(url: String?, name: String, size: Dp) {
    if (url != null) {
        Artwork(url, Modifier.size(size), circle = true)
        return
    }
    Box(Modifier.size(size).clip(CircleShape).background(Mono.Elevated), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).uppercase(), fontSize = (size.value * 0.46f).sp, lineHeight = (size.value * 0.6f).sp, fontWeight = FontWeight.SemiBold, color = Mono.Text)
    }
}

@Composable
private fun MemberRow(member: PartyMember) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(member.avatarUrl, member.name, 38.dp)
        Spacer(Modifier.width(12.dp))
        Text(member.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        val tags = listOfNotNull(
            stringResource(R.string.party_you).takeIf { member.isSelf },
            stringResource(R.string.party_host).takeIf { member.isHost },
        )
        if (tags.isNotEmpty()) Text(tags.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = Mono.Muted)
    }
}

@Composable
private fun Requests(state: PartyState, bottom: Dp, modifier: Modifier) {
    val mono = LocalMono.current
    if (state.requests.isEmpty()) {
        Text(
            stringResource(R.string.party_requests_empty, stringResource(R.string.party_request)),
            style = MaterialTheme.typography.bodyMedium,
            color = Mono.Muted,
            modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        )
        return
    }
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = bottom)) {
        items(state.requests, key = { it.id }) { r ->
            RequestRow(r, onAccept = {
                mono.container.party.accept(r.id)?.let {
                    mono.player.addToQueue(it)
                    mono.toast(mono.str(R.string.party_added, it.title))
                }
                Unit
            }.takeIf { state.isHost })
        }
    }
}

@Composable
private fun RequestRow(request: PartyRequest, onAccept: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Artwork(request.track.cover, Modifier.size(46.dp), radius = 4.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(request.track.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(request.track.artistLine + " · " + request.requestedBy, style = MaterialTheme.typography.bodyMedium, color = Mono.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onAccept != null) {
            Spacer(Modifier.width(10.dp))
            PillButton(stringResource(R.string.party_accept), onClick = onAccept)
        }
    }
}

@Composable
private fun Chat(state: PartyState, bottom: Dp, modifier: Modifier) {
    val mono = LocalMono.current
    val party = mono.container.party
    val list = rememberLazyListState()
    var text by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current

    LaunchedEffect(state.messages.lastOrNull()?.id) {
        if (state.messages.isNotEmpty() && (list.firstVisibleItemIndex < 3 || state.messages.last().mine)) list.animateScrollToItem(0)
    }
    DisposableEffect(Unit) { onDispose { party.typing(false) } }

    fun send() {
        if (text.isBlank()) return
        if (party.chat(text)) {
            text = ""
        } else mono.toast(mono.str(R.string.party_reconnecting))
    }

    Column(modifier.fillMaxWidth().padding(bottom = bottom)) {
        if (state.messages.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Hint(stringResource(R.string.party_chat_empty))
        } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, reverseLayout = true) {
            items(state.messages.asReversed(), key = { it.id }) { MessageRow(it) }
        }
        val names = state.typing
        if (names.isNotEmpty()) Text(
            when (names.size) {
                1 -> stringResource(R.string.party_typing_one, names[0])
                2 -> stringResource(R.string.party_typing_two, names[0], names[1])
                else -> pluralStringResource(R.plurals.party_typing_many, names.size - 1, names[0], names.size - 1)
            },
            style = MaterialTheme.typography.bodySmall,
            color = Mono.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(Mono.Elevated).tvFocusOutline(24.dp).padding(start = 18.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                val label = stringResource(R.string.party_chat_field)
                if (text.isEmpty()) Text(label, color = Mono.Faint, style = MaterialTheme.typography.bodyLarge)
                BasicTextField(
                    value = text,
                    onValueChange = {
                        text = it.take(CHAT_MAX)
                        party.typing(text.isNotEmpty())
                    },
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Mono.Text),
                    cursorBrush = SolidColor(Mono.Text),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (text.isBlank()) focus.clearFocus() else send() }),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                )
            }
            IconButton(onClick = ::send, enabled = text.isNotBlank()) {
                Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.party_chat_send), tint = if (text.isBlank()) Mono.Faint else Mono.Text)
            }
        }
    }
}

@Composable
private fun MessageRow(message: PartyMessage) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = if (message.continued) 2.dp else 10.dp)) {
        if (message.continued) Spacer(Modifier.width(34.dp)) else Avatar(message.avatarUrl, message.sender, 34.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            if (!message.continued) Text(
                if (message.mine) stringResource(R.string.party_you) else message.sender,
                style = MaterialTheme.typography.labelLarge,
                color = Mono.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val style = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
            val body = buildAnnotatedString {
                message.parts.forEach { p ->
                    when (p) {
                        is PartyChatPart.Text -> append(p.text)
                        is PartyChatPart.Link -> withLink(LinkAnnotation.Url(p.url, style)) { append(p.url) }
                        is PartyChatPart.Image -> {}
                    }
                }
            }
            if (body.isNotBlank()) Text(body, style = MaterialTheme.typography.bodyLarge)
            message.parts.filterIsInstance<PartyChatPart.Image>().forEach {
                var shown by rememberSaveable(message.id, it.url) { mutableStateOf(message.mine) }
                if (!shown) Text(
                    stringResource(R.string.party_chat_show_image),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).background(Mono.Surface).clickable { shown = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                ) else AsyncImage(
                    it.url, null,
                    Modifier.padding(top = 4.dp).widthIn(max = 260.dp).heightIn(min = 40.dp, max = 220.dp).clip(RoundedCornerShape(10.dp)).background(Mono.Surface),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}
