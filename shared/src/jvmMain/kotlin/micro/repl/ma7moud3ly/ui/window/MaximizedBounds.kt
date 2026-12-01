/*
 * Created by Mahmoud Aly - engma7moud3ly@gmail.com
 * Project Micro REPL - https://github.com/Ma7moud3ly/micro-repl
 * Copyright (c) 2023 . MIT license.
 *
 */

package micro.repl.ma7moud3ly.ui.window

import java.awt.Frame
import java.awt.Rectangle
import java.awt.Toolkit

private val isWindows: Boolean =
    System.getProperty("os.name").orEmpty().lowercase().startsWith("windows")

/**
 * On Windows, limits the maximized size of this undecorated window to the part of its
 * screen the taskbar leaves free. Takes effect the next time it is maximized.
 */
fun Frame.fitMaximizedToWorkArea() {
    if (isWindows.not()) return
    val screen = graphicsConfiguration.bounds
    val insets = Toolkit.getDefaultToolkit().getScreenInsets(graphicsConfiguration)
    maximizedBounds = Rectangle(
        screen.x + insets.left,
        screen.y + insets.top,
        screen.width - insets.left - insets.right,
        screen.height - insets.top - insets.bottom
    )
}
