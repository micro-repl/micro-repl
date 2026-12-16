/*
 * Created by Mahmoud Aly - engma7moud3ly@gmail.com
 * Project Micro REPL - https://github.com/Ma7moud3ly/micro-repl
 * Copyright (c) 2023 . MIT license.
 *
 */

package micro.repl.ma7moud3ly.managers

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.coroutines.withTimeoutOrNull
import micro.repl.ma7moud3ly.model.MicroFile
import micro.repl.ma7moud3ly.model.RemoteFileInfo
import micro.repl.ma7moud3ly.model.UploadResult
import micro.repl.ma7moud3ly.model.UploadRetry
import micro.repl.ma7moud3ly.util.Crc32
import kotlin.io.encoding.Base64
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import micro.repl.ma7moud3ly.platform.AppDispatchers
import micro.repl.ma7moud3ly.platform.AppLog
import org.koin.core.annotation.Single


/**
 * The board's filesystem, as the Files Explorer sees it: listing, creating,
 * deleting, renaming, reading and writing files and directories.
 *
 * There is no file protocol on the wire. Every operation is a snippet of
 * MicroPython from [CommandsManager], run silently through [replManager], whose
 * printed reply is decoded back into [MicroFile]s.
 *
 * [listDir] publishes what it finds to [files]; everything else answers its caller
 * directly.
 *
 * @param replManager Runs the snippets on the board and hands back what they printed.
 */
