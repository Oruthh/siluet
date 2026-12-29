package dev.siluet.exception

/**
 * Thrown when a locale file (e.g. `locales/en.json`) is invalid: its root is not a JSON object,
 * a translation is `null` or an array instead of text or a nested object, two keys collide
 * after flattening (e.g. `"a.b"` and `"a": { "b": ... }`), a key segment starts with `$`,
 * a translation has invalid `{name}` parameter syntax, a translation tag (`{#name}…{/name}`) is unknown, unclosed or
 * wrongly nested, or a plural (`$plural`) or select (`$select`) object is invalid.
 *
 * The message ends with the source name, e.g.
 * `Translation 'nav.home' must be text or a nested object, but was null in /theme/locales/en.json`
 * or `Translation 'nav.hello' has invalid syntax: unclosed '{' at position 7 in /theme/locales/en.json`.
 *
 * @param message Diagnostic message explaining the failure, without the source name.
 * @property sourceName The [dev.siluet.loader.SiluetAsset.sourceName] of the invalid locale file.
 * @property key The flattened translation key the error is about, e.g. `nav.home`,
 * or `null` when the whole file is invalid.
 */
class SiluetLocaleException(
    message: String,
    val sourceName: String,
    val key: String?,
) : SiluetException("$message in $sourceName")