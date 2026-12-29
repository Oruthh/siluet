package dev.siluet

import dev.siluet.adapter.AdapterKey
import dev.siluet.adapter.ValueAdapter
import dev.siluet.cache.CacheConfig
import dev.siluet.directive.BuiltInDirective
import dev.siluet.directive.DeclaredDirective
import dev.siluet.directive.DirectiveBuilder
import dev.siluet.directive.DirectiveSignature
import dev.siluet.directive.SiluetDirective
import dev.siluet.exception.internal.GlobalObjectAlreadyRegisteredException
import dev.siluet.filter.BuiltInFilter
import dev.siluet.filter.FilterBuilder
import dev.siluet.filter.FilterSignature
import dev.siluet.filter.DeclaredFilter
import dev.siluet.filter.SiluetFilter
import dev.siluet.global.GlobalObjectsRegistry
import dev.siluet.global.GlobalValue
import dev.siluet.loader.AssetNames
import dev.siluet.locale.SiluetTranslationTag
import dev.siluet.locale.TranslationTagBuilder
import dev.siluet.page.SiluetPage
import dev.siluet.plugin.SiluetPlugin
import dev.siluet.render.RenderContext
import dev.siluet.security.SecurityConfig
import java.util.Locale
import kotlin.reflect.KClass
import kotlin.reflect.typeOf
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * DSL configuration for instantiating a [Siluet] template engine.
 *
 * Provides options for cache limits, template model security, render limits, custom filters and directives,
 * translation tags, value adapters, global objects, pages and plugins. Everything configured here is shared by all themes created with
 * [Siluet.theme]; the asset loader is configured per theme in [dev.siluet.theme.SiluetThemeConfig].
 * The [defaultLocale] set here is used by every theme that does not set its own.
 *
 * ### Example:
 * ```kotlin
 * val siluet = Siluet {
 *     defaultLocale = Locale.ENGLISH
 *     maxLoopIterations = 5_000
 *
 *     filter<String>("reverse") {
 *         apply { value, _ -> value.reversed() }
 *     }
 *
 *     install(MoneyPlugin) {
 *         roundingMode = RoundingMode.HALF_EVEN
 *     }
 * }
 * ```
 */
class SiluetConfig {
    private class Registration<T>(
        val value: T,
        val plugin: Class<SiluetPlugin<*>>?
    )

    internal val globalObjectsRegistry = GlobalObjectsRegistry()

    private val installedPlugins = mutableSetOf<Class<SiluetPlugin<*>>>()

    private var installingPlugin: SiluetPlugin<*>? = null

    internal var timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic

    /**
     * Limits of the theme caches: entries per theme, entries across all themes and idle eviction.
     *
     * Configurable via the [cache] DSL block.
     */
    var cacheConfig: CacheConfig = CacheConfig()
        private set

    /**
     * Configures the theme caches using a [CacheConfig] DSL block.
     *
     * ### Example:
     * ```kotlin
     * cache {
     *     maxEntriesPerTheme = 1_000
     *     maxTotalEntries = 100_000
     *     evictIdleThemesAfter = 1.hours
     * }
     * ```
     *
     * @param block Configuration lambda applied to a new [CacheConfig] instance.
     */
    fun cache(block: CacheConfig.() -> Unit) {
        cacheConfig = CacheConfig().apply(block)
    }

    internal val securityConfig = SecurityConfig()

    /**
     * Configures which objects templates may read.
     *
     * Templates read only classes annotated with [dev.siluet.security.annotation.SiluetModel] and a set of
     * always-readable types (see [SecurityConfig]). Allow other types with [SecurityConfig.allow]. Can be called
     * several times; plugins can allow their types in [SiluetPlugin.install].
     *
     * ### Example:
     * ```kotlin
     * val siluet = Siluet {
     *     security {
     *         allow(LibraryPrice::class)
     *     }
     * }
     * ```
     *
     * @param block Configuration applied to the security settings of this engine.
     */
    fun security(block: SecurityConfig.() -> Unit) {
        securityConfig.apply(block)
    }

