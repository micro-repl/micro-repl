package micro.repl.ma7moud3ly.feature.explorer

import micro.repl.ma7moud3ly.model.MicroFile
import micro.repl.ma7moud3ly.model.MicroPath
import micro.repl.ma7moud3ly.model.UploadResult
import micro.repl.ma7moud3ly.model.UploadRetry

sealed interface ExplorerEvents {
    data class Run(val file: MicroFile) : ExplorerEvents
    data class OpenFolder(val file: MicroFile) : ExplorerEvents
    data class Remove(val file: MicroFile) : ExplorerEvents
    data class Rename(val file: MicroFile) : ExplorerEvents
    data class Edit(val file: MicroFile) : ExplorerEvents
    data class Info(val file: MicroFile) : ExplorerEvents
    data class New(val file: MicroFile) : ExplorerEvents
    data class Export(val file: MicroFile) : ExplorerEvents
    data object Import : ExplorerEvents
    data object Refresh : ExplorerEvents
    data object Up : ExplorerEvents
}

sealed interface ExplorerCommand {
    data object OpenTerminal : ExplorerCommand
    data object OpenEditor : ExplorerCommand
    data object Back : ExplorerCommand
    data object Refreshing : ExplorerCommand

    /** An import had to send a chunk or the whole file again. */
    data class UploadRetrying(val retry: UploadRetry) : ExplorerCommand

    /** [name] could not be read from the board, or not handed over. */
    data class ExportFailed(val name: String) : ExplorerCommand

    /** An import of [name] ended with [result]. */
    data class UploadDone(val name: String, val result: UploadResult) : ExplorerCommand
}
