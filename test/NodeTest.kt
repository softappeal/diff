package ch.softappeal.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

fun toString(print: Appendable.() -> Unit) = StringBuilder().apply { print() }.toString()

fun assertString(expected: String, actual: String) {
    assertEquals("$expected\n".trimIndent(), actual)
}

fun assertString(expected: String, print: Appendable.() -> Unit) {
    assertString(expected, toString { print() })
}

const val ROOT_LINE = "- $ROOT"
private const val ROOT_LINE_LENGTH = ROOT_LINE.length

/** Parses a tree in the format of [printNode], but without backticks: `- dir` and `- file:digest` (digest is a [Byte]). */
fun parseNodeRoot(tree: String): DirNode {
    require(tree.startsWith(ROOT_LINE)) { "tree must start with `$ROOT_LINE`" }
    var pos = ROOT_LINE_LENGTH // always at the end of a line: the `\n` before the next line, or the end of the tree

    fun parseChildren(indent: Int): List<Node> = buildList {
        while (pos < tree.length) {
            var start = pos + 1 // start of the next line
            while (start < tree.length && tree[start] == ' ') start++
            if ((start - pos - 1) / 4 != indent) break // belongs to a parent (or has a bad indentation, see below)
            val end = tree.indexOf('\n', start).let { if (it < 0) tree.length else it }
            val node = tree.substring(start, end).removePrefix("- ")
            pos = end
            add(
                if (':' in node)
                    FileNode(node.substringBefore(':'), Digest(byteArrayOf(node.substringAfter(':').toByte())))
                else
                    DirNode(node, parseChildren(indent + 1))
            )
        }
    }.sortedChildren()

    val root = DirNode("", parseChildren(1))
    require(pos == tree.length) { "bad indentation" }
    return root
}

val TestTree = parseNodeRoot("""
    - <root>
        - a1:1
        - dir
            - a2:1
            - b2:2
            - a3:1
            - c:4
        - b1:2
        - c:3
""".trimIndent())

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
                DirNode("", listOf(FileNode("a", Digest(byteArrayOf(0))), FileNode("b", Digest(byteArrayOf(1)))))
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