    /**
     * Maximum allowed iterations for loop directives (e.g., `@for`) to prevent infinite
     * loops or denial-of-service conditions during template rendering.
     *
     * The limit applies to each loop separately, not to the whole render. It is checked while
     * iterating, so it also protects against infinite or very large lazy sources (e.g., [Sequence])
     * without traversing them in advance. Exceeding the limit aborts the entire render with a
     * [dev.siluet.exception.SiluetLimitExceededException]; no partial output is returned.
     * Nested loops are limited as a whole by [maxRenderedNodes].
     *
     * Defaults to `1000`.
     */
    var maxLoopIterations: Int = 1_000

    /**
     * Maximum allowed nesting depth of views (components and sections) during a single render.
     *
     * Protects against infinite recursion, such as a component that includes itself directly
     * or through other components (`a` → `b` → `a`), or a section that renders `@sections`
     * containing itself, which would otherwise end in a [StackOverflowError].
     *
     * Every component rendered with `@component` and every section rendered with `@sections`
     * adds one level; the layout itself does not count. For example, a section rendered from
     * a layout has depth `1`, and a component rendered inside that section has depth `2`.
     * Views rendered side by side do not add up, so only the depth of nesting is limited,
     * not the total number of views on a page.
     *
     * Legitimate recursion, such as rendering a category tree, works up to this limit.
     * Exceeding it aborts the entire render with a [dev.siluet.exception.SiluetLimitExceededException]
     * that points to the directive call in the template and shows the repeating chain of views,
     * e.g. `/theme/components/ping.html → /theme/components/pong.html → /theme/components/ping.html`;
     * no partial output is returned.
     *
     * Must be between `1` and `128`, so that the deepest page still fits on the stack of a thread. Defaults to `32`.
     */
    var maxRenderDepth: Int = 32

    /**
     * Maximum number of nodes rendered in a single render: every piece of text, print, directive, component and
     * section call, and every iteration of a loop counts as one. Components, sections and blocks of custom
     * directives count towards the limit of the render they are part of.
     *
     * Unlike [maxLoopIterations] and [maxRenderDepth], which limit one loop or the depth of nesting, this limit
     * stops pages that grow with nested loops or with components that include other components several times.
     * Exceeding it aborts the entire render with a [dev.siluet.exception.SiluetLimitExceededException];
     * no partial output is returned.
     *
     * Must be greater than `0`. Defaults to `1_000_000`.
     */
    var maxRenderedNodes: Int = 1_000_000

    /**
     * Maximum number of characters of output of a single render. A block of a custom directive is rendered with
     * what is left of the limit of the output it is rendered for, so all output kept in memory at once never
     * exceeds the limit.
     *
     * Exceeding it aborts the entire render with a [dev.siluet.exception.SiluetLimitExceededException];
     * no partial output is returned.
     *
     * Must be greater than `0`. Defaults to `10_000_000`.
     */
    var maxOutputSize: Int = 10_000_000

    /**
     * Maximum time of a single render, checked before every node and loop iteration. A single slow model property,
     * filter or directive is not interrupted, unless it calls [dev.siluet.render.RenderContext.checkCancelled]; the
     * render stops at the next node.
     *
     * Exceeding it aborts the entire render with a [dev.siluet.exception.SiluetLimitExceededException];
     * no partial output is returned.
     *
     * Must be positive, or `null` for no timeout. Defaults to `null`.
     */
    var renderTimeout: Duration? = null

    /**
     * Default locale of every theme created from this engine that does not set its own
     * [dev.siluet.theme.SiluetThemeConfig.defaultLocale].
     *
     * A theme uses its default locale for renders without `locale = ...` and as the last step of the
     * translation fallback chain, for keys that the locale files of the requested locale do not define. Every theme must get a default locale
     * from its own configuration or from here; creating a theme without one throws
     * [IllegalArgumentException], so the output never depends on the JVM default locale.
     *
     * Defaults to `null`.
     */
    var defaultLocale: Locale? = null

