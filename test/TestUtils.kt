package ch.softappeal.diff

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

inline fun <reified E : Exception> assertFailsWithMessage(expectedMessage: String, block: () -> Unit) =
    assertEquals(expectedMessage, assertFailsWith(E::class, block).message)

fun toString(print: Appendable.() -> Unit) = StringBuffer().apply { print() }.toString()

fun assertString(expected: String, print: Appendable.() -> Unit) {
    val e = "$expected\n".trimIndent()
    val s = toString { print() }
    if (e == s) return
    println(s)
    assertEquals(e, s)
}
