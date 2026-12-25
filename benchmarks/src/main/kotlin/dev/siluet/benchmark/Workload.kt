package dev.siluet.benchmark

import dev.siluet.Siluet
import dev.siluet.directive.DirectiveBodyUsage
import dev.siluet.loader.ResourceSiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import java.util.Locale

/** A template with the models it is rendered with, one after another. */
enum class Workload(
    private val templateName: String,
    private val models: List<StorefrontPage>,
) {
    /** A page without a loop: the fixed cost of a render. */
    BANNER("banner", listOf(StorefrontTexts.ENGLISH.page(0))),

    /** Shop, banner and 50 products: loop, condition, property reads and escaping. */
    STOREFRONT("storefront", listOf(StorefrontTexts.ENGLISH.page(50))),

    /** The same page with characters outside Latin-1. */
    STOREFRONT_POLISH("storefront", listOf(StorefrontTexts.POLISH.page(50))),

    /** One template whose output length changes by a few percent between renders. */
    STOREFRONT_SIMILAR("storefront", listOf(50, 49, 51, 50, 52, 48, 51, 49).map { StorefrontTexts.ENGLISH.page(it) }),

    /** One template rendered with anything from 5 to 120 products. */
    STOREFRONT_VARYING("storefront", listOf(50, 47, 52, 5, 50, 49, 120, 51).map { StorefrontTexts.ENGLISH.page(it) }),

    /** Every product rendered by a component. */
    COMPONENTS("components", listOf(StorefrontTexts.ENGLISH.page(50))),

    /** Every product rendered inside the block of a custom directive. */
    DIRECTIVES("directives", listOf(StorefrontTexts.ENGLISH.page(50)));

    fun renderer(): WorkloadRenderer = WorkloadRenderer(createTheme(), templateName, models)

    private fun createTheme(): SiluetTheme {
        val siluet = Siluet {
            defaultLocale = Locale.ENGLISH
            directive("panel") {
                body = DirectiveBodyUsage.REQUIRED
                apply { body, _, out ->
                    out.append("<div class=\"panel\">").append(body!!()).append("</div>")
                }
            }
        }
        return siluet.theme { assetLoader = ResourceSiluetAssetLoader("theme") }
    }
}

class WorkloadRenderer(
    private val theme: SiluetTheme,
    private val templateName: String,
    private val models: List<StorefrontPage>,
) {
    private var next = 0

    fun render(): String {
        val model = models[next]
        next = (next + 1) % models.size
        return theme.render(templateName, model)
    }
}
