package micro.repl.ma7moud3ly.feature.explorer

import micro.repl.ma7moud3ly.platform.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import micro.repl.ma7moud3ly.feature.explorer.dialog.FileCreateDialog
import micro.repl.ma7moud3ly.feature.explorer.dialog.FileInfoDialog
import micro.repl.ma7moud3ly.feature.explorer.dialog.ImportScriptDialog
import micro.repl.ma7moud3ly.shared.resources.Res
import micro.repl.ma7moud3ly.model.UploadResult
import micro.repl.ma7moud3ly.model.UploadRetry
import micro.repl.ma7moud3ly.shared.resources.explorer_refresh
import micro.repl.ma7moud3ly.shared.resources.explorer_share_failed
import micro.repl.ma7moud3ly.shared.resources.upload_failed
import micro.repl.ma7moud3ly.shared.resources.upload_retry_chunk
import micro.repl.ma7moud3ly.shared.resources.upload_retry_file
import micro.repl.ma7moud3ly.shared.resources.upload_size_only
import micro.repl.ma7moud3ly.shared.resources.upload_verified
import micro.repl.ma7moud3ly.managers.RemoteFilesManager.Companion.MAX_RETRIES
import micro.repl.ma7moud3ly.ui.components.asErrorMessage
import micro.repl.ma7moud3ly.ui.components.MessageToast
import micro.repl.ma7moud3ly.ui.components.asSuccessMessage
import micro.repl.ma7moud3ly.ui.components.rememberMessageState
import micro.repl.ma7moud3ly.ui.dialog.FileDeleteDialog
import micro.repl.ma7moud3ly.ui.dialog.FileRenameDialog
import org.jetbrains.compose.resources.getString
import org.koin.compose.viewmodel.koinViewModel

/**
 * Files Explorer: browses and manages the files on the connected board.
 *
 * @param openTerminal Opens a terminal session on the stored script.
 * @param openEditor Opens the editor on the stored script.
 * @param onBack Leaves the explorer.
 */
@Composable
fun FilesExplorerScreen(
    viewModel: ExplorerViewModel = koinViewModel(),
    openTerminal: () -> Unit,
    openEditor: () -> Unit,
    onBack: () -> Unit
) {
    val files = viewModel.files.collectAsStateWithLifecycle()
    val pickFile = rememberFilesPicker(viewModel::importFile)
    val messageToast = rememberMessageState()

    val importDialogState = remember { viewModel.importDialogState }
    val deleteDialogState = remember { viewModel.deleteDialogState }
    val createDialogState = remember { viewModel.createDialogState }
    val renameDialogState = remember { viewModel.renameDialogState }
    val infoDialogState = remember { viewModel.infoDialogState }


    LaunchedEffect(Unit) {
        viewModel.commands.collect { command ->
            when (command) {
                is ExplorerCommand.OpenTerminal -> openTerminal()
                is ExplorerCommand.OpenEditor -> openEditor()
                is ExplorerCommand.Back -> onBack()
                is ExplorerCommand.Refreshing -> {
                    val refreshMessage = getString(Res.string.explorer_refresh)
                    messageToast.show(refreshMessage.asSuccessMessage)
                }

                is ExplorerCommand.UploadRetrying -> {
                    val retry = when (val r = command.retry) {
                        is UploadRetry.Chunk -> getString(
                            Res.string.upload_retry_chunk, r.index, r.total, r.attempt, MAX_RETRIES
                        )

                        is UploadRetry.File -> getString(
                            Res.string.upload_retry_file, r.attempt, MAX_RETRIES
                        )
                    }
                    messageToast.show(retry.asErrorMessage)
                }

                is ExplorerCommand.ExportFailed -> messageToast.show(
                    getString(Res.string.explorer_share_failed, command.name).asErrorMessage
                )

                is ExplorerCommand.UploadDone -> {
                    val message = when (val result = command.result) {
                        is UploadResult.Verified -> getString(Res.string.upload_verified, command.name)
                            .asSuccessMessage

                        is UploadResult.SizeOnly -> getString(Res.string.upload_size_only, command.name)
                            .asSuccessMessage

                        is UploadResult.Failed -> getString(
                            Res.string.upload_failed, command.name, result.reason
                        ).asErrorMessage
                    }
                    messageToast.show(message)
                }
            }
        }
    }

    BackHandler { viewModel.up() }

    MessageToast(state = messageToast)

    FileDeleteDialog(
        state = deleteDialogState,
        name = { viewModel.selectedFile?.name.orEmpty() },
        onOk = { viewModel.confirmDelete() }
    )

    FileCreateDialog(
        state = createDialogState,
        microFile = { viewModel.selectedFile },
        onOk = { file -> viewModel.confirmCreate(file) }
    )

    FileRenameDialog(
        state = renameDialogState,
        name = { viewModel.selectedFile?.name.orEmpty() },
        onOk = { newName -> viewModel.confirmRename(newName) }
    )

    FileInfoDialog(
        state = infoDialogState,
        name = { viewModel.selectedFile?.name.orEmpty() },
        info = { viewModel.fileInfo }
    )

    ImportScriptDialog(
        state = importDialogState,
        onOk = { pickFile() }
    )

    ExplorerScreenContent(
        files = { files.value },
        root = { viewModel.root.value },
        loading = { viewModel.loading },
        isMicroPython = viewModel.isMicroPython,
        uiEvents = {
            when (it) {
                is ExplorerEvents.OpenFolder -> viewModel.openFolder(it.file)
                is ExplorerEvents.Edit -> viewModel.edit(it.file)
                is ExplorerEvents.Info -> viewModel.onInfo(it.file)
                is ExplorerEvents.Run -> viewModel.run(it.file)
                is ExplorerEvents.Refresh -> viewModel.refresh()
                is ExplorerEvents.Up -> viewModel.up()
                is ExplorerEvents.Import -> viewModel.onImport()
                is ExplorerEvents.Rename -> viewModel.onRename(it.file)
                is ExplorerEvents.Remove -> viewModel.onDelete(it.file)
                is ExplorerEvents.New -> viewModel.onCreate(it.file)
                is ExplorerEvents.Export -> viewModel.export(it.file)
            }
        }
    )
}