    /**
     * Fails the render on template expressions that point at data that is not there.
     *
     * When enabled, rendering is aborted with a [dev.siluet.exception.SiluetViewException] that points
     * at the expression in the view when a template:
     * - uses a variable that does not exist (`{{ prodcut }}`),
     * - reads a property or map key that does not exist (`{{ product.prise }}`),
     * - reads a property of `null` (`{{ user.address.city }}` while `user.address` is `null`),
     * - uses a translation key that no locale file of the fallback chain defines, or leaves out a parameter of a
     *   translation, through the `t` filter,
     * - prints an address with a scheme that is not in [allowedUrlSchemes], or an invalid attribute name inside a tag.
     *
     * A variable or property that exists but holds `null` is allowed: it prints nothing, the
     * `default` filter replaces it and `@if` treats it as false, so optional data can be guarded with
     * `@if(user.address) { ... }`. The `default` filter does not hide a variable that does not exist.
     *
     * When disabled, such expressions resolve to `null` and a missing translation prints its key.
     * Useful in development and tests to catch typos and missing data early.
     *
     * Defaults to `false`.
     */
    var strictMode: Boolean = false

    /**
     * URL schemes allowed at the start of a URL printed in a URL attribute, such as `href` or `src`, in a quoted CSS
     * `url("…")` and by the `url` filter. Relative URLs (`/path`, `path`, `?query`, `#id`, `//host`) are always allowed.
     * A URL with another scheme is replaced with `about:invalid#siluet`, or fails the render in [strictMode].
     *
     * A value printed after a scheme written in the view, as in `href="javascript:show('{{ id }}')"`, fails when the view
     * is loaded if that scheme is not in the set.
     *
     * Setting it replaces the default set. Names are matched in any case. `javascript` and `vbscript` cannot be allowed.
     *
     * Defaults to `http`, `https`, `mailto`, `tel` and `sms`.
     */
    var allowedUrlSchemes: Set<String> = DEFAULT_URL_SCHEMES
        set(value) {
            val schemes = value.map {
                it.lowercase()
            }.toSet()

            schemes.forEach {
                require(URL_SCHEME.matches(it)) {
                    "'$it' is not a valid URL scheme."
                }
                require(it !in FORBIDDEN_URL_SCHEMES) {
                    "URL scheme '$it' can run code and cannot be allowed."
                }
            }
            field = schemes
        }

    private val registeredFilters = mutableMapOf<String, Registration<DeclaredFilter>>()

    /**
     * Read-only signatures of the custom filters registered so far, keyed by filter name; the same as
     * [Siluet.filters] of the engine built from this configuration.
     *
     * Register filters with [filter]; built-in filters are not included.
     */
    val filters: Map<String, FilterSignature>
        get() = registeredFilters.mapValues { it.value.value.signature }

    internal val declaredFilters: Map<String, DeclaredFilter>
        get() = registeredFilters.mapValues { it.value.value }

    private val registeredDirectives = mutableMapOf<String, Registration<DeclaredDirective>>()

    /**
     * Read-only signatures of the custom directives registered so far, keyed by directive name; the same as
     * [Siluet.directives] of the engine built from this configuration.
     *
     * Register directives with [directive].
     */
    val directives: Map<String, DirectiveSignature>
        get() = registeredDirectives.mapValues { it.value.value.signature }
    internal val declaredDirectives: Map<String, DeclaredDirective>
        get() = registeredDirectives.mapValues { it.value.value }

    private val registeredAdapters = mutableMapOf<AdapterKey, Registration<ValueAdapter<Any, Any>>>()
    internal val adapters: Map<AdapterKey, ValueAdapter<Any, Any>>
        get() = registeredAdapters.mapValues { it.value.value }

    private val registeredTranslationTags = mutableMapOf<String, Registration<SiluetTranslationTag>>()
    internal val translationTags: Map<String, SiluetTranslationTag>
        get() = registeredTranslationTags.mapValues { it.value.value }

