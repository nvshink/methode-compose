package dev.methode.token.core

data class InlineToken(
    val label: String,
    val raw: String,
    val payload: String,
) {
    init {
        require(label.isNotEmpty()) { "label must not be empty" }
        require(raw.isNotEmpty()) { "raw must not be empty" }
        require(payload.isNotEmpty()) { "payload must not be empty" }
    }
}

data class TokenRange(
    val start: Int,
    val endExclusive: Int,
    val token: InlineToken,
) {
    init {
        require(start >= 0) { "start must be >= 0" }
        require(endExclusive > start) { "endExclusive must be > start" }
    }

    val length: Int get() = endExclusive - start
}

interface InlineTokenCodec {
    fun encode(token: InlineToken): String
    fun decode(serialized: String): InlineToken?
    fun findTokenRanges(text: String): List<TokenRange>
}

class RegexInlineTokenCodec(
    private val pattern: Regex,
    private val encodeToken: (InlineToken) -> String,
    private val decodeMatch: (MatchResult) -> InlineToken?,
) : InlineTokenCodec {
    override fun encode(token: InlineToken): String = encodeToken(token)

    override fun decode(serialized: String): InlineToken? {
        val match = pattern.matchEntire(serialized) ?: return null
        return decodeMatch(match)?.let { token ->
            token.copy(raw = serialized)
        }
    }

    override fun findTokenRanges(text: String): List<TokenRange> =
        pattern.findAll(text).mapNotNull { match ->
            decodeMatch(match)?.let { token ->
                TokenRange(
                    start = match.range.first,
                    endExclusive = match.range.last + 1,
                    token = token.copy(raw = match.value),
                )
            }
        }.toList()
}

class MarkdownLinkTokenCodec(
    private val supportedSchemes: Set<String> = setOf("ref"),
) : InlineTokenCodec {
    override fun encode(token: InlineToken): String = "[${token.label}](${token.payload})"

    override fun decode(serialized: String): InlineToken? {
        if (!serialized.startsWith("[") || !serialized.endsWith(")")) return null
        val labelEnd = serialized.indexOf("](")
        if (labelEnd <= 1) return null
        val label = serialized.substring(1, labelEnd)
        val payload = serialized.substring(labelEnd + 2, serialized.length - 1)
        if (label.isEmpty() || payload.isEmpty()) return null
        if (label.contains('[') || label.contains(']')) return null
        if (payload.contains('(') || payload.contains(')') || payload.any(Char::isWhitespace)) return null

        val scheme = payload.substringBefore(':', missingDelimiterValue = "")
        if (scheme.isEmpty() || scheme !in supportedSchemes) return null

        return InlineToken(label = label, raw = serialized, payload = payload)
    }

    override fun findTokenRanges(text: String): List<TokenRange> {
        if (text.isEmpty()) return emptyList()

        val ranges = mutableListOf<TokenRange>()
        var cursor = 0
        while (cursor < text.length) {
            val start = text.indexOf('[', cursor)
            if (start == -1) break

            val labelEnd = text.indexOf("](", start + 1)
            if (labelEnd == -1) break

            val payloadEnd = text.indexOf(')', labelEnd + 2)
            if (payloadEnd == -1) break

            val raw = text.substring(start, payloadEnd + 1)
            val token = decode(raw)
            if (token != null) {
                ranges += TokenRange(
                    start = start,
                    endExclusive = payloadEnd + 1,
                    token = token.copy(raw = raw),
                )
                cursor = payloadEnd + 1
            } else {
                cursor = start + 1
            }
        }
        return ranges
    }
}

object InlineTokenCodecs {
    fun markdownLink(
        supportedSchemes: Set<String> = setOf("ref"),
    ): InlineTokenCodec = MarkdownLinkTokenCodec(supportedSchemes)

    fun regex(
        pattern: Regex,
        encode: (InlineToken) -> String,
        decode: (MatchResult) -> InlineToken?,
    ): InlineTokenCodec = RegexInlineTokenCodec(pattern, encode, decode)
}

object TokenParser {
    fun parse(text: String, codec: InlineTokenCodec): List<TokenRange> = codec.findTokenRanges(text)
}

object TokenProjector {
    fun plainText(text: String, codec: InlineTokenCodec): String =
        plainText(text, TokenParser.parse(text, codec))

    fun plainText(text: String, tokens: List<TokenRange>): String =
        TokenEdits.replaceRanges(text, tokens) { it.token.label }
}

object TokenNormalizer {
    fun normalize(text: String, codec: InlineTokenCodec): String {
        val tokens = TokenParser.parse(text, codec)
        if (tokens.isEmpty()) return text
        return TokenEdits.replaceRanges(text, tokens) { codec.encode(it.token) }
    }
}

object TokenEdits {
    fun replaceTokenWithLabel(text: String, tokenRange: TokenRange): String =
        replaceRange(text, tokenRange, tokenRange.token.label)

    fun replaceToken(text: String, tokenRange: TokenRange, replacement: InlineToken, codec: InlineTokenCodec): String =
        replaceRange(text, tokenRange, codec.encode(replacement))

    fun insertToken(
        text: String,
        start: Int,
        endExclusive: Int = start,
        token: InlineToken,
        codec: InlineTokenCodec,
    ): String {
        require(start in 0..text.length) { "start out of bounds" }
        require(endExclusive in start..text.length) { "endExclusive out of bounds" }
        return text.replaceRange(start, endExclusive, codec.encode(token))
    }

    fun replaceRanges(
        text: String,
        tokens: List<TokenRange>,
        replacement: (TokenRange) -> String,
    ): String {
        if (tokens.isEmpty()) return text

        val orderedTokens = tokens.sortedBy(TokenRange::start)
        val builder = StringBuilder()
        var cursor = 0
        for (tokenRange in orderedTokens) {
            require(tokenRange.start >= cursor) { "token ranges must not overlap" }
            require(tokenRange.endExclusive <= text.length) { "token range exceeds text length" }
            if (cursor < tokenRange.start) {
                builder.append(text.substring(cursor, tokenRange.start))
            }
            builder.append(replacement(tokenRange))
            cursor = tokenRange.endExclusive
        }
        if (cursor < text.length) {
            builder.append(text.substring(cursor))
        }
        return builder.toString()
    }

    private fun replaceRange(text: String, tokenRange: TokenRange, replacement: String): String {
        require(tokenRange.endExclusive <= text.length) { "token range exceeds text length" }
        return text.replaceRange(tokenRange.start, tokenRange.endExclusive, replacement)
    }
}
