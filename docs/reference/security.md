# Security

Templates read the model through getters, and every getter is code that runs when a template reads it. Whatever object reaches a template, the template can walk the getters of that object, of the objects they return, and so on. Siluet therefore lets templates read only the classes you mark as template models, plus a short list of value types that are always safe.

This page explains which objects a template may read, how to mark your models, how to hide single properties, how to allow types you cannot annotate, and which values a template may print. How printed values are kept from running as code in the page is described in [XSS Protection](/reference/xss).

---

## Why View Models

The most reliable way to control what templates can see is to pass them only what they need: a small view model (DTO) per page instead of domain objects or database entities. See [Data Model](/reference/data-model#recommended-pass-a-dedicated-view-model).

The security policy enforces this: a class that is not marked as a template model cannot be read at all. A forgotten entity, a framework object or a service that slips into the model fails the render instead of leaking its getters.

---

## Template Models: `@SiluetModel`

Annotate every class and interface whose properties templates read:

```kotlin
import dev.siluet.security.annotation.SiluetModel

@SiluetModel
data class ProductView(
    val name: String,
    val price: Money,
    val variants: List<VariantView>,
) {
    val isOnSale: Boolean get() = variants.any { it.discounted }
}

@SiluetModel
data class VariantView(val size: String, val discounted: Boolean)
```

Nested types need the annotation too: `product.variants` is readable because `ProductView` is a model, and `variant.size` is readable because `VariantView` is a model. Computed properties, `by lazy` properties, Java getters and record components are read the same way as described in [How Properties Are Resolved](/reference/data-model#how-properties-are-resolved).

### Interfaces, Subclasses and Proxies

A getter is readable when a **readable type that declares it** exists in the hierarchy of the object. The class of the object itself does not have to be annotated:

```kotlin
@SiluetModel
interface ProductCard {
    val title: String
}

data class Product(override val title: String, val costPrice: BigDecimal) : ProductCard
```

| Template | Result |
| :--- | :--- |
| <span v-pre>`{{ product.title }}`</span> | readable: declared by the annotated `ProductCard` |
| <span v-pre>`{{ product.costPrice }}`</span> | `SiluetSecurityException`: declared only by the unannotated `Product` |

The same rule makes subclasses and proxies safe. An ORM proxy of an annotated entity keeps the getters it inherits or overrides, but the getters it adds, such as `hibernateLazyInitializer`, stay forbidden. An unannotated subclass of a model keeps the inherited getters; annotate the subclass when templates need its own getters.

---

## Hiding a Property: `@SiluetIgnore`

Hide a single property with `@SiluetIgnore`. A hidden property behaves as if it did not exist: it prints nothing, is falsy in `@if`, and is undefined in [strict mode](/guide/getting-started#strict-mode).

`@SiluetIgnore` works independently of which classes templates may read: Siluet leaves the property out before it checks the class, so the property stays hidden on a `@SiluetModel` class and on a type allowed with `allow(...)` alike.

```kotlin
import dev.siluet.security.annotation.SiluetIgnore

@SiluetModel
class AccountView(
    val login: String,
    @SiluetIgnore val email: String,         // constructor property
) {
    @SiluetIgnore
    val token: String = createToken()        // body property

    @get:SiluetIgnore
    val riskScore: Int get() = computeRisk()  // computed property: annotate the getter
}
```

```java
@SiluetModel
public record AccountRecord(String login, @SiluetIgnore String token) {}

@SiluetModel
public class AccountBean {
    public String getLogin() { return login; }

    @SiluetIgnore
    public String getApiKey() { return apiKey; }
}
```

A property hidden in a class or an interface stays hidden in every subclass and implementation that overrides it. Because objects are never [printed](#printing-values) with `toString()`, a hidden property cannot leak through <span v-pre>`{{ account }}`</span> either.

An annotated field hides the getters named after it, in any case: `xApiKey` also hides `getXApiKey` (template name `XApiKey`), and a Java field `url` also hides `getURL()`. A Kotlin getter renamed with `@JvmName` has no such link to its field, so annotate the getter itself with `@get:SiluetIgnore`.

::: tip
A computed property has no field to carry the annotation, so write `@get:SiluetIgnore`. Kotlin reports `@SiluetIgnore` on such a property as an error instead of ignoring it silently.
:::

---

## Types You Cannot Annotate: `allow(...)`

Classes of other libraries or generated code cannot carry `@SiluetModel`. Allow them in the engine configuration:

```kotlin
val siluet = Siluet {
    security {
        allow(MonetaryAmount::class, GeoPoint::class)
    }
}
```

An allowed type makes **all** its public getters readable, also in its subclasses, so allow only types whose getters are all safe to show. `security { }` can be called several times; every call adds to the same list.

Plugins allow the types their templates need in the same way:

```kotlin
object GeoPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.security { allow(GeoPoint::class) }
    }
}
```

::: info Values passed to filters
The policy decides which properties a template may read. Values passed to a filter are not read by the template: a filter receives the object itself, also through a [value adapter](/reference/extending#value-adapters). <span v-pre>`{{ price | money }}`</span> works for an application price type with an adapter to `Money`, while <span v-pre>`{{ price.cents }}`</span> still needs `@SiluetModel` or `allow(...)`.
:::

---

## Always Readable

These types can be read without any configuration:

| Type | Readable |
| :--- | :--- |
| `String`, `CharSequence`, `SafeHTML` | their getters, e.g. `blank`, plus `size` and `empty` |
| Numbers of `java.lang` and `java.math` (`Int`, `Long`, `Double`, `BigDecimal`, …) | their getters, e.g. `scale` |
| `Boolean`, `Char` | nothing to read, but never forbidden |
| `java.time` and `kotlin.time` values | their getters, e.g. `date.year`, `date.dayOfWeek` |
| `Locale`, `UUID`, `Currency` | their getters, e.g. `currency.currencyCode` |
| Entries of a map in `@for` | `key` and `value` |
| Any enum | `name` and `ordinal`; its own getters need `@SiluetModel` on the enum |
| Siluet's own objects | `$localization`, `section`, `block`, pagination |
| [Global objects](/reference/extending#global-objects) you register | the same rules as the model: `$shop.name` needs `@SiluetModel` on the class of `$shop` or `allow(...)` |

Atomic numbers such as `AtomicInteger` are not included: their getters, e.g. `andIncrement`, change state.

### Collections, Arrays and Maps

- **Lists, sets, other collections and arrays** can be iterated with `@for` and have `size` and `empty`, computed by Siluet: <span v-pre>`{{ cart.items.size }}`</span>, `@if(cart.items.empty)`. They expose no other properties.
- **Maps** are read by key: <span v-pre>`{{ settings.theme }}`</span> returns `settings["theme"]`. `@for` iterates them over their entries.
- **Elements and values** are checked when their properties are read: a list of unannotated objects can be iterated, but reading `item.name` fails. The same applies to the values of a map: in [`@for`](/reference/directives#for), `entry.key` and `entry.value` are always readable, but `entry.value.name` is checked.

::: warning
All keys and values of a `Map` in the model are readable: by key, with `@for` and with the [`json`](/reference/filters#json) filter. Only objects among the values stay protected. Do not put data that templates must not see into maps passed to the model.
:::

---

## Printing Values

Reading a property and printing a value are separate steps. <span v-pre>`{{ product.name }}`</span> reads `name` and prints the text it returns. Printing an object itself would call its `toString()`, which for a data class lists every field, `@SiluetIgnore` ones included. Siluet therefore prints only values meant to be printed:

| Value | Printed as |
| :--- | :--- |
| Text (`String`, `CharSequence`) | Its text, HTML-escaped |
| `SafeHTML` | As it is |
| Numbers of `java.lang` and `java.math` | Their text, e.g. `42`, `1.50` |
| `Boolean`, `Char` | `true`, `c` |
| Any enum | Its name, not its `toString()` |
| `java.time` and `kotlin.time` values | Their text, e.g. `2026-12-09`, `PT1M30S`, `5s` |
| `Locale`, `UUID`, `Currency` | Their text, e.g. `pl_PL`, `PLN` |
| [`SiluetPrintable`](#your-own-printable-types-siluetprintable) | Its template text |
| `null` | Nothing |

Any other value, such as a template model, a list, a map, an array or `Unit`, fails the render with `SiluetSecurityException`, also without [strict mode](/guide/getting-started#strict-mode). The same rules apply wherever a value becomes text: [translation parameters](/reference/i18n#parameters), [`rawHTML`](/reference/filters#rawhtml), the names in `@component(...)` and `@sections(...)`, and custom [filters and directives](/reference/extending#printing-values) that print a value.

Inside tags and attribute values further rules apply: values must be quoted, and a print directly inside a tag renders attributes. See [Printing Values in Tags and Attributes](/reference/syntax#printing-values-in-tags-and-attributes).

In JavaScript and CSS a value is encoded for that language, and in JavaScript code lists and maps are printed as arrays and objects. See [Printing Values in JavaScript and CSS](/reference/syntax#printing-values-in-javascript-and-css).

In URL attributes such as `href` and `src` the scheme of a printed address is checked, so `javascript:` links never reach the page, and each value is percent-encoded for the part of the URL it stands in. See [Printing Values in URLs](/reference/syntax#printing-values-in-urls).

Objects still work everywhere else: in `@if` and `@for`, with `size` and `empty`, as component arguments and as the input of filters. Print one of their properties, or format them with a filter. When a registered filter accepts the value, directly or through a [value adapter](/reference/extending#value-adapters), the error names it:

```text
Value of class 'dev.siluet.money.Money' cannot be printed in templates. Format it with the filter 'money', print one of its properties or implement SiluetPrintable. at /theme/sections/product.html:7:14
```

### Your Own Printable Types: `SiluetPrintable`

Implement `SiluetPrintable` to let a type of yours be printed directly:

```kotlin
import dev.siluet.render.SiluetPrintable

@SiluetModel
data class OrderNumber(val year: Int, val sequence: Int) : SiluetPrintable {
    override fun toTemplateText(): CharSequence = "$year/$sequence"
}
```

<span v-pre>`{{ order.number }}`</span> prints `2026/42`, and `year` and `sequence` stay readable as properties. The text is HTML-escaped; return `SafeHTML` only for markup you fully trust. `toString()` is never used, so it stays free for logs. Filters still receive the object itself, not its text.

---

## Errors

A forbidden read and a value that cannot be printed fail the render with `SiluetSecurityException`, a [`SiluetException`](/reference/errors) that points at the expression in the view:

```text
Class 'com.example.Customer' is not readable in templates. Annotate it with @SiluetModel or register it with allow(...). at /theme/sections/account.html:4:18
Property 'costPrice' of class 'com.example.Product' is not readable in templates: it is not declared by a class annotated with @SiluetModel or registered with allow(...). at /theme/sections/product.html:9:22
Value of class 'com.example.ProductView' cannot be printed in templates. Print one of its properties or implement SiluetPrintable. at /theme/sections/product.html:3:8
```

A class with no readable type in its hierarchy is forbidden as a whole, so even a typo such as <span v-pre>`{{ customer.nmae }}`</span> reports the class rather than a missing property. Annotate the class first; strict mode then reports the typo.

Rendering without a model (`theme.render("home")`) is not an error: there are simply no variables.