    private val registeredPages = mutableMapOf<String, Registration<SiluetPage>>()
    private val registeredPagesByModel = mutableMapOf<KClass<*>, Registration<SiluetPage>>()

    /**
     * Read-only list of the page types registered so far, in registration order; the same as [Siluet.pages] of the
     * engine built from this configuration.
     *
     * Register pages with [page]. The model classes are checked when the engine is built, so a page listed here can
     * still make `Siluet { }` fail; see [page].
     */
    val pages: List<SiluetPage>
        get() = registeredPages.values.map { it.value }
    internal val pagesByName: Map<String, SiluetPage>
        get() = registeredPages.mapValues { it.value.value }
    internal val pagesByModel: Map<KClass<*>, SiluetPage>
        get() = registeredPagesByModel.mapValues { it.value.value }

    /**
     * Registers a filter declared as a [SiluetFilter] class under the specified [name].
     *
     * Registered filters can be applied in templates using the pipe operator:
     * `{{ value | name(args) }}`. Calls are checked against the declaration when a view is loaded (unknown,
     * missing and surplus arguments) and when it is rendered (argument and value types); see [SiluetFilter].
     *
     * Each name can be registered only once, by the application or by one [SiluetPlugin].
     *
     * ### Example:
     * ```kotlin
     * filter("excerpt", ExcerptFilter())
     * ```
     *
     * @param name The filter name used within template expressions.
     * @param filter The filter; its parameters must be declared before this call.
     * @throws IllegalArgumentException if [name] is the name of a built-in filter (such as `date`
     * or `t`), or if a filter with this name is already registered. The message names who
     * registered it first, e.g. `Filter 'money' is already registered by MoneyPlugin.` Also thrown for an
     * invalid declaration: no accepted type, a type argument other than `*` (`List<String>`), a parameter declared
     * twice, or a required positional parameter after an optional one.
     */
    fun <T> filter(name: String, filter: SiluetFilter<T>) {
        if(BuiltInFilter.names.contains(name)) {
            throw IllegalArgumentException("Filter '$name' is built in and cannot be replaced.")
        }
        if(registeredFilters.containsKey(name)){
            val registeredFilter = registeredFilters[name]
            val registrationOwner = getRegistrationOwner(registeredFilter)
            throw IllegalArgumentException("Filter '$name' is already registered by $registrationOwner.")
        }

        val declaredFilter = DeclaredFilter(
            name = name,
            filter = filter,
            owner = installingPlugin?.javaClass?.simpleName
        )

        registeredFilters[name] = Registration(declaredFilter, installingPlugin?.javaClass)
    }

    /**
     * Declares and registers a filter in the short form: [T] is the type of value it accepts, the block declares
     * its parameters and sets what it does with [FilterBuilder.apply].
     *
     * ### Example:
     * ```kotlin
     * filter<String>("excerpt") {
     *     val length = positional<Int>("length")
     *     val suffix = named("suffix", default = "…")
     *     apply { value, _ -> if (value.length <= args[length]) value else value.take(args[length]) + args[suffix] }
     * }
     * ```
     *
     * Make [T] nullable (`filter<String?>`) for a filter that receives `null`; otherwise `null` prints nothing and
     * the filter is not called. The short form declares the same as a [SiluetFilter] class with one accepted type.
     *
     * @param name The filter name used within template expressions.
     * @param block Declaration of the filter; must call [FilterBuilder.apply].
     * @throws IllegalArgumentException if the block doesn't call `apply`, and in the cases listed for the
     * [SiluetFilter] overload of this function.
     */
    inline fun <reified T> filter(name: String, block: FilterBuilder<T>.() -> Unit) {
        filter(name, FilterBuilder<T>(typeOf<T>()).apply(block).build(name))
    }

