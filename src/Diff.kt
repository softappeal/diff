package ch.softappeal.diff

private typealias Id = Int

/**
 * Content identity of nodes.
 *
 * Both [Node] subtypes get a signature; two nodes have the same signature if and only if they have the same content:
 * - The signature of a [FileNode] is its [FileNode.digest].
 * - The signature of a [DirNode] is the list of its [DirNode.children], each with its [Node.name], its type (file or dir)
 *   and its own signature id. Empty directories are part of the signature of their parent.
 *
 * Signatures are interned to an [Id], so comparing two subtrees is constant time.
 * File ids and directory ids are numbered independently; they must only be compared with ids of the same node type.
 * One instance must be used for all trees that are compared.
 */
private class Signatures {
    private val digestToId = mutableMapOf<Digest, Id>()

    fun fileId(file: FileNode): Id = digestToId.getOrPut(file.digest) { digestToId.size }

    private data class Signature(val name: String, val isDir: Boolean, val id: Id)

    private val dirToId = mutableMapOf<DirNode, Id>()
    private val signaturesToId = mutableMapOf<List<Signature>, Id>()

    fun dirId(dir: DirNode): Id = dirToId.getOrPut(dir) {
        val signatures = dir.children.map { child ->
            when (child) {
                is FileNode -> Signature(child.name, false, fileId(child))
                is DirNode -> Signature(child.name, true, dirId(child))
            }
        }
        signaturesToId.getOrPut(signatures) { signaturesToId.size }
    }
}

/**
 * Index of a tree by content: for each node type a map from signature id to all paths with that content.
 *
 * The root itself is not indexed, and neither are empty directories: they have the same content
 * and would match each other (but they are part of the signature of their non-empty parent).
 */
private class Index(root: DirNode, signatures: Signatures) {
    val fileIdToPaths = mutableMapOf<Id, MutableList<NodePath>>()
    val dirIdToPaths = mutableMapOf<Id, MutableList<NodePath>>()

    init {
        fun addChildren(dir: DirNode, parent: NodePath) {
            for (node in dir.children) {
                val path = parent.appendName(node.name)
                when (node) {
                    is FileNode -> fileIdToPaths.getOrPut(signatures.fileId(node)) { mutableListOf() }.add(path)
                    is DirNode -> {
                        if (node.children.isEmpty()) continue // empty directories are ignored
                        dirIdToPaths.getOrPut(signatures.dirId(node)) { mutableListOf() }.add(path)
                        addChildren(node, path)
                    }
                }
            }
        }
        addChildren(root, "")
    }
}

/** @property copiedPaths the paths in the old tree whose content is identical to the content of this node */
sealed class Diff(val name: String, val copiedPaths: List<NodePath>?) {
    fun toString(data: String) = "${name.ifEmpty { ROOT }}:$data${if (copiedPaths != null) "<$copiedPaths" else ""}"
}

enum class FileState { NewFile, DeletedFile, ChangedFile }

class FileDiff(name: String, val state: FileState, copiedPaths: List<NodePath>?) : Diff(name, copiedPaths) {
    override fun toString() = toString(state.name)
}

enum class DirState { NewDir, DeletedDir, KeptDir, FileToDir, DirToFile }

private fun List<Diff>.names() = map(Diff::name)

class DirDiff(
    name: String, val state: DirState, val children: List<Diff>, copiedPaths: List<NodePath>?,
) : Diff(name, copiedPaths) {
    override fun toString() = toString("$state${children.names()}")
}

private fun Appendable.printDiff(diff: Diff, indent: Int): Unit = with(diff) {
    fun copiedPaths() {
        if (copiedPaths == null) return
        append(" <")
        copiedPaths.forEach { append(" `$it`") }
    }
    append("${"    ".repeat(indent)}- ${if (name.isEmpty()) ROOT else "`$name`"}")
    when (this) {
        is FileDiff -> {
            append(" $state")
            copiedPaths()
            appendLine()
        }
        is DirDiff -> {
            if (state != DirState.KeptDir) append(" $state")
            copiedPaths()
            appendLine()
            children.forEach { printDiff(it, indent + 1) }
        }
    }
}

