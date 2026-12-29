package dev.siluet.lexer

import dev.siluet.exception.internal.InvalidHtmlException
import dev.siluet.html.AttributeRules
import dev.siluet.html.isHtmlWhitespace

internal class HtmlContextTracker(
    private val source: String
) {
    var context: HtmlContext = HtmlContext.Content
        private set
    val printContext: HtmlContext
        get() = when(val current = context) {
            is HtmlContext.RawText -> {
                if(current.isScript){
                    current.copy(embedded = js.position)
                } else if (current.isCss) {
                    current.copy(embedded = css.position)
                } else {
                    current
                }
            }
            is HtmlContext.ForeignText -> {
                if(current.isScript){
                    current.copy(embedded = js.position)
                } else if (current.isCss) {
                    current.copy(embedded = css.position)
                } else {
                    current
                }
            }
            is HtmlContext.AttributeValue -> {
                if(current.isScript){
                    current.copy(embedded = js.position)
                } else if (current.isCss) {
                    current.copy(embedded = css.position)
                } else if (current.isUrl) {
                    current.copy(
                        embedded = url.position,
                        urlScheme = url.scheme
                    )
                } else if (current.isUrlList) {
                    current.copy(embedded = urlList.position)
                } else {
                    current
                }
            }
            else -> current
        }
    var contextSwitchedAt: Int = -1
        private set

    private var resumeAt = -1
    private var lookaheadContext: HtmlContext = HtmlContext.Content

    private var tagStartIndex: Int = -1
    private var afterEquals: Boolean = false
    private var hasAttributeName: Boolean = false

    private class ForeignLevel(val tagName: String, val namespace: String) {
        val integrationPoints = ArrayDeque<String>()
    }

    private val foreignLevels = ArrayDeque<ForeignLevel>()
    private var tagOpenedInHtml: Boolean = true

    private var attributeName: String = ""

    private lateinit var currentTag: HtmlContext.Tag

    private var referenceSeen = false
    private var printSeen = false

    private var js = JsScanner()
    private var css = CssScanner()
    private var url = UrlScanner()
    private var urlList = UrlListScanner(false)

    fun advance(currentIndex: Int): HtmlContext {
        if(resumeAt > currentIndex) {
            return lookaheadContext
        }

        val c = source[currentIndex]

        return when(val current = context) {
            HtmlContext.Content -> advanceContent(currentIndex, c)
            HtmlContext.Comment -> advanceComment(currentIndex, c)
            is HtmlContext.Tag -> advanceTag(currentIndex, c)
            is HtmlContext.AttributeValue -> advanceAttributeValue(current, currentIndex, c)
            is HtmlContext.RawText -> advanceRawTextTag(current, currentIndex, c)
            is HtmlContext.ForeignText -> advanceForeignText(current, currentIndex, c)
            is HtmlContext.TextOnly -> {
                if(c == '<' && peek(currentIndex + 1) == '/' && isRawTextEndTagAt(current.tagName, currentIndex + 2)) {
                    openTag(currentIndex, currentIndex + 2, isEndTag = true)
                    currentTag
                } else {
                    current
                }
            }
        }
    }

    fun unclosed(): UnclosedHtml? = when (val current = context) {
        HtmlContext.Content -> null
        is HtmlContext.RawText -> UnclosedHtml(
            "Unclosed <${current.tagName}> element: missing </${current.tagName}>", contextSwitchedAt
        )
        is HtmlContext.ForeignText -> UnclosedHtml(
            "Unclosed <${current.tagName}> element: missing </${current.tagName}>", contextSwitchedAt
        )
        is HtmlContext.TextOnly -> UnclosedHtml(
            "Unclosed <${current.tagName}> element: missing </${current.tagName}>", contextSwitchedAt
        )
        is HtmlContext.AttributeValue -> current.quote
            ?.let { UnclosedHtml("Unclosed attribute value: missing closing $it", contextSwitchedAt) }
            ?: UnclosedHtml("Unclosed tag: missing '>'", tagStartIndex)
        is HtmlContext.Tag -> UnclosedHtml("Unclosed tag: missing '>'", contextSwitchedAt)
        is HtmlContext.Comment -> UnclosedHtml("Unclosed comment: missing '-->'", contextSwitchedAt)
    }

    private fun advanceContent(index: Int, c: Char): HtmlContext {
        if(c != '<'){
            return HtmlContext.Content
        }

        if(source.startsWith("<!--", index)) {
            return openComment(index)
        }

        val nextC = peek(index + 1)
        val afterSlash = peek(index + 2)
        when {
            nextC.isAsciiLetter() -> openTag(index, index + 1, false)
            nextC == '/' && afterSlash.isAsciiLetter() -> openTag(index, index + 2, true)
            nextC == '!' && matchesAsciiIgnoreCase(index + 2, "doctype") -> return skipDoctype(index)
            nextC == '!' || nextC == '?' || (nextC == '/' && afterSlash != '{' && afterSlash != '@' && afterSlash != '\u0000') ->
                throw InvalidHtmlException(
                    "Invalid markup: '<${nextC}' must start a tag, a comment or <!DOCTYPE>. Use &lt; to print a literal '<'.",
                    index
                )
            else -> return HtmlContext.Content
        }

        return context
    }

    private fun advanceTag(index: Int, c: Char): HtmlContext {
        if(afterEquals && !c.isHtmlWhitespace()) {
            afterEquals = false

            when(c) {
                '"', '\'' -> return enterAttributeValue(index, quote = c)
                '>' -> {}
                else -> return enterAttributeValue(index, quote = null)
            }
        }
        when {
            c == '>' -> closeTag(selfClosing = source.getOrNull(index - 1) == '/')
            c == '/' -> hasAttributeName = false
            c.isHtmlWhitespace() -> {}
            c == '=' && hasAttributeName -> {
                afterEquals = true
                attributeName = attributeNameBefore(index)
            }
            else -> hasAttributeName = true
        }
        return currentTag
    }

    private fun enterAttributeValue(index: Int, quote: Char?): HtmlContext {
        referenceSeen = false
        printSeen = false

        val value = HtmlContext.AttributeValue(
            tagName = currentTag.tagName,
            attributeName = attributeName,
            quote = quote
        )

        if(AttributeRules.isEventHandler(value.attributeName)) {
            js = JsScanner()
        } else if (value.attributeName.asciiLowercase() == "style") {
            css = CssScanner()
        } else if (value.attributeName.asciiLowercase() in setOf("srcset", "imagesrcset")) {
            urlList = UrlListScanner(true)
        } else if (value.attributeName.asciiLowercase() == "ping") {
            urlList = UrlListScanner(false)
        } else if(AttributeRules.isUrl(value.attributeName)) {
            url = UrlScanner()
        }

        switchTo(value, index)
        return value
    }

    private fun attributeNameBefore(equalsIndex: Int): String {
        var end = equalsIndex
        while(end > 0 && source[end - 1].isHtmlWhitespace()) {
            end--
        }
        var start = end
        while (start > 0 && isAttributeNameChar(source[start - 1])) {
            start--
        }
        return source.substring(start, end)
    }

    private fun isAttributeNameChar(c: Char): Boolean {
        return !c.isHtmlWhitespace() && c !in "\"'>/={})"
    }

    private fun advanceAttributeValue(value: HtmlContext.AttributeValue, index: Int, c: Char): HtmlContext {
        val quote = value.quote
        if(quote != null){
            if(quote == c){
                hasAttributeName = false
                switchTo(currentTag, tagStartIndex)
            } else if (value.isScript || value.isCss) {
                checkReferences(index, c)
                if (value.isScript) {
                    feedJs(index, c)
                } else {
                    feedCss(index, c)
                }
            } else if (value.isUrl || value.isUrlList) {
                if (value.isUrl) {
                    feedUrl(index, c)
                } else  {
                    feedUrlList(index, c)
                }
            }

            return value
        }

        return when {
            c.isHtmlWhitespace() -> {
                hasAttributeName = false
                switchTo(currentTag, tagStartIndex)
                currentTag
            }
            c == '>' -> {
                closeTag(selfClosing = false)
                currentTag
            }
            else -> value
        }
    }

    private fun advanceRawTextTag(rawText: HtmlContext.RawText, index: Int, c: Char): HtmlContext {
        if (c == '<' && rawText.tagName.asciiLowercase() == "script" && source.startsWith("<!--", index)) {
            throw InvalidHtmlException(
                "HTML comments '<!--' are not allowed inside <script>: they can hide its end tag from the browser.",
                index
            )
        }
        if (c == '<' && peek(index + 1) == '/' && isRawTextEndTagAt(rawText.tagName, index + 2)) {
            openTag(index, index + 2, isEndTag = true)
            return currentTag
        }
        if(rawText.isScript) {
            feedJs(index, c)
        } else if (rawText.isCss) {
            feedCss(index, c)
        }
        return rawText
    }

    private fun advanceForeignText(text: HtmlContext.ForeignText, index: Int, c: Char): HtmlContext {
        if (c == '<') {
            val next = peek(index + 1)
            if (next == '/' && isRawTextEndTagAt(text.tagName, index + 2)) {
                openTag(index, index + 2, isEndTag = true)
                return currentTag
            }
            if (next.isAsciiLetter() || next == '/' || next == '!' || next == '?') {
                throw InvalidHtmlException(
                    "Tags and comments are not allowed inside <${text.tagName}> in SVG or MathML: the browser may read them as text or as markup.",
                    index
                )
            }
        }
        if (text.isScript || text.isCss) {
            checkReferences(index, c)
            if (text.isScript) {
                feedJs(index, c)
            } else {
                feedCss(index, c)
            }
        }
        return text
    }

    private fun openComment(index: Int): HtmlContext {
        val bodyStart = index + 4
        val abruptEnd = COMMENT_ABRUPT_ENDS.firstOrNull{
            source.startsWith(it, bodyStart)
        }
        if(abruptEnd != null){
            skipTo(HtmlContext.Comment, bodyStart + abruptEnd.length)
            return HtmlContext.Comment
        }

        switchTo(HtmlContext.Comment, index)
        skipTo(HtmlContext.Comment, bodyStart)
        return HtmlContext.Comment
    }

    private fun advanceComment(index: Int, c: Char): HtmlContext {
        val end = COMMENT_ENDS.firstOrNull {
            source.startsWith(it, index)
        } ?: return HtmlContext.Comment

        switchTo(HtmlContext.Content, -1)
        skipTo(HtmlContext.Comment, index + end.length)
        return HtmlContext.Comment
    }

    private fun openTag(index: Int, nameStartIndex: Int, isEndTag: Boolean) {
        hasAttributeName = false

        var nameEndIndex = nameStartIndex
        while(nameEndIndex < source.length && isTagNameChar(source[nameEndIndex])){
            nameEndIndex++
        }

        tagStartIndex = index
        val tagName = source.substring(nameStartIndex, nameEndIndex)

        tagOpenedInHtml = inHtml()
        val lowerName = tagName.asciiLowercase()
        val level = foreignLevels.lastOrNull()
        val integrationPoints = level?.integrationPoints

        if(lowerName == "mglyph" || lowerName == "malignmark") {
            throw InvalidHtmlException("<$tagName> is not supported in views.", index)
        }

        when {
            lowerName == "svg" || lowerName == "math" -> {
                if (!isEndTag) {
                    val namespace = if (tagOpenedInHtml || level == null) lowerName else level.namespace
                    foreignLevels.addLast(ForeignLevel(lowerName, namespace))
                } else if (level != null && integrationPoints != null && level.tagName == lowerName) {
                    if (integrationPoints.isNotEmpty()) {
                        throw InvalidHtmlException(
                            "'</$tagName>' is ignored by the browser while <${integrationPoints.last()}> is open inside it. Close that element first.",
                            index
                        )
                    }
                    foreignLevels.removeLast()
                }
            }
            level != null && integrationPoints != null && lowerName in INTEGRATION_POINTS.getValue(level.namespace) -> {
                if (!isEndTag && integrationPoints.isEmpty()) {
                    integrationPoints.addLast(lowerName)
                } else if (isEndTag && integrationPoints.lastOrNull() == lowerName) {
                    integrationPoints.removeLast()
                }
            }
        }

        val tag = HtmlContext.Tag(
            tagName = tagName,
            isEndTag = isEndTag
        )

        currentTag = tag
        skipTo(tag, nameEndIndex)
        switchTo(tag, index)
    }
    private fun closeTag(selfClosing: Boolean) {
        val tag = currentTag
        val lowerName = tag.tagName.asciiLowercase()

        if(!tag.isEndTag && selfClosing && (lowerName == "svg" || lowerName == "math")) {
            foreignLevels.removeLastOrNull()
        }

        if(!tag.isEndTag && !tagOpenedInHtml && (lowerName in RAW_TEXT_ELEMENTS || lowerName in TEXT_ONLY_ELEMENTS)) {
            if(lowerName == "script"){
                js = JsScanner()
            } else if(lowerName == "style") {
                css = CssScanner()
            }

            switchTo(HtmlContext.ForeignText(tag.tagName), tagStartIndex)
            return
        }

        if(!tag.isEndTag && lowerName in RAW_TEXT_ELEMENTS){
            js = JsScanner()
            css = CssScanner()
            switchTo(HtmlContext.RawText(tag.tagName), tagStartIndex)
            return
        }

        if(!tag.isEndTag && lowerName in TEXT_ONLY_ELEMENTS) {
            switchTo(HtmlContext.TextOnly(tag.tagName), tagStartIndex)
            return
        }

        switchTo(HtmlContext.Content, -1)
    }

    private fun isRawTextEndTagAt(tagName: String, nameStart: Int): Boolean {
        if (!matchesAsciiIgnoreCase(nameStart, tagName)) {
            return false
        }
        val after = peek(nameStart + tagName.length)
        return after == '>' || after == '/' || after.isHtmlWhitespace()
    }

    private fun matchesAsciiIgnoreCase(start: Int, text: String): Boolean {
        if (start + text.length > source.length) {
            return false
        }
        return text.indices.all { source[start + it].asciiLowercase() == text[it].asciiLowercase() }
    }

    private fun skipDoctype(index: Int): HtmlContext {
        val end = source.indexOf('>', index)
        if (end == -1) {
            throw InvalidHtmlException("Unclosed <!DOCTYPE>: missing '>'", index)
        }
        val doctype = HtmlContext.Tag(tagName = "!DOCTYPE", isEndTag = false)
        skipTo(doctype, end + 1)
        return doctype
    }

    private fun checkReferences(index: Int, c: Char) {
        val next = peek(index + 1)
        if (c == '{' && next == '{') {
            if (referenceSeen) throw InvalidHtmlException(REFERENCES_NEXT_TO_PRINTS, index)
            printSeen = true
        } else if (c == '&' && (next.isAsciiLetter() || next == '#')) {
            if (printSeen) throw InvalidHtmlException(REFERENCES_NEXT_TO_PRINTS, index)
            referenceSeen = true
        } else if (c == '&' && source.startsWith("{{", index + 1)) {
            throw InvalidHtmlException(
                "A value can't be printed right after '&', because it could complete a character reference such as '&#39;'. " +
                        "Print the name and the value apart, e.g. '/list?a=1&' + {{ filter }}.",
                index = index
            )
        }
    }

    private fun inHtml(): Boolean {
        return foreignLevels.isEmpty() || foreignLevels.last().integrationPoints.isNotEmpty()
    }

    private fun skipTo(htmlContext: HtmlContext, until: Int){
        resumeAt = until
        lookaheadContext = htmlContext
    }

    private fun switchTo(htmlContext: HtmlContext, switchedAt: Int){
        context = htmlContext
        contextSwitchedAt = switchedAt
    }

    private fun peek(index: Int): Char = if (index < source.length) source[index] else '\u0000'

    private fun feedJs(index: Int, c: Char) {
        val next = if (c == '$' && source.startsWith("{{", index + 1)) '\u0000' else peek(index + 1)

        when (c) {
            '{' if next == '{' -> {
                js.print()
            }
            '<' if js.position == EmbeddedPosition.JS_CODE && source.startsWith("<!--", index) -> {
                throw InvalidHtmlException(
                    "'<!--' is not allowed in JavaScript.",
                    index
                )
            }
            else -> {
                js.advance(c, next)
            }
        }
    }

    private fun feedCss(index: Int, c: Char) {
        val next = peek(index + 1)

        if(c == '{' && next == '{') {
            css.print()
        } else if (!css.advance(c, next)) {
            throw InvalidHtmlException(START_FOLLOWED_BY_COLON, index)
        }
    }

    private fun feedUrl(index: Int, c: Char) {
        if(c == '{' && peek(index + 1) == '{') {
            url.print()
        } else if (!url.advance(c, source.startsWith("&amp;", index))) {
            if(c == '&') {
                throw InvalidHtmlException(START_FOLLOWED_BY_REFERENCE, index)
            }
            throw InvalidHtmlException(START_FOLLOWED_BY_COLON, index)
        }
    }

    private fun feedUrlList(index: Int, c: Char) {
        val next = peek(index + 1)

        if(c == '{' && next == '{') {
            urlList.print()
        } else if (!urlList.advance(c, next)) {
            throw InvalidHtmlException(START_FOLLOWED_BY_COLON, index)
        }
    }

    private fun isTagNameChar(c: Char): Boolean {
        return !c.isHtmlWhitespace() && c != '/' && c != '>' && c != '{' && c != '@'
    }

    private companion object {
        val RAW_TEXT_ELEMENTS = setOf("style", "script")
        val TEXT_ONLY_ELEMENTS = setOf("textarea", "title", "xmp", "iframe", "noembed", "noframes", "noscript")

        val INTEGRATION_POINTS = mapOf(
            "svg" to setOf("foreignobject", "desc"),
            "math" to setOf("mi", "mo", "mn", "ms", "mtext"),
        )

        val COMMENT_ENDS = listOf("-->", "--!>")
        val COMMENT_ABRUPT_ENDS = listOf(">", "->")

        const val REFERENCES_NEXT_TO_PRINTS = "Character references such as &quot; can't be used next to printed values in JavaScript or CSS; write the character itself."
        const val START_FOLLOWED_BY_REFERENCE = "Only &amp; can follow a value printed at the start of a URL; write other characters themselves."
        const val START_FOLLOWED_BY_COLON = "A value printed at the start of a URL can't be followed by ':'. Print the whole URL instead, e.g. href=\"{{ url }}\"."
    }
}
