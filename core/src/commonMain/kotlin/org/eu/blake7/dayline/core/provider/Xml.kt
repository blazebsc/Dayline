package org.eu.blake7.dayline.core.provider

/**
 * Minimal streaming-ish XML reader, just enough for the documents Dayline consumes
 * (KAMAR web services responses, RSS feeds, and the school.kiwi portal's server-
 * rendered HTML). Not a general parser: no DTD, no namespaces beyond stripping
 * prefixes. HTML tolerance: void elements close themselves, script/style bodies are
 * skipped raw, attribute values may be unquoted.
 *
 * ponytail: hand parser instead of an HTML library; no multiplatform one exists that
 * is worth the dependency. If pages ever outgrow this, swap in a real parser behind
 * the same Element facade.
 */
internal class XmlElement(
    val tag: String,
    val attributes: Map<String, String> = emptyMap(),
    val children: List<XmlElement> = emptyList(),
    val text: String = "",
) {
    /** Nearest enclosing element, or null for the root. Set while building the tree. */
    var parent: XmlElement? = null
        internal set

    /** True when the class attribute contains [name] as a whole word. */
    fun hasClass(name: String): Boolean =
        (attributes["class"] ?: "").split(' ').any { it == name }

    /** Ancestor chain, nearest first. */
    internal fun ancestors(): Sequence<XmlElement> = generateSequence(parent) { it.parent }

    /** First descendant (or self) whose class list contains [name]. */
    fun firstWithClass(name: String): XmlElement? =
        if (hasClass(name)) this else children.firstNotNullOfOrNull { it.firstWithClass(name) }

    /** All descendants whose class list contains [name], document order. */
    fun allWithClass(name: String): List<XmlElement> =
        (listOf(this).filter { it.hasClass(name) } + children.flatMap { it.allWithClass(name) })

    /** Own text plus all descendant text, concatenated in document order. */
    fun allText(): String = text + children.joinToString("") { it.allText() }
    /** First child element with this tag, or null. */
    fun child(tag: String): XmlElement? = children.firstOrNull { it.tag == tag }

    /** All direct child elements with this tag. */
    fun children(tag: String): List<XmlElement> = children.filter { it.tag == tag }

    /** Text of first child with this tag, or fallback. */
    fun text(tag: String, fallback: String = ""): String = child(tag)?.text ?: fallback

    /** Attribute value ignoring namespace prefix, or null. */
    fun attr(localName: String): String? = attributes.entries
        .firstOrNull { it.key.substringAfter(':') == localName }?.value

    /** Recursively find the first element with this tag (depth-first). */
    fun first(tag: String): XmlElement? {
        child(tag)?.let { return it }
        for (c in children) c.first(tag)?.let { return it }
        return null
    }

    /** Recursively find all elements with this tag, depth-first. */
    fun all(tag: String): List<XmlElement> = buildList {
        for (c in children) {
            if (c.tag == tag) add(c)
            addAll(c.all(tag))
        }
    }
}

internal object Xml {
    fun parse(source: String): XmlElement {
        // Skip anything before the first '<': BOMs, stray PHP notices, whitespace.
        // The portal's pages have been seen to carry such prefixes.
        val start = source.indexOf('<')
        if (start == -1) error("No root element found")
        val s = Parser(source.substring(start))
        s.skipProlog()
        val root = s.readElement() ?: error("No root element found")
        return root
    }
}

private class Parser(private val src: String) {
    private var i = 0

    private fun more() = i < src.length
    private fun peek() = src[i]
    private fun startsWith(s: String) = src.regionMatches(i, s, 0, s.length)

    fun skipProlog() {
        while (more()) {
            skipWhitespace()
            if (startsWith("<?")) skipUntil("?>")
            else if (startsWith("<!--")) skipUntil("-->")
            else if (startsWith("<!DOCTYPE")) skipUntil(">")
            else break
        }
    }

    private fun skipWhitespace() {
        while (more() && peek().isWhitespace()) i++
    }

    private fun skipUntil(end: String) {
        while (more() && !startsWith(end)) i++
        i += end.length
    }

    private fun startsWithIgnoreCase(s: String): Boolean =
        src.regionMatches(i, s, 0, s.length, ignoreCase = true)

