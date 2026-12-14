package dev.siluet.html

internal object AttributeRules {
    private val URL_ATTRIBUTES = setOf(
        "href", "src", "action", "formaction", "poster", "cite", "data", "srcset", "ping",
        "background", "xlink:href", "manifest", "codebase", "longdesc", "usemap", "imagesrcset",
    )

    private val ANIMATION_ATTRIBUTES = setOf("attributename", "to", "from", "by", "values")

    fun isEventHandler(name: String): Boolean {
        return name.lowercase().startsWith("on")
    }

    fun isUrl(name: String): Boolean {
        return name.lowercase() in URL_ATTRIBUTES
    }

    fun isAnimation(name: String): Boolean {
        return name.lowercase() in ANIMATION_ATTRIBUTES
    }

    fun hasOwnRules(name: String): Boolean {
        val lower = name.lowercase()
        return isEventHandler(lower) || lower == "style" || lower == "srcdoc" || isUrl(lower) || isAnimation(lower)
    }
}
