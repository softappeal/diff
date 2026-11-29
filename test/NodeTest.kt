package ch.softappeal.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class NodeBuilder {
    val children = mutableListOf<Node>()

    fun file(name: String, digest: Byte) {
        children.add(FileNode(name, FileState.NewFile, Digest(byteArrayOf(digest))))
    }

    fun dir(name: String, block: NodeBuilder.() -> Unit = {}) {
        val builder = NodeBuilder()
        builder.block()
        children.add(DirNode(name, DirState.NewDir, builder.children.sortedBy(Node::name)))
    }
}

fun root(block: NodeBuilder.() -> Unit): DirNode {
    val builder = NodeBuilder()
    builder.block()
    return DirNode("", DirState.NewDir, builder.children.sortedBy(Node::name))
}

val DUPLICATES = root {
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
        assertFailsWithMessage<IllegalArgumentException>("node name 'a/b' must not contain '/'") {
            FileNode("a/b", FileState.NewFile)
        }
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
        ) { printNode(DUPLICATES, false) }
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
                - duplicates
                    - `AQ==`
                        - `/a1`
                        - `/dir/a2`
                        - `/dir/a3`
                    - `Ag==`
                        - `/b1`
                        - `/dir/b2`
            """
        ) { printDuplicates(DUPLICATES) }
    }
}
