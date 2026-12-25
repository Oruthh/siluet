package dev.siluet.reflect

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.reflect.fixtures.Account
import dev.siluet.reflect.fixtures.FluentBean
import dev.siluet.reflect.fixtures.JavaBean
import dev.siluet.reflect.fixtures.JavaRecord
import dev.siluet.reflect.fixtures.LegacyBean
import dev.siluet.reflect.fixtures.Product
import dev.siluet.reflect.fixtures.Status
import dev.siluet.reflect.fixtures.ThreadHolder
import dev.siluet.security.annotation.SiluetIgnore
import dev.siluet.security.annotation.SiluetModel
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.fail

/**
 * Security guarantees of [CachedReflectionPropertyAccessor] with the default security policy.
 *
 * Templates may read only getters declared by classes annotated with `@SiluetModel` (or registered with
 * `allow(...)`, or always allowed). These tests pin down what must still never be reachable from a template,
 * even on an annotated model:
 * - reflection / classloader members and dangerous receivers returned by getters,
 * - methods that are not getters (side effects), static methods, `Object` methods,
 * - any second spelling of a property hidden with `@SiluetIgnore`.
 */
class CachedReflectionPropertyAccessorSecurityTest {

    private val accessor = CachedReflectionPropertyAccessor()

    private fun read(target: Any, property: String): Any? =
        when (val lookup = accessor.getProperty(target, property)) {
            is PropertyLookup.Found -> lookup.value
            PropertyLookup.Missing -> fail("Property '$property' should be found on ${target::class.java.name}")
        }

    private fun assertMissing(target: Any, property: String) {
        assertEquals(PropertyLookup.Missing, accessor.getProperty(target, property))
    }

    // --- Reflection members ---------------------------------------------------------------------

    @Test
    fun `class and getClass are not exposed`() {
        assertMissing(Product(100, 0), "class")
        assertMissing(Product(100, 0), "getClass")
    }

    @Test
    fun `classLoader is not exposed`() {
        assertMissing(Product(100, 0), "classLoader")
        assertMissing(Product(100, 0), "getClassLoader")
    }

    @Test
    fun `enum declaringClass is forbidden`() {
        assertFailsWith<SiluetSecurityException> { read(Status.ACTIVE, "declaringClass") }
        assertMissing(Status.ACTIVE, "getDeclaringClass")
    }

    @Test
    fun `thread control methods are not exposed`() {
        assertMissing(Product(100, 0), "wait")
        assertMissing(Product(100, 0), "notify")
        assertMissing(Product(100, 0), "notifyAll")
    }

    // --- Dangerous receivers reached through getters --------------------------------------------

    @Test
    fun `members of a Class object are forbidden`() {
        assertFailsWith<SiluetSecurityException> { read(String::class.java, "name") }
    }

    @Test
    fun `members of a Thread returned by a getter are forbidden`() {
        val thread = read(ThreadHolder(), "thread")!!
        assertFailsWith<SiluetSecurityException> { read(thread, "name") }
        assertFailsWith<SiluetSecurityException> { read(thread, "contextClassLoader") }
    }

    @Test
    fun `members of a ThreadGroup are forbidden`() {
        assertFailsWith<SiluetSecurityException> { read(Thread.currentThread().threadGroup, "name") }
    }

    @Test
    fun `members of a ClassLoader returned by a getter are forbidden`() {
        val classLoader = read(ThreadHolder(), "classLoaderHolder")!!
        assertFailsWith<SiluetSecurityException> { read(classLoader, "parent") }
    }

    @Test
    fun `members of a Module returned by a getter are forbidden`() {
        val module = read(ThreadHolder(), "module")!!
        assertFailsWith<SiluetSecurityException> { read(module, "layer") }
        assertFailsWith<SiluetSecurityException> { read(module, "classLoader") }
    }

    @Test
    fun `members of Runtime are forbidden`() {
        assertFailsWith<SiluetSecurityException> { read(Runtime.getRuntime(), "availableProcessors") }
    }

    @Test
    fun `members of java io classes are forbidden`() {
        assertFailsWith<SiluetSecurityException> { read(File("."), "absolutePath") }
    }

    @Test
    fun `members of JDK internal sun classes are forbidden`() {
        assertFailsWith<SiluetSecurityException> { read(Charsets.UTF_8, "name") }
    }

