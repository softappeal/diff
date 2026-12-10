package ch.softappeal.diff

import kotlin.io.encoding.Base64

/**
 * Content hash of a file.
 * Wraps a [ByteArray] to get value semantics: two digests are equal if their [bytes] are equal,
 * so a [Digest] can be used as a map key. [toString] returns the Base64 encoding.
 * The hash algorithm doesn't matter here; only equality is used.
 */
class Digest(val bytes: ByteArray) {
    override fun hashCode() = bytes.contentHashCode()
    override fun equals(other: Any?) = other is Digest && bytes.contentEquals(other.bytes)
    override fun toString() = Base64.encode(bytes)
}

// placeholder for nodes without content (e.g. results of diff); not accepted as input of diff
private val NO_DIGEST = Digest(byteArrayOf())

/** Separator of the node names in a [NodePath]. Must not occur in a [Node.name]. */
const val DIR_SEP = '/'

/**
 * Path of a node below the root, built by [append]: every node name is preceded by [DIR_SEP], e.g. `/dir/file`.
 * The path of the root itself is the empty string.
 */
typealias NodePath = String

/** Gets the last component of a [NodePath]. */
fun NodePath.name(): String = substring(lastIndexOf(DIR_SEP) + 1)

/** Appends [Node.name] (the root has the path `""`). */
fun NodePath.append(node: Node): NodePath = "$this$DIR_SEP${node.name}"

/**
 * Node of a file tree: either a [FileNode] or a [DirNode].
 * @property name name of the node without [DIR_SEP]; the root has the empty name
 */
sealed class Node(val name: String) {
    init {
        require(!name.contains(DIR_SEP)) { "node name `$name` must not contain `$DIR_SEP`" }
    }

    /**
     * Only set by [diff]: the paths in the old tree whose content is identical to the content of this node.
     * `null` means that there is no such path.
     */
    var copiedPaths: List<NodePath>? = null

    /**
     * Returns the node at [path] relative to this node or `null` if there is none.
     * Empty path segments are ignored, so `""`, `"/"` and `"a//b"` are valid; a leading [DIR_SEP] is optional.
     * Returns `null` if a segment other than the last one is not a [DirNode].
     */
    fun find(path: NodePath): Node? {
        var node = this
        for (p in path.split(DIR_SEP)) {
            if (p.isEmpty()) continue
            node = (node as? DirNode)?.findChild(p) ?: return null
        }
        return node
    }

    /** Helper for the `toString` of subclasses; [data] is the subclass specific part. */
    fun toString(data: String) = "`$name`:$data${if (copiedPaths != null) "<$copiedPaths" else ""}"
}

/** Returns the names of the nodes as a string, e.g. `[a, b]`; useful for debugging. */
fun List<Node>.names() = map(Node::name).toString()

/** State of a [FileNode]; in a diff relative to the old tree. */
enum class FileState {
    /** The file exists only in the new tree. */
    NewFile,

    /** The file exists only in the old tree. Every node of the old tree given to [diff] must have this state. */
    DeletedFile,

    /** The file exists in both trees but its [FileNode.digest] differs. */
    ChangedFile,
}

/**
 * A file.
 * @property digest content of the file; [diff] requires it to be non-empty
 */
class FileNode(name: String, val state: FileState, var digest: Digest) : Node(name) {
    /** Creates a file without content; used for the files in the result of [diff]. */
    constructor(name: String, state: FileState) : this(name, state, NO_DIGEST)

    override fun toString() = toString(state.name)
}

/** State of a [DirNode]; in a diff relative to the old tree. */
enum class DirState {
    /** The directory exists only in the new tree. */
    NewDir,

    /**
     * The directory exists only in the old tree. Every directory of the old tree given to [diff] must have this state.
     * In the result of [diff] it has no children unless `expandDeleted` is set.
     */
    DeletedDir,

    /** The directory exists in both trees; its [DirNode.children] contain the differences. */
    KeptDir,

    /** A file in the old tree has been replaced by a directory in the new tree. */
    FileToDir,

    /** A directory in the old tree has been replaced by a file in the new tree; [diff] reports it without children unless `expandDeleted`. */
    DirToFile,
}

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

/**
 * A directory.
 * @property children strictly sorted by [Node.name] (so names are unique); the names must not be empty
 */
class DirNode(name: String, val state: DirState, val children: List<Node>) : Node(name) {
    init {
        require(children.isStrictSortedByName())
    }

    /** Returns the child with the given [name] or `null`; binary search, so O(log n). */
    fun findChild(name: String): Node? {
        val c = children.binarySearch { it.name.compareTo(name) }
        return if (c >= 0) children[c] else null
    }

    override fun toString() = toString("$state:${children.names()}")
}

/**
 * Prints [node] and its descendants as a Markdown list, one line per node, indented by 4 spaces per level:
 * ```
 * - `name` State < `copiedPath1` `copiedPath2`
 * ```
 * With [diff] the state is printed (not for [DirState.KeptDir]) and the digest of files is omitted.
 * Without [diff] no state is printed but the digest of files is.
 * The list of [Node.copiedPaths] is printed in both modes if present.
 */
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
