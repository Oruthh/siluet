# Security Policy

## Supported Versions

Siluet is in early development. Security fixes are made only in the latest released version; older `0.0.x` versions do not receive fixes. Update to the newest release to get them.

| Version | Supported |
| :--- | :--- |
| Latest `0.0.x` release | ✅ |
| Older releases | ❌ |

## Reporting a Vulnerability

**Please do not report security vulnerabilities in public GitHub issues, discussions or pull requests.**

Report them privately through GitHub: open [Security → Advisories](https://github.com/Oruthh/siluet/security/advisories) in the repository and click **Report a vulnerability**, or go straight to the [new report form](https://github.com/Oruthh/siluet/security/advisories/new). The report is visible only to the maintainers.

Please include:

- the affected version (`siluet-core` or a plugin, e.g. `siluet-money`),
- what an attacker controls: the model data, the values in a template's JSON, a view, a locale file or the configuration of the engine,
- a minimal template, model and configuration that reproduce the issue,
- what happens: e.g. script execution in the page (XSS), reading data the template should not see, reading files outside the theme, or a render that does not finish or exhausts memory.

## What to Expect

Siluet is maintained in spare time, so responses are best effort. You can expect an acknowledgement of your report, an assessment of whether it is a vulnerability, and a fix in the next release when it is. You will be credited in the release notes unless you prefer otherwise.

## Scope

Siluet treats the **data** passed to templates as untrusted: model values, values edited in a theme editor and translation parameters must never be able to inject markup or code into a page. An ordinary mistake in a view, such as a missing space or quote, should not turn data into script execution either. What Siluet protects and what is left to authors of views is described in [XSS Protection](https://siluet.dev/reference/xss).

Reports about the following are in scope:

- printed values that escape their context (HTML, attribute values, JavaScript, CSS, URLs),
- templates reading objects or properties that the [security policy](https://siluet.dev/reference/security) should block,
- asset names that reach files outside a theme or of another theme,
- renders that bypass the [render limits](https://siluet.dev/guide/getting-started#render-limits).

Out of scope are:

- code of the application that bypasses these protections on purpose, e.g. `rawHTML` or `asSafeHTML()` on untrusted text, `allow(...)` for classes that should not be readable, or a custom filter, directive, translation tag or asset loader that does not follow the rules in the documentation,
- scripts written by the author of a view, who can run any code in the page anyway,
- views that nobody would write by accident, e.g. a scheme spelled with character references (`javascript&colon;`). Such reports are still welcome as ordinary issues.
