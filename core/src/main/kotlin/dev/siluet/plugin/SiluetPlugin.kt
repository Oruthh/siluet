package dev.siluet.plugin

import dev.siluet.SiluetConfig

/**
 * Extension contract for modular plugins extending the Siluet templating engine.
 *
 * Plugins bundle cohesive sets of template filters, custom directives, value adapters, specialized
 * asset loaders, or runtime security policies into reusable modules.
 *
 * A plugin can be installed only once per configuration, and the filter and directive names and
 * the adapter pairs it registers must not clash with built-in names, with the application's own
 * registrations or with other plugins; a clash throws an [IllegalArgumentException] naming both sides.
 *
 * ### Example Implementation:
 * ```kotlin
 * class MoneyConfig {
 *     var defaultCurrency: String = "USD"
 * }
 *
 * object MoneyPlugin : SiluetPlugin<MoneyConfig> {
 *     override fun install(builder: SiluetConfig, configure: MoneyConfig.() -> Unit) {
 *         val config = MoneyConfig().apply(configure)
 *
 *         builder.filter("currency") { value, _, namedArgs, _ ->
 *             val currency = namedArgs["currency"]?.toString() ?: config.defaultCurrency
 *             "$value$currency"
 *         }
 *     }
 * }
 * ```
 *
 * Installed into an engine instance via [SiluetConfig.install]:
 * ```kotlin
 * val siluet = Siluet {
 *     install(MoneyPlugin) {
 *         defaultCurrency = "EUR"
 *     }
 * }
 * ```
 *
 * @param TConfig The configuration object type exposed to consumer setup blocks.
 */
interface SiluetPlugin<TConfig: Any> {
    /**
     * Installs plugin capabilities and components into the provided engine configuration.
     *
     * @param builder The engine configuration being populated.
     * @param configure Optional configuration lambda applied to the plugin's [TConfig] instance.
     */
    fun install(builder: SiluetConfig, configure: TConfig.() -> Unit = {})
}