package dev.siluet.render

import dev.siluet.support.renderInline
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class SiluetVariableScopeTest {

    @Test
    fun `a loop variable hides a model property and an outer loop variable with the same name`() {
        val model = mapOf("item" to "model", "outer" to listOf("outer"), "inner" to listOf("inner"))

        val html = renderInline("{{ item }}@for(item in outer) {-{{ item }}@for(item in inner) {-{{ item }}}-{{ item }}}-{{ item }}", model)

        assertEquals("model-outer-inner-outer-model", html)
    }

    @Test
    fun `a loop variable that is null hides a model property with the same name`() {
        val model = mapOf("item" to "model", "items" to listOf(null))

        assertEquals("[]", renderInline("@for(item in items) {[{{ item }}]}", model))
    }

    @Test
    fun `a loop variable that is null hides an outer loop variable with the same name`() {
        val model = mapOf("outer" to listOf("outer"), "inner" to listOf(null))

        assertEquals("[]", renderInline("@for(item in outer) {@for(item in inner) {[{{ item }}]}}", model))
    }

    @Test
    fun `a loop variable that is null is defined in strict mode`() {
        assertEquals("[]", renderInline("@for(item in items) {[{{ item }}]}", mapOf("items" to listOf(null)), strictMode = true))
    }
}
