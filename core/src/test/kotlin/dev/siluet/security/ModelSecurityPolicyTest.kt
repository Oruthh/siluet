package dev.siluet.security

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.html.asSafeHTML
import dev.siluet.reflect.CachedReflectionPropertyAccessor
import dev.siluet.reflect.PropertyLookup
import dev.siluet.security.fixtures.AcronymConfig
import dev.siluet.security.fixtures.Bag
import dev.siluet.security.fixtures.Customer
import dev.siluet.security.fixtures.DeepSecretiveImpl
import dev.siluet.security.fixtures.Entity
import dev.siluet.security.fixtures.EntityProxy
import dev.siluet.security.fixtures.ForeignBase
import dev.siluet.security.fixtures.ForeignChild
import dev.siluet.security.fixtures.ForeignPrice
import dev.siluet.security.fixtures.ForeignPriceSubclass
import dev.siluet.security.fixtures.Greeter
import dev.siluet.security.fixtures.Holder
import dev.siluet.security.fixtures.JavaAccount
import dev.siluet.security.fixtures.JavaAcronymBean
import dev.siluet.security.fixtures.LabeledBag
import dev.siluet.security.fixtures.LazyHolder
import dev.siluet.security.fixtures.Plain
import dev.siluet.security.fixtures.Plan
import dev.siluet.security.fixtures.ProductImpl
import dev.siluet.security.fixtures.SecretiveImpl
import dev.siluet.security.fixtures.SecureJavaBean
import dev.siluet.security.fixtures.Service
import dev.siluet.security.fixtures.SpecialEntity
import dev.siluet.security.fixtures.Tier
import dev.siluet.security.fixtures.Unannotated
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Currency
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.seconds

/**
 * The default security policy: templates read only getters declared by a class or interface annotated with
 * [SiluetModel], by a type registered with `allow(...)`, or by an always-allowed type. Access is decided by the
 * types that declare the getter, not by the runtime class, so subclasses and proxies cannot add readable getters.
 */
class ModelSecurityPolicyTest {

    private val accessor = CachedReflectionPropertyAccessor()

    private fun read(target: Any, property: String, accessor: CachedReflectionPropertyAccessor = this.accessor): Any? =
        when (val lookup = accessor.getProperty(target, property)) {
            is PropertyLookup.Found -> lookup.value
            PropertyLookup.Missing -> fail("Property '$property' should be found on ${target::class.java.name}")
        }

    private fun assertMissing(target: Any, property: String) {
        assertEquals(PropertyLookup.Missing, accessor.getProperty(target, property))
    }

    private fun assertDenied(target: Any, property: String, accessor: CachedReflectionPropertyAccessor = this.accessor): String {
        val exception = assertFailsWith<SiluetSecurityException> { accessor.getProperty(target, property) }
        return exception.message.orEmpty()
    }

    // --- annotated classes and interfaces --------------------------------------------------------

    @Test
    fun `annotated class exposes its getters`() {
        val customer = Customer("John", "john@example.com")

        assertEquals("John", read(customer, "name"))
        assertEquals("Hello John", read(customer, "greeting"))
    }

    @Test
    fun `unknown property of an annotated class is missing`() {
        assertMissing(Customer("John", "john@example.com"), "doesNotExist")
    }

    @Test
    fun `annotated interface exposes its getters on an unannotated implementation`() {
        assertEquals("Mug", read(ProductImpl("Mug", 3), "title"))
    }

    @Test
    fun `getter of an implementation not declared by the annotated interface is forbidden`() {
        val message = assertDenied(ProductImpl("Mug", 3), "costPrice")

        assertTrue(message.contains("'costPrice'"), "Message should name the property: $message")
        assertTrue(message.contains(ProductImpl::class.java.name), "Message should name the class: $message")
        assertTrue(message.contains("@SiluetModel"), "Message should mention @SiluetModel: $message")
        assertTrue(message.contains("allow("), "Message should mention allow(...): $message")
    }

    @Test
    fun `unknown property of an implementation of an annotated interface is missing`() {
        assertMissing(ProductImpl("Mug", 3), "doesNotExist")
    }

    // --- unannotated classes ---------------------------------------------------------------------

