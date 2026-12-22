package dev.siluet.examples.ktor

import dev.siluet.money.Money
import dev.siluet.security.annotation.SiluetModel

// What templates may read. Templates see only classes marked with @SiluetModel,
// so the domain classes in Shops.kt stay out of their reach.

/** The shop, available in every template of its theme as `$shop`. */
@SiluetModel
class ShopView(shop: Shop) {
    val name = shop.name
}

@SiluetModel
class ProductCard(product: Product) {
    val slug = product.slug
    val name = product.name
    val price: Money = product.price
    val url = "/products/${product.slug}"
}

@SiluetModel
class ProductDetail(product: Product) {
    val slug = product.slug
    val name = product.name
    val description = product.description
    val price: Money = product.price
}

// Pages: each class is registered with its template in the engine.

@SiluetModel
class HomePage(val products: List<ProductCard>)

@SiluetModel
class ProductPage(val product: ProductDetail)

@SiluetModel
class NotFoundPage(val path: String)
