package micro.repl.ma7moud3ly.platform

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Single
import java.io.File

/**
 * Shares a file through the system chooser, so it can be sent to or opened in any
 * app that takes it. The copy lives in the app's cache, under `shared/`.
 */
@Single(binds = [FileExporter::class])
class AndroidFileExporter(private val context: Context) : FileExporter {

    override suspend fun export(name: String, bytes: ByteArray): Boolean {
        val file = withContext(Dispatchers.IO) {
            try {
                val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                // one file at a time is enough; older copies only take space
                dir.listFiles()?.forEach { it.delete() }
                File(dir, name).apply { writeBytes(bytes) }
            } catch (e: Exception) {
                AppLog.e(TAG, "export - cannot write $name", e)
                null
            }
        } ?: return false
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(file.extension.lowercase())
                ?: "application/octet-stream"
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            // the application context has no task of its own to put the chooser in
            context.startActivity(
                Intent.createChooser(send, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } catch (e: Exception) {
            AppLog.e(TAG, "export - cannot share $name", e)
            false
        }
    }

    private companion object {
        const val TAG = "AndroidFileExporter"
    }
}
