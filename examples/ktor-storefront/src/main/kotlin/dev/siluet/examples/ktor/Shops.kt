package dev.siluet.examples.ktor

import dev.siluet.money.Money
import java.util.Currency
import java.util.Locale

/** A shop of the platform: a tenant with its own host, language, currency and products. */
data class Shop(
    val id: String,
    val host: String,
    val name: String,
    val defaultLocale: Locale,
    val currency: Currency,
)

data class Product(
    val slug: String,
    val name: String,
    val description: String,
    val price: Money,
)

/** In-memory stand-in for your shop and product tables. */
class ShopDirectory {
    private val shops = listOf(
        Shop("aurora", "aurora.localhost", "Aurora Outdoor", Locale.forLanguageTag("pl"), Currency.getInstance("PLN")),
        Shop("nord", "nord.localhost", "Nord Coffee", Locale.ENGLISH, Currency.getInstance("EUR")),
    ).associateBy { it.id }

    private val products = mapOf(
        "aurora" to listOf(
            Product("trail-pack", "Trail Pack 28 L", "A light daypack with a ventilated back panel.", Money("459.00", "PLN")),
            Product("merino-layer", "Merino Base Layer", "Warm when wet, and it doesn't smell after a week.", Money("249.90", "PLN")),
            Product("titanium-mug", "Titanium Mug", "450 ml, 72 g. Goes straight on the stove.", Money("119.00", "PLN")),
        ),
        "nord" to listOf(
            Product("yirgacheffe", "Ethiopia Yirgacheffe", "Washed, light roast, notes of jasmine and lemon.", Money("16.50", "EUR")),
            Product("hand-grinder", "Hand Grinder", "Steel burrs, 40 clicks per turn.", Money("89.00", "EUR")),
            Product("pour-over-kettle", "Pour-over Kettle", "A gooseneck kettle for a steady pour.", Money("54.90", "EUR")),
        ),
    )

    val all: Collection<Shop> get() = shops.values

    /** The shop at [host], or `null` if the host is not one of ours. */
    fun findByHost(host: String): Shop? = shops.values.find { it.host == host }

    fun get(id: String): Shop = shops.getValue(id)

    fun products(shop: Shop): List<Product> = products.getValue(shop.id)

    fun product(shop: Shop, slug: String): Product? = products(shop).find { it.slug == slug }
}
