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

enum class State { New, Deleted, Kept }

sealed class Node(val name: String, val state: State) {
    init {
        require(!name.contains(DIR_SEP)) { "node name '$name' must not contain '$DIR_SEP'" }
    }

    var movedPaths: List<Path>? = null

    override fun toString() = "`$name${if (this is DirNode) "$DIR_SEP" else ""}`:$state"
}

class FileNode(name: String, state: State, var digest: Digest) : Node(name, state) {
    constructor(name: String, state: State) : this(name, state, NO_DIGEST)
}

enum class TypeChange { FileToDir, DirToFile }

class DirNode(name: String, state: State, val typeChange: TypeChange?, val children: List<Node>) : Node(name, state) {
    constructor(name: String, state: State, children: List<Node>) : this(name, state, null, children)
    constructor(name: String, typeChange: TypeChange, children: List<Node>) : this(name, State.Kept, typeChange, children)

    init {
        require(typeChange == null || state == State.Kept)
        require(children.isSortedBy(Node::name))
    }
}

private fun Node.stateToString(): String = when (this) {
    is FileNode -> when (state) {
        State.New -> "NewFile"
        State.Deleted -> "DeletedFile"
        State.Kept -> "ChangedFile"
    }
    is DirNode -> {
        if (typeChange != null) return typeChange.name
        when (state) {
            State.New -> "NewDir"
            State.Deleted -> "DeletedDir"
            State.Kept -> "KeptDir"
        }
    }
}

fun Appendable.printNode(node: Node, diff: Boolean = true, indent: Int = 0) {
    with(node) {
        append("${"    ".repeat(indent)}- `$name`")
        if (diff && (this !is DirNode || state != State.Kept || typeChange != null)) append(" ${stateToString()}")
        if (movedPaths != null) {
            append(" <")
            movedPaths!!.forEach { append(" `$it`") }
        }
        when (this) {
            is FileNode -> {
                if (!diff) append(" `$digest`")
                appendLine()
            }
            is DirNode -> {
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
