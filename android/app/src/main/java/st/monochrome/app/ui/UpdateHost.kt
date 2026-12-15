package st.monochrome.app.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import st.monochrome.app.BuildConfig
import st.monochrome.app.R
import st.monochrome.app.data.AppRelease
import st.monochrome.app.data.UpdateState
import st.monochrome.app.i18n.asString
import st.monochrome.app.ui.theme.Mono

@Composable
fun UpdateHost(modifier: Modifier = Modifier) {
    val updater = LocalMono.current.container.updater
    val state by updater.state.collectAsStateWithLifecycle()
    val prompt by updater.prompt.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val release = state.release()
    val visible = prompt && release != null

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 3 },
        exit = fadeOut() + slideOutVertically { it / 3 },
        modifier = modifier,
    ) {
        val r = release ?: return@AnimatedVisibility
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Mono.Elevated).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SystemUpdate, null, tint = Mono.Muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.update_prompt_title), style = MaterialTheme.typography.titleSmall, color = Mono.Text)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.update_prompt_versions, r.version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = Mono.Muted,
            )
            when (val s = state) {
                is UpdateState.Available -> {
                    if (r.notes.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            r.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = Mono.Muted,
                            modifier = Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState()),
                        )
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { updater.skip(r) }) { Text(stringResource(R.string.update_action_skip), color = Mono.Muted) }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = updater::later) { Text(stringResource(R.string.update_action_later), color = Mono.Muted) }
                        TextButton(onClick = { activity?.let { updater.update(it, r) } }) { Text(stringResource(R.string.update_action_update), color = Mono.Text) }
                    }
                }
                is UpdateState.Downloading -> {
                    Spacer(Modifier.height(12.dp))
                    val p = s.progress
                    if (p == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = Mono.Text, trackColor = Mono.Line)
                    } else {
                        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = Mono.Text, trackColor = Mono.Line)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (p == null) stringResource(R.string.update_downloading) else stringResource(R.string.update_downloading_percent, (p * 100).toInt()),
                        style = MaterialTheme.typography.labelMedium,
                        color = Mono.Muted,
                    )
                }
                is UpdateState.AwaitingPermission -> {
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.update_permission_body), style = MaterialTheme.typography.bodySmall, color = Mono.Muted)
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = updater::later) { Text(stringResource(R.string.update_action_later), color = Mono.Muted) }
                        TextButton(onClick = { activity?.let { updater.update(it, r) } }) { Text(stringResource(R.string.update_action_allow), color = Mono.Text) }
                    }
                }
                is UpdateState.Installing -> {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = Mono.Text, trackColor = Mono.Line)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.update_installing), style = MaterialTheme.typography.labelMedium, color = Mono.Muted)
                }
                is UpdateState.Failed -> {
                    Spacer(Modifier.height(10.dp))
                    Text(s.message.asString(), style = MaterialTheme.typography.bodySmall, color = Mono.Text)
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = updater::dismissError) { Text(stringResource(R.string.update_action_dismiss), color = Mono.Muted) }
                        TextButton(onClick = { activity?.let { updater.update(it, r) } }) { Text(stringResource(R.string.action_retry), color = Mono.Text) }
                    }
                }
                else -> {}
            }
        }
    }
}

private fun UpdateState.release(): AppRelease? = when (this) {
    is UpdateState.Available -> release
    is UpdateState.Downloading -> release
    is UpdateState.AwaitingPermission -> release
    is UpdateState.Installing -> release
    is UpdateState.Failed -> release
    else -> null
}