    fun readElement(): XmlElement? {
        skipWhitespace()
        if (!more() || peek() != '<') return null
        if (startsWith("<?") || startsWith("<!--") || startsWith("<!")) {
            skipUntil(if (startsWith("<!--")) "-->" else ">")
            return readElement()
        }
        i++ // consume '<'
        val tag = readName() ?: return null
        val attrs = readAttributes()
        skipWhitespace()
        if (startsWith("/>")) { // self-closing
            i += 2
            return XmlElement(tag, attrs)
        }
        if (more() && peek() == '>') i++
        if (tag.lowercase() in VOID_TAGS) return XmlElement(tag, attrs)
        if (tag.lowercase() in RAW_TEXT_TAGS) {
            // script/style: consume everything raw up to the real closing tag.
            val close = "</${tag}"
            val start = i
            while (more() && !startsWithIgnoreCase(close)) i++
            val raw = src.substring(start, i)
            skipUntil(">")
            return XmlElement(tag, attrs, text = raw)
        }
        val (children, text) = readContent(tag)
        val element = XmlElement(tag, attrs, children, text.trim())
        children.forEach { it.parent = element }
        return element
    }

    private fun readName(): String? {
        val start = i
        while (more() && (peek().isLetterOrDigit() || peek() in "._-:")) i++
        return if (i > start) src.substring(start, i) else null
    }

    private fun readAttributes(): Map<String, String> {
        val attrs = mutableMapOf<String, String>()
        while (more()) {
            skipWhitespace()
            if (!more() || peek() == '>' || peek() == '/') break
            val name = readName() ?: break
            skipWhitespace()
            if (more() && peek() == '=') {
                i++
                skipWhitespace()
                val quote = peek()
                if (quote == '"' || quote == '\'') {
                    i++
                    val start = i
                    while (more() && peek() != quote) i++
                    attrs[name] = unescape(src.substring(start, i))
                    if (more()) i++
                } else {
                    // HTML allows unquoted values: class=foo
                    val start = i
                    while (more() && !peek().isWhitespace() && peek() != '>') i++
                    attrs[name] = unescape(src.substring(start, i))
                }
            } else {
                attrs[name] = "" // bare attribute
            }
        }
        return attrs
    }

    private fun readContent(closingTag: String): Pair<List<XmlElement>, String> {
        val children = mutableListOf<XmlElement>()
        val text = StringBuilder()
        while (more()) {
            if (startsWith("</")) {
                skipUntil(">")
                return children to text.toString()
            }
            if (startsWith("<![CDATA[")) {
                i += 9
                val start = i
                while (more() && !startsWith("]]>")) i++
                text.append(src.substring(start, i))
                i += (if (startsWith("]]>")) 3 else 0)
                continue
            }
            if (startsWith("<!--")) { skipUntil("-->"); continue }
            if (startsWith("<")) {
                // text content before the child element stays as text
                readElement()?.let { children.add(it) }
                continue
            }
            if (peek() == '&') { text.append(readEntity()); continue }
            text.append(peek()); i++
        }
        return children to text.toString() // unterminated tag; caller decides
    }

    private fun readEntity(): String {
        val semi = src.indexOf(';', i)
        if (semi == -1) { val c = peek(); i++; return c.toString() }
        val body = src.substring(i + 1, semi)
        i = semi + 1
        return when {
            body == "amp" -> "&"
            body == "lt" -> "<"
            body == "gt" -> ">"
            body == "quot" -> "\""
            body == "apos" -> "'"
            body.startsWith("#x") || body.startsWith("#X") ->
                body.substring(2).toIntOrNull(16)?.toChar()?.toString() ?: ""
            body.startsWith("#") -> body.substring(1).toIntOrNull()?.toChar()?.toString() ?: ""
            else -> ""
        }
    }
}

/** HTML void elements: written without a closing tag, so treat them as self-closing. */
private val VOID_TAGS = setOf(
    "br", "hr", "img", "input", "meta", "link", "source", "wbr",
    "area", "base", "col", "embed", "track", "param",
)

/** Elements whose bodies are raw text, not markup. */
private val RAW_TEXT_TAGS = setOf("script", "style")

internal fun unescape(s: String): String {
    if ('&' !in s) return s
    val sb = StringBuilder(s.length)
    var i = 0
    while (i < s.length) {
        if (s[i] == '&') {
            val semi = s.indexOf(';', i)
            if (semi != -1 && semi - i <= 10) {
                val body = s.substring(i + 1, semi)
                when (body) {
                    "amp" -> sb.append('&')
                    "lt" -> sb.append('<')
                    "gt" -> sb.append('>')
                    "quot" -> sb.append('"')
                    "apos" -> sb.append('\'')
                    else -> sb.append('&').append(body).append(';')
                }
                i = semi + 1
                continue
            }
        }
        sb.append(s[i]); i++
    }
    return sb.toString()
}
