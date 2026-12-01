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

    var movedPaths: List<Path>? = null

    fun toString(data: String) = "${name.ifEmpty { "<ROOT>" }}:$data${if (movedPaths != null) "<$movedPaths" else ""}"
}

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

fun Appendable.printDuplicates(node: DirNode) {
    val digestToPaths = buildMap {
        fun Node.visit(current: Path) {
            val next = if (name.isEmpty()) "" else "$current$DIR_SEP$name"
            when (this) {
                is FileNode -> getOrPut(digest) { mutableListOf() }.add(next)
                is DirNode -> children.forEach { it.visit(next) }
            }
        }
        node.visit("")
    }
    val duplicates = digestToPaths.filter { it.value.size != 1 }
    if (duplicates.isEmpty()) return
    appendLine("- duplicates")
    duplicates.forEach { [digest, paths] ->
        appendLine("    - `$digest`")
        paths.forEach { appendLine("        - `$it`") }
    }
}
