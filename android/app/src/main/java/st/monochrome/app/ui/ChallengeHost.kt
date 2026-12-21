package st.monochrome.app.ui

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import st.monochrome.app.R
import st.monochrome.app.data.PlaybackSession
import st.monochrome.app.data.PlaybackSession.Challenge
import st.monochrome.app.ui.theme.Mono

private fun PlaybackSession.onBridgeMessage(raw: String) {
    val kind = raw.substringBefore(':')
    val value = raw.substringAfter(':', "")
    when (kind) {
        "token" -> onToken(value)
        "state" -> onChallengeState(value == "interactive")
        "error" -> onChallengeError()
    }
}

private val HOOK = """
(function () {
  var notify = function (fn, arg) { try { MonoNative.postMessage(fn + ':' + (arg == null ? '' : String(arg))); } catch (e) {} };
  var wrap = function (ts) {
    if (!ts || ts.__mono || typeof ts.render !== 'function') return ts;
    var render = ts.render;
    ts.render = function (el, opts) {
      var o = Object.assign({}, opts || {});
      var cb = o.callback, bi = o['before-interactive-callback'], ai = o['after-interactive-callback'], ec = o['error-callback'];
      o.callback = function (t) { notify('token', t); if (cb) return cb(t); };
      o['before-interactive-callback'] = function () { notify('state', 'interactive'); if (bi) return bi(); };
      o['after-interactive-callback'] = function () { notify('state', 'idle'); if (ai) return ai(); };
      o['error-callback'] = function (c) { notify('error', c); if (ec) return ec(c); };
      return render.call(this, el, o);
    };
    ts.__mono = true;
    return ts;
  };
  var onload;
  try {
    Object.defineProperty(window, 'onTurnstile', {
      configurable: true,
      get: function () { return onload; },
      set: function (fn) { onload = function () { wrap(window.turnstile); return fn.apply(this, arguments); }; }
    });
  } catch (e) {}
})();
""".trimIndent()

// TV: a remote cannot tap the check, so the D-pad moves a pointer and OK taps where the person put it.
private class RemotePointer(private val max: Offset, private val step: Float) {
    var at by mutableStateOf(Offset(max.x / 2, max.y / 2))

    fun handle(view: View, e: KeyEvent): Boolean {
        val move = when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> Offset(-step, 0f)
            KeyEvent.KEYCODE_DPAD_RIGHT -> Offset(step, 0f)
            KeyEvent.KEYCODE_DPAD_UP -> Offset(0f, -step)
            KeyEvent.KEYCODE_DPAD_DOWN -> Offset(0f, step)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> null
            else -> return false
        }
        if (move != null) {
            if (e.action == KeyEvent.ACTION_DOWN) at = Offset((at.x + move.x).coerceIn(0f, max.x), (at.y + move.y).coerceIn(0f, max.y))
        } else if (e.action == KeyEvent.ACTION_UP) {
            val t = SystemClock.uptimeMillis()
            for ((action, time) in listOf(MotionEvent.ACTION_DOWN to t, MotionEvent.ACTION_UP to t + 50)) {
                val m = MotionEvent.obtain(t, time, action, at.x, at.y, 0)
                m.source = InputDevice.SOURCE_TOUCHSCREEN
                view.dispatchTouchEvent(m)
                m.recycle()
            }
        }
        return true
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ChallengeHost(session: PlaybackSession, onRetried: () -> Unit, modifier: Modifier = Modifier) {
    val state by session.challenge.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val running = state == Challenge.Running || state == Challenge.Interactive
    val visible = state == Challenge.Interactive || state == Challenge.Failed
    val tv = LocalTv.current
    val density = LocalDensity.current
    val pointer = remember(tv, density) {
        if (tv) with(density) { RemotePointer(Offset(300.dp.toPx(), 65.dp.toPx()), 10.dp.toPx()) } else null
    }

    val again = remember { FocusRequester() }
    // Back declines the check instead of leaving the app. Composed only while needed, so it outranks the page's own handler.
    if (tv && visible) BackHandler { if (state == Challenge.Failed) session.dismissFailure() else session.onChallengeError() }
    if (tv) LaunchedEffect(state) {
        if (state != Challenge.Failed) return@LaunchedEffect
        withFrameNanos { }
        again.requestFocus()
    }

    Box(modifier) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Mono.Elevated).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VerifiedUser, null, tint = Mono.Muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(if (state == Challenge.Failed) R.string.challenge_failed_title else R.string.challenge_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                if (state == Challenge.Failed) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.challenge_failed_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = Mono.Muted,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { session.dismissFailure() }) { Text(stringResource(R.string.challenge_dismiss), color = Mono.Muted) }
                        TextButton(modifier = Modifier.focusRequester(again), onClick = {
                            session.retry()
                            scope.launch {
                                session.ensure()
                                if (session.isFresh()) onRetried()
                            }
                        }) { Text(stringResource(R.string.challenge_try_again), color = Mono.Text) }
                    }
                } else {
                    Spacer(Modifier.height(10.dp + 65.dp))
                }
            }
        }
        if (running) {
            AndroidView(
                factory = { ctx ->
                    object : WebView(ctx) {
                        override fun dispatchKeyEvent(event: KeyEvent): Boolean =
                            pointer?.handle(this, event) == true || super.dispatchKeyEvent(event)
                    }.apply {
                        setBackgroundColor(AColor.TRANSPARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        val origins = setOf("https://monochrome.st")
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) &&
                            WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
                        ) {
                            WebViewCompat.addWebMessageListener(this, "MonoNative", origins) { _, message, _, isMainFrame, _ ->
                                if (isMainFrame) message.data?.let(session::onBridgeMessage)
                            }
                            WebViewCompat.addDocumentStartJavaScript(this, HOOK, origins)
                        } else {
                            session.onChallengeError()
                        }
                        loadUrl(PlaybackSession.CHALLENGE_URL)
                    }
                },
                // TV: nobody can tap the check, so hand it focus and let the remote reach it.
                update = { if (tv && state == Challenge.Interactive) it.requestFocus() },
                onRelease = { it.destroy() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .offset { if (state == Challenge.Interactive) IntOffset.Zero else IntOffset(0, 100_000) }
                    .size(300.dp, 65.dp),
            )
            if (pointer != null && state == Challenge.Interactive) Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).size(300.dp, 65.dp),
            ) {
                Box(
                    Modifier
                        .offset { IntOffset((pointer.at.x - 7.dp.toPx()).roundToInt(), (pointer.at.y - 7.dp.toPx()).roundToInt()) }
                        .size(14.dp)
                        .background(Color.White, CircleShape)
                        .border(2.dp, Color.Black, CircleShape),
                )
            }
        }
    }
}
