package micro.repl.ma7moud3ly.platform

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.write
import org.koin.core.annotation.Single

/** Saves a file wherever the user picks in the save dialog. */
@Single(binds = [FileExporter::class])
class DesktopFileExporter : FileExporter {

    override suspend fun export(name: String, bytes: ByteArray): Boolean {
        val dot = name.lastIndexOf('.')
        val file = FileKit.openFileSaver(
            suggestedName = if (dot > 0) name.substring(0, dot) else name,
            defaultExtension = if (dot > 0) name.substring(dot + 1) else null,
            directory = null
        ) ?: return true
        return try {
            file.write(bytes)
            true
        } catch (e: Exception) {
            AppLog.e(TAG, "export - cannot write ${file.name}", e)
            false
        }
    }

    private companion object {
        const val TAG = "DesktopFileExporter"
    }
}
