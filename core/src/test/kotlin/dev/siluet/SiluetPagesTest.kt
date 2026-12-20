package dev.siluet

import dev.siluet.exception.SiluetAssetNotFoundException
import dev.siluet.exception.SiluetBlueprintException
import dev.siluet.exception.SiluetTemplateNotFoundException
import dev.siluet.exception.SiluetViewException
import dev.siluet.loader.SiluetAsset
import dev.siluet.loader.SiluetAssetLoader
import dev.siluet.page.SiluetPage
import dev.siluet.plugin.SiluetPlugin
import dev.siluet.security.annotation.SiluetModel
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@SiluetModel
class HomeDto(val title: String)

@SiluetModel
class ProductDto(val name: String)

@SiluetModel
open class ContentDto(val heading: String)

@SiluetModel
open class ArticleDto(heading: String) : ContentDto(heading)

class ProxiedArticleDto(heading: String) : ArticleDto(heading)

class ProxiedContentDto(heading: String) : ContentDto(heading)

@SiluetModel
interface PageView {
    val heading: String
}

class UnreadableDto(val secret: String)

class AllowedDto(val note: String)

private object ShopPagesPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.page<ProductDto>("product")
    }
}

/**
 * Page types are registered in the engine: a template name and the class of the model it is rendered with.
 *
 * - `render(model)` finds the page by the model's class, or by its nearest registered superclass (e.g. a proxy);
 * - `render(name, model)` checks the model of a registered name and renders any other name as before;
 * - a missing top-level template fails with [SiluetTemplateNotFoundException], so the application can answer 404;
 * - mistakes of the application fail with [IllegalArgumentException], never with a "not found" exception;
 * - `hasPage` and `missingPages` tell whether a theme has templates for the registered pages.
 */
class SiluetPagesTest {

    private val assets = mapOf(
        "templates/home.json" to """{ "layout": "main", "sections": { "s": { "name": "home" } } }""",
        "templates/product.json" to """{ "layout": "main", "sections": { "s": { "name": "product" } } }""",
        "templates/content.json" to """{ "layout": "main", "sections": { "s": { "name": "content" } } }""",
        "templates/article.json" to """{ "layout": "main", "sections": { "s": { "name": "article" } } }""",
        "templates/landing.json" to """{ "layout": "main", "sections": { "s": { "name": "landing" } } }""",
        "layouts/main.html" to "@sections()",
        "sections/home.html" to "[home {{ title }}]",
        "sections/product.html" to "[product {{ name }}]",
        "sections/content.html" to "[content {{ heading }}]",
        "sections/article.html" to "[article {{ heading }}]",
        "sections/landing.html" to "[landing {{ campaign }}]",
    )

    private class RecordingLoader(private val delegate: InMemorySiluetAssetLoader) : SiluetAssetLoader {
        val templates = mutableListOf<String>()

        operator fun set(key: String, content: String) {
            delegate[key] = content
        }

        override fun loadTemplate(name: String): SiluetAsset? = delegate.loadTemplate(name.also { templates += it })
        override fun loadSectionsGroup(name: String): SiluetAsset? = delegate.loadSectionsGroup(name)
        override fun loadLayout(name: String): SiluetAsset? = delegate.loadLayout(name)
        override fun loadSection(name: String): SiluetAsset? = delegate.loadSection(name)
        override fun loadComponent(name: String): SiluetAsset? = delegate.loadComponent(name)
        override fun loadLocale(locale: Locale): SiluetAsset? = delegate.loadLocale(locale)
    }

    private fun loader(assets: Map<String, String> = this.assets): RecordingLoader =
        RecordingLoader(InMemorySiluetAssetLoader(assets))

    private fun engine(configure: SiluetConfig.() -> Unit): Siluet = Siluet {
        defaultLocale = Locale.ENGLISH
        configure()
    }

    private fun theme(
        loader: SiluetAssetLoader = loader(),
        configure: SiluetConfig.() -> Unit = {
            page<HomeDto>("home")
            page<ProductDto>("product")
        },
    ): SiluetTheme = engine(configure).theme { assetLoader = loader }

