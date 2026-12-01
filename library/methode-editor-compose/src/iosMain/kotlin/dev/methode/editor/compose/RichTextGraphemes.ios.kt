@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package dev.methode.editor.compose

import kotlinx.cinterop.useContents
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.rangeOfComposedCharacterSequenceAtIndex

internal actual fun richGraphemeBoundaries(text: String): List<Int> = buildList {
    add(0)
    val string = NSString.create(string = text)
    var offset = 0
    while (offset < text.length) {
        offset = string.rangeOfComposedCharacterSequenceAtIndex(offset.toULong()).useContents { (location + length).toInt() }
        add(offset)
    }
}
