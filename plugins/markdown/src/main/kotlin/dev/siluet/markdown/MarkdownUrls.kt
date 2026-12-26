package dev.siluet.markdown

import dev.siluet.html.HTMLEscape
import dev.siluet.markdown.variables.MarkdownVariables
import dev.siluet.render.RenderContext

internal fun safeDestination(
    destination: CharSequence,
    variables: MarkdownVariables,
    renderContext: RenderContext,
): String {
    val url = variables.insertIntoUrl(unescapeHtml(destination))
    return HTMLEscape.escape(renderContext.safeUrl(url))
}

private fun unescapeHtml(text: CharSequence): String {
    return text.toString()
        .replace("&quot;", "\"")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
}