package dev.siluet.support

import dev.siluet.Siluet
import dev.siluet.SiluetConfig
import dev.siluet.exception.SiluetViewException
import java.util.Locale
import kotlin.test.assertFailsWith

/**
 * Renders [layout] (with optional [components]) on an engine configured by [configure], with [model] as the model.
 */
internal fun renderDeclared(
    layout: String,
    model: Map<String, Any?> = emptyMap(),
    components: Map<String, String> = emptyMap(),
    strict: Boolean = false,
    configure: SiluetConfig.() -> Unit,
): String = Siluet {
    defaultLocale = Locale.ENGLISH
    strictMode = strict
    configure()
}.theme {
    assetLoader = InMemorySiluetAssetLoader(
        mapOf(
            "templates/home.json" to """{ "layout": "main" }""",
            "layouts/main.html" to layout,
        ) + components.mapKeys { "components/${it.key}.html" }
    )
}.render("home", model)

/** Renders like [renderDeclared], expects a [SiluetViewException] and returns its full message, location included. */
internal fun declaredError(
    layout: String,
    model: Map<String, Any?> = emptyMap(),
    components: Map<String, String> = emptyMap(),
    configure: SiluetConfig.() -> Unit,
): String = assertFailsWith<SiluetViewException> {
    renderDeclared(layout, model, components, configure = configure)
}.message!!
