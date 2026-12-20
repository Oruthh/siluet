package dev.siluet.page

import kotlin.reflect.KClass

/**
 * A page type registered in the engine with [dev.siluet.SiluetConfig.page]: the template a page is rendered from and
 * the class of the model it is rendered with. Listed by [dev.siluet.Siluet.pages] and
 * [dev.siluet.theme.SiluetTheme.missingPages], e.g. for tools that show which pages exist and what data they receive.
 *
 * @property templateName The template of the page, `templates/<templateName>.json` in every theme.
 * @property modelClass The class of the model; `theme.render(model)` renders this page for a model of this class or
 * of a subclass.
 */
data class SiluetPage(
    val templateName: String,
    val modelClass: KClass<*>
)
