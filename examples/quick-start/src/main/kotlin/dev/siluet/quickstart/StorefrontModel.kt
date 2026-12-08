package dev.siluet.quickstart

import dev.siluet.security.annotation.SiluetModel
import java.time.LocalDateTime

@SiluetModel
data class StorefrontModel(
    val storeName: String,
    val activeUser: String?,
    val generatedAt: LocalDateTime,
    val featuredProducts: List<Product>
)
