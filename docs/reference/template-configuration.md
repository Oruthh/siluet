# Template Configuration (JSON)

In Siluet, templates are not monolithic HTML files. Instead, they are declarative JSON configuration files that orchestrate how layouts, sections, and blocks are combined to build a page.

## 1. The Template Structure

A template represents a single page type (e.g., `home.json`, `product.json`). It defines which base layout to use and maps specific sections into the layout's mount points.

### Schema

* **`layout`** *(String)*: The name of the base HTML layout file to use (defaults to `"main"`).

* **`sections`** *(Object)*: A dictionary (map) of sections to be injected into the layout. The keys act as unique identifiers for the sections.

* **`sectionsOrder`** *(Array of Strings, optional)*: Keys of sections that should be rendered first, in the listed order. See [Ordering Rules](#ordering-rules).

**Example: `templates/home.json`**

```json
{
  "layout": "shop",
  "sectionsOrder": ["heroSection", "productsGrid"],
  "sections": {
    "heroSection": {
      "name": "heroBanner"
    },
    "productsGrid": {
      "name": "featuredProducts"
    }
  }
}
```

## 2. Sections and Blocks

Sections are the primary building blocks of your UI. A section can define its own **properties** (arguments passed to the HTML template) and can contain smaller, repeatable child elements called **blocks**.

### Section Definition Schema

* **`name`** *(String, required)*: The name of the HTML file in the `sections/` directory to render.

* **`properties`** *(Object, optional)*: Values passed to the section's view: text, numbers, booleans, lists, objects and translations. See section 4, Properties and Data Types.

* **`blocks`** *(Object, optional)*: A dictionary of child blocks nested within this section.

* **`blocksOrder`** *(Array of Strings, optional)*: Keys of blocks that should be rendered first, in the listed order. Follows the same [Ordering Rules](#ordering-rules) as `sectionsOrder`.

### Block Definition Schema

Blocks are very similar to sections but are typically used for repeatable elements inside a section (e.g., slides in a slider, columns in a grid).

* **`name`** *(String, required)*: The identifier/name of the block type.

* **`properties`** *(Object, optional)*: Values passed to the block, with the same types as section properties.

**Example: A section with properties and blocks**

```json
{
  "name": "featuresGrid",
  "properties": {
    "title": "Why Choose Us?",
    "showBackground": true
  },
  "blocksOrder": ["feature2", "feature1"],
  "blocks": {
    "feature1": {
      "name": "featureItem",
      "properties": {
        "icon": "shield",
        "description": "100% Secure"
      }
    },
    "feature2": {
      "name": "featureItem",
      "properties": {
        "icon": "zap",
        "description": "Lightning Fast"
      }
    }
  }
}
```

### Ordering Rules

`sectionsOrder` and `blocksOrder` let you reorder sections and blocks without cutting and pasting large JSON objects. Both follow the same rules, in templates and in section groups:

* Keys listed in the order are rendered **first**, in the listed order.
* Keys that are **not listed** are rendered **after them**, in the order they are declared in `sections` / `blocks`. Adding a new section without updating `sectionsOrder` therefore renders it at the end; nothing is skipped.
* An empty or omitted order renders everything in declaration order.
* A key that is **not defined** in `sections` / `blocks` is an error. This catches typos such as `"shiping"`.
* A key listed **more than once** is an error.

For example, with sections `hero`, `promo`, `footer` and `newsletter` declared in this order, `"sectionsOrder": ["footer"]` renders `footer`, `hero`, `promo`, `newsletter`.

Invalid orders fail the render with a `SiluetBlueprintException` that names the key, the section it belongs to and the file it comes from:

```text
'shiping' listed in blocksOrder of section 'features' is not defined. Defined: 'shipping', 'support'. in /theme/templates/home.json
```

See [Error Handling](/reference/errors) for the full list of exceptions.

## 3. Section Groups

Sometimes you need to reuse the same set of sections across multiple templates (for example, a complex footer or sidebar). Instead of duplicating the section definitions in every template, you can define a **Sections Group**.

A Section Group uses the same structure as a Template but omits the `layout` property. These are typically saved in `sections/groups/`. Its `sectionsOrder` follows the same [Ordering Rules](#ordering-rules); errors point to the group's file, not to the template that uses it.

To render a group in your HTML layout, you use the `@sections()` directive and pass the group's name as an argument.

**Example: `sections/groups/footer.json`**

```json
{
  "sectionsOrder": ["newsletter", "copyright"],
  "sections": {
    "newsletter": { "name": "newsletterForm" },
    "copyright": { "name": "legalText" }
  }
}
```

To mount this specific group inside your HTML layout (e.g., `layouts/shop.html`), you would write:

```html
<footer class="site-footer">
    @sections("footer")
</footer>
```

## 4. Properties and Data Types

Section and block `properties` can hold any JSON value. Inside your HTML views they are read like any other variable, e.g. <span v-pre>`{{ section.properties.title }}`</span> or <span v-pre>`{{ block.properties.label }}`</span>.

| JSON | In the view |
| :--- | :--- |
| `"Hello World"` | text; a JSON string is always text, so `"007"`, `"0"` or `"false"` stay as written |
| `42`, `9000000000` | a whole number (`Int` or `Long`) |
| `99.99` | a decimal number (`Double`) |
| `true`, `false` | a boolean |
| `null` | nothing: prints nothing and is false in `@if` |
| `[ … ]` | a list, iterated with `@for` |
| `{ … }` | an object, whose fields are read with `.` |
| `{ "$t": "key" }` | a [translation](#translated-values) |

Arrays and objects can be nested at any depth. Empty arrays and objects are false in `@if`.

```json
{
  "name": "footerLinks",
  "properties": {
    "title": { "$t": "footer.title" },
    "columns": 3,
    "links": [
      { "url": "/shipping", "label": { "$t": "footer.shipping" } },
      { "url": "/returns", "label": { "$t": "footer.returns" } }
    ],
    "logo": { "src": "/img/logo.svg", "alt": { "$t": "footer.logoAlt" }, "width": 120 }
  }
}
```

```html
<!-- sections/footerLinks.html -->
<h2>{{ section.properties.title }}</h2>
<img src="{{ section.properties.logo.src }}" alt="{{ section.properties.logo.alt }}" width="{{ section.properties.logo.width }}">

@if(section.properties.links) {
    <ul>
        @for(link in section.properties.links) {
            <li><a href="{{ link.url }}">{{ link.label }}</a></li>
        }
    </ul>
}
```

Lists and objects can be passed to components (`@component("menu", links = section.properties.links)`) and filters like any other value. Object fields are read with `.`, so a key must be a valid name (letters, digits and `_`, starting with a letter) to be readable in a view; keys such as `data-id` are allowed in JSON but cannot be read.

### Translated Values

A translated value is an object with a single `$t` key holding the translation key:

```json
"heading": { "$t": "home.hero.title" }
```

In the view, `heading` contains the text for the render locale, looked up along the [fallback chain](/reference/i18n#fallback-chain) like any translation. Translated values can be used anywhere a value can: as a property, as a field of an object or as an element of a list. When a view reads a property, every translation inside it is resolved, so loops, components and filters always receive plain text.

Rules:

- A translation object contains only `$t`, with a non-empty string. Any other key in it fails, e.g. `Translation object in property 'heading' can only contain '$t', but also has 'label'`.
- A translation key with a segment starting with `$` fails when the blueprint is loaded, e.g. `Translation key 'home.$title' in property 'heading' is invalid: segments starting with '$' are reserved`.
- Translated values take no [parameters](/reference/i18n#parameters). A translation with placeholders prints them as they are (`Hello {name}`), and fails in strict mode with `Missing parameter 'name' for translation 'home.greeting' in locale 'en' in property 'heading' of ...`. A [plural translation](/reference/i18n#plurals) prints its `$other` form, and fails in strict mode in the same way.
- Keys starting with `$` are reserved for built-in keys, at every level including property names: `Key '$label' in property 'links[0]' must not start with '$', which is reserved for built-in keys such as '$t'`. Every other key, including `t`, is plain data.
- Errors name the property path inside the value, e.g. `links[1].label`, and the JSON file. See [Error Handling](/reference/errors).

In [strict mode](/reference/i18n#missing-keys-in-strict-mode), a key that no locale file defines fails the render when the property is read, with an error that names the property path and this JSON file.

## 5. Complete Template Example

Putting it all together, here is what a full, production-ready template configuration might look like:

```json
{
  "layout": "storefront",
  "sectionsOrder": ["hero", "promo", "testimonials"],
  "sections": {
    "hero": {
      "name": "slider",
      "properties": {
        "fullWidth": true
      },
      "blocksOrder": ["slide1", "slide2"],
      "blocks": {
        "slide1": {
          "name": "imageSlide",
          "properties": { "imageUrl": "/assets/promo1.jpg", "text": { "$t": "promo.summerSale" } }
        },
        "slide2": {
          "name": "imageSlide",
          "properties": { "imageUrl": "/assets/promo2.jpg", "text": { "$t": "promo.newArrivals" } }
        }
      }
    },
    "promo": {
      "name": "newsletter",
      "properties": {
        "buttonColor": "#FF5733"
      }
    },
    "testimonials": {
      "name": "reviewsGrid"
    }
  }
}
```