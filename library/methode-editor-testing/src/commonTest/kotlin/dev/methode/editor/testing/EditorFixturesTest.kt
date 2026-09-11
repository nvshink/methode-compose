package dev.methode.editor.testing

import kotlin.test.Test
import kotlin.test.assertEquals

class EditorFixturesTest {
    @Test
    fun createsDeterministicDocument() {
        assertEquals("test-document", testDocument().id.value)
    }
}
