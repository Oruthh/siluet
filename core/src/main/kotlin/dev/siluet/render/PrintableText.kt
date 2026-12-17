package dev.siluet.render

import dev.siluet.exception.SiluetSecurityException
import java.util.Currency
import java.util.Locale
import java.util.UUID

internal object PrintableText {
    internal val NUMBER_PACKAGES = setOf("java.lang", "java.math")

    fun of(input: Any?): CharSequence{
        if(input == null) {
            return ""
        }
        return when {
            input is SiluetPrintable -> input.toTemplateText()
            input is CharSequence -> input
            input is Enum<*> -> input.name
            input is Boolean ||
            input is Char ||
            input is Locale ||
            input is UUID ||
            input is Currency  -> input.toString()
            input is Number && input.javaClass.packageName in NUMBER_PACKAGES -> input.toString()
            input.isTimeValue() -> input.toString()
            else -> throw SiluetSecurityException(exceptionMessage(input, suggestedFilters = emptyList()))
        }
    }

    fun exceptionMessage(input: Any, suggestedFilters: Collection<String>): String {
        val base = "Value of class '${input.javaClass.name}' cannot be printed in templates. "
        if(suggestedFilters.isEmpty()) {
            return base + "Print one of its properties or implement SiluetPrintable."
        }
        val filters = suggestedFilters.sorted().joinToString(", ") { "'$it'" }
        val which = if(suggestedFilters.size == 1) "the filter" else "one of the filters"
        return base + "Format it with $which $filters, print one of its properties or implement SiluetPrintable."
    }

    private fun Any.isTimeValue(): Boolean {
        val pkg = javaClass.packageName
        return pkg == "java.time" || pkg.startsWith("java.time.") || pkg == "kotlin.time"
    }
}