    private fun Throwable.assertMessageContains(vararg parts: String) {
        parts.forEach { assertTrue(message.orEmpty().contains(it), "Unexpected message: $message") }
    }

    // ============================================================================================
    // Registration
    // ============================================================================================

    @Test
    fun `registered pages are listed in registration order`() {
        val siluet = engine {
            page<HomeDto>("home")
            page("pages/product", ProductDto::class)
            page<ContentDto>("content")
        }

        assertEquals(
            listOf(
                SiluetPage("home", HomeDto::class),
                SiluetPage("pages/product", ProductDto::class),
                SiluetPage("content", ContentDto::class),
            ),
            siluet.pages,
        )
    }

    @Test
    fun `an engine without pages lists none`() {
        assertEquals(emptyList(), engine { }.pages)
    }

    @Test
    fun `the same page name twice fails and names the application`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            engine {
                page<HomeDto>("home")
                page<ProductDto>("home")
            }
        }

        exception.assertMessageContains("Page 'home' is already registered by the application.")
    }

    @Test
    fun `the same page name twice fails and names the plugin that registered it`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            engine {
                install(ShopPagesPlugin)
                page<HomeDto>("product")
            }
        }

        exception.assertMessageContains("Page 'product' is already registered by ShopPagesPlugin.")
    }

    @Test
    fun `the same model class twice fails and names its page`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            engine {
                page<HomeDto>("home")
                page<HomeDto>("start")
            }
        }

        exception.assertMessageContains("HomeDto", "already registered for page 'home'", "the application")
    }

    @Test
    fun `the same model class as a plugin page fails and names the plugin`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            engine {
                install(ShopPagesPlugin)
                page<ProductDto>("item")
            }
        }

        exception.assertMessageContains("ProductDto", "already registered for page 'product'", "ShopPagesPlugin")
    }

    @Test
    fun `a page name must be a valid asset name`() {
        listOf("../admin", "", "/home", "home/", "a//b", "a.b", "a b", "a\\b").forEach { name ->
            val exception = assertFailsWith<IllegalArgumentException>("Name: '$name'") {
                engine { page<HomeDto>(name) }
            }

            exception.assertMessageContains("Invalid page name '$name'")
        }
    }

    @Test
    fun `a page model must be a class, not an interface`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            engine { page<PageView>("page") }
        }

        exception.assertMessageContains("'page'", "PageView", "interface")
    }

    @Test
    fun `a page model must be readable in templates`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            engine { page<UnreadableDto>("secret") }
        }

        exception.assertMessageContains("'secret'", "UnreadableDto", "@SiluetModel", "allow(")
    }

    @Test
    fun `a page model allowed after the page was registered is readable`() {
        val siluet = engine {
            page<AllowedDto>("note")
            security { allow(AllowedDto::class) }
        }

        assertEquals(listOf(SiluetPage("note", AllowedDto::class)), siluet.pages)
    }

    @Test
    fun `a page model is readable through an annotated superclass`() {
        val siluet = engine { page<ProxiedContentDto>("content") }

        assertEquals(listOf(SiluetPage("content", ProxiedContentDto::class)), siluet.pages)
    }

    // ============================================================================================
    // render(model)
    // ============================================================================================

    @Test
    fun `the page is found by the class of the model`() {
        val theme = theme()

        assertEquals("[home Welcome]", theme.render(HomeDto("Welcome")))
        assertEquals("[product Boots]", theme.render(ProductDto("Boots")))
    }

    @Test
    fun `the context builder is applied`() {
        val loader = loader(assets + ("sections/home.html" to "[{{ title }} {{ \$localization.locale.tag }}]"))
        val theme = theme(loader)

        assertEquals("[Welcome pl]", theme.render(HomeDto("Welcome")) { locale = Locale.forLanguageTag("pl") })
    }

    @Test
    fun `a subclass of a registered class renders the page of the registered class`() {
        val theme = theme(configure = { page<ContentDto>("content") })

        assertEquals("[content About]", theme.render(ProxiedContentDto("About")))
    }

    @Test
    fun `the nearest registered superclass wins`() {
        val theme = theme(configure = {
            page<ContentDto>("content")
            page<ArticleDto>("article")
        })

        assertEquals("[article News]", theme.render(ProxiedArticleDto("News")))
        assertEquals("[article News]", theme.render(ArticleDto("News")))
        assertEquals("[content About]", theme.render(ContentDto("About")))
    }

    @Test
    fun `a model of an unregistered class fails with an IllegalArgumentException`() {
        val theme = theme(configure = { page<HomeDto>("home") })

        val exception = assertFailsWith<IllegalArgumentException> { theme.render(ProductDto("Boots")) }

        exception.assertMessageContains("No page is registered for", "ProductDto", "page<ProductDto>(")
    }

    @Test
    fun `a model that only implements an annotated interface is not a page`() {
        val model = object : PageView {
            override val heading = "x"
        }
        val theme = theme()

        assertFailsWith<IllegalArgumentException> { theme.render(model) }
    }

    @Test
    fun `a missing template of a registered page fails with SiluetTemplateNotFoundException`() {
        val loader = loader(assets - "templates/product.json")
        val theme = theme(loader)

        val exception = assertFailsWith<SiluetTemplateNotFoundException> { theme.render(ProductDto("Boots")) }

        assertEquals("product", exception.templateName)
        assertEquals("template", exception.assetType)
        assertEquals("product", exception.name)
        exception.assertMessageContains("Could not find template 'product'")
    }

    // ============================================================================================
    // render(name, model)
    // ============================================================================================

    @Test
    fun `a registered name renders with its model`() {
        assertEquals("[home Welcome]", theme().render("home", HomeDto("Welcome")))
    }

    @Test
    fun `a registered name renders with a subclass of its model`() {
        val theme = theme(configure = { page<ContentDto>("content") })

        assertEquals("[content About]", theme.render("content", ProxiedContentDto("About")))
    }

    @Test
    fun `a registered name with a model of another class fails`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            theme().render("product", HomeDto("Welcome"))
        }

        exception.assertMessageContains("Page 'product' expects ProductDto, but got HomeDto.")
    }

    @Test
    fun `a registered name without a model fails`() {
        val exception = assertFailsWith<IllegalArgumentException> { theme().render("product") }

        exception.assertMessageContains("Page 'product' expects ProductDto, but got Unit.")
    }

    @Test
    fun `a registered name with a map as model fails`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            theme().render("home", mapOf("title" to "Welcome"))
        }

        exception.assertMessageContains("Page 'home' expects HomeDto")
    }

    @Test
    fun `a model is checked before the template is loaded`() {
        val loader = loader()

        assertFailsWith<IllegalArgumentException> { theme(loader).render("product", HomeDto("Welcome")) }

        assertEquals(emptyList(), loader.templates)
    }

    @Test
    fun `an unregistered name renders with any model`() {
        assertEquals("[landing Winter]", theme().render("landing", mapOf("campaign" to "Winter")))
    }

    @Test
    fun `an unregistered name renders without pages registered`() {
        assertEquals("[landing Winter]", theme(configure = { }).render("landing", mapOf("campaign" to "Winter")))
    }

    @Test
    fun `a missing template fails with SiluetTemplateNotFoundException`() {
        val exception = assertFailsWith<SiluetTemplateNotFoundException> {
            theme().render("contact", mapOf<String, Any>())
        }

        assertEquals("contact", exception.templateName)
        exception.assertMessageContains("Could not find template 'contact'")
    }

    @Test
    fun `a missing template of a registered name fails with SiluetTemplateNotFoundException`() {
        val loader = loader(assets - "templates/home.json")

        val exception = assertFailsWith<SiluetTemplateNotFoundException> {
            theme(loader).render("home", HomeDto("Welcome"))
        }

        assertEquals("home", exception.templateName)
    }

    @Test
    fun `an invalid name fails with SiluetTemplateNotFoundException`() {
        val loader = loader()

        val exception = assertFailsWith<SiluetTemplateNotFoundException> {
            theme(loader).render("../admin", mapOf<String, Any>())
        }

        assertEquals("../admin", exception.templateName)
        assertEquals(emptyList(), loader.templates)
    }

    @Test
    fun `SiluetTemplateNotFoundException is a SiluetAssetNotFoundException`() {
        val exception = assertFailsWith<SiluetAssetNotFoundException> {
            theme().render("contact", mapOf<String, Any>())
        }

        assertIs<SiluetTemplateNotFoundException>(exception)
    }

    // ============================================================================================
    // A broken theme is not a missing page
    // ============================================================================================

    @Test
    fun `a missing layout is a blueprint error, not a missing page`() {
        val loader = loader(assets - "layouts/main.html")

        assertFailsWith<SiluetBlueprintException> { theme(loader).render(HomeDto("Welcome")) }
    }

    @Test
    fun `a missing section is a view error, not a missing page`() {
        val loader = loader(assets - "sections/home.html")

        assertFailsWith<SiluetViewException> { theme(loader).render(HomeDto("Welcome")) }
    }

    @Test
    fun `a missing component is a view error, not a missing page`() {
        val loader = loader(assets + ("sections/home.html" to "@component(\"card\")"))

        assertFailsWith<SiluetViewException> { theme(loader).render(HomeDto("Welcome")) }
    }

    // ============================================================================================
    // hasPage and missingPages
    // ============================================================================================

    @Test
    fun `hasPage is true for a template the theme has`() {
        val theme = theme()

        assertTrue(theme.hasPage("home"))
        assertTrue(theme.hasPage("product"))
    }

    @Test
    fun `hasPage works for names that are not registered`() {
        val theme = theme()

        assertTrue(theme.hasPage("landing"))
        assertFalse(theme.hasPage("contact"))
    }

    @Test
    fun `hasPage is false for a missing template`() {
        val theme = theme(loader(assets - "templates/product.json"))

        assertFalse(theme.hasPage("product"))
    }

    @Test
    fun `hasPage is false for an invalid name without asking the loader`() {
        val loader = loader()
        val theme = theme(loader)

        assertFalse(theme.hasPage("../admin"))
        assertFalse(theme.hasPage(""))

        assertEquals(emptyList(), loader.templates)
    }

    @Test
    fun `hasPage fails for a broken template`() {
        val loader = loader(assets + ("templates/home.json" to "{ not json"))

        val exception = assertFailsWith<SiluetBlueprintException> { theme(loader).hasPage("home") }

        assertTrue(exception.sourceName.contains("templates/home.json"), "Unexpected source: ${exception.sourceName}")
    }

    @Test
    fun `hasPage uses the template cache of the theme`() {
        val loader = loader()
        val theme = theme(loader)

        assertTrue(theme.hasPage("home"))
        assertTrue(theme.hasPage("home"))
        theme.render(HomeDto("Welcome"))

        assertEquals(listOf("home"), loader.templates)
    }

    @Test
    fun `a template added later is found without invalidating the cache`() {
        val loader = loader(assets - "templates/product.json")
        val theme = theme(loader)

        assertFalse(theme.hasPage("product"))

        loader["templates/product.json"] = assets.getValue("templates/product.json")

        assertTrue(theme.hasPage("product"))
        assertEquals("[product Boots]", theme.render(ProductDto("Boots")))
    }

    @Test
    fun `missingPages lists registered pages without a template in registration order`() {
        val loader = loader(assets - "templates/home.json" - "templates/article.json")
        val theme = theme(loader, configure = {
            page<ArticleDto>("article")
            page<ProductDto>("product")
            page<HomeDto>("home")
        })

        assertEquals(
            listOf(SiluetPage("article", ArticleDto::class), SiluetPage("home", HomeDto::class)),
            theme.missingPages(),
        )
    }

    @Test
    fun `missingPages is empty when the theme has every page`() {
        assertEquals(emptyList(), theme().missingPages())
    }

    @Test
    fun `missingPages is empty without registered pages`() {
        assertEquals(emptyList(), theme(loader(emptyMap()), configure = { }).missingPages())
    }
}
