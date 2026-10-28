package dev.methode.editor.compose

import android.icu.text.BreakIterator

internal actual fun richGraphemeBoundaries(text: String): List<Int> {
    val iterator = BreakIterator.getCharacterInstance(java.util.Locale.ROOT)
    iterator.setText(text)
    return buildList {
        var offset = iterator.first()
        while (offset != BreakIterator.DONE) { add(offset); offset = iterator.next() }
    }
}