    // --- Only getters, never other methods ------------------------------------------------------

    @Test
    fun `Java non-getter method with side effects is never invoked`() {
        val bean = JavaBean()

        assertMissing(bean, "cancel")

        assertEquals(0, bean.cancelCalls(), "cancel() must not be invoked by property access")
    }

    @Test
    fun `Kotlin function with side effects is never invoked`() {
        val account = Account("john", "s3cret")

        assertMissing(account, "delete")

        assertEquals(0, account.deleteCalls, "delete() must not be invoked by property access")
    }

    @Test
    fun `fluent looking method without a same-named field is never invoked`() {
        val bean = FluentBean()

        assertMissing(bean, "reset")

        assertEquals(0, bean.resetCalls(), "reset() must not be invoked by property access")
    }

    @Test
    fun `Object methods are not exposed`() {
        assertMissing(Product(100, 0), "toString")
        assertMissing(Product(100, 0), "hashCode")
    }

    @Test
    fun `data class generated methods are not exposed`() {
        assertMissing(Product(100, 0), "component1")
        assertMissing(Product(100, 0), "copy")
    }

    @Test
    fun `record methods other than components are not exposed`() {
        assertMissing(JavaRecord("Mug", 3), "summary")
    }

    @Test
    fun `static getters are not exposed`() {
        assertMissing(JavaBean(), "instanceCount")
        assertMissing(Account("john", "s3cret"), "instanceCount")
    }

    // --- One name per property ------------------------------------------------------------------

    @Test
    fun `raw getter method names are not exposed`() {
        assertMissing(Product(100, 20), "getFinalPrice")
        assertMissing(JavaBean(), "getComputed")
        assertMissing(JavaBean(), "isActive")
    }

    @Test
    fun `Kotlin is property is not exposed without the prefix`() {
        assertMissing(Product(100, 20), "onSale")
        assertMissing(Account("john", "s3cret"), "admin")
    }

    @Test
    fun `badly named Java bean is not exposed under a second name`() {
        assertMissing(LegacyBean(), "enabled")
    }

    // --- @SiluetIgnore cannot be bypassed ------------------------------------------------------

    @Test
    fun `ignored Kotlin property cannot be read under any name`() {
        val account = Account("john", "s3cret")

        assertMissing(account, "passwordHash")
        assertMissing(account, "getPasswordHash")
    }

    @Test
    fun `ignored Java property cannot be read under any name`() {
        assertMissing(JavaBean(), "passwordHash")
        assertMissing(JavaBean(), "getPasswordHash")
    }

    @Test
    fun `ignored Kotlin is property cannot be read under any name`() {
        val account = Account("john", "s3cret")

        assertMissing(account, "isSuperuser")
        assertMissing(account, "superuser")
        assertMissing(account, "getIsSuperuser")
    }

    @Test
    fun `ignored Java boolean property cannot be read under any name`() {
        assertMissing(JavaBean(), "internal")
        assertMissing(JavaBean(), "isInternal")
    }

    // --- Repeated reads -------------------------------------------------------------------------

    @SiluetModel
    open class Vehicle(val name: String) {
        @get:SiluetIgnore
        val vin: String = "VIN"
    }

    class StolenVehicle(name: String, val owner: String) : Vehicle(name)

    @Test
    fun `a denied property stays denied after other properties of the class were read`() {
        val vehicle = StolenVehicle("Bike", owner = "Jan")

        repeat(3) {
            assertEquals("Bike", read(vehicle, "name"))
            assertFailsWith<SiluetSecurityException> { accessor.getProperty(vehicle, "owner") }
        }
    }

    @Test
    fun `an ignored property stays missing after other properties of the class were read`() {
        val vehicle = Vehicle("Bike")

        repeat(3) {
            assertEquals("Bike", read(vehicle, "name"))
            assertMissing(vehicle, "vin")
        }
    }

    @Test
    fun `repeated reads return the current value of each object`() {
        assertEquals("Bike", read(Vehicle("Bike"), "name"))
        assertEquals("Car", read(Vehicle("Car"), "name"))
        assertEquals("Van", read(StolenVehicle("Van", owner = "Jan"), "name"))
    }
}
