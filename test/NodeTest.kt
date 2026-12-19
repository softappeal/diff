package ch.softappeal.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

fun toString(print: Appendable.() -> Unit) = StringBuilder().apply { print() }.toString()

fun assertString(expected: String, actual: String) {
    val e = "$expected\n".trimIndent()
    if (e == actual) return
    println(actual)
    assertEquals(e, actual)
}

fun assertString(expected: String, print: Appendable.() -> Unit) {
    assertString(expected, toString { print() })
}

class NodeBuilder {
    private val children = mutableListOf<Node>()
    fun sortedChildren() = children.sortedChildren()

    fun file(name: String, digest: Byte) {
        children.add(FileNode(name, Digest(byteArrayOf(digest))))
    }

    fun dir(name: String, block: NodeBuilder.() -> Unit = {}): Unit = NodeBuilder().let {
        it.block()
        children.add(DirNode(name, it.sortedChildren()))
    }
}

fun root(block: NodeBuilder.() -> Unit) = DirNode("", NodeBuilder().apply { block() }.sortedChildren())

val TestTree = root {
    file("a1", 1)
    dir("dir") {
        file("a2", 1)
        file("b2", 2)
        file("a3", 1)
        file("c", 4)
    }
    file("b1", 2)
    file("c", 3)
}

class NodeTest {
    @Test
    fun nodePath() {
        assertEquals("a/b", "a".appendName("b"))
        assertEquals("b", "a/b".nodeName())
    }

    @Test
    fun illegalNodeName() {
        assertEquals(
            "node name `a/b` must not contain `/`",
            assertFailsWith<IllegalArgumentException> { FileNode("a/b", Digest(byteArrayOf())) }.message,
        )
    }

    @Test
    fun digest() {
        val digest1 = Digest(byteArrayOf(1))
        val digest2 = Digest(byteArrayOf(2))
        assertEquals("AQ==", digest1.toString())
        assertEquals(32, digest1.hashCode())
        assertEquals(33, digest2.hashCode())
        assertEquals(digest1, digest1)
        assertNotEquals(digest1, digest2)
    }

    @Test
    fun findChild() {
        assertNull(TestTree.findChild("a2"))
        assertEquals("a1", TestTree.findChild("a1")!!.name)
        assertEquals("c", TestTree.findChild("c")!!.name)
    }

    @Test
    fun debug() {
        assertEquals("file:AA==", FileNode("file", Digest(byteArrayOf(0))).toString())
        assertEquals("dir[]", DirNode("dir", emptyList()).toString())
        assertEquals("<root>[a1, b1, c, dir]", TestTree.toString())
    }

    @Test
    fun printNode() {
        assertString(
            """
                - <root>
                    - `a1` `AQ==`
                    - `b1` `Ag==`
                    - `c` `Aw==`
                    - `dir`
                        - `a2` `AQ==`
                        - `a3` `AQ==`
                        - `b2` `Ag==`
                        - `c` `BA==`
            """
        ) { printNode(TestTree) }
    }

    @Test
    fun noDuplicates() {
        assertString(
            ""
        ) {
            printDuplicates(
                root {
                    file("a", 0)
                    file("b", 1)
                }
            )
        }
    }

    @Test
    fun duplicates() {
        assertString(
            """
                - duplicates:
                    - `AQ==`
                        - `/a1`
                        - `/dir/a2`
                        - `/dir/a3`
                    - `Ag==`
                        - `/b1`
                        - `/dir/b2`

            """
        ) { printDuplicates(TestTree) }
    }
}
