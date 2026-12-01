package ch.softappeal.diff

import kotlin.io.encoding.Base64

class Digest(val bytes: ByteArray) {
    override fun hashCode() = bytes.contentHashCode()
    override fun equals(other: Any?) = other is Digest && bytes.contentEquals(other.bytes)
    override fun toString() = Base64.encode(bytes)
}

private val NO_DIGEST = Digest(byteArrayOf())

const val DIR_SEP = '/'

typealias Path = String

sealed class Node(val name: String) {
    init {
        require(!name.contains(DIR_SEP)) { "node name '$name' must not contain '$DIR_SEP'" }
    }

    var copiedPaths: List<Path>? = null

    fun find(path: Path): Node? {
        var node = this
        for (p in path.split(DIR_SEP)) {
            if (p.isEmpty()) continue
            node = (node as? DirNode)?.findChild(p) ?: return null
        }
        return node
    }

    fun toString(data: String) = "`$name`:$data${if (copiedPaths != null) "<$copiedPaths" else ""}"
}

fun List<Node>.names() = map(Node::name).toString()

fun Node.path(parent: Path): Path = "$parent$DIR_SEP$name"

enum class FileState { NewFile, DeletedFile, ChangedFile }

class FileNode(name: String, val state: FileState, var digest: Digest) : Node(name) {
    constructor(name: String, state: FileState) : this(name, state, NO_DIGEST)

    override fun toString() = toString(state.name)
}

enum class DirState { NewDir, DeletedDir, KeptDir, FileToDir, DirToFile }

private fun List<Node>.isStrictSortedByName(): Boolean {
    if (size < 2) return true
    var previous = this[0].name
    for (i in 1..<size) {
        val current = this[i].name
        if (previous >= current) return false
        previous = current
    }
    return true
}

class DirNode(name: String, val state: DirState, val children: List<Node>) : Node(name) {
    init {
        require(children.isStrictSortedByName())
    }

    fun findChild(name: String): Node? {
        val c = children.binarySearch { it.name.compareTo(name) }
        return if (c >= 0) children[c] else null
    }

    override fun toString() = toString("$state:${children.names()}")
}

fun Appendable.printNode(node: Node, diff: Boolean = true, indent: Int = 0) {
    with(node) {
        fun copiedPaths() {
            if (copiedPaths == null) return
            append(" <")
            copiedPaths!!.forEach { append(" `$it`") }
        }
        append("${"    ".repeat(indent)}- `$name`")
        when (this) {
            is FileNode -> {
                if (diff) append(" $state")
                copiedPaths()
                if (!diff) append(" `$digest`")
                appendLine()
            }
            is DirNode -> {
                if (diff && state != DirState.KeptDir) append(" $state")
                copiedPaths()
                appendLine()
                children.forEach { printNode(it, diff, indent + 1) }
            }
        }
    }
}
