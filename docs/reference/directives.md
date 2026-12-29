# Template Directives

Directives in Siluet are special tags prefixed with the `@` symbol. They control the logic, flow, and composition of your templates, allowing you to build dynamic and complex views cleanly.

Directives work in HTML content, inside tags and in comments. Inside attribute values, `<style>` and `<script>` an `@` is plain text, so CSS at-rules like `@media` and addresses like `mailto:hello@shop.com` need no escaping. In content, write `\@` to print a literal `@`. See [Where Template Syntax Is Active](/reference/syntax#where-template-syntax-is-active).

## Control Flow

### `@if` and `@else`

Conditionally render blocks of HTML based on a boolean expression or variable. Conditions can use comparisons and logical operators, and any value can be used as a condition: `null`, `false`, `0`, empty strings and empty collections, maps and arrays are false (see [Truthiness](/reference/syntax#truthiness)).

```html
<div class="stock-status">
    @if(product.inStock) {
        <span class="badge success">In Stock</span>
    } @else {
        <span class="badge danger">Out of Stock</span>
    }
</div>
```

`@if` also works inside a tag, which makes an attribute conditional:

```html
<option value="{{ option.id }}" @if(option.selected) { selected }>{{ option.name }}</option>
```

Blocks can contain inline `<style>` and `<script>` and attributes with braces, such as JSON in `data-*` or JavaScript in `onclick`. Their braces never close the block.

### `@for`

Iterates over collections or iterables. This is commonly used for rendering lists of items, such as a product grid or shopping cart rows.

```html
<ul class="cart-items">
    @for(item in cartItems) {
        <li>{{ item.name }} - ${{ item.price }}</li>
    }
</ul>
```

**Supported sources:** collections and any `Iterable`, arrays of objects such as `Array<String>`, maps and Kotlin `Sequence`. A `null` value renders nothing. Any other value, including a primitive array such as `IntArray`, fails the render; convert a primitive array with `toList()`.

A map is iterated over its entries, each with a `key` and a `value`:

```html
@for(entry in product.attributes) {
    <dt>{{ entry.key }}</dt>
    <dd>{{ entry.value }}</dd>
}
```

When the values are objects, their properties follow the usual [security rules](/reference/security#collections-arrays-and-maps): `entry.value.name` needs `@SiluetModel` on the class of the value.

Lazy sources such as a `Sequence`, a stream or a database cursor are traversed exactly once, so single-use sequences are safe to pass to the model.

**Iteration limit:** each loop may run at most `maxLoopIterations` times (default: `1000`, configurable in `Siluet { }`). The limit is checked while iterating, so even an infinite sequence is stopped. When it is exceeded, the whole render is aborted with a `SiluetLimitExceededException` and no partial HTML is returned. Nested loops are limited as a whole by `maxRenderedNodes`, see [Render Limits](/guide/getting-started#render-limits).

```kotlin
val siluet = Siluet {
    maxLoopIterations = 5_000
}
```

## Composition & Structure

### `@component`

Injects a reusable, self-contained HTML component. You can pass local arguments directly to the component, which keeps your UI atomic and modular.

```html
<div class="product-grid">
    @for(product in featuredProducts) {
        <!-- Injects components/productCard.html -->
        @component("productCard", item = product, showBadge = true)
    }
</div>
```

**Scope:** a component sees only the arguments passed to it. The root model, loop variables, pagination, the `section` variable and the arguments of an outer component are not visible inside it, so everything a component uses is listed in the call. Pass whatever it needs explicitly:

```html
<!-- sections/hero.html -->
@component("heroTitle", section = section, siteName = siteName)
```

Argument values are evaluated where the component is used, so they can read the caller's variables (`item = product`, `title = product.name`). Variables defined inside the component, such as its loop variables, do not leak back to the caller. With [`strictMode`](/guide/getting-started#strict-mode) enabled, using a name that was not passed to the component fails the render, so pass optional arguments explicitly (`showBadge = false`).

A component can render other components, including itself. This makes recursive structures such as a category tree possible:

```html
<!-- components/category.html -->
<li>
    {{ node.name }}
    @if(node.children) {
        <ul>
            @for(child in node.children) {
                @component("category", node = child)
            }
        </ul>
    }
</li>
```

**Where it can be used:** `@component` works only between tags. Inside a tag, a comment or an element such as `<title>` it fails when the view loads, because the component's view starts as text between tags. To pass attributes to a tag, print them inside the component's own tag instead, see [Printing Values in Tags and Attributes](/reference/syntax#printing-values-in-tags-and-attributes).

**Render depth limit:** views can be nested at most `maxRenderDepth` levels deep (default: `32`, configurable in `Siluet { }` up to `128`). Every `@component` and every section mounted with `@sections` adds one level; views rendered side by side do not add up. This stops infinite recursion, such as a component that includes itself unconditionally or two components that include each other. When the limit is exceeded, the render is aborted with a `SiluetLimitExceededException` that shows the repeating chain of views and where it started, for example:

```text
Maximum render depth (32) exceeded while rendering '/theme/components/ping.html': /theme/components/ping.html → /theme/components/pong.html → /theme/components/ping.html (entered from /theme/layouts/main.html:1:2) at /theme/components/pong.html:1:5
```

### `@sections`

Defines mount points (slots) within your base layouts or wrapper components. Siluet replaces these directives with the sections configured in your template's JSON mapping.

* **`@sections()`**: Mounts the default/root sections defined for the current template.
* **`@sections("groupName")`**: Mounts a specific group of sections (e.g., from `sections/groups/groupName.json`).

Names of components and section groups, also ones that come from data, must be [valid asset names](/reference/template-configuration#asset-names); any other name fails the render with a `SiluetViewException`, before a file is loaded.

```html
<!-- Inside layouts/shop.html -->
<main>
    @sections()
</main>

<aside class="sidebar">
    @sections("sidebar")
</aside>
```

Like `@component`, `@sections` works only between tags. Every mounted section counts toward the render depth limit (see [`@component`](#component)). Avoid mounting `@sections` inside a section that is itself part of the mounted sections, as it renders the section within itself.

## Data Handling & Pagination

### `@paginate`

Splits a list into pages. The block gets the items of one page, together with everything needed to link to the others.

**Syntax:** `@paginate(list as alias by pageSize, pageParamName = "parameter")`

```html
<div class="reviews-section">
    <!-- 10 reviews per page, the page number is in the address: ?reviews=2 -->
    @paginate(allReviews as page by 10, pageParamName = "reviews") {
        <p>Page {{ page.currentPage }} of {{ page.totalPages }} ({{ page.totalItems }} reviews)</p>

        @for(review in page.items) {
            @component("reviewCard", data = review)
        }

        <nav>
            @if(page.previousUrl) {
                <a href="{{ page.previousUrl }}">Previous</a>
            }
            @if(page.nextUrl) {
                <a href="{{ page.nextUrl }}">Next</a>
            }
        </nav>
    }
</div>
```

`pageParamName` is the name of the query parameter that holds the page number. Siluet reads the page from it and writes the addresses of the other pages, which keep all other parameters: on `?sort=price&reviews=2`, `nextUrl` is `?sort=price&reviews=3`. A parameter that is missing or is not a number shows the first page.

With the [Ktor plugin](/plugins/ktor#pagination) this works without any setup. In other applications, [pass the query parameters](#page-numbers-from-the-request) to the render.

#### Page Properties

Inside the block, the alias (`page` above) has these properties:

| Property | Value |
| :--- | :--- |
| `items` | The items of this page |
| `currentPage` | The number of this page, starting with 1 |
| `pageSize` | The number of items per page |
| `totalItems` | The number of all items |
| `totalPages` | The number of pages, at least 1 |
| `hasPrevious`, `hasNext` | Whether there is a page before and after this one |
| `previousPage`, `nextPage` | Their numbers, `null` when there is no such page |
| `previousUrl`, `nextUrl` | Their addresses, `null` when there is no such page |
| `links` | [Links to pages](#links-to-pages) for a list of page numbers |

A page number below 1 shows the first page. A page number after the last page has no `items`, and `currentPage` is the last page.

#### Links to Pages

`links` holds the first page, the last page and two pages on both sides of the current one, with gaps between them: `1 … 8 9 10 11 12 … 20`. A short list has no gaps.

| Property | Value |
| :--- | :--- |
| `number` | The page number, `null` for a gap |
| `url` | The address of the page, `null` for a gap |
| `current` | Whether this is the current page |
| `gap` | Whether pages are left out here |

Put them in a component to use the same navigation for every list:

```html
<!-- components/pagination.html -->
@if(page.totalPages > 1) {
    <nav aria-label="Pages">
        @for(link in page.links) {
            @if(link.gap) {
                <span>…</span>
            } @else {
                <a href="{{ link.url }}" @if(link.current) { aria-current="page" }>{{ link.number }}</a>
            }
        }
    </nav>
}
```

```html
@paginate(products as page by 12, pageParamName = "products") {
    ...
    @component("pagination", page = page)
}
```

#### Several Lists on One Page

Give each list its own parameter. The links of one list keep the page of the other:

```html
@paginate(products as page by 12, pageParamName = "products") { ... }

@paginate(reviews as page by 10, pageParamName = "reviews") { ... }
```

`pageParamName` can also come from data. A section that is used several times on a page takes it from its properties, so that each copy has its own page number:

```html
@paginate(products as page by 12, pageParamName = section.properties.pageParamName) { ... }
```

It must be a non-empty text, otherwise the render fails.

#### Page Numbers from the Request

Siluet does not know the request, so the application passes it to the render as `pagination`. `QueryPaginationRequest` takes the query parameters, decoded, with all values of each of them:

```kotlin
val html = theme.render("product", model) {
    pagination = QueryPaginationRequest(mapOf("reviews" to listOf("2"), "sort" to listOf("price")))
}
```

Its addresses contain only the query, e.g. `?sort=price&reviews=3`, so they lead to the page the visitor is on. If the layout has a `<base>` element, the browser resolves them against its address instead.

For addresses of another shape, implement `PaginationRequest`. Views stay the same:

```kotlin
// /bikes/page/2
class PathPaginationRequest(private val path: String, private val page: Int?) : PaginationRequest {
    override fun page(name: String): Int? = page

    override fun url(name: String, page: Int): String = "$path/page/$page"
}
```

`name` is the value of `pageParamName`. A view with `pageParamName` rendered without `pagination` fails with `'pageParamName' needs a PaginationRequest.`

#### Your Own Page Number

To choose the page yourself, pass its number in `page` instead of `pageParamName`:

```html
@paginate(allReviews as page by 10, page = currentPage) {
    @if(page.hasNext) {
        <a href="/reviews/{{ page.nextPage }}">Next</a>
    }
}
```

It must be a number, so convert a value from the address in your application, and use `1` when it is missing. Siluet does not know the addresses then: `previousUrl` and `nextUrl` are `null` and `links` is empty.

A view must have either `page` or `pageParamName`, otherwise it fails when it is loaded.

#### Loading Only One Page

With a list, all items are loaded and the directive picks the ones to show. To read only the current page, e.g. from a database, pass a `PaginationSource` instead. Siluet calls it with the page number, at least 1, and the page size:

```kotlin
class ReviewSource(private val reviews: ReviewRepository) : PaginationSource<ReviewView> {
    override fun fetchPage(page: Int, pageSize: Int): PaginationContext<ReviewView> {
        val items = reviews.find(offset = (page - 1L) * pageSize, limit = pageSize)
        return PaginationContext.of(items, page, pageSize, totalItems = reviews.count())
    }
}

theme.render("reviews", mapOf("allReviews" to ReviewSource(reviews)))
```

The template stays the same. Always pass `totalItems`: without it, the items of the page are taken for all items and there are no links to other pages.

#### Supported Sources

| Value | Result |
| :--- | :--- |
| `List`, `Set` and any other `Collection`, arrays of objects | The items of the requested page |
| `PaginationSource` | The page it returns |
| `null` | A page without items |
| Anything else, e.g. a `Sequence`, a map or a number | The render fails |

A `Sequence` does not know how many items it has, so the number of pages cannot be computed. Convert it with `toList()`, or pass a `PaginationSource` when there are too many items to load:

```text
Value of type 'kotlin.sequences.GeneratorSequence' cannot be used in @paginate. Pass a list, another collection or an array, or a PaginationSource that loads one page. at /theme/sections/reviews.html:3:6
```

## Custom Directives

You can register your own directives in Kotlin, e.g. `@alert("warning", dismissible = true) { ... }`. They are called with the same syntax as the built-in ones and follow the same rules. Each one declares its parameters and whether it takes a block, and every call is checked when the view is loaded. See [Extending Siluet](/reference/extending#custom-directives).
