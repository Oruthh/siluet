package dev.siluet

import dev.siluet.adapter.ValueAdapter
import dev.siluet.plugin.SiluetPlugin
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

data class RegisteredMoney(val amount: BigDecimal, val currency: String)

class RegisteredAmount(val value: BigDecimal)

private object MoneyAdaptersPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.adapter<RegisteredAmount, RegisteredMoney> { RegisteredMoney(it.value, "PLN") }
    }
}

private object OtherMoneyAdaptersPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.adapter<RegisteredAmount, RegisteredMoney> { RegisteredMoney(it.value, "EUR") }
    }
}

private object InnerAdaptersPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.adapter<RegisteredAmount, RegisteredMoney> { RegisteredMoney(it.value, "USD") }
    }
}

private object OuterAdaptersPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.install(InnerAdaptersPlugin)
    }
}

/**
 * A value adapter is registered for a pair of source and target types. Each pair can be registered only once:
 * a second registration fails while the engine is configured, naming who registered the pair first, the
 * application or the plugin. Pairs that differ in the source or in the target type do not clash.
 */
class SiluetAdapterRegistrationTest {

    private fun build(configure: SiluetConfig.() -> Unit): SiluetTheme = Siluet {
        defaultLocale = Locale.ENGLISH
        configure()
    }.theme {
        assetLoader = InMemorySiluetAssetLoader(
            mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to "{{ value | money }}",
            )
        )
    }

    private fun duplicateError(configure: SiluetConfig.() -> Unit): String? =
        assertFailsWith<IllegalArgumentException> { build(configure) }.message

    private val moneyFilter: SiluetConfig.() -> Unit = {
        filter<Any?>("money") { apply { value, ctx ->
            ctx.adapters.adapt<RegisteredMoney>(value)?.let { "${it.amount} ${it.currency}" } ?: "unsupported"
        } }
    }

    @Test
    fun `application registering the same pair twice fails`() {
        val message = duplicateError {
            adapter<RegisteredAmount, RegisteredMoney> { RegisteredMoney(it.value, "PLN") }
            adapter<RegisteredAmount, RegisteredMoney> { RegisteredMoney(it.value, "EUR") }
        }

        assertEquals("Adapter from RegisteredAmount to RegisteredMoney is already registered by the application.", message)
    }

    @Test
    fun `application registering a pair already registered by a plugin fails`() {
        val message = duplicateError {
            install(MoneyAdaptersPlugin)
            adapter<RegisteredAmount, RegisteredMoney> { RegisteredMoney(it.value, "EUR") }
        }

        assertEquals("Adapter from RegisteredAmount to RegisteredMoney is already registered by MoneyAdaptersPlugin.", message)
    }

    @Test
    fun `plugin registering a pair already registered by the application fails`() {
        val message = duplicateError {
            adapter<RegisteredAmount, RegisteredMoney> { RegisteredMoney(it.value, "EUR") }
            install(MoneyAdaptersPlugin)
        }

        assertEquals("Adapter from RegisteredAmount to RegisteredMoney is already registered by the application.", message)
    }

    @Test
    fun `plugin registering a pair already registered by another plugin fails`() {
        val message = duplicateError {
            install(MoneyAdaptersPlugin)
            install(OtherMoneyAdaptersPlugin)
        }

        assertEquals("Adapter from RegisteredAmount to RegisteredMoney is already registered by MoneyAdaptersPlugin.", message)
    }

    @Test
    fun `adapter registered by a nested plugin belongs to that plugin`() {
        val message = duplicateError {
            install(OuterAdaptersPlugin)
            adapter<RegisteredAmount, RegisteredMoney> { RegisteredMoney(it.value, "EUR") }
        }

        assertEquals("Adapter from RegisteredAmount to RegisteredMoney is already registered by InnerAdaptersPlugin.", message)
    }

    @Test
    fun `KClass registration of a pair registered with type arguments fails`() {
        val message = duplicateError {
            adapter<RegisteredAmount, RegisteredMoney> { RegisteredMoney(it.value, "PLN") }
            adapter(RegisteredAmount::class, RegisteredMoney::class, ValueAdapter { RegisteredMoney(it.value, "EUR") })
        }

        assertEquals("Adapter from RegisteredAmount to RegisteredMoney is already registered by the application.", message)
    }

    @Test
    fun `pairs with the same target and different sources do not clash`() {
        val theme = build {
            moneyFilter()
            adapter<Number, RegisteredMoney> { RegisteredMoney(BigDecimal(it.toString()), "NUMBER") }
            adapter<BigDecimal, RegisteredMoney> { RegisteredMoney(it, "DECIMAL") }
        }

        assertEquals("5 NUMBER", theme.render("home", mapOf("value" to 5)))
        assertEquals("2.50 NUMBER", theme.render("home", mapOf("value" to BigDecimal("2.50"))))
    }

    @Test
    fun `pairs with the same source and different targets do not clash`() {
        val theme = build {
            moneyFilter()
            adapter<RegisteredAmount, RegisteredMoney> { RegisteredMoney(it.value, "PLN") }
            adapter<RegisteredAmount, BigDecimal> { it.value }
        }

        assertEquals("1.99 PLN", theme.render("home", mapOf("value" to RegisteredAmount(BigDecimal("1.99")))))
    }

    @Test
    fun `adapter registered by a plugin is used`() {
        val theme = build {
            moneyFilter()
            install(MoneyAdaptersPlugin)
        }

        assertEquals("10 PLN", theme.render("home", mapOf("value" to RegisteredAmount(BigDecimal.TEN))))
    }
}
