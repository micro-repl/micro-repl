package micro.repl.ma7moud3ly.feature.explorer.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import micro.repl.ma7moud3ly.model.RemoteFileInfo
import micro.repl.ma7moud3ly.shared.resources.Res
import micro.repl.ma7moud3ly.shared.resources.dialog_ok
import micro.repl.ma7moud3ly.shared.resources.explorer_info_changed
import micro.repl.ma7moud3ly.shared.resources.explorer_info_crc
import micro.repl.ma7moud3ly.shared.resources.explorer_info_failed
import micro.repl.ma7moud3ly.shared.resources.explorer_info_no_crc
import micro.repl.ma7moud3ly.shared.resources.explorer_info_size
import micro.repl.ma7moud3ly.ui.components.MyButton
import micro.repl.ma7moud3ly.ui.components.MyDialog
import micro.repl.ma7moud3ly.ui.components.MyDialogState
import org.jetbrains.compose.resources.stringResource

/**
 * Size, time of the last change and CRC-32 of a file on the board.
 *
 * @param name The file's name, as the title.
 * @param info What the board reported, or null if it couldn't.
 */
@Composable
fun FileInfoDialog(
    state: MyDialogState,
    name: () -> String,
    info: () -> RemoteFileInfo?
) {
    MyDialog(state) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = name(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
            val details = info()
            // selectable, so the CRC can be copied for a comparison
            SelectionContainer {
                Text(
                    text = if (details == null) stringResource(Res.string.explorer_info_failed)
                    else listOf(
                        stringResource(Res.string.explorer_info_size, details.size.toString()),
                        stringResource(Res.string.explorer_info_changed, details.modified),
                        stringResource(
                            Res.string.explorer_info_crc,
                            details.crcHex ?: stringResource(Res.string.explorer_info_no_crc)
                        )
                    ).joinToString("\n"),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            MyButton(
                text = stringResource(Res.string.dialog_ok),
                onClick = { state.dismiss() }
            )
        }
    }
}
