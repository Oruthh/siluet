package dev.siluet.exception

/**
 * Thrown when an asset requested directly by the application does not exist, e.g. when
 * `theme.render("homee")` is called and the asset loader has no template named `homee`.
 *
 * Assets referenced from other assets (a component used in a view, a section group used by
 * `@sections`) are reported as [SiluetViewException] at the place where they are referenced.
 *
 * Siluet throws one of its subclasses: [SiluetTemplateNotFoundException] for a missing template and
 * [SiluetLocaleNotFoundException] for a missing locale file.
 *
 * @property assetType Kind of the missing asset, e.g. `template` or `locale`.
 * @property name Name of the missing asset as requested by the application.
 */
open class SiluetAssetNotFoundException(val assetType: String, val name: String)
    : SiluetException("Could not find $assetType '$name'")
