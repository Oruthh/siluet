# Extending Siluet

Siluet can be extended from your Kotlin code with custom filters, custom directives, value adapters, reusable plugins and asset loaders that read themes from anywhere. Filters, directives, translation tags, value adapters and plugins are registered once, in the `Siluet { }` block, and are available in every theme. Asset loaders are set per theme, in `siluet.theme { }`. Render attributes and global objects can be set on several levels.

---

## Custom Filters

A filter declares the type of value it accepts and its parameters, and Siluet does the rest: it checks every call in the templates against the declaration, converts the arguments and the value, and hands the filter typed values. Register a filter with `filter<T>(name) { }`, where `T` is the type of value it accepts:

```kotlin
val siluet = Siluet {
    filter<String>("initials") {
        apply { value, _ ->
            value.split(" ")
                .filter { it.isNotBlank() }
                .joinToString("") { it.first().uppercase() }
        }
    }
}
```

```html
<span class="avatar">{{ user.fullName | initials }}</span>
<!-- If fullName is "Jane Doe", renders: <span class="avatar">JD</span> -->
```

`apply` receives the value and the current `RenderContext` (locale, time zone, [render attributes](#render-attributes) and [value adapters](#value-adapters)). Filters that depend on the reader's language should use the locale from the context. `renderContext.strictMode` tells whether the engine renders in [strict mode](/guide/getting-started#strict-mode), so that a filter can fail on missing data there and print a fallback otherwise.

### Parameters

Declare parameters before `apply`. Each declaration returns a typed key, and `args[key]` reads the argument of the call, already converted to the declared type:

```kotlin
enum class SizeUnit(val label: String, val divisor: Double) {
    KB("KB", 1e3),
    MB("MB", 1e6),
    GB("GB", 1e9),
}

filter<Number>("filesize") {
    val unit = named("unit", default = SizeUnit.MB)
    val decimals = named("decimals", default = 1)

    apply { value, context ->
        NumberFormat.getNumberInstance(context.locale)
            .apply { maximumFractionDigits = args[decimals] }
            .format(value.toDouble() / args[unit].divisor) + " " + args[unit].label
    }
}
```

```html
<p class="download">{{ file.size | filesize(unit = "gb") }}</p>
<!-- 1 500 000 000 bytes: "1.5 GB" in English, "1,5 GB" in Polish -->
```

| Declaration | In the template | Type |
| :--- | :--- | :--- |
| `positional<Int>("length")` | `truncate(80)`, required | `Int` |
| `positional("suffix", default = "…")` | `truncate(80, "…")`, optional | from the default: `String` |
| `named<Currency>("currency")` | `money(currency = order.currency)`, required | `Currency` |
| `named("display", default = Display.SYMBOL)` | `money(display = "code")`, optional | from the default: `Display` |

- **Positional or named:** a parameter is one or the other. `truncate(length = 80)` fails with `unknown argument 'length'` when `length` is positional. Positional arguments come before named ones in a call.
- **Required first:** required positional parameters must be declared before optional ones; declaring them in another order fails when the filter is registered.
- **Defaults:** an argument that the call doesn't give takes the default. An explicit `null` stays `null`, and is accepted only by a nullable parameter, e.g. `named<Currency?>("fallback", default = null)`.
- **Descriptions:** add one for docs and editor tooling in the last block: `positional<Int>("length") { description = "Maximum number of characters." }`, and `description = "..."` for the filter itself.

::: tip Enum template values
An enum parameter takes its constants by their camelCase names: `SYMBOL` is `"symbol"`, `HALF_EVEN` is `"halfEven"`, `GB` is `"gb"`. Template values are case-sensitive, and an unknown one fails with a list of the allowed values: `unit must be "kb", "mb" or "gb", got 'GB'`.
:::

### Argument types

Arguments are converted to the declared type when the filter runs. Numbers are widened only when no information is lost; nothing is parsed from strings:

| Parameter | Accepts |
| :--- | :--- |
| `Int` | `Byte`, `Short`, `Int` |
| `Long` | `Byte`, `Short`, `Int`, `Long` |
| `Double` | `Float`, `Double`, `Byte`, `Short`, `Int` |
| `BigDecimal` | any integer type, `Float`, `Double` |
| `Number` | any number, unchanged |
| `Boolean` | `true` or `false` |
| an enum | the template value of a constant, or the constant itself |
| anything else | an instance of that class |

Integer literals in templates are `Int` (`Long` when they don't fit) and decimal literals are `Double`, so declare a parameter meant for any whole number as `Long` or `Number`. A wrong argument fails the render with a message for the template author:

```text
Filter 'money' failed: display must be "symbol" or "code", got 'name'
Filter 'money' failed: hideZeroDecimals must be true or false, got 'yes'
Filter 'excerpt' failed: length must be a whole number, got '2.5'
Filter 'filesize' failed: decimals must be an Int, got String
```

Arguments are checked before the value, so a wrong argument fails even when the value is `null`.

### Accepted values

Before `apply` runs, the value on the left of `|` is matched against the accepted type:

1. **`null`** prints nothing and the filter is not called, unless the accepted type is nullable: `filter<String?>("orEmpty")` receives `null`.
2. **A value of the accepted type** (or a subtype) is passed as it is.
3. **A number** is widened without loss, like an argument: a filter for `Long` or `Double` receives an `Int` price as a `Long` or a `Double`, and a filter for `BigDecimal` receives any number. Nothing is narrowed: a `Long` is not passed to a filter for `Int`.
4. **Any other value** is passed to the [value adapters](#value-adapters) registered for the accepted type, so a filter for `Money` also formats the application's own `Price` once an adapter from `Price` to `Money` is registered.
5. **Nothing matches:** the render fails with `Filter '<name>' failed: expected a Money value, got String`.

Values are matched by class. Type arguments can't be checked at runtime, so only star projections are allowed: declare `List<*>` or `Map<*, *>` and check the elements in the filter. A concrete type argument such as `List<String>` fails when the filter is registered.

### Rejected values

A filter can accept a type but still be unable to read a particular value: `date` accepts strings, but not `"10/11/2026"`. It then calls `rejectValue(message)`, available in `apply` of both forms. Siluet asks the value adapters for the accepted types the value is not an instance of, in declaration order, and calls the filter once more with the first result:

```kotlin
class DayFilter : SiluetFilter<Any>(type<LocalDate>(), type<String>()) {
    override fun apply(value: Any, args: Args, renderContext: RenderContext): Any? {
        val date = when (value) {
            is LocalDate -> value
            is String -> runCatching { LocalDate.parse(value) }.getOrNull()
                ?: rejectValue("cannot read '$value' as a date")
            else -> error("unreachable")
        }
        return date.dayOfMonth
    }
}

val siluet = Siluet {
    filter("day", DayFilter())
    adapter<String, LocalDate> { runCatching { LocalDate.parse(it, DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrNull() }
}
```

`"2026-11-10"` is read by the filter; `"10/11/2026"` is rejected, adapted to a `LocalDate` and read on the second call. The adapter is not asked for `String`, because the value already is one.

When no adapter gives a value, or the filter rejects the adapted value too, the render fails with `Filter '<name>' failed: <message>`. A filter is retried at most once per print. Only `rejectValue` triggers the retry; any other exception is reported at once, so throw an ordinary exception for errors no adapter can fix, such as an invalid argument.

### Any named arguments

Some filters take named arguments they can't know in advance, like the parameters of a translation. `namedRest<T>(name)` collects every named argument the filter doesn't declare into a map, in template order, with each value converted to `T` like a parameter:

```kotlin
filter<String>("replaceNamed") {
    val values = namedRest<Any?>("values") { description = "Replacements by name." }
    apply { value, ctx ->
        args[values].entries.fold(value) { text, (name, replacement) -> text.replace("{$name}", ctx.printableText(replacement).toString()) }
    }
}
```

```html
{{ "Hi {name}, you have {count} items" | replaceNamed(name = user.firstName, count = cart.size) }}
```

Use `Any?` to take every value as it is, `null` included, or a type such as `namedRest<Long>("parts")` to have the values checked: `sum(a = 1, b = "2")` fails with `b must be a Long, got String`. Declared named parameters keep their own types and never go into the rest, positional arguments are checked as usual, and a filter declares at most one rest.

### Class form

For larger filters and in plugins, declare the filter as a class. Pass the accepted types to `SiluetFilter` with `type<T>()` and declare the parameters as properties:

```kotlin
class ExcerptFilter : SiluetFilter<String>(type<String>()) {
    override val description = "Shortens a text to a number of characters."

    private val length = positional<Int>("length")
    private val suffix = named("suffix", default = "…")

    override fun apply(value: String, args: Args, renderContext: RenderContext): Any? =
        if (value.length <= args[length]) value else value.take(args[length]) + args[suffix]
}

val siluet = Siluet {
    filter("excerpt", ExcerptFilter())
}
```

Both forms produce the same declaration. Only the class form can accept several types, tried in the order they are given; the filter then receives their common supertype and tells them apart with `when`:

```kotlin
class CodeFilter : SiluetFilter<Any>(type<Currency>(), type<Money>()) {
    override fun apply(value: Any, args: Args, renderContext: RenderContext): Any? = when (value) {
        is Currency -> value.currencyCode
        is Money -> value.currency.currencyCode
        else -> error("unreachable")
    }
}
```

For prices, use the official [Money plugin](/plugins/money).

### Checked when the view is loaded

Names and numbers of arguments don't depend on the data, so Siluet checks them when it loads a view, in every branch, including `@if` blocks and loops that the current render skips. A typo fails on the first render of the view, not when a rare branch is finally rendered:

```text
Filter 'money': unknown argument 'dispaly', did you mean 'display'? at /theme/sections/cart.html:12:31
Filter 'excerpt': missing argument 'length' at /theme/sections/hero.html:5:18
Filter 'money': too many arguments: expected at most 0, got 1 at /theme/sections/cart.html:14:31
Filter 'frobnicate' is not registered at /theme/layouts/main.html:8:19
```

Argument values and the piped value are checked when the filter runs, because they come from the data.

### Reading signatures

`siluet.filters` lists every filter of the engine with its signature: accepted types (`KType`), positional and named parameters with their types, defaults, descriptions and enum values, the rest of named arguments, and the owner: `"Siluet"` for built-in filters, the plugin's class name for plugin filters, `null` for the application. Use it to generate docs or editor hints for your themes:

```kotlin
siluet.filters.values.forEach { filter ->
    val params = filter.named.joinToString { "${it.name}: ${it.type.shortName()} = ${it.defaultText}" }
    println("${filter.name}(${params}) — ${filter.description.orEmpty()}")
}
// money(display: MoneyDisplay = "symbol", hideZeroDecimals: Boolean = false, accounting: Boolean = false) — …
```

### Returning HTML

A filter that produces markup, such as an inline SVG icon, returns it as `SafeHTML` with `asSafeHTML()` from `dev.siluet.html`. `SafeHTML` is printed without escaping, so escape every untrusted part with `HTMLEscape.escape(...)` before combining it into the result:

```kotlin
import dev.siluet.html.HTMLEscape
import dev.siluet.html.asSafeHTML

filter<String>("icon") {
    apply { value, _ ->
        """<svg class="icon"><use href="#icon-${HTMLEscape.escape(value)}"/></svg>""".asSafeHTML()
    }
}
```

```html
<button>{{ "cart" | icon }} Add to cart</button>
```

::: danger Only wrap trusted content
`asSafeHTML()` turns off escaping for the whole value. Never call it on user input or other untrusted text that has not been escaped, or the page becomes open to cross-site scripting (XSS).
:::

In `<script>`, `<style>`, event handler and `style` attributes a `SafeHTML` result is encoded like text, because HTML that is safe between tags is not safe code. Only `rawHTML`, and `json` in JavaScript code, print as they are there. See [Printing Values in JavaScript and CSS](/reference/syntax#printing-values-in-javascript-and-css).

Printed **directly inside a tag** — between its attributes, as in <span v-pre>`<button {{ attributes | myHtmlFilter }}>`</span> — a `SafeHTML` result is inserted as raw attributes, without the attribute-name checks that text goes through (see [Printing Values in Tags and Attributes](/reference/syntax#printing-values-in-tags-and-attributes)). The engine rejects the built-in `json` and `t` there, but it cannot tell a custom filter's trusted `SafeHTML` from an untrusted one, so a filter that returns `SafeHTML` is meant for element content and quoted attribute values. Keep untrusted data out of a result printed directly inside a tag.

`SafeHTML` passes through filters that do not change it, such as `default`, but built-in text filters (`uppercase`, `truncate`...) reject it with `expected a String value, got SafeHTML`, because changing HTML as plain text would break it. Put such filters before the one that returns HTML.

### Long-Running Code {#long-running-code}

The engine checks [`renderTimeout`](/guide/getting-started#render-limits) and an interrupted thread between nodes, not while a filter runs. A filter whose work grows with its input calls `renderContext.checkCancelled()` regularly, e.g. once per loop iteration:

```kotlin
filter<String>("highlight") {
    apply { value, ctx ->
        value.lines().joinToString("\n") { line ->
            ctx.checkCancelled()
            highlight(line)
        }.asSafeHTML()
    }
}
```

When the time is up, the call throws an exception that ends the whole render with the same `SiluetLimitExceededException` as a timeout between two nodes (or `Render interrupted.` for an interrupted thread). Let it pass: don't catch it, also not with `catch (e: Exception)`. Call the method on the thread that renders. Without a timeout it only checks for an interrupted thread.

It works the same way in directives, [translation tags](#translation-tags) and [lazy global objects](#lazy-values). It can't wake code that waits, such as a network call; give such a call its own timeout, or better, load the data before the render.

### Rules

A few rules apply to every filter:

- **The result is escaped when printed**, like any other value, for the place it is printed in: HTML, JavaScript or CSS. To output markup, return it as `SafeHTML` (see [Returning HTML](#returning-html)).
- **Exceptions become template errors.** If a filter throws, the render fails with a `SiluetViewException` whose location points at the filter in the template. Siluet adds the name the filter was called by, so the message reads `Filter '<name>' failed: <your message>`. Write the message as the rest of that sentence, without the filter name, e.g. `expects a positive number, got -3`. An exception without a message is reported by its type, e.g. `Filter 'money' failed: IllegalStateException`.
- **Names are unique.** Registering a filter under the name of a built-in filter (`date`, `t`, `default`...) throws an `IllegalArgumentException`, and so does registering the same name twice, whether by the application or by a [plugin](#plugins). The error is raised by the `filter(...)` call itself and names whoever registered the name first.
- **Filters must be thread-safe.** One `Siluet` instance renders many pages in parallel and shares its filters; keep per-call state in local variables.

---

## Custom Directives

A directive declares its parameters and whether it takes a block, and Siluet checks every call in the templates against the declaration, converts the arguments and hands the directive typed values, the same way as for [filters](#custom-filters). Register a directive with `directive(name) { }`:

```kotlin
enum class AlertType { INFO, WARNING, ERROR }

val siluet = Siluet {
    directive("alert") {
        description = "A highlighted message box."
        body = DirectiveBodyUsage.REQUIRED
        val type = positional("type", default = AlertType.INFO)
        val dismissible = named("dismissible", default = false)

        apply { body, _, out ->
            out.append("""<div class="alert alert-${args[type].name.lowercase()}">""")
            out.append(body!!())
            if (args[dismissible]) {
                out.append("""<button class="alert-close" aria-label="Close">×</button>""")
            }
            out.append("</div>")
        }
    }
}
```

```html
@alert("warning", dismissible = true) {
    <p>Your session expires in {{ minutesLeft }} minutes.</p>
}
```

`apply` receives the block, the current `RenderContext` (locale, time zone, [render attributes](#render-attributes) and [value adapters](#value-adapters)) and `out`, where the directive writes its output. The arguments of the call are read with `args[key]`.

### Parameters

Directives declare parameters with the same `positional`, `named` and `namedRest` as filters, with the same defaults, descriptions and enum template values, and their arguments are converted by the same rules: see [Parameters](#parameters), [Argument types](#argument-types) and [Any named arguments](#any-named-arguments). `namedRest` suits directives that pass attributes through:

```kotlin
directive("tag") {
    val name = positional<String>("name")
    val attributes = namedRest<Any?>("attributes")
    apply { body, ctx, out ->
        out.append("<${args[name]}")
        args[attributes].forEach { (key, value) ->
            out.append(" $key=\"")
            HTMLEscape.escapeTo(ctx.printableText(value), out)
            out.append("\"")
        }
        out.append(">${body?.invoke().orEmpty()}</${args[name]}>")
    }
}
```

A directive is always called with parentheses, even without arguments, and positional arguments come before named ones. A named argument given twice, such as `@alert("info", dismissible = true, dismissible = false)`, fails when the view is parsed. A wrong argument fails the render with `Directive '<name>' failed:` and the reason, e.g. `Directive 'alert' failed: type must be "info", "warning" or "error", got 'danger'`; the block is not rendered then.

### The block

`body` declares whether the directive takes a block:

| `body` | `@alert() { ... }` | `@alert()` |
| :--- | :--- | :--- |
| `DirectiveBodyUsage.OPTIONAL` (default) | block passed | `null` passed |
| `DirectiveBodyUsage.REQUIRED` | block passed | fails: `requires a block` |
| `DirectiveBodyUsage.NONE` | fails: `takes no block` | `null` passed |

The block is a function: call it to render the block, skip it to leave the block out, or call it several times to repeat it. It returns the rendered HTML of the block, with the block's own expressions already escaped. An empty block, `@alert() {}`, counts as a block.

::: warning Directive output is not escaped
Everything a directive writes to `out` goes to the page as it is. Write any value that comes from arguments or from the model with `HTMLEscape.escapeTo(value, out)` from `dev.siluet.html`, as the `tag` example above does with the attribute values. Only the result of the block is safe to write directly. `HTMLEscape.escapeTo` takes text, writes nothing for `null` and writes `SafeHTML` as it is. `HTMLEscape.escape(value)` returns the same text as a string, for when you need it as a value.

Escaping protects text between tags and attribute values **in quotes**. Always write the quotes around a value yourself, as the `tag` example does: a space in a value without quotes, ` data-x=${...}`, starts a new attribute even after escaping.
:::

### Printing Values

`HTMLEscape.escape` and `HTMLEscape.escapeTo` accept only text. To print a value of another type, as the `tag` and `replaceNamed` examples above do, turn it into text with `ctx.printableText(value)` (`renderContext.printableText(value)` in the class form). It follows the same rules as <span v-pre>`{{ }}`</span>: numbers, enums, dates, [`SiluetPrintable`](/reference/security#your-own-printable-types-siluetprintable) and the other [printable values](/reference/security#printing-values) give their text, `SafeHTML` stays `SafeHTML`, and any other object fails the render with `SiluetSecurityException` at the filter or directive instead of being printed with `toString()`. Do not call `toString()` on values from the model yourself: for a data class it lists every field, hidden ones included.

### Class form

For larger directives and in plugins, extend `SiluetDirective`, pass the block usage to its constructor and declare the parameters as properties:

```kotlin
class AlertDirective : SiluetDirective(body = DirectiveBodyUsage.REQUIRED) {
    override val description = "A highlighted message box."

    private val type = positional("type", default = AlertType.INFO)
    private val title = named<String?>("title", default = null)

    override fun apply(args: Args, body: (() -> String)?, renderContext: RenderContext, out: Appendable) {
        out.append("""<div class="alert alert-${args[type].name.lowercase()}">""")
        args[title]?.let {
            out.append("<strong>")
            HTMLEscape.escapeTo(it, out)
            out.append("</strong>")
        }
        out.append(body!!())
        out.append("</div>")
    }
}

val siluet = Siluet {
    directive("alert", AlertDirective())
}
```

Both forms produce the same declaration.

### Checked when the view is loaded

As with filters, Siluet checks every directive call when it loads a view, in every branch, including `@if` blocks, loops and components that the current render skips:

```text
Directive 'alert': unknown argument 'dismisible', did you mean 'dismissible'? at /theme/sections/hero.html:4:2
Directive 'tag': missing argument 'name' at /theme/sections/hero.html:9:6
Directive 'alert': too many arguments: expected at most 1, got 2 at /theme/sections/hero.html:4:2
Directive 'alert': requires a block at /theme/sections/hero.html:4:2
Directive 'divider': takes no block at /theme/sections/hero.html:11:2
Directive 'alret' is not registered at /theme/layouts/main.html:8:2
```

Argument values are checked when the directive runs, because they come from the data.

### Reading signatures

`siluet.directives` lists the custom directives of the application and of plugins with their signatures: positional and named parameters, the rest of named arguments, the block usage (`body`) and the owner, the plugin's class name or `null` for the application. Built-in directives such as `@if` and `@for` are language constructs with their own syntax and are not listed. `SiluetConfig.directives` gives the same signatures while the configuration is being built.

### Rules

- **Exceptions become template errors.** If a directive throws, the render fails with a `SiluetViewException` that points at the directive in the template, with the message `Directive '<name>' failed: <your message>` (or the exception type when there is no message). As with filters, write the message without the directive name. Errors raised while rendering the block, such as a failing filter or another directive inside it, are reported as they are, with their own message and location, not as an error of your directive.
- **Names are unique.** The names of built-in directives (`if`, `else`, `for`, `component`, `sections`, `paginate`, `schema`) are reserved, and as with filters, registering a reserved name or the same name twice throws an `IllegalArgumentException`. A filter and a directive may share a name.
- **Syntax rules.** Directives follow the same [syntax rules](/reference/syntax#where-template-syntax-is-active) as the built-in ones: they work in HTML content, inside tags and in comments, but not inside attribute values, `<style>` or `<script>`.
- **Long-running code** checks the render timeout with `renderContext.checkCancelled()`, as in [filters](#long-running-code).
- **Render limits.** The block and `out` count towards the [render limits](/guide/getting-started#render-limits) of the page: `body()` gets what is left of `maxOutputSize`, and writing more to `out` than is left fails the render. Catching a limit error from `body()` does not help, because the next node of the page fails with the same error.
- **Directives must be thread-safe.** One `Siluet` instance renders many pages in parallel and shares its directives; keep per-call state in local variables.

---

## Translation Tags

A translation tag turns a part of a translation into markup. The translation marks the part with `{#name}…{/name}` or `{#name param}…{/name}` (see [Translation Tags](/reference/i18n#translation-tags)), and the tag registered under that name decides what it becomes. Siluet registers no tags: a translation can use only the tags your application or a plugin registers.

```kotlin
import dev.siluet.html.HTMLEscape
import dev.siluet.html.asSafeHTML

val siluet = Siluet {
    translationTag("link") {
        description = "A link to the address in the parameter."
        apply { content, value, renderContext ->
            if(value == null) {
                content
            } else {
                val href = HTMLEscape.escape(renderContext.safeUrl(value))
                "<a href=\"$href\">$content</a>".asSafeHTML()
            }
        }
    }
}
```

`apply` receives:

| Argument | Value |
| :--- | :--- |
| `content` | The text inside the tag as `SafeHTML`: already escaped, with its parameters filled and inner tags applied. Insert it as it is. |
| `value` | The value of the `t` parameter named in the tag, as it was passed: text, a number, an object of your model. `null` for a tag without a parameter (`{#home}…{/home}`) or when the parameter is missing outside strict mode. |
| `renderContext` | The [render context](#render-attributes): locale, time zone, render attributes and `safeUrl`. |

A tag without a parameter always does the same thing, e.g. a link to the home page:

```kotlin
translationTag("home") {
    apply { content, _, _ -> "<a href=\"/\">$content</a>".asSafeHTML() }
}
```

### Addresses: `safeUrl`

`renderContext.safeUrl(value)` returns an address that is safe to put into a link: it checks the scheme against [`allowedUrlSchemes`](/reference/syntax#allowed-schemes) and normalizes the address like a value printed at the start of `href`. A `javascript:` address or another scheme that is not allowed becomes `about:invalid#siluet`, or fails the render in [strict mode](/guide/getting-started#strict-mode). The result is not escaped for HTML, because a query can contain `&`, so pass it to `HTMLEscape.escape(...)` before putting it into an attribute, as in the `link` tag above. The [`url`](/reference/filters#url) filter does the same in templates.

### Class form

```kotlin
class StrongTag : SiluetTranslationTag() {
    override val description = "Bold text."

    override fun apply(content: SafeHTML, value: Any?, renderContext: RenderContext): CharSequence {
        return "<strong>$content</strong>".asSafeHTML()
    }
}

val siluet = Siluet {
    translationTag("strong", StrongTag())
}
```

### Rules

- **Return `SafeHTML` for markup.** A `SafeHTML` result is inserted as it is; any other text is escaped, like the result of a [filter](#returning-html).
- **Escape what you add.** `content` is already escaped, but `value` is not: escape every part of it you put into the result, and check addresses with `safeUrl`.
- **Names are parameter names**: letters, digits and `_`, starting with a letter. Registering the same name twice, by the application or by a [plugin](#plugins), throws an `IllegalArgumentException` that names who registered it first, e.g. `Translation tag 'link' is already registered by the application.`
- **Exceptions become template errors.** If a tag throws, the render fails with a `SiluetViewException` that points at the `t` filter, with the message `Filter 't' failed: Translation tag '<name>' failed: <your message>`.
- **Tags must be thread-safe.** One `Siluet` instance renders many pages in parallel and shares its tags.

---

## Plugins

A plugin bundles filters, directives, [translation tags](#translation-tags), [value adapters](#value-adapters), [global objects](#global-objects) and [pages](/guide/pages) into a reusable module with its own configuration:

```kotlin
class ImagesConfig {
    var baseUrl: String = "/images"
}

object ImagesPlugin : SiluetPlugin<ImagesConfig> {
    override fun install(builder: SiluetConfig, configure: ImagesConfig.() -> Unit) {
        val config = ImagesConfig().apply(configure)

        builder.filter<String>("image") {
            apply { value, _ -> "${config.baseUrl}/$value" }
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

The official plugins, [Money](/plugins/money), [Markdown](/plugins/markdown) and [Ktor](/plugins/ktor), are published as separate artifacts with the same version as `siluet-core`; `siluet-bom` keeps them aligned.

A plugin can also let templates read the types it brings: `builder.security { allow(SomeLibraryType::class) }` in `install()`. Types the plugin defines itself are simply annotated with `@SiluetModel`. Plugins cannot replace the security policy of the engine. See [Security](/reference/security#types-you-cannot-annotate-allow).

A plugin can be installed only once, and the names, adapter pairs and page models it registers must not clash with built-in names, with the application's own filters, directives, translation tags, adapters, global objects and pages or with other plugins. A clash fails when the configuration is built, with a message that names both sides, e.g. `Filter 'money' is already registered by MoneyPlugin.`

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
    filter<String>("image") {
        apply { value, context ->
            val baseUrl = context.attributes[ImageAttributes.CdnBaseUrl] ?: "/images"
            "$baseUrl/$value"
        }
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

        builder.filter<String>("image") {
            apply { value, context ->
                val baseUrl = context.attributes[ImageAttributes.CdnBaseUrl] ?: config.baseUrl
                "$baseUrl/$value"
            }
        }
    }
}
```

---

## Global Objects {#global-objects}

Components see only the arguments they get, so data that every template needs (the shop, the signed-in user, theme settings) would otherwise have to be passed through every `@component(...)` call or copied into every model. Register it as a global object instead: templates read it as `$name`, like the built-in [`$localization`](/reference/syntax#global-objects), in layouts, sections and components, without it being passed.

```kotlin
// Engine: shared by all themes
val siluet = Siluet {
    global("app", AppInfo(version = "1.4.0"))
}

// Theme: e.g. per tenant
val theme = siluet.theme {
    assetLoader = DatabaseAssetLoader(repository, shopId)
    global("shop", ShopView(shop))
}

// Render: per request
val html = theme.render("home", model) {
    global("user", currentUser?.let(::UserView))
}
```

```html
<header>{{ $shop.name }}</header>
@if($user) {
    <a href="/account">{{ $user.firstName }}</a>
}
<footer>v{{ $app.version }}</footer>
```

| Level | Where | Checked | Lasts |
| :--- | :--- | :--- | :--- |
| Engine | `Siluet { global(...) }`, also from a plugin | When the engine is built | As long as the engine |
| Theme | `siluet.theme { global(...) }` | When the theme is created | As long as the theme |
| Render | `theme.render(...) { global(...) }` | When the render starts | One render |

- **Lookup order:** render, then theme, then engine. A global object of the same name on a higher level replaces the lower one; a render-level value lasts one render only.
- **Names:** a letter followed by letters, digits or `_`, without the `$`. Built-in names such as `localization` are reserved: `Global object 'localization' is built in and cannot be replaced.` The same name twice on one level fails; on the engine the message names who registered it first, e.g. `Global object 'currency' is already registered by MoneyPlugin.`
- **`null`** is a valid value: <span v-pre>`{{ $user }}`</span> prints nothing and `@if($user)` is false, also in [strict mode](/guide/getting-started#strict-mode). An unregistered name stays an undefined global object.
- **Readable values:** a value is read with the same [security policy](/reference/security) as the model, and printed under the same rules. A value given directly must be a plain value (text, numbers, dates, …), a collection, a map, an array, or an instance of a class annotated with `@SiluetModel` or allowed with `allow(...)`; otherwise registering fails with `Global object 'shop' of type com.example.Shop is not readable in templates. …`, also when no template reads it.
- **Shared values:** engine and theme values are read by concurrent renders, so they must be safe to read from several threads. Immutable view objects are recommended.

### Lazy Values

A value can be computed from the render context instead, at most once per render and only when a template reads it:

```kotlin
val siluet = Siluet {
    global("money") { context -> MoneyFormatView(context.locale) }
}
```

Lazy values can be registered on every level. A lazy value is not checked when it is registered; reading its properties follows the security policy like any other value. If the function throws, the render fails where the template reads the value, e.g. `Global object '$rates' failed: rates service down at /theme/layouts/main.html:4:12`.

### Plugins

A plugin registers global objects in its `install` like filters and directives, on the engine level:

```kotlin
object ShopPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.global("currency", "PLN")
    }
}
```

A theme or a render can still replace it with its own value of the same name.

### Global Objects or Render Attributes

[Render attributes](#render-attributes) and global objects are set on similar levels, but for different readers:

| | Global objects | Render attributes |
| :--- | :--- | :--- |
| Read by | Templates, as `$name` | Your Kotlin code: filters, directives, plugins |
| Keys | Names | Typed `RenderAttributeKey<T>` objects |
| Security policy | Applies | Does not apply: templates can't read them |

Use global objects for data the page shows, and render attributes for settings your code needs but templates must not see, such as API keys or internal addresses.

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

A filter doesn't need to do anything: the engine asks the adapters for the types it [accepts](#accepted-values), so a filter declared for `Money` formats a `Price` as soon as the adapter above is registered:

```kotlin
filter<Money>("price") {
    apply { value, context -> formatMoney(value, context.locale) }
}
```

A directive, or a filter that needs another type than its value (e.g. for the elements of a list), asks for the type it understands with `context.adapters.adapt<T>(value)`. It gets the value as is when it already has that type, the converted value when an adapter handles it, or `null`:

```kotlin
filter<List<*>>("total") {
    apply { value, context ->
        val prices = value.map { context.adapters.adapt<Money>(it) ?: throw IllegalArgumentException("expected a list of prices") }
        formatMoney(sum(prices), context.locale)
    }
}
```

The built-in filters work the same way. The [`date` filter](/reference/filters#accepted-values) accepts `java.time` types, so the first adapter above is all it takes to format kotlinx-datetime values with every date style, and an adapter to `String` makes `uppercase` or `truncate` work for an application type.

- **Shared by the engine:** adapters are registered once and used by every theme. Plugins register them in `install()`, next to their filters, with `builder.adapter<S, T> { … }`.
- **One adapter per pair:** each pair of source and target type can be registered only once; a second registration fails when the configuration is built, e.g. `Adapter from MonetaryAmount to Money is already registered by MoneyPlugin.` Pairs with the same target and different sources, such as `Number` and `BigDecimal`, are fine.
- **Lookup order:** adapters for the requested type are tried in registration order. An adapter registered for a supertype or an interface also receives its subclasses and implementations. Returning `null` from an adapter means "not mine", and the next one is tried.
- **One step only:** adapters are not chained; an adapter from `A` to `B` and one from `B` to `C` don't convert an `A` into a `C`.
- **Classes, not type arguments:** generic type arguments are erased at runtime, so an adapter for `List<Foo>` also receives a `List<Bar>`.
- **Only when asked for:** printing, property access, `@if`, comparisons and `@for` always see the original value. Templates never notice adapters; only filters (for the types they accept) and directives or filters that call `adapt` do.
- **Errors:** an exception thrown by an adapter fails the render as an error of the filter or directive that asked, e.g. `Filter 'money' failed: <message>`.
- **Thread-safe:** adapters are called from concurrent renders, so keep them stateless.

For Java, or when the types are only known at runtime, use `adapter(Source::class, Target::class, ValueAdapter { … })` and `context.adapters.adapt(value, Target::class)`.

---

## Custom Asset Loaders

Siluet reads every theme file through a `SiluetAssetLoader`. Two loaders are built in:

- `ResourceSiluetAssetLoader("theme")` reads a theme packaged with the application, from the classpath.
- `FileSystemSiluetAssetLoader(Path.of("/srv/themes/aurora"))` reads a theme from a directory on disk; see [Themes on Disk](#themes-on-disk).

Themes can live anywhere else too: in a database, in S3 or behind an API. This is what makes a theme editor possible, where merchants change sections and properties without redeploying the application.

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

Every `name` passed to a loader is a [valid asset name](/reference/template-configuration#asset-names): letters, digits, `_` and `-`, with `/` between folders, never `..`, a leading `/` or a `\`. Siluet checks it before calling the loader, also for names that come from data, so the loader can use the name in a path or a query as it is.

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

### Themes on Disk {#themes-on-disk}

`FileSystemSiluetAssetLoader` reads a theme from a directory with the same layout as on the classpath, e.g. themes kept on a volume and replaced without a new deployment, or the theme sources while you work on them:

```kotlin
val theme = siluet.theme {
    assetLoader = FileSystemSiluetAssetLoader(Path.of("/srv/themes/aurora"))
}
```

- **Checked at once.** A directory that does not exist, or is a file, fails when the loader is created, with its absolute path: `Theme directory '/srv/themes/aurora' does not exist.`
- **Read on every call.** Files are read as UTF-8 each time the theme asks for them; the theme caches what it loads, so call `theme.clearCache()` or `theme.invalidate(...)` after files change.
- **Only the theme directory.** A symbolic link whose target is outside the directory, or a name that leaves it, fails with a `SiluetSecurityException`: `Theme file 'aurora/layouts/main.html' is outside the theme directory.` Links that stay inside the theme are followed. A theme uploaded by a tenant can therefore never read other files on the server, also not another tenant's theme.
- **Source names without the location.** Errors name the file within the theme with the name of the theme directory in front, e.g. `aurora/layouts/main.html:3:14`, so error pages and logs don't reveal where themes are stored. Pass `absoluteSourceNames = true` to show the real path instead, e.g. in development, so your IDE can open the file:

```kotlin
FileSystemSiluetAssetLoader(Path.of("src/main/resources/theme"), absoluteSourceNames = true)
```

Like `ResourceSiluetAssetLoader`, it lists `locales/` for `availableLocales()`, or takes the locales as `locales = setOf(...)`.
