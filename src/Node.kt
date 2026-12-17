package ch.softappeal.diff

import kotlin.io.encoding.Base64

private const val DIR_SEP = '/'

/** Path of a node below the root, built by [appendName]. The path of the root itself is the empty string. */
typealias NodePath = String

fun NodePath.appendName(name: String): NodePath = "$this$DIR_SEP$name"

/** Gets the last component of a [NodePath]. */
fun NodePath.nodeName(): String = substring(lastIndexOf(DIR_SEP) + 1)

/** Node of a file system. [name] of root is empty. */
sealed class Node(val name: String) {
    init {
        require(!name.contains(DIR_SEP)) { "node name `$name` must not contain `$DIR_SEP`" }
    }
}

class Digest(val bytes: ByteArray) {
    override fun hashCode() = bytes.contentHashCode()
    override fun equals(other: Any?) = other is Digest && bytes.contentEquals(other.bytes)
    override fun toString() = Base64.encode(bytes)
}

class FileNode(name: String, var digest: Digest) : Node(name) {
    override fun toString() = "$name:$digest"
}

const val ROOT = "<root>"

/** @property children must be strictly sorted by [Node.name] (so names are unique; that's guaranteed by a file system) */
class DirNode(name: String, val children: List<Node>) : Node(name) {
    /** Returns the child with the given [name] or `null`; binary search, so O(log n). */
    fun findChild(name: String): Node? {
        val child = children.binarySearch { it.name.compareTo(name) }
        return if (child >= 0) children[child] else null
    }

    override fun toString() = "${name.ifEmpty { ROOT }}${children.map(Node::name)}"
}

fun List<Node>.sortedChildren() = sortedBy(Node::name)

fun Appendable.printNode(node: Node, indent: Int = 0): Unit = with(node) {
    append("${"    ".repeat(indent)}- ${if (name.isEmpty()) ROOT else "`$name`"}")
    when (this) {
        is FileNode -> {
            append(" `$digest`")
            appendLine()
        }
        is DirNode -> {
            appendLine()
            children.forEach { printNode(it, indent + 1) }
        }
    }
}

fun Appendable.printDuplicates(node: DirNode) {
    val digestToPaths = buildMap {
        fun Node.visit(parent: NodePath) {
            val path = if (name.isEmpty()) "" else parent.appendName(name)
            when (this) {
                is FileNode -> getOrPut(digest) { mutableListOf() }.add(path)
                is DirNode -> children.forEach { it.visit(path) }
            }
        }
        node.visit("")
    }
    val duplicates = digestToPaths.filter { it.value.size != 1 }
    if (duplicates.isEmpty()) return
    appendLine("- duplicates:")
    duplicates
        .toList()
        .sortedBy { [digest, _] -> digest.toString() }
        .forEach { [digest, paths] ->
            appendLine("    - `$digest`")
            paths.forEach { appendLine("        - `$it`") }
        }
    appendLine()
}
