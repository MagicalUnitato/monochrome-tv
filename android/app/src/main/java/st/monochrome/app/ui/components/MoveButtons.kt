package st.monochrome.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import st.monochrome.app.R

@Composable
fun MoveButtons(canMoveUp: Boolean, canMoveDown: Boolean, onMove: (Int) -> Unit) {
    IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
        Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.action_move_up))
    }
    IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
        Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.action_move_down))
    }
}
