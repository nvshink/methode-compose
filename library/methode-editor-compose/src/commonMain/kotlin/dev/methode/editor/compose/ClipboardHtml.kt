package dev.methode.editor.compose

import dev.methode.editor.core.*

/** A deliberately bounded HTML subset; unsupported input falls back to plain text. */
internal object ClipboardHtml {
    private const val limit = 1_000_000
    private fun escape(text: String): String = text.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;")

    fun encode(fragment: MethodeEditorFragment): String? {
        fun supported(node: RichTextNode): Boolean = when (node) {
            is TextNode, is ChipNode -> true
            is ParagraphNode -> node.content.all(::supported)
            is HeadingNode -> node.content.all(::supported)
            is CodeBlockNode -> node.content.all(::supported)
            is BulletListNode -> node.items.all(::supported)
            is OrderedListNode -> node.items.all(::supported)
            is ListItemNode -> node.content.all(::supported)
            is QuoteNode -> node.children.all(::supported)
            is TodoNode -> node.content.all(::supported)
            is ToggleNode -> node.content.all(::supported) && node.children.all(::supported)
            else -> false
        }
        if (!fragment.blocks.all(::supported)) return null
        return buildString {
        fun inline(nodes: List<RichTextNode>) {
            nodes.forEach { node ->
                when (node) {
                    is TextNode -> {
                        val tags = buildList {
                            if (Bold in node.marks) add("strong" to "<strong>")
                            if (Italic in node.marks) add("em" to "<em>")
                            if (InlineCode in node.marks) add("code" to "<code>")
                            node.marks.filterIsInstance<Link>().firstOrNull()?.let {
                                if (safeUrl(it.href)) add("a" to "<a href=\"${escape(it.href)}\">")
                            }
                        }
                        tags.forEach { append(it.second) }
                        append(escape(node.text).replace("\n", "<br>"))
                        tags.asReversed().forEach { append("</${it.first}>") }
                    }
                    is ChipNode -> append(escape(node.label))
                    else -> Unit
                }
            }
        }
        fun block(node: RichTextNode) {
            when (node) {
                is ParagraphNode -> { append("<p>"); inline(node.content); append("</p>") }
                is HeadingNode -> { val tag = "h${node.level.coerceIn(1, 6)}"; append("<$tag>"); inline(node.content); append("</$tag>") }
                is CodeBlockNode -> { append("<pre><code>"); inline(node.content); append("</code></pre>") }
                is BulletListNode -> { append("<ul>"); node.items.forEach { block(it) }; append("</ul>") }
                is OrderedListNode -> { append("<ol start=\"${node.start}\">"); node.items.forEach { block(it) }; append("</ol>") }
                is ListItemNode -> { append("<li>"); node.content.forEach { block(it) }; append("</li>") }
                is QuoteNode -> { append("<blockquote>"); node.children.forEach { block(it) }; append("</blockquote>") }
                is TodoNode -> { append("<p>"); inline(node.content); append("</p>") }
                is ToggleNode -> { append("<p>"); inline(node.content); append("</p>"); node.children.forEach { block(it) } }
                else -> Unit
            }
        }
            fragment.blocks.forEach { block(it) }
        }
    }

    private fun safeUrl(url: String): Boolean = url.startsWith("https://", true) ||
        url.startsWith("http://", true) || url.startsWith("mailto:", true)

    private class Element(val name: String, val raw: String = "") {
        val children = mutableListOf<Any>()
    }

