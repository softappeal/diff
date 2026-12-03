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

    var movedPaths: List<Path>? = null // TODO: is this a copiedPaths ?

    fun find(path: Path): Node? {
        var node = this
        for (p in path.split(DIR_SEP)) {
            if (p.isEmpty()) continue
            node = (node as? DirNode)?.findChild(p) ?: return null
        }
        return node
    }

    fun toString(data: String) = "`$name`:$data${if (movedPaths != null) "<$movedPaths" else ""}"
}

fun Node.path(parent: Path): Path = "$parent$DIR_SEP$name"

enum class FileState { NewFile, DeletedFile, ChangedFile }

class FileNode(name: String, val state: FileState, var digest: Digest) : Node(name) {
    constructor(name: String, state: FileState) : this(name, state, NO_DIGEST)

    override fun toString() = toString(state.name)
}

enum class DirState { NewDir, DeletedDir, KeptDir, FileToDir, DirToFile }

class DirNode(name: String, val state: DirState, val children: List<Node>) : Node(name) {
    init {
        require(children.isSortedBy(Node::name))
    }

    fun findChild(name: String): Node? {
        val c = children.binarySearch { it.name.compareTo(name) }
        return if (c >= 0) children[c] else null
    }

    override fun toString() = toString("$state:${children.map(Node::name)}")
}

fun Appendable.printNode(node: Node, diff: Boolean = true, indent: Int = 0) {
    with(node) {
        fun movedPaths() {
            if (movedPaths == null) return
            append(" <")
            movedPaths!!.forEach { append(" `$it`") }
        }
        append("${"    ".repeat(indent)}- `$name`")
        when (this) {
            is FileNode -> {
                if (diff) append(" $state")
                movedPaths()
                if (!diff) append(" `$digest`")
                appendLine()
            }
            is DirNode -> {
                if (diff && state != DirState.KeptDir) append(" $state")
                movedPaths()
                appendLine()
                children.forEach { printNode(it, diff, indent + 1) }
            }
        }
    }
}
