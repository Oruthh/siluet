package dev.siluet.quickstart

import dev.siluet.security.annotation.SiluetModel

@SiluetModel
data class Product(
    val id: String,
    val name: String,
    val price: Double
)