    fun decode(html: String): MethodeEditorFragment? {
        if (html.length > limit || html.contains('\u0000')) return null
        val root = Element("root")
        val stack = mutableListOf(root)
        val allowed = setOf("html", "body", "div", "p", "h1", "h2", "h3", "h4", "h5", "h6",
            "ul", "ol", "li", "blockquote", "pre", "br", "b", "strong", "i", "em", "code", "a", "span")
        val token = Regex("<!--[\\s\\S]*?-->|<[^<>]*>|[^<]+")
        var end = 0
        var count = 0
        for (match in token.findAll(html)) {
            if (match.range.first != end || ++count > 100_000) return null
            val value = match.value
            end = match.range.last + 1
            if (value.startsWith("<!--") || value.startsWith("<!doctype", ignoreCase = true)) continue
            if (!value.startsWith("<")) {
                stack.last().children.add(decodeEntities(value) ?: return null)
                continue
            }
            val raw = value.substring(1, value.length - 1).trim()
            val closing = raw.startsWith('/')
            val name = raw.removePrefix("/").takeWhile { it.isLetterOrDigit() }.lowercase()
            if (name !in allowed) return null
            if (closing) {
                if (stack.size == 1 || stack.last().name != name) return null
                stack.removeAt(stack.lastIndex)
            } else {
                if (stack.size >= 64) return null
                val node = Element(name, raw)
                stack.last().children.add(node)
                if (name != "br" && !raw.endsWith('/')) stack.add(node)
            }
        }
        if (end != html.length || stack.size != 1) return null
        var nextId = 0
        fun id(): NodeId = NodeId("html-${nextId++}")
        fun inline(children: List<Any>, marks: List<Mark> = emptyList()): List<RichTextNode>? {
            val result = mutableListOf<RichTextNode>()
            for (child in children) {
                if (child is String) { if (child.isNotEmpty()) result.add(TextNode(child, marks)); continue }
                child as Element
                if (child.name == "br") { result.add(TextNode("\n", marks)); continue }
                val mark: Mark? = when (child.name) {
                    "b", "strong" -> Bold
                    "i", "em" -> Italic
                    "code" -> InlineCode
                    "a" -> {
                        val href = Regex("(?i)\\bhref\\s*=\\s*([\"'])(.*?)\\1").find(child.raw)?.groupValues?.get(2)
                        val url = href?.let(::decodeEntities)
                        if (url != null && safeUrl(url)) Link(url) else null
                    }
                    "span" -> null
                    else -> return null
                }
                val active = marks.toMutableList()
                if (mark != null && mark !in active) active.add(mark)
                val style = Regex("(?i)\\bstyle\\s*=\\s*([\"'])(.*?)\\1").find(child.raw)?.groupValues?.get(2)
                val declarations = style?.split(';')?.mapNotNull { declaration ->
                    val parts = declaration.split(':', limit = 2)
                    if (parts.size == 2) parts[0].trim().lowercase() to parts[1].trim().lowercase() else null
                }.orEmpty()
                if (declarations.any { (name, value) -> name == "font-weight" && (value == "bold" || value.toIntOrNull()?.let { it >= 600 } == true) } && Bold !in active) active.add(Bold)
                if (declarations.any { (name, value) -> name == "font-style" && value == "italic" } && Italic !in active) active.add(Italic)
                result.addAll(inline(child.children, active) ?: return null)
            }
            return result
        }
        fun blocks(children: List<Any>): List<BlockNode>? {
            val result = mutableListOf<BlockNode>()
            val pending = mutableListOf<Any>()
            fun flush(): Boolean {
                if (pending.isEmpty()) return true
                if (pending.all { it is String && it.isBlank() }) { pending.clear(); return true }
                val content = inline(pending) ?: return false
                result.add(ParagraphNode(id(), content)); pending.clear(); return true
            }
            for (child in children) {
                if (child !is Element || child.name in setOf("br", "b", "strong", "i", "em", "code", "a", "span")) {
                    pending.add(child); continue
                }
                if (!flush()) return null
                when (child.name) {
                    "root", "html", "body", "div" -> result.addAll(blocks(child.children) ?: return null)
                    "p" -> result.add(ParagraphNode(id(), inline(child.children) ?: return null))
                    "h1", "h2", "h3", "h4", "h5", "h6" -> result.add(HeadingNode(id(), child.name.drop(1).toInt(), inline(child.children) ?: return null))
                    "blockquote" -> result.add(QuoteNode(id(), blocks(child.children) ?: return null))
                    "pre" -> {
                        val source = child.children.singleOrNull().let { if (it is Element && it.name == "code") it.children else child.children }
                        result.add(CodeBlockNode(id(), inline(source) ?: return null))
                    }
                    "ul", "ol" -> {
                        val items = mutableListOf<ListItemNode>()
                        for (item in child.children) {
                            if (item is String && item.isBlank()) continue
                            if (item !is Element || item.name != "li") return null
                            items.add(ListItemNode(id(), blocks(item.children) ?: return null))
                        }
                        if (child.name == "ul") result.add(BulletListNode(id(), items))
                        else {
                            val start = Regex("(?i)\\bstart\\s*=\\s*[\"']?(\\d+)").find(child.raw)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                            result.add(OrderedListNode(id(), items, start))
                        }
                    }
                    else -> return null
                }
            }
            if (!flush()) return null
            return result
        }
        return blocks(root.children)?.takeIf { it.isNotEmpty() }?.let(::MethodeEditorFragment)
    }

    private fun decodeEntities(text: String): String? {
        val pattern = Regex("&(?:amp|lt|gt|quot|apos|nbsp|#\\d+|#x[0-9a-fA-F]+);")
        val out = StringBuilder()
        var start = 0
        for (match in pattern.findAll(text)) {
            val prefix = text.substring(start, match.range.first)
            if ('&' in prefix) return null
            out.append(prefix)
            val entity = match.value
            val value = when (entity) {
                "&amp;" -> "&"; "&lt;" -> "<"; "&gt;" -> ">"; "&quot;" -> "\""; "&apos;" -> "'"; "&nbsp;" -> "\u00a0"
                else -> {
                    val number = entity.removePrefix("&#").removeSuffix(";")
                    val code = if (number.startsWith("x")) number.drop(1).toIntOrNull(16) else number.toIntOrNull()
                    if (code == null || code !in 1..0xFFFF || code in 0xD800..0xDFFF) return null
                    code.toChar().toString()
                }
            }
            out.append(value)
            start = match.range.last + 1
        }
        val tail = text.substring(start)
        if ('&' in tail) return null
        return out.append(tail).toString()
    }
}
