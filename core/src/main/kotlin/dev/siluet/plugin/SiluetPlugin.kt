package dev.siluet.plugin

import dev.siluet.SiluetConfig

/**
 * Extension contract for modular plugins extending the Siluet templating engine.
 *
 * Plugins bundle cohesive sets of template filters, custom directives, translation tags, value adapters, global objects,
 * pages and the types their templates may read (`builder.security { allow(...) }`) into reusable modules.
 *
 * A plugin can be installed only once per configuration, and the names, adapter pairs and page models
 * it registers must not clash with built-in names, with the application's own
 * registrations or with other plugins; a clash throws an [IllegalArgumentException] naming both sides.
 *
 * ### Example Implementation:
 * ```kotlin
 * class ImagesConfig {
 *     var baseUrl: String = "/images"
 * }
 *
 * object ImagesPlugin : SiluetPlugin<ImagesConfig> {
 *     override fun install(builder: SiluetConfig, configure: ImagesConfig.() -> Unit) {
 *         val config = ImagesConfig().apply(configure)
 *
 *         builder.filter<String>("image") {
 *             apply { value, _ -> "${config.baseUrl}/$value" }
 *         }
 *     }
 * }
 * ```
 *
 * Installed into an engine instance via [SiluetConfig.install]:
 * ```kotlin
 * val siluet = Siluet {
 *     install(ImagesPlugin) {
 *         baseUrl = "https://cdn.example.com"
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