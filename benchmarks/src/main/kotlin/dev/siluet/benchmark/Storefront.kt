package dev.siluet.benchmark

import dev.siluet.security.annotation.SiluetModel
import java.math.BigDecimal

@SiluetModel
data class Shop(val name: String, val tagline: String)

@SiluetModel
data class Banner(val title: String, val text: String)

@SiluetModel
data class Product(val name: String, val description: String, val price: BigDecimal, val available: Boolean)

@SiluetModel
data class StorefrontPage(val shop: Shop, val banner: Banner, val products: List<Product>)

/** The texts of a page: [ENGLISH] fits in one byte per character, [POLISH] makes the JVM store two. */
enum class StorefrontTexts(
    val shop: Shop,
    val banner: Banner,
    val productName: String,
    val productDescription: String,
) {
    ENGLISH(
        shop = Shop("Tom & Jerry's", "Everything for the road"),
        banner = Banner("Winter sale", "Up to 50% off <selected> items"),
        productName = "Helmet",
        productDescription = "Light & quiet, sizes \"S\" to \"XL\"",
    ),
    POLISH(
        shop = Shop("Żółw & Spółka", "Wszystko na drogę"),
        banner = Banner("Zimowa wyprzedaż", "Do 50% taniej na <wybrane> rzeczy"),
        productName = "Kask",
        productDescription = "Lekki & cichy, także w rozmiarze \"XL\"",
    );

    fun page(productCount: Int): StorefrontPage {
        return StorefrontPage(
            shop = shop,
            banner = banner,
            products = List(productCount) { index ->
                Product(
                    name = "$productName ${index + 1}",
                    description = productDescription,
                    price = BigDecimal(100 + index).setScale(2),
                    available = index % 5 != 0,
                )
            }
        )
    }
}
