package ch.softappeal.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

fun toString(print: Appendable.() -> Unit) = StringBuilder().apply { print() }.toString()

fun assertString(expected: String, print: Appendable.() -> Unit) {
    val e = "$expected\n".trimIndent()
    val s = toString { print() }
    if (e == s) return
    println(s)
    assertEquals(e, s)
}

class NodeBuilder {
    val children = mutableListOf<Node>()

    fun file(name: String, digest: Byte) {
        children.add(FileNode(name, FileState.DeletedFile, Digest(byteArrayOf(digest))))
    }

    fun dir(name: String, block: NodeBuilder.() -> Unit = {}) {
        val builder = NodeBuilder()
        builder.block()
        children.add(DirNode(name, DirState.DeletedDir, builder.children.sortedBy(Node::name)))
    }
}

fun root(block: NodeBuilder.() -> Unit): DirNode {
    val builder = NodeBuilder()
    builder.block()
    return DirNode("", DirState.DeletedDir, builder.children.sortedBy(Node::name))
}

val TestRoot = root {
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
    fun isStrictSorted() {
        val a = FileNode("a", FileState.NewFile)
        val b = FileNode("b", FileState.NewFile)
        DirNode("", DirState.KeptDir, listOf())
        DirNode("", DirState.KeptDir, listOf(a))
        DirNode("", DirState.KeptDir, listOf(a, b))
        assertFails { DirNode("", DirState.KeptDir, listOf(a, a)) }
        assertFails { DirNode("", DirState.KeptDir, listOf(b, a)) }
    }

    @Test
    fun find() {
        assertEquals("", TestRoot.find("")!!.name)
        assertEquals("", TestRoot.find("/")!!.name)
        assertNull(TestRoot.find("fail"))
        assertNull(TestRoot.find("/fail"))

        assertEquals("a1", TestRoot.find("/a1")!!.name)
        assertEquals("a1", TestRoot.find("a1")!!.name)
        assertNull(TestRoot.find("/a1/c"))

        assertEquals("dir", TestRoot.find("/dir")!!.name)
        assertEquals("c", TestRoot.find("/dir/c")!!.name)
        assertNull(TestRoot.find("/dir/fail"))

        assertEquals("b2", TestRoot.find("/dir/b2")!!.name)
        assertNull(TestRoot.find("/dir/b2/fail"))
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
    fun illegalNodeName() {
        assertFailsWith<IllegalArgumentException> { FileNode("a/b", FileState.NewFile) }
    }

    @Test
    fun printNode() {
        assertString(
            """
                - ``
                    - `a1` `AQ==`
                    - `b1` `Ag==`
                    - `c` `Aw==`
                    - `dir`
                        - `a2` `AQ==`
                        - `a3` `AQ==`
                        - `b2` `Ag==`
                        - `c` `BA==`
            """
        ) { printNode(TestRoot, false) }
    }
}
