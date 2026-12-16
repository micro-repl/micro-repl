package micro.repl.ma7moud3ly.platform

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.download
import org.koin.core.annotation.Single

/** Hands a file to the browser as a download. */
@Single(binds = [FileExporter::class])
class WebFileExporter : FileExporter {

    override suspend fun export(name: String, bytes: ByteArray): Boolean = try {
        FileKit.download(bytes = bytes, fileName = name)
        true
    } catch (e: Exception) {
        AppLog.e(TAG, "export - cannot download $name", e)
        false
    }

    private companion object {
        const val TAG = "WebFileExporter"
    }
}
