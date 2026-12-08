package dev.siluet.security.fixtures

import dev.siluet.security.annotation.SiluetIgnore
import dev.siluet.security.annotation.SiluetModel

// Fixtures live in their own package on purpose: the accessor must not get package-private access to them.

@SiluetModel
class Customer(val name: String, @SiluetIgnore val email: String) {
    val greeting: String get() = "Hello $name"

    @SiluetIgnore
    val token: String = "secret-token"

    @get:SiluetIgnore
    val computedSecret: String get() = "computed-secret"
}

@SiluetModel
class AcronymConfig(@SiluetIgnore val xApiKey: String) {
    @SiluetIgnore
    val eTag: String = "secret-etag"
}

class Unannotated(val name: String) {
    var reads: Int = 0
        private set

    val counted: String get() {
        reads++
        return "counted"
    }
}

@SiluetModel
interface ProductView {
    val title: String
}

data class ProductImpl(override val title: String, val costPrice: Int) : ProductView

@SiluetModel
open class Entity(open val id: Int) {
    open val label: String get() = "entity"
}

/** Behaves like an ORM proxy: overrides inherited getters and adds its own. */
class EntityProxy(id: Int) : Entity(id) {
    override val id: Int get() = super.id
    override val label: String get() = "proxied"
    val lazyInitializer: String get() = "proxy internals"
}

class SpecialEntity : Entity(2) {
    val secret: String get() = "special secret"
}

@SiluetModel
interface Secretive {
    val visible: String

    @get:SiluetIgnore
    val hidden: String
}

class SecretiveImpl : Secretive {
    override val visible: String = "visible"
    override val hidden: String = "hidden"
}

@SiluetModel
interface SecretiveBase {
    @get:SiluetIgnore
    val inherited: String
}

interface SecretiveChild : SecretiveBase

class DeepSecretiveImpl : SecretiveChild {
    override val inherited: String = "inherited secret"
}

/** Stands for a type from another library that cannot be annotated. */
open class ForeignPrice(val cents: Long)

class ForeignPriceSubclass(cents: Long) : ForeignPrice(cents) {
    val note: String get() = "subclass note"
}

open class ForeignBase(val base: String)

class ForeignChild : ForeignBase("base")

@SiluetModel
enum class Plan(val label: String) {
    FREE("Free"),
    PRO("Pro") {
        override val description: String get() = "Everything"
    };

    open val description: String get() = "Basics"
}

enum class Tier(val label: String) {
    BASIC("Basic")
}

class Bag : ArrayList<String>() {
    val session: String get() = "bag session"
}

@SiluetModel
class LabeledBag : ArrayList<String>() {
    val label: String get() = "labeled bag"
}

@SiluetModel
class Holder(val value: Any?)

@SiluetModel
class LazyHolder {
    var initialized: Boolean = false
        private set

    val lazyValue: Lazy<String> = lazy {
        initialized = true
        "initialized"
    }
}

class Service(private val dbPassword: String) {
    val url: String get() = "jdbc:db"
}

@SiluetModel
interface Greeter {
    val greeting: String
}

interface Plain {
    val value: String
}
