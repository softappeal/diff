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
private class SignatureIds {
    private val digestToSignatureId = mutableMapOf<Digest, Id>()

    fun FileNode.fileSignatureId(): Id = digestToSignatureId.getOrPut(digest) { digestToSignatureId.size }

    private data class Signature(val name: String, val isDir: Boolean, val id: Id)

    private val dirNodeToSignatureId = mutableMapOf<DirNode, Id>()
    private val signaturesToSignatureId = mutableMapOf<List<Signature>, Id>()

    fun DirNode.dirSignatureId(): Id = dirNodeToSignatureId.getOrPut(this) {
        val signatures = children.map { child ->
            when (child) {
                is FileNode -> Signature(child.name, false, child.fileSignatureId())
                is DirNode -> Signature(child.name, true, child.dirSignatureId())
            }
        }
        signaturesToSignatureId.getOrPut(signatures) { signaturesToSignatureId.size }
    }
}

/**
 * Index of a tree by content and by path.
 *
 * There are two maps for each node type: one from signature id to all paths with that content
 * and one from path to signature id. The paths of a signature are in pre-order (parent before children, siblings sorted).
 * The root itself is not indexed, and neither are empty directories: they have the same content
 * and would match each other (but they are part of the signature of their non-empty parent).
 */
private class PathMaps(root: DirNode, signatureIds: SignatureIds) {
    val fileSignatureIdToPaths = mutableMapOf<Id, MutableList<NodePath>>()
    val filePathToSignatureId = mutableMapOf<NodePath, Id>()

    val dirSignatureIdToPaths = mutableMapOf<Id, MutableList<NodePath>>()
    val dirPathToSignatureId = mutableMapOf<NodePath, Id>()

    init {
        fun SignatureIds.mapChildren(dirNode: DirNode, parent: NodePath) {
            for (node in dirNode.children) {
                val path = parent.append(node)
                when (node) {
                    is FileNode -> {
                        val signatureId = node.fileSignatureId()
                        fileSignatureIdToPaths.getOrPut(signatureId) { mutableListOf() }.add(path)
                        filePathToSignatureId[path] = signatureId
                    }
                    is DirNode -> {
                        if (node.children.isEmpty()) continue // empty directories are ignored
                        val signatureId = node.dirSignatureId()
                        dirSignatureIdToPaths.getOrPut(signatureId) { mutableListOf() }.add(path)
                        dirPathToSignatureId[path] = signatureId
                        mapChildren(node, path)
                    }
                }
            }
        }
        signatureIds.mapChildren(root, "")
    }
}

private const val DEBUG = false

/**
 * Compares [oldRoot] with [newRoot] and returns the differences as a tree.
 * Nodes are matched by path; there is no rename detection, but moved and copied content is reported
 * with [Node.copiedPaths].
 *
 * ## Result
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
 * ## Copies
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
 * ## Details
 * - Only structure, names and digests of [newRoot] are used; the states of its nodes are ignored.
 * - Time and memory are roughly linear in the size of both trees (plus sorting of the children).
 *   The implementation is recursive, so the depth of the trees is limited by the stack size.
 * - The result shares [Node] instances of [oldRoot] (the deleted nodes). Without [expandDeleted] deleted directories
 *   are new childless instances, only the deleted files are shared.
 *
 * ## Example
 * Old tree `/a/x` (digest 1), `/b/x` (digest 1); new tree `/a/x` (digest 1), `/c/y` (digest 1):
 * ```
 * - ``
 *     - `b` DeletedDir
 *     - `c` NewDir
 *         - `y` NewFile < `/a/x` `/b/x`
 * ```
 * (`/a` is unchanged and therefore omitted.)
 *
 * @param oldRoot the old tree; all its nodes must have state [FileState.DeletedFile] or [DirState.DeletedDir]
 * @param newRoot the new tree; all its files must have a non-empty digest
 * @param expandDeleted `false`: deleted directories and [DirState.DirToFile] nodes have no children (compact, for display);
 *   `true`: they contain the whole old subtree (for processing per file, e.g. a patch or a sync plan).
 *   The example above would then list `x` below `b`. Copies and all other nodes are the same in both modes.
 */
