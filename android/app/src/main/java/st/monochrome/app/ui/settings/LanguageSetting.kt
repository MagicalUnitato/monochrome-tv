package st.monochrome.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import st.monochrome.app.R
import st.monochrome.app.i18n.AppLanguage
import st.monochrome.app.ui.theme.Mono

@Composable
fun LanguageRow() {
    var picking by remember { mutableStateOf(false) }
    val current = remember { AppLanguage.current() }
    val systemLabel = stringResource(R.string.settings_language_system)
    Column(Modifier.fillMaxWidth().clickable { picking = true }.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(stringResource(R.string.settings_language_title), style = MaterialTheme.typography.titleMedium)
        Text(
            current?.let { AppLanguage.nativeNames[it] } ?: systemLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = Mono.Muted,
        )
    }
    if (picking) {
        val options = listOf<String?>(null) + AppLanguage.tags
        AlertDialog(
            onDismissRequest = { picking = false },
            containerColor = Mono.Raised,
            titleContentColor = Mono.Text,
            textContentColor = Mono.Text,
            title = { Text(stringResource(R.string.settings_language_title)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(options) { tag ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                picking = false
                                if (tag != current) AppLanguage.set(tag)
                            }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = tag == current,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = Mono.Text, unselectedColor = Mono.Faint),
                                modifier = Modifier.padding(12.dp),
                            )
                            Text(
                                if (tag == null) systemLabel else AppLanguage.nativeNames.getValue(tag),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.action_cancel), color = Mono.Muted) } },
        )
    }
}
