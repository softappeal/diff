package ch.softappeal.diff

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

inline fun <reified E : Exception> assertFailsWithMessage(expectedMessage: String, block: () -> Unit) =
    assertEquals(expectedMessage, assertFailsWith(E::class, block).message)

fun toString(print: Appendable.() -> Unit) = StringBuffer().apply { print() }.toString()

fun assertString(expected: String, print: Appendable.() -> Unit) {
    assertEquals(
        "$expected\n".trimIndent(),
        toString { print() }
    )
}