/**
 * Compares [oldRoot] with [newRoot] and returns the differences as a tree.
 * Nodes are matched by path; there is no rename detection, but moved and copied content is reported with [Diff.copiedPaths].
 *
 * ### Result
 * The result is a [DirDiff] with the empty name and state [DirState.KeptDir]. It only contains nodes that differ;
 * unchanged files and directories are omitted, so equal trees give a root without children.
 * - A file only in [newRoot] is [FileState.NewFile], a file with a different digest is [FileState.ChangedFile].
 * - A directory only in [newRoot] is [DirState.NewDir]; its children are the new nodes below it.
 * - A directory in both trees that contains differences is [DirState.KeptDir]; its children are the differences.
 * - A node only in [oldRoot] is reported with its state `Deleted*`. A deleted directory is a
 *   [DirState.DeletedDir] without children: its old content is not listed (look it up in [oldRoot] by path if needed).
 *   With [expandDeleted] the whole old subtree is listed below it.
 * - A file replaced by a directory is [DirState.FileToDir], its children are the new nodes of the directory.
 *   A directory replaced by a file is [DirState.DirToFile]; like a deleted directory it has no children,
 *   or with [expandDeleted] the old (deleted) nodes of the directory.
 * - The children of every [DirDiff] are strictly sorted by name; deleted nodes are merged in.
 *
 * ### Copies
 * [Diff.copiedPaths] lists all paths of [oldRoot] with the same content as the reported node
 * (same digest for a file; same names, types, digests and empty directories for a directory).
 * The sources may be deleted, changed or unchanged nodes, so moves, renames and copies all look the same.
 * The paths are in pre-order of [oldRoot]. If there is no such path, [Diff.copiedPaths] is `null`.
 * - A [DirState.NewDir] or [DirState.FileToDir] that is a copy has no children, because the copy covers its whole content.
 * - A [DirState.KeptDir] is always listed with its own differences, even if it also matches another directory.
 *   Then [Diff.copiedPaths] is additional information; the other directory may even be one of its own descendants.
 * - Empty directories never have [Diff.copiedPaths] (they would match every other empty directory).
 *   An empty directory is only reported as new, deleted or replaced; for a replacement by a file the result has no children.
 *
 * @param expandDeleted `false`: deleted directories and [DirState.DirToFile] nodes have no children (compact, for display);
 *   `true`: they contain the whole old subtree (for processing per file, e.g. a patch or a sync plan).
 */
fun diff(oldRoot: DirNode, newRoot: DirNode, expandDeleted: Boolean): DirDiff {
    val signatures = Signatures()
    return DirDiff(
        "",
        DirState.KeptDir,
        Differ(signatures, Index(oldRoot, signatures), expandDeleted)
            .diffChildren(oldRoot, newRoot, "", 0),
        null,
    )
}

private const val DEBUG = false

private class Differ(private val signatures: Signatures, private val oldIndex: Index, private val expandDeleted: Boolean) {
    fun List<Node>.expandDeleted(): List<Diff> = map {
        when (it) {
            is FileNode -> FileDiff(it.name, FileState.DeletedFile, null)
            is DirNode -> DirDiff(
                it.name, DirState.DeletedDir, if (expandDeleted) it.children.expandDeleted() else emptyList(), null
            )
        }
    }

    fun diffChildren(oldDir: DirNode?, newDir: DirNode, parent: NodePath, debugIndent: Int): List<Diff> {
        fun debug(message: String) = println("${"|   ".repeat(debugIndent)}$message")
        if (DEBUG) debug("> parent=${parent.ifEmpty { ROOT }} oldDir=$oldDir newDir=$newDir")
        val children = newDir.children.mapNotNull { new ->
            val old = oldDir?.findChild(new.name)
            if (DEBUG) debug(">> old=$old new=$new")
            when (new) {
                is FileNode -> diffFile(old, new)
                is DirNode -> diffDir(old, new, parent.appendName(new.name), debugIndent)
            }.apply { if (DEBUG) debug("<< $this") }
        }
        return run {
            if (oldDir !is DirNode) return@run children
            val deleted = oldDir.children.filter { newDir.findChild(it.name) == null }.expandDeleted()
            if (DEBUG) debug("children=${children.names()} deleted=${deleted.names()}")
            (children + deleted).sortedBy(Diff::name)
        }.apply { if (DEBUG) debug("< $this") }
    }

    private fun diffFile(old: Node?, newFile: FileNode): Diff? {
        val newFileId = signatures.fileId(newFile)
        if (old is FileNode && signatures.fileId(old) == newFileId) return null // unchanged
        val copiedPaths = oldIndex.fileIdToPaths[newFileId]
        return when (old) {
            null -> FileDiff(newFile.name, FileState.NewFile, copiedPaths)
            is FileNode -> FileDiff(newFile.name, FileState.ChangedFile, copiedPaths)
            is DirNode -> DirDiff(
                newFile.name, DirState.DirToFile, if (expandDeleted) old.children.expandDeleted() else emptyList(), copiedPaths
            )
        }
    }

    private fun diffDir(old: Node?, newDir: DirNode, path: NodePath, debugIndent: Int): DirDiff? {
        val newDirId = signatures.dirId(newDir)
        if (old is DirNode && signatures.dirId(old) == newDirId) return null // unchanged
        val copiedPaths = oldIndex.dirIdToPaths[newDirId]
        val children = if (copiedPaths != null && old !is DirNode) emptyList() else diffChildren(
            old as? DirNode, newDir, path, debugIndent + 1
        )
        return DirDiff(
            newDir.name,
            when (old) {
                null -> DirState.NewDir
                is FileNode -> DirState.FileToDir
                is DirNode -> DirState.KeptDir
            },
            children,
            copiedPaths,
        )
    }
}

fun Appendable.printDiff(oldRoot: DirNode, newRoot: DirNode, expandDeleted: Boolean) {
    printDiff(diff(oldRoot, newRoot, expandDeleted), 0)
}