    /**
     * Registers a custom directive declared as a [SiluetDirective] class under the specified [name].
     *
     * Custom directives are called in templates with the `@` prefix: `@name(args) { ... }`. Every call is checked
     * against the declared parameters and block usage when a view is loaded.
     *
     * Each name can be registered only once, by the application or by one [SiluetPlugin].
     * A filter and a directive may share a name.
     *
     * @param name The directive name without the leading `@`.
     * @param directive The directive.
     * @throws IllegalArgumentException if [name] is the name of a built-in directive (`if`, `else`,
     * `for`, `component`, `sections`, `paginate`, `schema`), if a directive with this name is
     * already registered (the message names who registered it first), or if the declaration is invalid: a parameter
     * declared twice, a required positional parameter after an optional one, a type argument other than `*`, or
     * `namedRest` declared twice.
     */
    fun directive(name: String, directive: SiluetDirective) {
        if(BuiltInDirective.keywords.contains(name)) {
            throw IllegalArgumentException("Directive '$name' is built in and cannot be replaced.")
        }
        if(registeredDirectives.containsKey(name)){
            val registeredDirective = registeredDirectives[name]
            val registrationOwner = getRegistrationOwner(registeredDirective)
            throw IllegalArgumentException("Directive '$name' is already registered by $registrationOwner.")
        }

        val declaredDirective = DeclaredDirective(
            name = name,
            directive = directive,
            owner = installingPlugin?.javaClass?.simpleName
        )

        registeredDirectives[name] = Registration(declaredDirective, installingPlugin?.javaClass)
    }

    /**
     * Registers a custom directive declared in the short form:
     *
     * ```kotlin
     * directive("alert") {
     *     body = DirectiveBodyUsage.REQUIRED
     *     val type = named("type", default = "info")
     *     apply { body, _, out ->
     *         out.append("""<div class="alert alert-${HTMLEscape.escape(args[type])}">""").append(body!!()).append("</div>")
     *     }
     * }
     * ```
     *
     * @throws IllegalArgumentException if the block doesn't call `apply`, and in the cases listed for the
     * [SiluetDirective] overload of this function.
     */
    fun directive(name: String, block: DirectiveBuilder.() -> Unit) {
        directive(name, DirectiveBuilder().apply(block).build(name))
    }

    /**
     * Registers a [ValueAdapter] that converts values of [source] into [target], for filters and directives that ask
     * for a [target] through [RenderContext.adapters].
     *
     * Prefer the overload with type arguments in Kotlin; this one is meant for Java and for types known only at
     * runtime. Adapters are shared by all themes. Each pair of [source] and [target] can be registered only once,
     * by the application or by one [SiluetPlugin]; pairs with the same target and different sources, such as
     * `Number` and `BigDecimal`, may both be registered and are tried in registration order.
     *
     * @param source The type the adapter reads; subclasses and implementations of it match too.
     * @param target The type the adapter produces.
     * @param adapter The adapter.
     * @throws IllegalArgumentException if an adapter for the same [source] and [target] is already registered. The
     * message names who registered it first, e.g. `Adapter from MonetaryAmount to Money is already registered by MoneyPlugin.`
     */
    fun <S : Any, T : Any> adapter(source: KClass<S>, target: KClass<T>, adapter: ValueAdapter<S, T>){
        val key = AdapterKey(source, target)
        if(registeredAdapters.containsKey(key)){
            val registeredAdapter = registeredAdapters[key]
            val registrationOwner = getRegistrationOwner(registeredAdapter)
            throw IllegalArgumentException("Adapter from ${source.simpleName} to ${target.simpleName} is already registered by $registrationOwner.")
        }
        @Suppress("UNCHECKED_CAST")
        registeredAdapters[key] = Registration(adapter as ValueAdapter<Any, Any>, installingPlugin?.javaClass)
    }

