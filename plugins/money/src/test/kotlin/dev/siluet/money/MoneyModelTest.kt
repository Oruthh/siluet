package dev.siluet.money

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.money.support.renderMoney
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.Currency
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [Money] is a template model: templates can read its properties under the default security policy, with or
 * without [MoneyPlugin] installed. Application types adapted to [Money] reach the filters but stay unreadable.
 */
class MoneyModelTest {

    private val price = Money(BigDecimal("12.50"), Currency.getInstance("PLN"))

    @Test
    fun `properties of Money are readable`() {
        assertEquals("12.50 PLN", renderMoney("{{ value.amount }} {{ value.currency.currencyCode }}", price))
    }

    @Test
    fun `properties of Money are readable without the plugin`() {
        assertEquals("12.50", renderMoney("{{ value.amount }}", price) { })
    }

    @Test
    fun `Money itself is not printed and the money filter is suggested`() {
        val exception = assertFailsWith<SiluetSecurityException> { renderMoney("{{ value }}", price) }

        assertTrue(exception.message.orEmpty().contains("'money'"), "Message should suggest the money filter: ${exception.message}")
    }

    @Test
    fun `money filter is not suggested without the plugin`() {
        val exception = assertFailsWith<SiluetSecurityException> { renderMoney("{{ value }}", price) { } }

        assertFalse(exception.message.orEmpty().contains("money'"), "Unexpected message: ${exception.message}")
    }

    @Test
    fun `money filter is suggested for an application type adapted to Money`() {
        val exception = assertFailsWith<SiluetSecurityException> {
            renderMoney("{{ value }}", ApplicationPrice(1250, "PLN")) {
                install(MoneyPlugin)
                adapter<ApplicationPrice, Money> { Money(BigDecimal.valueOf(it.cents, 2), Currency.getInstance(it.currencyCode)) }
            }
        }

        assertTrue(exception.message.orEmpty().contains("'money'"), "Message should suggest the money filter: ${exception.message}")
    }

    @Test
    fun `application type adapted to Money is formatted but its properties stay forbidden`() {
        val configure: dev.siluet.SiluetConfig.() -> Unit = {
            install(MoneyPlugin)
            adapter<ApplicationPrice, Money> { Money(BigDecimal.valueOf(it.cents, 2), Currency.getInstance(it.currencyCode)) }
        }
        val applicationPrice = ApplicationPrice(1250, "PLN")

        assertEquals("12,50 zł", renderMoney("{{ value | money }}", applicationPrice, configure = configure))
        assertFailsWith<SiluetSecurityException> {
            renderMoney("{{ value.cents }}", applicationPrice, configure = configure)
        }
    }
}