@Single
class RemoteFilesManager(
    private val replManager: ReplManager,
    private val dispatchers: AppDispatchers
) {

    private val _files = MutableStateFlow<List<MicroFile>>(emptyList())

    /** Contents of the directory last listed by [listDir]. */
    val files: StateFlow<List<MicroFile>> = _files.asStateFlow()

    companion object {
        private const val TAG = "RemoteFilesManager"

        /**
         * The bytes [upload] sends in one command. Small enough for the board to hold
         * the command and its base64 text in RAM at once.
         */
        internal const val CHUNK_SIZE = 2 * 1024

        /** How often a chunk, or the whole file, is sent again before [upload] gives up. */
        const val MAX_RETRIES = 3

        /** How long one chunk may take before it counts as lost. */
        private val CHUNK_TIMEOUT = 15.seconds

        /** How long the board may take to read a whole file back for its CRC. */
        private val VERIFY_TIMEOUT = 120.seconds

        /** `# <numbers…>`, the line the upload commands answer with. */
        private val REPORT = Regex("""#((?:\s+-?\d+)+)""")
    }

    /** Keeps the chunks of one upload from mixing with another's. */
    private val writeMutex = Mutex()


    /**
     * The current working directory path on the MicroPython board.
     */
    private var path = ""

    /**
     * Lists the files and directories in the current working directory.
     *
     * This method sends a command to the MicroPython board to list the contents
     * of the current working directory. The response from the board is then
     * decoded into a list of `MicroFile` objects, which is then passed to the
     * [files] flow.
     */
    suspend fun listDir(path: String) {
        AppLog.v(TAG, "path: $path")
        this.path = path
        val code = CommandsManager.listDir(path)
        // a board that gives no listing has nothing to show
        _files.value = decodeFiles(replManager.writeInSilentMode(code)) ?: emptyList()
    }

    /** Empties [files], for a listing that belongs to another session. */
    fun clear() {
        _files.value = emptyList()
    }

    /**
     * Lists the files and directories in the current working directory.
     * This method calls the overloaded `listDir` method with the current path.
     */
    suspend fun listDir() {
        listDir(this.path)
    }

    /**
     * Removes a file or directory.
     *
     * @param file The `MicroFile` object representing the file or directory to remove.
     */
    suspend fun remove(file: MicroFile) {
        val code = if (file.isFile) CommandsManager.removeFile(file)
        else CommandsManager.removeDirectory(file)
        updateFiles(replManager.writeInSilentMode(code))
    }

    /**
     * Creates a new file or directory.
     *
     * @param file The `MicroFile` object representing the file or directory to create.
     */
    suspend fun new(file: MicroFile) {
        val code = if (file.isFile) CommandsManager.makeFile(file)
        else CommandsManager.makeDirectory(file)
        updateFiles(replManager.writeInSilentMode(code))
    }

    /**
     * Renames a file or directory.
     *
     * @param src The `MicroFile` object representing the source file or directory.
     * @param dst The `MicroFile` object representing the destination file or directory.
     */
    suspend fun rename(src: MicroFile, dst: MicroFile) {
        val code = CommandsManager.rename(src, dst)
        updateFiles(replManager.writeInSilentMode(code))
    }

    /**
     * Reads the contents of a file.
     *
     * @param path The path to the file to read.
     * @return The contents of the file.
     */
    suspend fun read(path: String): String {
        val code = CommandsManager.readFile(path)
        return replManager.writeInSilentMode(code)
    }

    /**
     * Writes text to a file as UTF-8, checked like any other [upload].
     *
     * @param path The path to the file to write to.
     * @param content The content to write to the file.
     * @param onRetry Told about every chunk or file that has to be sent again.
     * @return false if the file could not be written and checked.
     */
    suspend fun write(
        path: String,
        content: String,
        onRetry: (UploadRetry) -> Unit = {}
    ): Boolean = upload(path, content.encodeToByteArray(), onRetry) !is UploadResult.Failed

    /**
     * Writes binary content to a file, checked like any other [upload].
     *
     * @param path The path to the file to write to.
     * @param bytes The bytes to write to the file.
     * @param onRetry Told about every chunk or file that has to be sent again.
     */
    suspend fun writeBinary(
        path: String,
        bytes: ByteArray,
        onRetry: (UploadRetry) -> Unit = {}
    ): UploadResult = upload(path, bytes, onRetry)

    /**
     * Uploads [bytes] to [path] and makes sure they arrived whole.
     *
     * 1. The bytes go, in chunks of [CHUNK_SIZE], to `<path>.tmp`. The board answers
     *    each chunk with its offset, length and CRC-32; a chunk that doesn't match is
     *    sent again, up to [MAX_RETRIES] times.
     * 2. The board then reads the whole temporary file back. Only if its size and CRC
     *    match is it moved over [path], so a failed upload never leaves a broken file
     *    behind. Otherwise the whole file is sent again, up to [MAX_RETRIES] times.
     *
     * A board without `binascii.crc32` can only be checked for sizes; that upload ends
     * [UploadResult.SizeOnly].
     */
    suspend fun upload(
        path: String,
        bytes: ByteArray,
        onRetry: (UploadRetry) -> Unit = {}
    ): UploadResult = writeMutex.withLock {
        withContext(dispatchers.io) {
            AppLog.v(TAG, "upload: $path, ${bytes.size} bytes")
            val temp = "$path.tmp"
            val expected = Crc32.of(bytes)
            var reason = "unknown"
            for (attempt in 0..MAX_RETRIES) {
                if (attempt > 0) {
                    AppLog.w(TAG, "upload: $path again ($attempt/$MAX_RETRIES): $reason")
                    onRetry(UploadRetry.File(attempt, reason))
                }
                val crcKnown = sendChunks(temp, bytes, onRetry)
                if (crcKnown == null) {
                    reason = "a chunk failed ${MAX_RETRIES + 1} times"
                    continue
                }
                val info = fileInfo(temp, VERIFY_TIMEOUT)
                reason = when {
                    info == null -> "the board did not report the file"
                    info.size != bytes.size.toLong() -> "size ${info.size} instead of ${bytes.size}"
                    info.crc != null && info.crc != expected -> "CRC mismatch"
                    else -> {
                        if (succeeds(CommandsManager.replaceFile(src = temp, dst = path)).not()) {
                            "the board could not rename the file"
                        } else {
                            AppLog.i(TAG, "upload: $path verified")
                            return@withContext if (crcKnown && info.crc != null) UploadResult.Verified
                            else UploadResult.SizeOnly
                        }
                    }
                }
            }
            AppLog.e(TAG, "upload: $path failed: $reason")
            silently(CommandsManager.removeQuietly(temp), CHUNK_TIMEOUT)
            UploadResult.Failed(reason)
        }
    }

    /**
     * Sends [bytes] to [path] chunk by chunk, each checked and retried.
     *
     * @return null if a chunk failed every time, else whether the board could
     * report CRCs.
     */
    private suspend fun sendChunks(
        path: String,
        bytes: ByteArray,
        onRetry: (UploadRetry) -> Unit
    ): Boolean? {
        val total = maxOf(1, (bytes.size + CHUNK_SIZE - 1) / CHUNK_SIZE)
        var crcKnown = true
        for (index in 0 until total) {
            val offset = index * CHUNK_SIZE
            val end = minOf(offset + CHUNK_SIZE, bytes.size)
            val code = CommandsManager.writeChunk(
                path, offset, Base64.encode(bytes, offset, end)
            )
            val expected = Crc32.of(bytes, offset, end)
            var done = false
            for (attempt in 0..MAX_RETRIES) {
                if (attempt > 0) onRetry(UploadRetry.Chunk(index + 1, total, attempt))
                val report = report(silently(code, CHUNK_TIMEOUT))
                val ok = report != null && report.size == 3 &&
                        report[0] == offset.toLong() &&
                        report[1] == (end - offset).toLong() &&
                        (report[2] == -1L || report[2] == expected)
                if (ok) {
                    if (report?.getOrNull(2) == -1L) crcKnown = false
                    done = true
                    break
                }
                AppLog.w(TAG, "chunk ${index + 1}/$total failed: $report")
            }
            if (!done) return null
        }
        return crcKnown
    }

    /**
     * Reads a file of any kind, text or binary, and checks it against the size and
     * CRC-32 the board reports. A copy that doesn't match is read again, up to
     * [MAX_RETRIES] times.
     *
     * @param onRetry Told every time the file has to be read again.
     * @return the bytes, or null if no copy matched.
     */
    suspend fun readBinary(
        path: String,
        onRetry: (UploadRetry) -> Unit = {}
    ): ByteArray? = writeMutex.withLock {
        withContext(dispatchers.io) {
            var reason = "unknown"
            for (attempt in 0..MAX_RETRIES) {
                if (attempt > 0) {
                    AppLog.w(TAG, "readBinary: $path again ($attempt/$MAX_RETRIES): $reason")
                    onRetry(UploadRetry.File(attempt, reason))
                }
                val info = fileInfo(path, VERIFY_TIMEOUT)
                if (info == null) {
                    reason = "the board did not report the file"
                    continue
                }
                val text = silently(CommandsManager.readBinary(path), VERIFY_TIMEOUT)
                val bytes = text?.let {
                    try {
                        Base64.decode(it.filterNot(Char::isWhitespace))
                    } catch (e: IllegalArgumentException) {
                        null
                    }
                }
                reason = when {
                    bytes == null -> "the board sent no readable copy"
                    bytes.size.toLong() != info.size -> "size ${bytes.size} instead of ${info.size}"
                    info.crc != null && Crc32.of(bytes) != info.crc -> "CRC mismatch"
                    else -> return@withContext bytes
                }
            }
            AppLog.e(TAG, "readBinary: $path failed: $reason")
            null
        }
    }

    /**
     * Size, CRC-32 and time of the last change of the file at [path], worked out on
     * the board, or null if it couldn't.
     */
    suspend fun info(path: String): RemoteFileInfo? = withContext(dispatchers.io) {
        fileInfo(path, VERIFY_TIMEOUT)
    }

    private suspend fun fileInfo(path: String, timeout: Duration): RemoteFileInfo? {
        val result = silently(CommandsManager.fileInfo(path), timeout) ?: return null
        val match = Regex("""#\s+(\d+)\s+(-?\d+)\s+(\S+ \S+)""").find(result) ?: return null
        val (size, crc, time) = match.destructured
        return RemoteFileInfo(
            size = size.toLong(),
            crc = crc.toLong().takeIf { it >= 0 },
            modified = time
        )
    }

    /** The numbers of the `# …` line in [result], or null when there is none. */
    private fun report(result: String?): List<Long>? {
        val match = REPORT.find(result ?: return null) ?: return null
        return match.groupValues[1].trim().split(Regex("\\s+")).map { it.toLong() }
    }

    /**
     * Runs [code] silently, or gives up after [timeout] and interrupts the board, so a
     * lost answer can't hang the upload.
     */
    private suspend fun silently(code: String, timeout: Duration): String? {
        val result = withTimeoutOrNull(timeout) { replManager.writeInSilentMode(code) }
        if (result == null) {
            AppLog.w(TAG, "no answer within $timeout")
            replManager.writeCommand(CommandsManager.TERMINATE)
        }
        return result
    }

    /** Runs [code], which prints a number on success; a board that fails prints none. */
    private suspend fun succeeds(code: String): Boolean {
        val result = silently(code, CHUNK_TIMEOUT) ?: return false
        AppLog.i(TAG, "result $result")
        return result.trim().toIntOrNull() != null
    }

    /** Publishes the listing in [json] to [files], keeping the current one if it can't be read. */
    private fun updateFiles(json: String) {
        decodeFiles(json)?.let { _files.value = it }
    }

    /**
     * Decodes the JSON response from the board manager into a list of `MicroFile` objects.
     *
     * This method parses the JSON response received from the MicroPython board
     * and creates a list of `MicroFile` objects representing the files and
     * directories in the current working directory. objects are sorted to show directories
     * first then files.
     *
     * @param json The JSON response string received from the board manager.
     * @return the files, or null when [json] is not a listing.
     */
    private fun decodeFiles(json: String): List<MicroFile>? {
        val list = mutableListOf<MicroFile>()
        val jsonFormated = json.replace("(", "[").replace(")", "]").replace("'", "\"")
        val items: JsonArray?
        try {
            items = Json.parseToJsonElement(jsonFormated).jsonArray
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
        for (i in items.indices) {
            val item = items[i] as? JsonArray ?: continue
            val length = item.size

            if (length >= 3) {
                val name = (item[0] as? JsonPrimitive)?.content.orEmpty()
                val type = (item[1] as? JsonPrimitive)?.intOrNull ?: 0x8000
                val size = if (length == 4) ((item[3] as? JsonPrimitive)?.intOrNull ?: 0)
                else 0
                list.add(MicroFile(name = name, path = this.path, type = type, size = size))
            }
        }
        val sortedFiles = list.sortedBy { file ->
            if (file.isDIRECTORY) {
                0 // Prioritized directories comes first
            } else {
                1 // Other files come after
            }
        }
        AppLog.i(TAG, sortedFiles.toString())
        return sortedFiles
    }
}