    @Test
    fun `unannotated class is forbidden with a message telling how to allow it`() {
        val message = assertDenied(Unannotated("John"), "name")

        assertTrue(message.contains(Unannotated::class.java.name), "Message should name the class: $message")
        assertTrue(message.contains("@SiluetModel"), "Message should mention @SiluetModel: $message")
        assertTrue(message.contains("allow("), "Message should mention allow(...): $message")
    }

    @Test
    fun `unknown property of an unannotated class is forbidden too`() {
        assertDenied(Unannotated("John"), "doesNotExist")
    }

    @Test
    fun `getter of an unannotated class is not invoked`() {
        val target = Unannotated("John")

        assertDenied(target, "counted")

        assertEquals(0, target.reads, "A forbidden getter must not be invoked")
    }

    // --- subclasses and proxies ------------------------------------------------------------------

    @Test
    fun `unannotated subclass keeps the inherited getters`() {
        assertEquals(2, read(SpecialEntity(), "id"))
        assertEquals("entity", read(SpecialEntity(), "label"))
    }

    @Test
    fun `own getter of an unannotated subclass is forbidden`() {
        val message = assertDenied(SpecialEntity(), "secret")

        assertTrue(message.contains("'secret'"), "Message should name the property: $message")
    }

    @Test
    fun `proxy-like subclass keeps the overridden getters`() {
        assertEquals(7, read(EntityProxy(7), "id"))
        assertEquals("proxied", read(EntityProxy(7), "label"))
    }

    @Test
    fun `getter added by a proxy-like subclass is forbidden`() {
        assertDenied(EntityProxy(7), "lazyInitializer")
    }

    @Test
    fun `annotated class itself exposes its getters`() {
        assertEquals(1, read(Entity(1), "id"))
    }

    // --- @SiluetIgnore ---------------------------------------------------------------------------

    @Test
    fun `ignored constructor property is missing`() {
        assertMissing(Customer("John", "john@example.com"), "email")
    }

    @Test
    fun `ignored body property is missing`() {
        assertMissing(Customer("John", "john@example.com"), "token")
    }

    @Test
    fun `ignored computed property is missing`() {
        assertMissing(Customer("John", "john@example.com"), "computedSecret")
    }

    @Test
    fun `ignored Java getter is missing`() {
        assertEquals("john", read(SecureJavaBean(), "login"))
        assertMissing(SecureJavaBean(), "apiKey")
    }

    @Test
    fun `ignored Java record component is missing`() {
        val account = JavaAccount("john", "secret-token")

        assertEquals("john", read(account, "login"))
        assertMissing(account, "token")
    }

    @Test
    fun `property ignored in an annotated interface stays hidden in the implementation`() {
        assertEquals("visible", read(SecretiveImpl(), "visible"))
        assertMissing(SecretiveImpl(), "hidden")
    }

    @Test
    fun `property ignored in an interface inherited by another interface stays hidden`() {
        assertMissing(DeepSecretiveImpl(), "inherited")
    }

    @Test
    fun `ignored Kotlin property whose template name differs from the field name is missing`() {
        val config = AcronymConfig("secret-key")

        assertMissing(config, "XApiKey")
        assertMissing(config, "xApiKey")
        assertMissing(config, "ETag")
        assertMissing(config, "eTag")
    }

    @Test
    fun `ignored Java field whose getter has another spelling is missing`() {
        assertMissing(JavaAcronymBean(), "URL")
        assertMissing(JavaAcronymBean(), "url")
        assertMissing(JavaAcronymBean(), "XSecret")
    }

    // --- allowed types ---------------------------------------------------------------------------

    @Test
    fun `allowed type exposes its getters`() {
        val allowing = CachedReflectionPropertyAccessor(ModelSecurityPolicy(setOf(ForeignPrice::class)))

        assertEquals(500L, read(ForeignPrice(500), "cents", allowing))
    }

    @Test
    fun `subclass of an allowed type keeps the inherited getters but not its own`() {
        val allowing = CachedReflectionPropertyAccessor(ModelSecurityPolicy(setOf(ForeignPrice::class)))

        assertEquals(500L, read(ForeignPriceSubclass(500), "cents", allowing))
        assertDenied(ForeignPriceSubclass(500), "note", allowing)
    }