    /**
     * Registers a [ValueAdapter] that converts values of [S] into [T], for filters and directives that ask for a [T]
     * through [RenderContext.adapters].
     *
     * Adapters let templates work with the application's own types: a plugin's filter asks for the type it
     * understands, and the application tells the engine how to get there. Adapters are used only when a filter or
     * directive asks for them, never for printing, property access, `@if`, comparisons or `@for`. The built-in `date`
     * filter uses them for values it can't read directly.
     *
     * ### Example:
     * ```kotlin
     * val siluet = Siluet {
     *     adapter<kotlinx.datetime.Instant, java.time.Instant> { it.toJavaInstant() }
     * }
     * ```
     *
     * Each pair of [S] and [T] can be registered only once, by the application or by one [SiluetPlugin].
     *
     * @param adapter The adapter, usually a lambda; return `null` from it to let the next adapter for [T] try.
     * @throws IllegalArgumentException if an adapter for the same [S] and [T] is already registered; see the
     * [KClass] overload.
     */
    inline fun <reified S : Any, reified T : Any> adapter(adapter: ValueAdapter<S, T>) {
        adapter(S::class, T::class, adapter)
    }

    /**
     * Registers a translation tag declared as a [SiluetTranslationTag] class under the specified [name].
     *
     * Translations mark a part of their text with the tag, `{#name}…{/name}` or `{#name param}…{/name}`, and the tag
     * decides what that part becomes, e.g. a link: `"I accept the {#link terms}terms of sale{/link}"`. Siluet registers
     * no tags. An unknown, unclosed or wrongly nested tag fails when the locale file is loaded, with
     * [dev.siluet.exception.SiluetLocaleException].
     *
     * Each name can be registered only once, by the application or by one [SiluetPlugin].
     *
     * ### Example:
     * ```kotlin
     * translationTag("strong", StrongTag())
     * ```
     *
     * @param name The tag name used in translations: letters, digits and `_`, starting with a letter.
     * @param tag The translation tag.
     * @throws IllegalArgumentException if [name] is not a valid tag name, or if a tag with this name is already
     * registered. The message names who registered it first, e.g.
     * `Translation tag 'link' is already registered by the application.`
     */
    fun translationTag(name: String, tag: SiluetTranslationTag) {
        require(name.isNotEmpty() && name.first().isLetter() && name.all { it.isLetterOrDigit() || it == '_' }) {
            "'$name' is not a valid translation tag name."
        }

        if(registeredTranslationTags.containsKey(name)){
            val registeredTag = registeredTranslationTags[name]
            val registrationOwner = getRegistrationOwner(registeredTag)
            throw IllegalArgumentException("Translation tag '$name' is already registered by $registrationOwner.")
        }
        registeredTranslationTags[name] = Registration(tag, installingPlugin?.javaClass)
    }

    /**
     * Declares and registers a translation tag in the short form: the block sets what the tag does with
     * [TranslationTagBuilder.apply] and, optionally, its description.
     *
     * ### Example:
     * ```kotlin
     * translationTag("link") {
     *     description = "A link to the address in the parameter."
     *     apply { content, value, renderContext ->
     *         if(value == null) {
     *             content
     *         } else {
     *             val href = HTMLEscape.escape(renderContext.safeUrl(value))
     *             "<a href=\"$href\">$content</a>".asSafeHTML()
     *         }
     *     }
     * }
     * ```
     *
     * @param name The tag name used in translations: letters, digits and `_`, starting with a letter.
     * @param block Declaration of the tag; must call [TranslationTagBuilder.apply].
     * @throws IllegalArgumentException if the block doesn't call `apply`, and in the cases listed for the
     * [SiluetTranslationTag] overload of this function.
     */
    fun translationTag(name: String, block: TranslationTagBuilder.() -> Unit) {
        translationTag(name, TranslationTagBuilder().apply(block).build(name))
    }

