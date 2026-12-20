package dev.siluet.security

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.reflect.CachedReflectionPropertyAccessor
import dev.siluet.reflect.PropertyLookup
import dev.siluet.security.fixtures.Customer
import dev.siluet.security.fixtures.Entity
import dev.siluet.security.fixtures.ForeignPrice
import dev.siluet.security.fixtures.ProductImpl
import dev.siluet.security.fixtures.Unannotated
import org.junit.jupiter.api.Test
import kotlin.reflect.KClass
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The contract between the property accessor and its [SecurityPolicy]: the policy receives the resolved getter for
 * every property read on an object (map keys excepted) before it is invoked, and properties hidden with
 * `@SiluetIgnore` stay missing whatever the policy decides.
 */
class SecurityPolicyContractTest {

    private val defaultPolicy = ModelSecurityPolicy()

    private class RecordingPolicy : SecurityPolicy {
        val accesses = mutableListOf<MemberAccess>()

        override fun checkAccess(access: MemberAccess) {
            accesses += access
        }

        override fun isReadableModel(type: KClass<*>): Boolean {
            return true
        }
    }

    private fun policy(check: (MemberAccess) -> Unit): SecurityPolicy = object : SecurityPolicy {
        override fun checkAccess(access: MemberAccess) {
            check(access)
        }

        override fun isReadableModel(type: KClass<*>): Boolean {
            return true
        }
    }

    @Test
    fun `policy receives the target class, the property name and the resolved getter`() {
        val policy = RecordingPolicy()
        val accessor = CachedReflectionPropertyAccessor(securityPolicy = policy)

        accessor.getProperty(ProductImpl("Mug", 3), "title")

        val access = policy.accesses.single()
        assertEquals(ProductImpl::class.java, access.targetClass)
        assertEquals("title", access.propertyName)
        val getter = assertNotNull(access.getter)
        assertEquals("getTitle", getter.name)
        assertEquals(String::class.java, getter.returnType)
    }

    @Test
    fun `policy receives no getter for a property that does not exist`() {
        val policy = RecordingPolicy()
        val accessor = CachedReflectionPropertyAccessor(securityPolicy = policy)

        val lookup = accessor.getProperty(Customer("John", "john@example.com"), "doesNotExist")

        assertEquals(PropertyLookup.Missing, lookup)
        val access = policy.accesses.single()
        assertEquals("doesNotExist", access.propertyName)
        assertNull(access.getter)
    }

    @Test
    fun `policy is not consulted for map keys`() {
        val policy = RecordingPolicy()
        val accessor = CachedReflectionPropertyAccessor(securityPolicy = policy)

        accessor.getProperty(mapOf("key" to "value"), "key")

        assertTrue(policy.accesses.isEmpty())
    }

    @Test
    fun `policy that allows everything can read unannotated classes`() {
        val accessor = CachedReflectionPropertyAccessor(securityPolicy = policy { })

        assertEquals(PropertyLookup.Found("John"), accessor.getProperty(Unannotated("John"), "name"))
    }

    @Test
    fun `ignored property stays missing even when the policy allows everything`() {
        val accessor = CachedReflectionPropertyAccessor(securityPolicy = policy { })

        assertEquals(PropertyLookup.Missing, accessor.getProperty(Customer("John", "john@example.com"), "email"))
    }

    @Test
    fun `policy can deny what the default rules allow`() {
        val accessor = CachedReflectionPropertyAccessor(securityPolicy = policy { access ->
            if (access.propertyName == "id") throw SiluetSecurityException("ids are private")
            defaultPolicy.checkAccess(access)
        })

        val exception = assertFailsWith<SiluetSecurityException> { accessor.getProperty(Entity(1), "id") }
        assertEquals("ids are private", exception.message)
        assertEquals(PropertyLookup.Found("entity"), accessor.getProperty(Entity(1), "label"))
    }

    @Test
    fun `policy can extend the default rules`() {
        val accessor = CachedReflectionPropertyAccessor(securityPolicy = policy { access ->
            if (access.targetClass == ForeignPrice::class.java) return@policy
            defaultPolicy.checkAccess(access)
        })

        assertEquals(PropertyLookup.Found(500L), accessor.getProperty(ForeignPrice(500), "cents"))
        assertEquals(PropertyLookup.Found("John"), accessor.getProperty(Customer("John", "john@example.com"), "name"))
        assertFailsWith<SiluetSecurityException> { accessor.getProperty(Unannotated("John"), "name") }
    }
}