    @Test
    fun `allowing a subclass does not allow getters declared by its unallowed superclass`() {
        val allowing = CachedReflectionPropertyAccessor(ModelSecurityPolicy(setOf(ForeignChild::class)))

        assertDenied(ForeignChild(), "base", allowing)
    }

    @Test
    fun `allowing a superclass allows its getters on subclasses`() {
        val allowing = CachedReflectionPropertyAccessor(ModelSecurityPolicy(setOf(ForeignBase::class)))

        assertEquals("base", read(ForeignChild(), "base", allowing))
    }

    @Test
    fun `type that is not allowed stays forbidden`() {
        assertDenied(ForeignPrice(500), "cents")
    }

    // --- always-allowed types --------------------------------------------------------------------

    @Test
    fun `String getters are readable`() {
        assertEquals(true, read(" ", "blank"))
    }

    @Test
    fun `SafeHTML is readable`() {
        assertEquals(false, read("<b>x</b>".asSafeHTML(), "empty"))
    }

    @Test
    fun `numbers are readable`() {
        assertEquals(2, read(BigDecimal("1.50"), "scale"))
        assertEquals(3, read(BigDecimal("1.50"), "precision"))
        assertMissing(42, "doesNotExist")
        assertMissing(4.2, "doesNotExist")
        assertMissing(42L, "doesNotExist")
    }

    @Test
    fun `atomic numbers are not readable`() {
        val counter = AtomicInteger(5)

        assertDenied(counter, "andIncrement")

        assertEquals(5, counter.get(), "A forbidden getter must not be invoked")
    }

    @Test
    fun `Boolean and Char are readable`() {
        assertMissing(true, "doesNotExist")
        assertMissing('c', "doesNotExist")
    }

    @Test
    fun `Unit is readable and has no properties`() {
        assertMissing(Unit, "greeting")
    }

    @Test
    fun `java time values are readable`() {
        val date = LocalDate.of(2026, 12, 8)
        val zoned = ZonedDateTime.of(2026, 12, 8, 12, 0, 0, 0, ZoneId.of("Europe/Warsaw"))

        assertEquals(2026, read(date, "year"))
        assertEquals("TUESDAY", read(read(date, "dayOfWeek")!!, "name"))
        assertEquals("Europe/Warsaw", read(read(zoned, "zone")!!, "id"))
        assertEquals(90L, read(java.time.Duration.ofSeconds(90), "seconds"))
    }

    @Test
    fun `kotlin time values are readable`() {
        assertMissing(5.seconds, "doesNotExist")
    }

    @Test
    fun `Locale UUID and Currency are readable`() {
        assertEquals("de", read(Locale.GERMANY, "language"))
        assertEquals(0L, read(UUID(0L, 7L), "mostSignificantBits"))
        assertEquals("PLN", read(Currency.getInstance("PLN"), "currencyCode"))
    }

    // --- enums -----------------------------------------------------------------------------------

    @Test
    fun `name and ordinal of any enum are readable`() {
        assertEquals("BASIC", read(Tier.BASIC, "name"))
        assertEquals(0, read(Tier.BASIC, "ordinal"))
    }

    @Test
    fun `own getter of an unannotated enum is forbidden`() {
        assertDenied(Tier.BASIC, "label")
    }

    @Test
    fun `own getters of an annotated enum are readable`() {
        assertEquals("Free", read(Plan.FREE, "label"))
        assertEquals("Basics", read(Plan.FREE, "description"))
    }

    @Test
    fun `enum constant with a body exposes the getters of its annotated enum`() {
        assertEquals("PRO", read(Plan.PRO, "name"))
        assertEquals("Pro", read(Plan.PRO, "label"))
        assertEquals("Everything", read(Plan.PRO, "description"))
    }

    @Test
    fun `enum declaringClass is forbidden`() {
        assertDenied(Plan.FREE, "declaringClass")
    }

    // --- values reached through getters ----------------------------------------------------------

    @Test
    fun `unannotated value returned by an annotated getter is forbidden`() {
        val value = read(Holder(Unannotated("John")), "value")!!

        assertDenied(value, "name")
    }

    @Test
    fun `bound receiver of a function reference is forbidden`() {
        val reference = read(Holder(Service("db-password")::url), "value")!!

        assertDenied(reference, "boundReceiver")
    }

