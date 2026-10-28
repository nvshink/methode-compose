@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.methode.editor.compose

private fun graphemeOffsets(text: String): String = js("Array.from(new Intl.Segmenter(undefined, {granularity:'grapheme'}).segment(text), part => part.index).concat(text.length).join(',')")

internal actual fun richGraphemeBoundaries(text: String): List<Int> = graphemeOffsets(text).split(',').map(String::toInt)
