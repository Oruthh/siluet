package dev.siluet.money.support

import dev.siluet.Siluet
import dev.siluet.SiluetConfig
import dev.siluet.exception.SiluetViewException
import dev.siluet.loader.SiluetAsset
import dev.siluet.loader.SiluetAssetLoader
import dev.siluet.money.MoneyPlugin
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

/**
 * Renders [layout] with `value` in the model, in [locale], on an engine with [MoneyPlugin] installed unless
 * [configure] installs it itself.
 */
internal fun renderMoney(
    layout: String,
    value: Any?,
    locale: Locale = Locale.forLanguageTag("pl-PL"),
    strict: Boolean = false,
    configure: SiluetConfig.() -> Unit = { install(MoneyPlugin) },
): String =
    Siluet {
        defaultLocale = Locale.ENGLISH
        strictMode = strict
        configure()
    }.theme {
        assetLoader = LayoutOnlyAssetLoader(layout)
    }.render("home", mapOf("value" to value)) {
        this.locale = locale
    }

/** Renders [layout] like [renderMoney], expects it to fail and returns the message without the location suffix. */
internal fun moneyError(
    layout: String,
    value: Any?,
    locale: Locale = Locale.forLanguageTag("pl-PL"),
    configure: SiluetConfig.() -> Unit = { install(MoneyPlugin) },
): String {
    val exception = assertFailsWith<SiluetViewException> { renderMoney(layout, value, locale, configure = configure) }
    return exception.message!!.substringBefore(" at memory:")
}