    @Test
    fun `lazy value is not initialized from a template`() {
        val holder = LazyHolder()
        val lazy = read(holder, "lazyValue")!!

        assertDenied(lazy, "value")

        assertFalse(holder.initialized, "A forbidden getter must not run the lazy initializer")
    }

    @Test
    fun `JDK dynamic proxy of an unannotated interface is forbidden and its handler is not called`() {
        var calls = 0
        val proxy = Proxy.newProxyInstance(Plain::class.java.classLoader, arrayOf(Plain::class.java)) { _, _, _ ->
            calls++
            "proxied"
        }

        assertDenied(proxy, "value")

        assertEquals(0, calls, "The invocation handler must not be called")
    }

    @Test
    fun `JDK dynamic proxy of an annotated interface exposes the interface getters`() {
        val proxy = Proxy.newProxyInstance(Greeter::class.java.classLoader, arrayOf(Greeter::class.java)) { _, method, _ ->
            if (method.name == "getGreeting") "hello" else null
        }

        assertEquals("hello", read(proxy, "greeting"))
    }

    @Test
    fun `process handle is forbidden`() {
        assertDenied(ProcessHandle.current(), "pid")
    }

    @Test
    fun `throwable is forbidden`() {
        assertDenied(IllegalStateException("failure"), "stackTrace")
        assertDenied(IllegalStateException("failure"), "message")
    }

    // --- containers ------------------------------------------------------------------------------

    @Test
    fun `size and empty are readable on any list or set`() {
        assertEquals(3, read(arrayListOf("a", "b", "c"), "size"))
        assertEquals(2, read(listOf("a", "b"), "size"))
        assertEquals(1, read(listOf("a"), "size"))
        assertEquals(0, read(emptyList<String>(), "size"))
        assertEquals(3, read(java.util.List.of(1, 2, 3), "size"))
        assertEquals(2, read(setOf(1, 2), "size"))
        assertEquals(true, read(emptyList<String>(), "empty"))
        assertEquals(false, read(listOf("a", "b"), "empty"))
        assertEquals(false, read(setOf(1), "empty"))
    }

    @Test
    fun `size and empty are readable on arrays`() {
        assertEquals(2, read(arrayOf("a", "b"), "size"))
        assertEquals(3, read(intArrayOf(1, 2, 3), "size"))
        assertEquals(true, read(emptyArray<String>(), "empty"))
        assertEquals(false, read(longArrayOf(1), "empty"))
    }

    @Test
    fun `size and empty are readable on strings`() {
        assertEquals(3, read("abc", "size"))
        assertEquals(true, read("", "empty"))
        assertEquals(2, read(StringBuilder("ab"), "size"))
        assertEquals(4, read("<b/>".asSafeHTML(), "size"))
    }

    @Test
    fun `unknown property of a list or array is missing`() {
        assertMissing(listOf("a", "b"), "doesNotExist")
        assertMissing(arrayOf("a"), "doesNotExist")
        assertMissing(arrayOf("a"), "length")
    }

    @Test
    fun `size of a map is read as a key`() {
        assertMissing(mapOf("a" to 1), "size")
        assertEquals("big", read(mapOf("size" to "big"), "size"))
    }

    @Test
    fun `map values are read regardless of their type and checked when their properties are read`() {
        val value = read(mapOf("customer" to Unannotated("John")), "customer")!!

        assertDenied(value, "name")
    }

    @Test
    fun `unannotated collection subclass exposes size but not its own getters`() {
        val bag = Bag().apply { add("x") }

        assertEquals(1, read(bag, "size"))
        assertDenied(bag, "session")
    }

    @Test
    fun `annotated collection subclass exposes its own getters and size`() {
        val bag = LabeledBag().apply { add("x") }

        assertEquals("labeled bag", read(bag, "label"))
        assertEquals(1, read(bag, "size"))
    }

    @Test
    fun `list elements are checked when their properties are read`() {
        val elements = read(Holder(listOf(Unannotated("John"), Customer("Ann", "ann@example.com"))), "value") as List<*>

        assertDenied(elements[0]!!, "name")
        assertEquals("Ann", read(elements[1]!!, "name"))
    }
}