    /**
     * Registers a page type: the template [templateName], rendered with a model of [modelClass].
     *
     * Prefer the overload with a type argument in Kotlin; this one is meant for Java and for classes known only at
     * runtime. Pages are registered only in the engine, never in themes: every theme is expected to have
     * `templates/<templateName>.json`, and a theme without it fails only when the page is rendered, with
     * [dev.siluet.exception.SiluetTemplateNotFoundException]. See [dev.siluet.theme.SiluetTheme.hasPage].
     *
     * Each template name and each model class can be registered only once, by the application or by one
     * [SiluetPlugin].
     *
     * @param templateName The template of the page, a valid asset name: letters, digits, `_` and `-`, with `/`
     * between folders, e.g. `"product"` or `"pages/about"`.
     * @param modelClass The class of the model, not an interface; a subclass of it renders the same page.
     * @throws IllegalArgumentException if [templateName] is not a valid asset name, if [modelClass] is an interface,
     * or if the template name or the model class is already registered. The message names who registered it first,
     * e.g. `Page 'product' is already registered by ShopPlugin.` When the engine is built, a model class that
     * templates cannot read (not annotated with [dev.siluet.security.annotation.SiluetModel] and not allowed with
     * [SecurityConfig.allow]) fails `Siluet { }` with an [IllegalArgumentException] too.
     */
    fun page(templateName: String, modelClass: KClass<*>) {
        if(!AssetNames.isValid(templateName)) {
            throw IllegalArgumentException(AssetNames.invalidMessage("page", templateName))
        }

        if(modelClass.java.isInterface) {
            throw IllegalArgumentException("Page '$templateName' must be registered with a class, but ${modelClass.simpleName} is an interface.")
        }

        if(registeredPages.containsKey(templateName)) {
            val registeredPage = registeredPages[templateName]
            val registrationOwner = getRegistrationOwner(registeredPage)
            throw IllegalArgumentException("Page '$templateName' is already registered by $registrationOwner.")
        }

        if(registeredPagesByModel.containsKey(modelClass)) {
            val registeredPage = registeredPagesByModel[modelClass]
            val registrationOwner = getRegistrationOwner(registeredPage)
            throw IllegalArgumentException("Model class ${modelClass.simpleName} is already registered for page '${registeredPage!!.value.templateName}' by $registrationOwner.")
        }

        val page = SiluetPage(templateName, modelClass)
        val registration = Registration(page, installingPlugin?.javaClass)
        registeredPages[templateName] = registration
        registeredPagesByModel[modelClass] = registration
    }

    /**
     * Registers a page type: the template [templateName], rendered with a model of [T].
     *
     * ### Example:
     * ```kotlin
     * val siluet = Siluet {
     *     page<HomeDto>("home")
     *     page<ProductDto>("product")
     * }
     *
     * theme.render(ProductDto(product))      // renders templates/product.json
     * theme.render("product", HomeDto(shop)) // IllegalArgumentException: Page 'product' expects ProductDto
     * ```
     *
     * @param templateName The template of the page; see the [KClass] overload.
     * @throws IllegalArgumentException in the cases listed for the [KClass] overload of this function.
     */
    inline fun <reified T : Any> page(templateName: String) {
        page(templateName, T::class)
    }

    /**
     * Registers a global object read in templates as `$name`, in every theme of this engine.
     *
     * Global objects are available in layouts, sections and components (also isolated ones) without being passed,
     * and never collide with model keys. A theme ([dev.siluet.theme.SiluetThemeConfig.global]) and a single render
     * ([dev.siluet.render.RenderContext.Builder.global]) can register a global object of the same name, which replaces
     * this one: the render level wins over the theme level, which wins over the engine level.
     *
     * The value is read with the same security policy as the model: its properties are readable when its class is
     * annotated with `@SiluetModel` or allowed with `allow(...)`. `null` is a valid value: it prints nothing and is falsy.
     * The value is shared by all renders of all themes, so it must be safe to read from several threads; immutable
     * view objects are recommended.
     *
     * ### Example:
     * ```kotlin
     * val siluet = Siluet {
     *     global("app", AppInfo(version = "1.4.0"))
     * }
     * ```
     * ```html
     * <footer>v{{ $app.version }}</footer>
     * ```
     *
     * @param name The name without `$`: a letter followed by letters, digits or `_`.
     * @param value The value of the global object.
     * @throws IllegalArgumentException If [name] is invalid or built in (e.g. `localization`), or if a global object of
     * this name is already registered on the engine; the message names who registered it first, e.g.
     * `Global object 'currency' is already registered by MoneyPlugin.` When the engine is built, a value that templates
     * could not read (neither a plain value, a collection, a map or an array, nor an instance of a class annotated with
     * `@SiluetModel` or allowed with `allow(...)`) fails too.
     */
    fun global(name: String, value: Any?) {
        registerGlobal(name, GlobalValue.Eager(value))
    }

