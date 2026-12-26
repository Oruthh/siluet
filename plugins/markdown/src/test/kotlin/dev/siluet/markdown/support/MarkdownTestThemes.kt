package dev.siluet.markdown.support

import dev.siluet.Siluet
import dev.siluet.SiluetConfig
import dev.siluet.exception.SiluetViewException
import dev.siluet.loader.SiluetAsset
import dev.siluet.loader.SiluetAssetLoader
import dev.siluet.markdown.MarkdownConfig
import dev.siluet.markdown.MarkdownPlugin
import java.util.Locale
import kotlin.test.assertFailsWith

/** In-memory [SiluetAssetLoader] with a single `home` template whose layout is [layout]. */
private class LayoutOnlyAssetLoader(private val layout: String) : SiluetAssetLoader {
    override fun loadTemplate(name: String) =
        if (name == "home") SiluetAsset("memory:templates/home.json", """{ "layout": "main" }""") else null

    override fun loadSectionsGroup(name: String): SiluetAsset? = null
    override fun loadLayout(name: String) = if (name == "main") SiluetAsset("memory:layouts/main.html", layout) else null
    override fun loadSection(name: String): SiluetAsset? = null
    override fun loadComponent(name: String): SiluetAsset? = null
    override fun loadLocale(locale: Locale): SiluetAsset? = null
}

/** Renders [layout] with [model] on an engine with [MarkdownPlugin] installed with [markdown]. */
internal fun renderLayout(
    layout: String,
    model: Map<String, Any?>,
    strict: Boolean = false,
    engine: SiluetConfig.() -> Unit = {},
    markdown: MarkdownConfig.() -> Unit = {},
): String =
    Siluet {
        defaultLocale = Locale.ENGLISH
        strictMode = strict
        install(MarkdownPlugin, markdown)
        engine()
    }.theme {
        assetLoader = LayoutOnlyAssetLoader(layout)
    }.render("home", model)

/**
 * Renders [text] with the `markdown` filter, passing every entry of [variables] as a named argument.
 *
 * Whitespace between tags is dropped, because it does not show on the page and depends on the parser.
 */
internal fun renderMarkdown(
    text: String?,
    variables: Map<String, Any?> = emptyMap(),
    strict: Boolean = false,
    engine: SiluetConfig.() -> Unit = {},
    markdown: MarkdownConfig.() -> Unit = {},
): String {
    val names = variables.keys.toList()
    val arguments = names.withIndex().joinToString(", ") { (index, name) -> "$name = v$index" }
    val filter = if (arguments.isEmpty()) "markdown" else "markdown($arguments)"
    val model = mapOf("text" to text) + names.withIndex().associate { (index, name) -> "v$index" to variables[name] }

    return renderLayout("{{ text | $filter }}", model, strict, engine, markdown)
        .replace(Regex(">\\s+<"), "><")
        .trim()
}

/** Renders [text] like [renderMarkdown], expects it to fail and returns the message without the location suffix. */
internal fun markdownError(
    text: String,
    variables: Map<String, Any?> = emptyMap(),
    strict: Boolean = false,
    markdown: MarkdownConfig.() -> Unit = {},
): String {
    val exception = assertFailsWith<SiluetViewException> {
        renderMarkdown(text, variables, strict, markdown = markdown)
    }
    return exception.message!!.substringBefore(" at memory:")
}
