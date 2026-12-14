package dev.siluet.lexer

internal sealed interface HtmlContext {
    val directives: Boolean
    val prints: Boolean

    data object Content : HtmlContext {
        override val directives: Boolean = true
        override val prints: Boolean = true
    }

    data object Comment : HtmlContext {
        override val directives: Boolean = true
        override val prints: Boolean = true
    }

    data class Tag(
        val tagName: String,
        val isEndTag: Boolean
    ) : HtmlContext {
        override val directives: Boolean = true
        override val prints: Boolean = true
    }

    data class AttributeValue(
        val tagName: String,
        val attributeName: String,
        val quote: Char?,
    ) : HtmlContext {
        override val directives: Boolean = false
        override val prints: Boolean = true
    }

    data class RawText(
        val tagName: String
    ) : HtmlContext {
        override val directives: Boolean = false
        override val prints: Boolean = true
    }

    data class ForeignText(
        val tagName: String,
    ) : HtmlContext {
        override val directives: Boolean = tagName.asciiLowercase() != "style" && tagName.asciiLowercase() != "script"
        override val prints: Boolean = true
    }

    data class TextOnly(
        val tagName: String,
    ) : HtmlContext {
        override val directives: Boolean = true
        override val prints: Boolean = true
    }
}