    /**
     * Registers a global object read in templates as `$name`, computed by [value] from the render context.
     *
     * The value is computed at most once per render, and only when a template reads it, so it suits values that
     * depend on the locale or are expensive to get. A function reference such as `::currentRates` registers a lazy
     * value too. If [value] throws, the render fails with `Global object '$name' failed: <message>` at the place the
     * template reads it. The result is not checked when it is registered; reading its properties follows the security
     * policy like any other value.
     *
     * ### Example:
     * ```kotlin
     * val siluet = Siluet {
     *     global("money") { context -> MoneyFormatView(context.locale) }
     * }
     * ```
     *
     * See the other overload for names, levels and errors.
     */
    fun global(name: String, value: (RenderContext) -> Any?) {
        registerGlobal(name, GlobalValue.Lazy(value))
    }

    private fun registerGlobal(name: String, value: GlobalValue) {
        try {
            globalObjectsRegistry.register(name, value, owner = installingPlugin?.javaClass?.simpleName)
        } catch (e: GlobalObjectAlreadyRegisteredException) {
            val owner = when {
                e.owner == null -> "the application"
                e.owner.isEmpty() -> "an anonymous plugin"
                else -> e.owner
            }
            throw IllegalArgumentException("Global object '$name' is already registered by $owner.")
        }
    }

    /**
     * Installs and configures a [SiluetPlugin].
     *
     * Plugins encapsulate bundles of filters, directives, translation tags, value adapters, global objects and pages. Everything
     * registered while the plugin is installed belongs to that plugin, which is named in the error when
     * another registration uses the same name, adapter pair or page model class. A plugin may install other plugins.
     *
     * ### Example:
     * ```kotlin
     * install(MoneyPlugin) {
     *     roundingMode = RoundingMode.HALF_EVEN
     * }
     * ```
     *
     * @param TConfig Configuration type expected by the plugin.
     * @param plugin The plugin to install into this configuration.
     * @param configure Optional configuration lambda applied to the plugin's config object.
     * @return This [SiluetConfig] instance for method chaining.
     * @throws IllegalArgumentException if a plugin of the same class is already installed, or if
     * the plugin registers a built-in or already registered filter or directive name, or an already registered
     * translation tag, adapter pair, global object, page template or page model class.
     */
    fun <TConfig : Any> install(
        plugin: SiluetPlugin<TConfig>,
        configure: TConfig.() -> Unit = {}
    ): SiluetConfig = apply {
        if(installedPlugins.contains(plugin.javaClass)){
            throw IllegalArgumentException("${plugin.javaClass.simpleName.ifEmpty { "An anonymous plugin" }} is already installed.")
        }
        val previous = installingPlugin
        installingPlugin = plugin

        installedPlugins.add(plugin.javaClass)

        try {
            plugin.install(this, configure)
        } finally {
            installingPlugin = previous
        }
    }

    private fun getRegistrationOwner(registration: Registration<*>?): String {
        return registration?.plugin?.simpleName?.ifEmpty { "an anonymous plugin" } ?: "the application"
    }

    companion object {
        private val DEFAULT_URL_SCHEMES = setOf("http", "https", "mailto", "tel", "sms")
        private val FORBIDDEN_URL_SCHEMES = setOf("javascript", "vbscript")
        private val URL_SCHEME = Regex("[a-z][a-z0-9+.-]*")
    }
}
