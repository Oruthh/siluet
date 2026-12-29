# Template Configuration (JSON)

In Siluet, templates are not monolithic HTML files. Instead, they are declarative JSON configuration files that orchestrate how layouts, sections, and blocks are combined to build a page.

## 1. The Template Structure

A template represents a single page type (e.g., `home.json`, `product.json`). It defines which base layout to use and maps specific sections into the layout's mount points. The engine can [register each page type](/guide/pages) with the class of the model it is rendered with.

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

### Asset Names

The names of templates, layouts, sections, components and section groups are paths inside the theme, without the file extension: one or more parts made of letters `A-Z` `a-z`, digits, `_` and `-`, with `/` between folders.

| Valid | Invalid |
| :--- | :--- |
| `home`, `main`, `heroBanner` | `../admin`, `.`, `..` |
| `pages/home-2`, `forms/text-input` | `/home`, `home/`, `a//b` |
| `shop/main_v2`, `Card_1` | `a\b`, `C:home`, `%2e%2e/x`, `hero.v2`, `hero banner`, `łódź`, `""` |

Every other name fails before the asset loader is asked for a file, so a name can never point outside the theme's folder or to another theme, also when it comes from data, e.g. `@component(item.type)`:

* the name passed to `theme.render(...)`: `SiluetTemplateNotFoundException`, like a template that does not exist;
* a `layout` or section `name` in a template or a section group: `SiluetBlueprintException` for that file;
* a name in `@component` or `@sections`: `SiluetViewException` at the directive.

The check does not depend on [strict mode](/guide/getting-started#strict-mode). See [Error Handling](/reference/errors).

## 2. Sections and Blocks

Sections are the primary building blocks of your UI. A section can define its own **properties** (arguments passed to the HTML template) and can contain smaller, repeatable child elements called **blocks**.

### Section Definition Schema

* **`name`** *(String, required)*: The name of the HTML file in the `sections/` directory to render.

* **`properties`** *(Object, optional)*: Values passed to the section's view: text, numbers, booleans, lists and objects. See [Properties and Data Types](#_4-properties-and-data-types).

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

Arrays and objects can be nested at any depth. Empty arrays and objects are false in `@if`.

```json
{
  "name": "footerLinks",
  "properties": {
    "title": "Customer service",
    "columns": 3,
    "links": [
      { "url": "/shipping", "label": "Shipping" },
      { "url": "/returns", "label": "Returns" }
    ],
    "logo": { "src": "/img/logo.svg", "alt": "Store logo", "width": 120 }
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

### Reserved Keys

Keys starting with `$` are reserved for built-in keys, at every level including property names. Such a key fails when the blueprint is loaded, with the property path and the JSON file:

```text
Key '$label' in property 'links[0]' must not start with '$', which is reserved for built-in keys in /theme/templates/home.json
```

Every other key, including `t`, is plain data, and a string such as `"t:home.title"` is plain text. See [Error Handling](/reference/errors) for the full list of exceptions.

### Text in Several Languages

Property values are not translated. Text that depends on the locale belongs in the section view, through the [`t` filter](/reference/filters#t):

```html
<h1>{{ "home.hero.title" | t }}</h1>
```

When a section should let you choose the text, a property can hold the translation key, and the view translates it:

```json
"heading": "home.hero.title"
```

```html
<h1>{{ section.properties.heading | t }}</h1>
```

For text that is written per page but has a translated default, print the property when it is set and the translation otherwise:

```html
@if(section.properties.heading) {
    <h1>{{ section.properties.heading }}</h1>
} @else {
    <h1>{{ "home.hero.title" | t }}</h1>
}
```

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
          "properties": { "imageUrl": "/assets/promo1.jpg", "text": "Summer sale" }
        },
        "slide2": {
          "name": "imageSlide",
          "properties": { "imageUrl": "/assets/promo2.jpg", "text": "New arrivals" }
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