fun diff(oldRoot: DirNode, newRoot: DirNode, expandDeleted: Boolean = false): DirNode {
    fun Node.requireDeleted() = when (this) {
        is FileNode -> require(state == FileState.DeletedFile)
        is DirNode -> {
            require(state == DirState.DeletedDir)
            children.forEach(Node::requireDeleted)
        }
    }
    oldRoot.requireDeleted()

    fun Node.withoutChildren() = if (this is DirNode && children.isNotEmpty()) DirNode(name, state, emptyList()) else this
    fun Node.reportedDeleted() = if (expandDeleted) this else withoutChildren()

    val signatureIds = SignatureIds()
    val oldPathMaps = PathMaps(oldRoot, signatureIds)

    /** [oldDir] is the node of the old tree at [parent]; it's passed down to avoid searching from the root each time */
    fun diffChildren(newDir: DirNode, oldDir: DirNode?, parent: NodePath, debugIndent: Int): List<Node> {
        fun debug(message: String) = println("${"|   ".repeat(debugIndent)}$message")
        if (DEBUG) debug("diffChildren.enter: parent=`$parent` newDir=$newDir")
        return newDir.children.mapNotNull { new ->
            if (DEBUG) debug("mapNotNull.enter: new=$new")
            val path = parent.append(new)
            val old = oldDir?.findChild(new.name)

            fun FileNode.diff(): Node? {
                val newSignatureId: Id = with(signatureIds) { fileSignatureId() }
                val oldSignatureId: Id? = oldPathMaps.filePathToSignatureId[path]
                if (oldSignatureId == newSignatureId) return null // unchanged
                return (
                    if (old is DirNode)
                        DirNode(name, DirState.DirToFile, if (expandDeleted) old.children else emptyList()) else
                        FileNode(name, if (oldSignatureId == null) FileState.NewFile else FileState.ChangedFile)
                    ).also { it.copiedPaths = oldPathMaps.fileSignatureIdToPaths[newSignatureId] }
            }

            fun DirNode.diff(): DirNode? {
                val dirState = when {
                    old == null -> DirState.NewDir
                    oldPathMaps.filePathToSignatureId[path] != null -> DirState.FileToDir
                    else -> DirState.KeptDir
                }
                if (children.isEmpty()) {
                    val oldChildren = (old as? DirNode)?.children ?: emptyList()
                    if (dirState == DirState.KeptDir && oldChildren.isEmpty()) return null // empty dir stays empty
                    return DirNode(name, dirState, oldChildren.map { it.reportedDeleted() }) // the old children are deleted
                }
                val newSignatureId: Id = with(signatureIds) { dirSignatureId() }
                val oldSignatureId: Id? = oldPathMaps.dirPathToSignatureId[path]
                if (oldSignatureId == newSignatureId) return null // unchanged
                val copiedPaths: List<NodePath>? = oldPathMaps.dirSignatureIdToPaths[newSignatureId]
                // for a new directory, the copy covers the whole content; a kept directory must also list its own changes
                if (copiedPaths != null && dirState != DirState.KeptDir) return DirNode(name, dirState, emptyList())
                    .also { it.copiedPaths = copiedPaths }
                val changed = diffChildren(this, old as? DirNode, path, debugIndent + 1)
                check(changed.isNotEmpty()) { "signatures of `$path` differ but no child differs" }
                return DirNode(name, dirState, changed).also { it.copiedPaths = copiedPaths }
            }

            when (new) {
                is FileNode -> new.diff()
                is DirNode -> new.diff()
            }.apply { if (DEBUG) debug("mapNotNull.exit: $this") }
        }.let { changed ->
            if (oldDir !is DirNode) return@let changed
            if (DEBUG) debug("addDeleted: changed=${changed.names()} old=${oldDir.children.names()} new=${newDir.children.names()}")
            (changed + oldDir.children.filter { newDir.findChild(it.name) == null }.map { it.reportedDeleted() })
                .sortedBy(Node::name)
        }.apply { if (DEBUG) debug("diffChildren.exit: $this") }
    }
    return DirNode("", DirState.KeptDir, diffChildren(newRoot, oldRoot, "", 0))
}
