package micro.repl.ma7moud3ly.platform

/**
 * Hands a file from the board to the device the app runs on.
 *
 * What that means is up to the platform: the share sheet on Android ("send to",
 * "open in"), a save dialog on the desktop, a download in the browser.
 */
interface FileExporter {

    /**
     * Offers [bytes] under [name].
     *
     * @return false if the file could not be handed over; a dismissed dialog
     * counts as handed over.
     */
    suspend fun export(name: String, bytes: ByteArray): Boolean
}
