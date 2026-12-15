package st.monochrome.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import st.monochrome.app.R
import st.monochrome.app.ui.LocalMono
import st.monochrome.app.ui.theme.LocalAccent
import st.monochrome.app.ui.theme.Mono

private fun deviceIcon(kind: String): ImageVector = when (kind) {
    "phone" -> Icons.Rounded.PhoneAndroid
    "tablet" -> Icons.Rounded.TabletAndroid
    "computer" -> Icons.Rounded.Computer
    else -> Icons.Rounded.Speaker
}

@Composable
fun DevicesButton(tint: Color = Color.White) {
    val mono = LocalMono.current
    val status by mono.player.connect.status.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    if (!status.connected) return
    val remote = status.remote != null
    IconButton(onClick = { open = true }) {
        Icon(Icons.Rounded.Devices, stringResource(R.string.devices_button), tint = if (remote) LocalAccent.current.brighten() else tint.copy(alpha = if (status.devices.size > 1) 1f else 0.55f))
    }
    if (open) DevicesSheet { open = false }
}

private fun Color.brighten(): Color = Color(red + (1 - red) * 0.4f, green + (1 - green) * 0.4f, blue + (1 - blue) * 0.4f, alpha)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesSheet(onDismiss: () -> Unit) {
    val mono = LocalMono.current
    val status by mono.player.connect.status.collectAsStateWithLifecycle()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Mono.Raised, dragHandle = null) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(stringResource(R.string.devices_play_on_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(20.dp))
            HorizontalDivider(color = Mono.Divider)
            val devices = status.devices.sortedWith(compareByDescending<st.monochrome.core.ConnectDevice> { it.active }.thenByDescending { it.isSelf })
            devices.forEach { d ->
                Row(
                    Modifier.fillMaxWidth()
                        .clickable {
                            if (!d.active) mono.player.transferTo(d.id)
                            onDismiss()
                        }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(if (d.active) Mono.Text else Mono.Elevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(deviceIcon(d.kind), null, tint = if (d.active) Mono.Raised else Mono.Text)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (d.isSelf) stringResource(R.string.devices_this_device, d.name) else d.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (d.active) FontWeight.Bold else null,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (d.active) Text(stringResource(R.string.devices_playing), style = MaterialTheme.typography.bodyMedium, color = Mono.Muted)
                    }
                    if (d.active) Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Mono.Text, modifier = Modifier.size(20.dp))
                }
            }
            if (devices.size <= 1) Text(
                stringResource(R.string.devices_empty_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Mono.Muted,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
fun RemoteBanner(modifier: Modifier = Modifier) {
    val mono = LocalMono.current
    val status by mono.player.connect.status.collectAsStateWithLifecycle()
    val remote = status.remote ?: return
    if (remote.track == null) return
    var open by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.1f))
            .clickable { open = true }
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(LocalAccent.current.brighten()))
        Spacer(Modifier.width(10.dp))
        Text(
            status.activeName?.let { stringResource(R.string.connect_playing_on_device, it) } ?: stringResource(R.string.connect_playing_on_other_device),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.devices_play_here),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { mono.player.playHere() }.padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
    if (open) DevicesSheet { open = false }
}
