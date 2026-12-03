package dev.siluet.adapter

import kotlin.reflect.KClass

internal data class AdapterKey(val source: KClass<*>, val target: KClass<*>)
