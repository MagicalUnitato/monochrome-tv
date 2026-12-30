package st.monochrome.app.ui.components

import st.monochrome.app.ui.LocalTv
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.Alignment
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.focusGroup
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.AnimatedVisibility
import st.monochrome.app.ui.tvFocusOutline
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.VisualTransformation
import st.monochrome.app.R
import st.monochrome.app.ui.theme.Mono

// Menus: a bottom sheet under a thumb, a side panel for a remote.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonoSheet(onDismiss: () -> Unit, handle: Boolean = false, tvWidth: Dp = 380.dp, content: @Composable ColumnScope.() -> Unit) {
    if (!LocalTv.current) {
        GlassSheet(onDismiss, handle = handle, content = content)
        return
    }
    // The panel has its own window, so it can blur the page or player behind it without sampling itself.
    val source = stage()
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val shown = remember { MutableTransitionState(false) }.apply { targetState = true }
        val panel = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            panel.requestFocus()
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            AnimatedVisibility(shown, enter = slideInHorizontally(tween(260)) { it / 2 } + fadeIn(tween(200))) {
                CompositionLocalProvider(LocalContentColor provides Mono.Text, LocalGlassSource provides null) {
                    Column(
                        Modifier.width(tvWidth).fillMaxHeight().glassPane(source, 0.dp, Mono.Raised, deep = true).padding(horizontal = 12.dp, vertical = 16.dp)
                            .focusRequester(panel).focusGroup(),
                        content = content,
                    )
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    extra: (@Composable () -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Mono.Raised,
        titleContentColor = Mono.Text,
        textContentColor = Mono.Muted,
        title = { Text(title) },
        text = {
            Column {
                Text(body, style = MaterialTheme.typography.bodyMedium)
                extra?.invoke()
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else Mono.Text)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = Mono.Muted) } },
    )
}

@Composable
fun MonoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    isError: Boolean = false,
    supportingText: String? = null,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.tvFocusOutline(),
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        isError = isError,
        enabled = enabled,
        supportingText = supportingText?.let { { Text(it) } },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Mono.Text,
            unfocusedBorderColor = Mono.Line,
            focusedLabelColor = Mono.Text,
            unfocusedLabelColor = Mono.Muted,
            cursorColor = Mono.Text,
            focusedTextColor = Mono.Text,
            unfocusedTextColor = Mono.Text,
            errorBorderColor = MaterialTheme.colorScheme.error,
            errorLabelColor = MaterialTheme.colorScheme.error,
            errorSupportingTextColor = MaterialTheme.colorScheme.error,
        ),
    )
}
