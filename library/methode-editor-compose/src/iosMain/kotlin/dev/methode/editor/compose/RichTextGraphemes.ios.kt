@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package dev.methode.editor.compose

import kotlinx.cinterop.useContents
import platform.Foundation.NSString

internal actual fun richGraphemeBoundaries(text: String): List<Int> = buildList {
    add(0)
    @Suppress("CAST_NEVER_SUCCEEDS")
    val string = text as NSString
    var offset = 0
    while (offset < text.length) {
        offset = string.rangeOfComposedCharacterSequenceAtIndex(offset.toULong()).useContents { (location + length).toInt() }
        add(offset)
    }
}
