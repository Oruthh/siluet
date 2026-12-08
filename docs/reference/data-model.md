# Data Model

The model you pass to `theme.render(...)` is what layouts and sections see. Components see only the arguments passed to them (see [`@component`](/reference/directives#component)). This page explains how expressions such as <span v-pre>`{{ product.finalPrice }}`</span> are resolved against it. Which objects templates may read at all is described in [Security](/reference/security).

---

## Recommended: Pass a Dedicated View Model

Build a small class (DTO / view model) for each page and put in it **only** what the templates need:

```kotlin
@SiluetModel
data class ProductView(
    val name: String,
    val price: BigDecimal,
    val discount: BigDecimal,
) {
    val isOnSale: Boolean get() = discount > BigDecimal.ZERO
    val finalPrice: BigDecimal get() = price - discount
}

val model = mapOf("product" to ProductView(entity.name, entity.price, entity.discount))
theme.render("product", model)
```

Templates can read the public getters of classes annotated with `@SiluetModel` (see [Security](/reference/security)). Passing a view model instead of your domain objects means:

- templates see only fields you chose to expose, not password hashes, internal flags or API keys added to an entity later,
- framework objects never reach the template. JPA/Hibernate entities, for example, are often runtime proxies whose public getters expose ORM internals,
- getters never trigger hidden work such as lazy loading or database queries during rendering.

This matters most when templates are edited by people other than the application developers (e.g. merchants in a theme editor).

---

## How Properties Are Resolved

An expression like `product.finalPrice` reads the property `finalPrice` of the object `product`. Siluet looks for a **public, non-static method without parameters that returns a value**, named according to the conventions below:

| Declared as | Template name |
| :--- | :--- |
| Kotlin `val price: Int` / `val finalPrice get() = ...` | `price` / `finalPrice` |
| Kotlin `val isOnSale: Boolean` | `isOnSale` (Kotlin keeps the `is` prefix) |
| Java `getPrice()` | `price` |
| Java `boolean isActive()` / `Boolean isActive()` | `active` |
| Java `getURL()` | `URL` (two leading capitals are kept) |
| Java record component `title()` | `title` |
| Method `name()` backed by a field `name` (enums, fluent accessors) | `name` |

This covers:

- stored and **computed** Kotlin properties (`val total get() = ...`),
- `by lazy` properties,
- properties declared in **interfaces**, including default getters,
- Java beans and records,
- enum `name` and `ordinal`.

`Map` models are read by key: <span v-pre>`{{ settings.theme }}`</span> returns `settings["theme"]`.

Each property is reachable under **exactly one name**. `product.getFinalPrice`, `product.onSale` (for Kotlin `isOnSale`) or `bean.isActive` (for Java `isActive()`) are not aliases. They resolve to nothing.

::: info
A Kotlin function named like a getter, e.g. `fun getTotal(): Int`, cannot be told apart from a property at runtime and is exposed as `total`.
:::

### What Is Never Called

Only getters are invoked. Templates cannot call:

- methods that do not follow the getter naming, e.g. `cancel()`, `delete()`, `clear()`, `toString()`, `component1()`. <span v-pre>`{{ order.cancel }}`</span> renders nothing and `cancel()` is **not** invoked,
- methods with parameters,
- static methods,
- non-public methods. Siluet never uses `setAccessible`.

### Missing Values and Failures

- An unknown property, or a property whose value is `null`, renders as an empty string and is falsy in `@if`.
- If a getter throws, rendering fails with a `SiluetViewException` pointing at the property in the template:

```text
Failed to read property 'finalPrice' of 'com.example.ProductView': ArithmeticException: / by zero at /theme/sections/product.html:12:19
```

- A public getter of a non-public class is read through a public interface or superclass that declares it. If there is none, rendering fails with the same kind of error instead of silently rendering nothing.

---

## Security

Templates read only classes annotated with `@SiluetModel`, types allowed with `security { allow(...) }` and a short list of always-readable value types. Hide single properties with `@SiluetIgnore`. A forbidden read fails the render with `SiluetSecurityException`.

See [Security](/reference/security) for the full rules and the always-readable types.
