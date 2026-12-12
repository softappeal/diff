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
 * One instance must be used for all trees that are compared. Results are cached per [DirNode] instance.
 * The state of a node and its [Node.copiedPaths] are not part of its signature.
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
 * The paths are in pre-order (parent before children, siblings sorted).
 * The root itself is not indexed, and neither are empty directories: they have the same content
 * and would match each other (but they are part of the signature of their non-empty parent).
 */
private class Index(root: DirNode, signatures: Signatures) {
    val fileIdToPaths = mutableMapOf<Id, MutableList<NodePath>>()
    val dirIdToPaths = mutableMapOf<Id, MutableList<NodePath>>()

    init {
        fun addChildren(dir: DirNode, parent: NodePath) {
            for (node in dir.children) {
                val path = parent.append(node)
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

/**
 * Compares [oldRoot] with [newRoot] and returns the differences as a tree.
 * Nodes are matched by path; there is no rename detection, but moved and copied content is reported with [Node.copiedPaths].
 *
 * ### Result
 * The result is a [DirNode] with the empty name and state [DirState.KeptDir]. It only contains nodes that differ;
 * unchanged files and directories are omitted, so equal trees give a root without children.
 * - A file only in [newRoot] is [FileState.NewFile], a file with a different digest is [FileState.ChangedFile].
 * - A directory only in [newRoot] is [DirState.NewDir]; its children are the new nodes below it.
 * - A directory in both trees that contains differences is [DirState.KeptDir]; its children are the differences.
 * - A node only in [oldRoot] is reported with its state `Deleted*`. By default, a deleted directory is a
 *   [DirState.DeletedDir] without children: its old content is not listed (look it up in [oldRoot] by path if needed).
 *   With [expandDeleted] the whole old subtree is listed below it.
 * - A file replaced by a directory is [DirState.FileToDir], its children are the new nodes of the directory.
 *   A directory replaced by a file is [DirState.DirToFile]; like a deleted directory it has no children,
 *   or with [expandDeleted] the old (deleted) nodes of the directory.
 * - The children of every [DirNode] are strictly sorted by name; deleted nodes are merged in.
 *
 * ### Copies
 * [Node.copiedPaths] lists all paths of [oldRoot] with the same content as the reported node
 * (same digest for a file; same names, types, digests and empty directories for a directory).
 * The sources may be deleted, changed or unchanged nodes, so moves, renames and copies all look the same.
 * The paths are in pre-order of [oldRoot]. If there is no such path, [Node.copiedPaths] is `null`.
 * - A [DirState.NewDir] or [DirState.FileToDir] that is a copy has no children, because the copy covers its whole content.
 * - A [DirState.KeptDir] is always listed with its own differences, even if it also matches another directory.
 *   Then [Node.copiedPaths] is additional information; the other directory may even be one of its own descendants.
 * - Empty directories never have [Node.copiedPaths] (they would match every other empty directory).
 *   An empty directory is only reported as new, deleted or replaced; for a replacement by a file the result has no children.
 *
 * ### Details
 * - Only structure, names and digests of [newRoot] are used; the states of its nodes are ignored.
 * - Time and memory are roughly linear in the size of both trees (plus sorting of the children).
 *   The implementation is recursive, so the depth of the trees is limited by the stack size.
 * - The result shares [Node] instances of [oldRoot] (the deleted nodes). Without [expandDeleted] deleted directories
 *   are new childless instances, only the deleted files are shared.
 *
 * @param oldRoot the old tree; all its nodes must have state [FileState.DeletedFile] or [DirState.DeletedDir]
 * @param newRoot the new tree; all its files must have a non-empty digest
 * @param expandDeleted `false`: deleted directories and [DirState.DirToFile] nodes have no children (compact, for display);
 *   `true`: they contain the whole old subtree (for processing per file, e.g. a patch or a sync plan).
 */
fun diff(oldRoot: DirNode, newRoot: DirNode, expandDeleted: Boolean = false): DirNode {
    oldRoot.requireDeleted()
    val signatures = Signatures()
    return DirNode(
        "",
        DirState.KeptDir,
        Differ(signatures, Index(oldRoot, signatures), expandDeleted)
            .diffChildren(oldRoot, newRoot, "", 0),
    )
}

private const val DEBUG = false

/** Computes the differences of the children of two directories; see [diff]. */
private class Differ(private val signatures: Signatures, private val oldIndex: Index, private val expandDeleted: Boolean) {
    /** Without [expandDeleted], a deleted directory is reported without its old content. */
    private fun Node.expandDeleted(): Node =
        if (expandDeleted || this !is DirNode || children.isEmpty()) this else DirNode(name, DirState.DeletedDir, emptyList())

    /** [oldDir] is the node of the old tree at [parent] (`null` if there is none, or it's a file). */
    fun diffChildren(oldDir: DirNode?, newDir: DirNode, parent: NodePath, debugIndent: Int): List<Node> {
        fun debug(message: String) = println("${"|   ".repeat(debugIndent)}$message")
        if (DEBUG) debug("> parent=`$parent` oldDir=$oldDir newDir=$newDir")
        val changed: List<Node> = newDir.children.mapNotNull { new: Node ->
            val old: Node? = oldDir?.findChild(new.name)
            if (DEBUG) debug(">> old=$old new=$new")
            when (new) {
                is FileNode -> diffFile(old, new)
                is DirNode -> diffDir(old, new, parent.append(new), debugIndent)
            }.apply { if (DEBUG) debug("<< $this") }
        }
        return run {
            if (oldDir !is DirNode) return@run changed
            val deleted: List<Node> = oldDir.children.filter { newDir.findChild(it.name) == null }.map { it.expandDeleted() }
            if (DEBUG) debug("changed=${changed.names()} deleted=${deleted.names()}")
            (changed + deleted).sortedBy(Node::name)
        }.apply { if (DEBUG) debug("< $this") }
    }

    private fun diffFile(old: Node?, newFile: FileNode): Node? {
        val newFileId: Id = signatures.fileId(newFile)
        if (old is FileNode && signatures.fileId(old) == newFileId) return null // unchanged
        return when (old) {
            null -> FileNode(newFile.name, FileState.NewFile)
            is FileNode -> FileNode(newFile.name, FileState.ChangedFile)
            is DirNode -> DirNode(newFile.name, DirState.DirToFile, if (expandDeleted) old.children else emptyList())
        }.apply { copiedPaths = oldIndex.fileIdToPaths[newFileId] }
    }

    private fun diffDir(old: Node?, newDir: DirNode, path: NodePath, debugIndent: Int): DirNode? {
        val state: DirState = when (old) {
            null -> DirState.NewDir
            is FileNode -> DirState.FileToDir
            is DirNode -> DirState.KeptDir
        }
        if (newDir.children.isEmpty()) {
            val oldChildren: List<Node> = (old as? DirNode)?.children.orEmpty()
            if (state == DirState.KeptDir && oldChildren.isEmpty()) return null // empty dir stays empty
            return DirNode(newDir.name, state, oldChildren.map { it.expandDeleted() }) // the old children are deleted
        }
        val newDirId: Id = signatures.dirId(newDir)
        if (old is DirNode && signatures.dirId(old) == newDirId) return null // unchanged
        val copiedPaths: List<NodePath>? = oldIndex.dirIdToPaths[newDirId]
        // a copied new directory is covered by its copy; a kept directory always lists its own changes
        val changed: List<Node> = if (copiedPaths != null && state != DirState.KeptDir) emptyList() else {
            diffChildren(old as? DirNode, newDir, path, debugIndent + 1)
                .apply { check(isNotEmpty()) { "signatures of `$path` differ but no child differs" } }
        }
        return DirNode(newDir.name, state, changed).apply { this.copiedPaths = copiedPaths }
    }
}

private fun Node.requireDeleted(): Unit = when (this) {
    is FileNode -> require(state == FileState.DeletedFile)
    is DirNode -> {
        require(state == DirState.DeletedDir)
        children.forEach(Node::requireDeleted)
    }
}
