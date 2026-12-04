# Extending Siluet

Siluet can be extended from your Kotlin code with custom filters, custom directives, value adapters, reusable plugins and asset loaders that read themes from anywhere. Filters, directives, value adapters and plugins are registered once, in the `Siluet { }` block, and are available in every theme. Asset loaders and render attributes are set per theme, in `siluet.theme { }`.

---

## Custom Filters

A filter receives the value on the left of `|`, the positional arguments, the named arguments and the current `RenderContext` (locale, time zone and [render attributes](#render-attributes)). Register it with a lambda:

```kotlin
val siluet = Siluet {
    filter("initials") { value, _, _, _ ->
        value?.toString()
            ?.split(" ")
            ?.filter { it.isNotBlank() }
            ?.joinToString("") { it.first().uppercase() }
    }
}
```

```html
<span class="avatar">{{ user.fullName | initials }}</span>
<!-- If fullName is "Jane Doe", renders: <span class="avatar">JD</span> -->
```

Arguments are evaluated before the filter is called, so they can be literals or any expression. Filters that depend on the reader's language should use the locale from the render context:

```kotlin
filter("filesize") { value, _, namedArgs, context ->
    val bytes = (value as? Number)?.toDouble() ?: return@filter value
    val unit = namedArgs["unit"]?.toString() ?: "MB"
    val divisor = when (unit) {
        "KB" -> 1e3
        "MB" -> 1e6
        "GB" -> 1e9
        else -> throw IllegalArgumentException("unknown unit '$unit'")
    }
    NumberFormat.getNumberInstance(context.locale)
        .apply { maximumFractionDigits = 1 }
        .format(bytes / divisor) + " " + unit
}
```

```html
<p class="download">{{ file.size | filesize(unit = "GB") }}</p>
<!-- 1 500 000 000 bytes: "1.5 GB" in English, "1,5 GB" in Polish -->
```

For prices, use the official [Money plugin](/plugins/money).

### Named arguments

When a filter has several optional settings, take them as named arguments (`name = expression`) instead of guessing the meaning of a positional value from its shape. Positional arguments arrive in `args`, named ones in `namedArgs`:

| Template | `args` | `namedArgs` |
| :--- | :--- | :--- |
| <span v-pre>`{{ text \| excerpt }}`</span> | `[]` | `{}` |
| <span v-pre>`{{ text \| excerpt(80) }}`</span> | `[80]` | `{}` |
| <span v-pre>`{{ text \| excerpt(80, suffix = "…") }}`</span> | `[80]` | `{suffix=…}` |
| <span v-pre>`{{ price \| money(display = "code", hideZeroDecimals = true) }}`</span> | `[]` | `{display=code, hideZeroDecimals=true}` |

`namedArgs` keeps the order of the template and is an empty map, never `null`, when no named arguments are given. A name missing from the call is simply absent from the map, so read it with a fallback, e.g. `namedArgs["suffix"] ?: "…"`. Positional arguments must come before named ones, and repeating a name in one call is a parse error.

For larger filters, implement the `Filter` interface and register an instance with `filter("name", MyFilter())`.

### Returning HTML

A filter that produces markup, such as rendered Markdown or an inline SVG icon, returns it as `SafeHTML` with `asSafeHTML()` from `dev.siluet.html`. `SafeHTML` is printed without escaping, so escape every untrusted part with `HTMLEscape.escape(...)` before combining it into the result:

```kotlin
import dev.siluet.html.HTMLEscape
import dev.siluet.html.asSafeHTML

filter("icon") { value, _, _, _ ->
    """<svg class="icon"><use href="#icon-${HTMLEscape.escape(value)}"/></svg>""".asSafeHTML()
}
```

```html
<button>{{ "cart" | icon }} Add to cart</button>
```

::: danger Only wrap trusted content
`asSafeHTML()` turns off escaping for the whole value. Never call it on user input or other untrusted text that has not been escaped, or the page becomes open to cross-site scripting (XSS).
:::

`SafeHTML` passes through filters that do not change it, such as `default`, but built-in text filters (`uppercase`, `truncate`...) reject it with `expects a String value, but received SafeHTML`, because changing HTML as plain text would break it. Put such filters before the one that returns HTML.

A few rules apply to every filter:

- **The result is escaped when printed**, like any other value. To output markup, return it as `SafeHTML` (see [Returning HTML](#returning-html) below).
- **Exceptions become template errors.** If a filter throws, the render fails with a `SiluetViewException` whose location points at the filter in the template. Siluet adds the name the filter was called by, so the message reads `Filter '<name>' failed: <your message>`. Write the message as the rest of that sentence, without the filter name, e.g. `expects a number, but received String`. An exception without a message is reported by its type, e.g. `Filter 'money' failed: IllegalStateException`.
- **Names are unique.** Registering a filter under the name of a built-in filter (`date`, `t`, `default`...) throws an `IllegalArgumentException`, and so does registering the same name twice, whether by the application or by a [plugin](#plugins). The error is raised by the `filter(...)` call itself and names whoever registered the name first.
- **Filters must be thread-safe.** One `Siluet` instance renders many pages in parallel and shares its filters.

---

## Custom Directives

A directive receives its positional arguments, named arguments, an optional body and the render context, and writes its output to `out`:

```kotlin
val siluet = Siluet {
    directive("alert") { args, namedArgs, body, _, out ->
        val level = args.firstOrNull()?.toString() ?: "info"
        val dismissible = namedArgs["dismissible"] == true

        out.append("""<div class="alert alert-${HTMLEscape.escape(level)}">""")
        out.append(body?.invoke() ?: "")
        if (dismissible) {
            out.append("""<button class="alert-close" aria-label="Close">×</button>""")
        }
        out.append("</div>")
    }
}
```

```html
@alert("warning", dismissible = true) {
    <p>Your session expires in {{ minutesLeft }} minutes.</p>
}
```

How a directive is called in a template:

| Template | `args` | `namedArgs` | `body` |
| :--- | :--- | :--- | :--- |
| `@alert()` | `[]` | `{}` | `null` |
| `@alert() { ... }` | `[]` | `{}` | renders the block |
| `@alert("warning")` | `["warning"]` | `{}` | `null` |
| `@alert("warning", dismissible = true)` | `["warning"]` | `{dismissible=true}` | `null` |
| `@alert("warning") { ... }` | `["warning"]` | `{}` | renders the block |

A directive is always called with parentheses, even without arguments. Positional arguments must come before named ones. All arguments are evaluated before the directive runs. Number literals arrive as `Int` (`Long` when too large for `Int`) or `Double` when written with a decimal point, so `@stars(5)` passes `5` as an `Int`.

`body` is a function: call it to render the block, skip it to leave the block out, or call it several times to repeat it. It returns the rendered HTML of the block, with the block's own expressions already escaped.

::: warning Directive output is not escaped
Everything a directive writes to `out` goes to the page as it is. Escape any value that comes from arguments or from the model with `HTMLEscape.escape(...)` from `dev.siluet.html` before writing it, as the example above does with `level`. Only the result of `body()` is safe to write directly. `HTMLEscape.escape` returns an empty string for `null` and writes `SafeHTML` as it is.
:::

Directives follow the same [syntax rules](/reference/syntax#where-template-syntax-is-active) as the built-in ones: they work in HTML content, inside tags and in comments, but not inside attribute values, `<style>` or `<script>`. The names of built-in directives (`if`, `else`, `for`, `component`, `sections`, `paginate`, `schema`) are reserved, and as with filters, registering a reserved name or the same name twice throws an `IllegalArgumentException`. A filter and a directive may share a name. As with filters, directives must be thread-safe.

If a directive throws, the render fails with a `SiluetViewException` that points at the directive in the template, with the message `Directive '<name>' failed: <your message>` (or the exception type when there is no message). As with filters, write the message without the directive name. Errors raised while rendering the block you get from `body`, such as a failing filter or another directive inside it, are reported as they are, with their own message and location, not as an error of your directive.

---

## Plugins

A plugin bundles filters, directives and [value adapters](#value-adapters) into a reusable module with its own configuration:

```kotlin
class ImagesConfig {
    var baseUrl: String = "/images"
}

object ImagesPlugin : SiluetPlugin<ImagesConfig> {
    override fun install(builder: SiluetConfig, configure: ImagesConfig.() -> Unit) {
        val config = ImagesConfig().apply(configure)

        builder.filter("image") { value, _, _, _ ->
            "${config.baseUrl}/$value"
        }
    }
}
```

```kotlin
val siluet = Siluet {
    install(ImagesPlugin) {
        baseUrl = "https://cdn.example.com"
    }
}
```

Official plugins, such as [Money](/plugins/money), are published as separate artifacts with the same version as `siluet-core`; `siluet-bom` keeps them aligned.

A plugin can be installed only once, and the names and adapter pairs it registers must not clash with built-in names, with the application's own filters, directives and adapters or with other plugins. A clash fails when the configuration is built, with a message that names both sides, e.g. `Filter 'money' is already registered by MoneyPlugin.`

---

## Render Attributes

Filters, directives and plugins are shared by all themes, but they often need a setting that differs per tenant or per request: a CDN base URL, a default currency, the HTML tags allowed in a merchant's content. The template model is the wrong place for such values: components see only the arguments they get, and any template could print them. Render attributes pass these settings to your Kotlin code instead.

Define a typed key once, usually in an object of your plugin or application:

```kotlin
object ImageAttributes {
    val CdnBaseUrl = RenderAttributeKey<String>("cdnBaseUrl")
}
```

Read it in a filter or directive through `context.attributes`. The result has the type of the key, or is `null` when nothing sets it:

```kotlin
val siluet = Siluet {
    filter("image") { value, _, _, context ->
        val baseUrl = context.attributes[ImageAttributes.CdnBaseUrl] ?: "/images"
        "$baseUrl/$value"
    }
}
```

Set the value for a theme, for a single render, or both:

```kotlin
val theme = siluet.theme {
    assetLoader = DatabaseAssetLoader(repository, themeId)
    attributes {
        this[ImageAttributes.CdnBaseUrl] = "https://cdn.example.com/shop-42"
    }
}

val preview = theme.render("product", model) {
    attributes {
        this[ImageAttributes.CdnBaseUrl] = "https://staging-cdn.example.com/shop-42"
    }
}
```

```html
<img src="{{ product.photo | image }}" alt="{{ product.name }}">
<!-- <img src="https://cdn.example.com/shop-42/mug.jpg" alt="Mug"> -->
```

| Level | Where | Lasts |
| :--- | :--- | :--- |
| Theme | `siluet.theme { attributes { } }` | As long as the theme |
| Render | `theme.render(...) { attributes { } }` | One render |

- **Lookup order:** render, then theme, then `null`. A render-level value replaces the theme's value of the same key for that render only; the next render sees the theme's value again. Your code reads the merged result and doesn't need to know where a value came from.
- **Blocks add up:** several `attributes { }` blocks are merged, and a later value of the same key replaces an earlier one. Values can't be `null`; to leave a key without a value, don't set it. `contains(key)`, or `key in context.attributes`, tells whether a key has a value.
- **Keys are compared by instance:** the name is only used in messages. Two plugins that both name a key `cdnBaseUrl` don't see each other's values, as long as each uses its own key object.
- **Not template variables:** templates can't read attributes. <span v-pre>`{{ cdnBaseUrl }}`</span> is an ordinary variable lookup and fails in strict mode. Your filter or directive decides what reaches the page, and a filter's result is escaped like any other print.
- **Visible in the whole render:** in the layout, in sections and in components, including components that don't see the model.
- **Read-only and thread-safe:** attributes never change during a render, so concurrent renders of one theme and renders of different themes never see each other's values.

A plugin defines its keys next to its filters and can fall back to its own configuration when a theme sets no value:

```kotlin
object ImagesPlugin : SiluetPlugin<ImagesConfig> {
    override fun install(builder: SiluetConfig, configure: ImagesConfig.() -> Unit) {
        val config = ImagesConfig().apply(configure)

        builder.filter("image") { value, _, _, context ->
            val baseUrl = context.attributes[ImageAttributes.CdnBaseUrl] ?: config.defaultBaseUrl
            "$baseUrl/$value"
        }
    }
}
```

---

## Value Adapters

A filter understands a few types, but applications bring their own: a `kotlinx.datetime.Instant` instead of a `java.time.Instant`, a Moneta `MonetaryAmount` or a custom `Price` class instead of the money type a plugin expects. A value adapter tells the engine how to turn one into the other, so the filter keeps working with its own type and the application doesn't have to convert every value in its view models.

Register an adapter in `Siluet { }`, from the application's type to the type a filter understands:

```kotlin
val siluet = Siluet {
    adapter<kotlinx.datetime.Instant, java.time.Instant> { it.toJavaInstant() }
    adapter<Price, Money> { Money(it.amount, Currency.getInstance(it.currencyCode)) }
}
```

A filter or directive asks for the type it understands with `context.adapters.adapt<T>(value)`. It gets the value as is when it already has that type, the converted value when an adapter handles it, or `null`:

```kotlin
filter("money") { value, _, _, context ->
    val money = context.adapters.adapt<Money>(value)
        ?: throw IllegalArgumentException("unsupported value of type ${value?.let { it::class.simpleName }}")
    formatMoney(money, context.locale)
}
```

The built-in [`date` filter](/reference/filters#accepted-values) asks for `java.time` types this way, so the first adapter above is all it takes to format kotlinx-datetime values with every date style.

- **Shared by the engine:** adapters are registered once and used by every theme. Plugins register them in `install()`, next to their filters, with `builder.adapter<S, T> { … }`.
- **One adapter per pair:** each pair of source and target type can be registered only once; a second registration fails when the configuration is built, e.g. `Adapter from MonetaryAmount to Money is already registered by MoneyPlugin.` Pairs with the same target and different sources, such as `Number` and `BigDecimal`, are fine.
- **Lookup order:** adapters for the requested type are tried in registration order. An adapter registered for a supertype or an interface also receives its subclasses and implementations. Returning `null` from an adapter means "not mine", and the next one is tried.
- **One step only:** adapters are not chained; an adapter from `A` to `B` and one from `B` to `C` don't convert an `A` into a `C`.
- **Classes, not type arguments:** generic type arguments are erased at runtime, so an adapter for `List<Foo>` also receives a `List<Bar>`.
- **Only when asked for:** printing, property access, `@if`, comparisons and `@for` always see the original value. Templates never notice adapters; only filters and directives that call `adapt` do.
- **Errors:** an exception thrown by an adapter fails the render as an error of the filter or directive that asked, e.g. `Filter 'money' failed: <message>`.
- **Thread-safe:** adapters are called from concurrent renders, so keep them stateless.

For Java, or when the types are only known at runtime, use `adapter(Source::class, Target::class, ValueAdapter { … })` and `context.adapters.adapt(value, Target::class)`.

---

## Custom Asset Loaders

Siluet reads every theme file through a `SiluetAssetLoader`. The built-in `ResourceSiluetAssetLoader` reads from the classpath, but themes can live anywhere: in a database, in S3 or behind an API. This is what makes a theme editor possible, where merchants change sections and properties without redeploying the application.

Implement one method per kind of asset and return `null` when an asset does not exist:

```kotlin
class DatabaseAssetLoader(private val themes: ThemeRepository, private val themeId: Long) : SiluetAssetLoader {

    override fun loadTemplate(name: String) = asset("templates", name)
    override fun loadSectionsGroup(name: String) = asset("groups", name)
    override fun loadLayout(name: String) = asset("layouts", name)
    override fun loadSection(name: String) = asset("sections", name)
    override fun loadComponent(name: String) = asset("components", name)
    override fun loadLocale(locale: Locale) = asset("locales", locale.toLanguageTag())

    private fun asset(kind: String, name: String): SiluetAsset? =
        themes.find(themeId, kind, name)?.let { row ->
            SiluetAsset(sourceName = "db:theme_files#${row.id}", content = row.content)
        }
}
```

| Method | Returns |
| :--- | :--- |
| `loadTemplate` | JSON template, e.g. `home` |
| `loadSectionsGroup` | JSON section group, e.g. `footer` |
| `loadLayout`, `loadSection`, `loadComponent` | HTML views |
| `loadLocale` | JSON translations for exactly one `Locale`, by language tag (`pt-BR`, `pt`); return `null` instead of falling back, the theme walks the [fallback chain](/reference/i18n#fallback-chain) itself |
| `availableLocales` | Optional. The locales the loader has files for, shown by `theme.availableLocales()`; the default empty set means unknown |

The `sourceName` appears in error messages and must be unique per asset. See [Source Names](/reference/errors#source-names).

Override `availableLocales` when your storage can list the locales cheaply, e.g. with one query:

```kotlin
override fun availableLocales(): Set<Locale> =
    themes.listNames(themeId, "locales").map(Locale::forLanguageTag).toSet()
```

The theme then lists them in `theme.availableLocales()` and asks `loadLocale` only for locales on the list. Every listed locale must have a file. See [Available Locales](/reference/i18n#available-locales).

Give each theme its own loader instance and pass it in `siluet.theme { }`:

```kotlin
val theme = siluet.theme {
    assetLoader = DatabaseAssetLoader(repository, themeId)
}
```

Compiled views, parsed templates and translations are cached per theme. If your loader returns content that changes at runtime, call `theme.invalidate(...)` for the changed asset or `theme.clearCache()` to pick up the changes; see [Picking Up Changes](/guide/themes#picking-up-changes).
