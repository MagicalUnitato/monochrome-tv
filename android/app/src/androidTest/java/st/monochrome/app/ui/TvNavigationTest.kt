package st.monochrome.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Before
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import st.monochrome.app.MonoApp
import st.monochrome.app.data.*
import st.monochrome.app.playback.PlayerConnection
import st.monochrome.app.ui.album.AlbumContent
import st.monochrome.app.ui.components.AlbumRow
import st.monochrome.app.ui.components.TrackSelectable
import st.monochrome.app.ui.components.TrackSelection
import st.monochrome.app.ui.library.LibraryScreen
import st.monochrome.app.ui.player.SyncedLyrics
import st.monochrome.app.ui.player.TvQueueRow
import st.monochrome.app.ui.playlist.PlaylistContent
import st.monochrome.app.ui.podcast.ShowContent
import st.monochrome.app.ui.search.Filter
import st.monochrome.app.ui.search.LetterKeys
import st.monochrome.app.ui.search.Results
import st.monochrome.app.ui.search.TvBrowse
import st.monochrome.app.ui.settings.SettingsScreen
import st.monochrome.app.ui.theme.MonoTheme

class TvNavigationTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    // One tap on the emulator leaves it in touch mode, where nothing takes focus.
    @Before fun useRemote() = InstrumentationRegistry.getInstrumentation().setInTouchMode(false)

    private val tracks = List(100) { Track("test-$it", "Test track $it", emptyList()) }

    private fun screen(navigate: (Any) -> Unit = {}, openParty: () -> Unit = {}, content: @Composable () -> Unit) {
        val app = rule.activity.application as MonoApp
        rule.setContent {
            val actions = remember {
                MonoActions(
                    app.resources, app.container, PlayerConnection(app, app.container.library),
                    openAlbum = {}, openArtist = {}, openCollection = {}, openSearch = {},
                    openSettings = {}, back = {}, showTrackMenu = {}, toast = {},
                    navigate = navigate, openParty = openParty,
                )
            }
            DisposableEffect(actions) { onDispose { actions.player.release() } }
            MonoTheme {
                TvTheme(true) { CompositionLocalProvider(LocalMono provides actions, content = content) }
            }
        }
        settle()
    }

    private fun settle() {
        // Advance the Compose test clock through the focus request and scroll animation.
        rule.mainClock.advanceTimeBy(600)
        rule.waitForIdle()
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        settle()
    }

    @Test fun albumKeepsCoverAndRestoresTrackAfterReturning() {
        val album = AlbumPage(Album("test", "Local album", emptyList()), tracks, null)
        var visible by mutableStateOf(true)
        screen {
            val holder = rememberSaveableStateHolder()
            if (visible) holder.SaveableStateProvider("album") {
                TvPage { AlbumContent(album, PaddingValues(0.dp)) }
            }
        }
        rule.onNodeWithText("Test track 0").assertIsFocused()
        repeat(18) { press(Key.DirectionDown) }
        rule.onNodeWithText("Test track 18").assertIsFocused().assertIsDisplayed()
        rule.onAllNodesWithText("Local album", ignoreCase = true).assertCountEquals(1)
        rule.runOnIdle { visible = false }
        rule.waitForIdle()
        rule.runOnIdle { visible = true }
        settle()
        rule.onNodeWithText("Test track 18").assertIsFocused().assertIsDisplayed()
    }

    @Test fun playlistShowsOneCopyAndBackExitsSelection() {
        val playlist = UserPlaylist("test", "Long playlist", tracks.take(2).map { SavedTrack(it, 0L) },
            description = "A very long description. ".repeat(60))
        screen {
            TvPage {
                TrackSelectable("test") { PlaylistContent(playlist, false, false, PaddingValues(0.dp)) }
            }
        }
        rule.onAllNodesWithText("Test track 0").assertCountEquals(1)
        rule.onNodeWithText("Test track 0").assertIsFocused()
        rule.onNodeWithText("Test track 1").assertIsDisplayed()
        rule.runOnIdle { TrackSelection.begin("test", tracks.first()) }
        rule.waitForIdle()
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
        rule.runOnIdle { check(TrackSelection.scope == null) }
        rule.onNodeWithText("Test track 0").assertIsDisplayed()
    }

    @Test fun searchWaitsForMatchingQuery() {
        var completed by mutableStateOf("old")
        screen {
            val results = remember { FocusRequester() }
            val submit = rememberSearchSubmit("new", completed, results)
            Column {
                Text("Submit", Modifier.clickable(onClick = submit))
                Column(Modifier.focusRequester(results).focusGroup()) {
                    Text(completed, Modifier.clickable {})
                }
            }
        }
        rule.onNodeWithText("Submit").performClick()
        rule.onNodeWithText("old").assertIsNotFocused()
        rule.runOnIdle { completed = "new" }
        settle()
        rule.onNodeWithText("new").assertIsFocused()
    }

    @Test fun lyricsBackReturnsToFollowControl() {
        val lines = List(32) { LyricLine(it * 1000L, "Line $it", (it + 1) * 1000L, emptyList(), emptyList(), false) }
        screen { SyncedLyrics("test", lines, "test", 0L, false, false) }
        rule.onNodeWithText("Line 0").requestFocus()
        repeat(8) { press(Key.DirectionDown) }
        rule.onNodeWithText("Line 8").assertIsFocused().assertIsDisplayed()
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
        rule.onNodeWithText(rule.activity.getString(st.monochrome.app.R.string.lyrics_follow)).assertIsFocused()
    }

    @Test fun settingsOpensCategoryWithRemote() {
        screen { TvPage { SettingsScreen(PaddingValues(0.dp)) } }
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        rule.onNodeWithText(rule.activity.getString(st.monochrome.app.R.string.settings_group_display).uppercase()).assertIsDisplayed()
    }

    @Test fun readOnlyQueueStillAllowsBrowsingWithoutEditing() {
        var editable by mutableStateOf(false)
        var moved = 0
        screen {
            Column {
                tracks.take(2).forEach { track ->
                    TvQueueRow(track, editable, shuffle = false, canMove = { true },
                        onMove = { moved = it }, onClick = { error("Unexpected playback") },
                        onRemove = { error("Unexpected removal") })
                }
            }
        }
        rule.onNodeWithText("Test track 0").requestFocus()
        press(Key.DirectionDown)
        rule.onNodeWithText("Test track 1").assertIsFocused().assertHasNoClickAction()
        val up = rule.activity.getString(st.monochrome.app.R.string.action_move_up)
        val remove = rule.activity.getString(st.monochrome.app.R.string.action_remove)
        rule.onNodeWithContentDescription(up).assertDoesNotExist()
        rule.onNodeWithContentDescription(remove).assertDoesNotExist()
        rule.runOnIdle { editable = true }
        settle()
        rule.onNodeWithText("Test track 1").requestFocus()
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        rule.runOnIdle { check(moved == -1) }
    }

    @Test fun albumShelfRemembersHorizontalPosition() {
        val albums = List(20) { Album("album-$it", "Record $it", emptyList()) }
        screen {
            TvPage {
                Column {
                    AlbumRow(albums, {})
                    Spacer(Modifier.height(20.dp))
                    Text("Next section", Modifier.fillMaxWidth().clickable {})
                }
            }
        }
        rule.onNodeWithText("Record 0").requestFocus()
        repeat(8) { press(Key.DirectionRight) }
        rule.onNodeWithText("Record 8").assertIsFocused()
        press(Key.DirectionDown)
        rule.onNodeWithText("Next section").assertIsFocused()
        press(Key.DirectionUp)
        rule.onNodeWithText("Record 8").assertIsFocused()
    }

    @Test fun searchGridMovesAcrossAndDown() {
        val albums = List(16) { Album("album-$it", "Record $it", emptyList()) }
        screen {
            TvPage {
                Results(SearchResults(null, emptyList(), albums, emptyList()), emptyList(),
                    Filter.Albums, PaddingValues(0.dp), {}, false, false, {})
            }
        }
        rule.onNodeWithText("Record 0").requestFocus()
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        rule.onNodeWithText("Record 5").assertIsFocused().assertIsDisplayed()
    }

    @Test fun letterKeysTypeAndEdit() {
        var query by mutableStateOf("")
        screen { TvPage { LetterKeys(query) { query = it } } }
        rule.onNodeWithText("a").assertIsFocused()
        press(Key.DirectionCenter)
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        rule.runOnIdle { check(query == "ah") { query } }
        rule.onNodeWithContentDescription(rule.activity.getString(st.monochrome.app.R.string.search_key_space)).performClick().performClick()
        rule.runOnIdle { check(query == "ah ") { query } }
        rule.onNodeWithContentDescription(rule.activity.getString(st.monochrome.app.R.string.action_delete)).performClick()
        rule.runOnIdle { check(query == "ah") { query } }
    }

    @Test fun closingAnOverlayReturnsFocusToThePage() {
        var closed by mutableIntStateOf(0)
        val albums = List(6) { Album("album-$it", "Record $it", emptyList()) }
        val overlay = FocusRequester()
        screen {
            Column {
                CompositionLocalProvider(LocalTvReturn provides closed) { TvPage { AlbumRow(albums, {}) } }
                Text("Overlay", Modifier.focusRequester(overlay).clickable {})
            }
        }
        rule.onNodeWithText("Record 0").assertIsFocused()
        repeat(3) { press(Key.DirectionRight) }
        rule.runOnIdle { overlay.requestFocus() }
        settle()
        rule.onNodeWithText("Overlay").assertIsFocused()
        rule.runOnIdle { closed++ }
        settle()
        rule.onNodeWithText("Record 3").assertIsFocused()
    }

    @Test fun trackMenuIsReachableFromItsRow() {
        val album = AlbumPage(Album("test", "Local album", emptyList()), tracks.take(3), null)
        screen { TvPage { AlbumContent(album, PaddingValues(0.dp)) } }
        val more = rule.activity.getString(st.monochrome.app.R.string.action_more)
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        rule.onAllNodesWithContentDescription(more).filterToOne(isFocused()).assertExists()
        press(Key.DirectionLeft)
        rule.onNodeWithText("Test track 1").assertIsFocused()
    }

    @Test fun libraryChipOpensParties() {
        var opened = false
        screen(openParty = { opened = true }) { TvPage { LibraryScreen(PaddingValues(0.dp)) } }
        rule.onNodeWithText(rule.activity.getString(st.monochrome.app.R.string.collection_history_title)).requestFocus()
        press(Key.DirectionRight)
        rule.onNodeWithText(rule.activity.getString(st.monochrome.app.R.string.party_nav)).assertIsFocused()
        press(Key.DirectionCenter)
        rule.runOnIdle { check(opened) }
    }

    @Test fun searchBrowseOpensUnreleased() {
        var opened: Any? = null
        screen(navigate = { opened = it }) { TvPage { TvBrowse(listOf("recent"), PaddingValues(0.dp)) {} } }
        rule.onNodeWithText("recent").requestFocus()
        press(Key.DirectionDown)
        rule.onNodeWithText(rule.activity.getString(st.monochrome.app.R.string.unreleased_title)).assertIsFocused()
        press(Key.DirectionCenter)
        rule.runOnIdle { check(opened == UnreleasedRoute) { "$opened" } }
    }

    @Test fun podcastMenuOpensWithRemote() {
        val show = PodcastShow("test", "Local show", null, null, null, null, null, false, emptyList(), 0, null, false, false)
        screen { TvPage { ShowContent(PodcastShowPage(show, emptyList(), 0, 0), false, false, PaddingValues(0.dp), {}, {}) } }
        // Without episodes there is no play button: sort is the first control and the menu follows it.
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        rule.onNodeWithContentDescription(rule.activity.getString(st.monochrome.app.R.string.menu_more_options)).assertIsFocused()
        press(Key.DirectionCenter)
        rule.onNodeWithText(rule.activity.getString(st.monochrome.app.R.string.cover_change)).assertIsDisplayed()
    }
}
