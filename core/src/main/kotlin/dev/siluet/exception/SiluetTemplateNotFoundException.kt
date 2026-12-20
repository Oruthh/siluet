package dev.siluet.exception

/**
 * Thrown when the template a page is rendered from does not exist: `theme.render("contact", model)` or
 * `theme.render(model)` with a theme whose asset loader has no template of that name, e.g.
 * `Could not find template 'contact'`. The [assetType] is `template` and the [name] is the [templateName].
 *
 * Also thrown for a [templateName] that is not a valid asset name, e.g. `../admin`, without asking the asset loader,
 * so a name taken from a URL always ends here and never reads a file outside the theme.
 *
 * It is thrown only for the template that is rendered: a missing layout is a [SiluetBlueprintException] and a missing
 * section or component a [SiluetViewException], because the theme is broken, not the page missing. An application can
 * therefore answer it with a 404 page.
 *
 * @property templateName The name of the template passed to `render` or registered for the model's page.
 */
class SiluetTemplateNotFoundException(
    val templateName: String
) : SiluetAssetNotFoundException("template", templateName)
