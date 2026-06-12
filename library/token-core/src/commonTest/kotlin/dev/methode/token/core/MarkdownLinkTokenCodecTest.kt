package dev.methode.token.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MarkdownLinkTokenCodecTest {
    private val codec = MarkdownLinkTokenCodec(setOf("ref"))
    private val customCodec = InlineTokenCodecs.regex(
        pattern = Regex("""\{\{token:([^|}]+)\|([^}]+)}}"""),
        encode = { token -> "{{token:${token.label}|${token.payload}}}" },
        decode = { match ->
            val label = match.groupValues[1]
            val payload = match.groupValues[2]
            if (label.isBlank() || payload.isBlank()) {
                null
            } else {
                InlineToken(
                    label = label,
                    raw = match.value,
                    payload = payload,
                )
            }
        },
    )

    @Test
    fun `parse supported markdown token`() {
        val source = "Check [UserService](ref://class/com.example.UserService) now."

        val parsed = TokenParser.parse(source, codec)

        assertEquals(1, parsed.size)
        assertEquals("UserService", parsed.single().token.label)
        assertEquals("ref://class/com.example.UserService", parsed.single().token.payload)
    }

    @Test
    fun `parse multiple supported markdown tokens`() {
        val source = "[User](ref://class/User) and [Order](ref://class/Order)"

        val parsed = TokenParser.parse(source, codec)

        assertEquals(2, parsed.size)
        assertEquals("User", parsed[0].token.label)
        assertEquals("Order", parsed[1].token.label)
    }

    @Test
    fun `ignore unsupported scheme`() {
        val source = "Visit [site](https://example.com)"

        val parsed = TokenParser.parse(source, codec)

        assertTrue(parsed.isEmpty())
    }

    @Test
    fun `ignore malformed token without closing payload`() {
        val source = "Check [UserService](ref://class/com.example.UserService now."

        val parsed = TokenParser.parse(source, codec)

        assertTrue(parsed.isEmpty())
    }

    @Test
    fun `reject labels with nested brackets`() {
        val decoded = codec.decode("[User[Service]](ref://class/UserService)")

        assertNull(decoded)
    }

    @Test
    fun `project markdown token into plain text label`() {
        val source = "Check [UserService](ref://class/com.example.UserService) now."

        val projected = TokenProjector.plainText(source, codec)

        assertEquals("Check UserService now.", projected)
    }

    @Test
    fun `normalize tokens using codec encoding`() {
        val source = "Use [User Service](ref://class/UserService) then [Order](ref://class/Order)"

        val normalized = TokenNormalizer.normalize(source, codec)

        assertEquals(source, normalized)
    }

    @Test
    fun `replace token with label`() {
        val source = "Call [UserService](ref://class/UserService) today."
        val tokenRange = TokenParser.parse(source, codec).single()

        val updated = TokenEdits.replaceTokenWithLabel(source, tokenRange)

        assertEquals("Call UserService today.", updated)
    }

    @Test
    fun `replace token with another token`() {
        val source = "Call [UserService](ref://class/UserService) today."
        val tokenRange = TokenParser.parse(source, codec).single()

        val updated = TokenEdits.replaceToken(
            text = source,
            tokenRange = tokenRange,
            replacement = InlineToken(
                label = "OrderService",
                raw = "[OrderService](ref://class/OrderService)",
                payload = "ref://class/OrderService",
            ),
            codec = codec,
        )

        assertEquals("Call [OrderService](ref://class/OrderService) today.", updated)
    }

    @Test
    fun `insert token over selected text`() {
        val source = "Call service today."

        val updated = TokenEdits.insertToken(
            text = source,
            start = 5,
            endExclusive = 12,
            token = InlineToken(
                label = "UserService",
                raw = "[UserService](ref://class/UserService)",
                payload = "ref://class/UserService",
            ),
            codec = codec,
        )

        assertEquals("Call [UserService](ref://class/UserService) today.", updated)
    }

    @Test
    fun `decoded token keeps canonical raw`() {
        val raw = "[UserService](ref://class/UserService)"

        val token = codec.decode(raw)

        assertEquals(raw, token?.raw)
    }

    @Test
    fun `parser reports token boundaries`() {
        val source = "A [User](ref://class/User) B"

        val range = TokenParser.parse(source, codec).single()

        assertEquals(2, range.start)
        assertEquals(26, range.endExclusive)
        assertFalse(source.substring(range.start, range.endExclusive).isEmpty())
    }

    @Test
    fun `custom regex codec supports alternate raw token form`() {
        val source = "Call {{token:UserService|ref://class/UserService}} now."

        val parsed = TokenParser.parse(source, customCodec)
        val projected = TokenProjector.plainText(source, customCodec)
        val normalized = TokenNormalizer.normalize(source, customCodec)

        assertEquals(1, parsed.size)
        assertEquals("UserService", parsed.single().token.label)
        assertEquals("ref://class/UserService", parsed.single().token.payload)
        assertEquals("Call UserService now.", projected)
        assertEquals(source, normalized)
    }
}
