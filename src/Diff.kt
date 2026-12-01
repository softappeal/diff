package ch.softappeal.diff

private typealias Id = Int

/**
 * Both [Node] subtypes get a signature.
 * The signature of [FileNode] is its [FileNode.digest].
 * The signature of [DirNode] are its [DirNode.children] sorted by [Node.name].
 * Signatures are interned to [Id], so comparing two subtrees is constant time.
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
 * There are two maps for each node type.
 * One for the signature to paths and one for the path to signature.
 */
private class PathMaps(root: DirNode, signatureIds: SignatureIds) {
    val fileSignatureIdToPaths = mutableMapOf<Id, MutableList<Path>>()
    val filePathToSignatureId = mutableMapOf<Path, Id>()

    val dirSignatureIdToPaths = mutableMapOf<Id, MutableList<Path>>()
    val dirPathToSignatureId = mutableMapOf<Path, Id>()

    init {
        fun SignatureIds.mapChildren(dirNode: DirNode, parent: Path) {
            for (node in dirNode.children) {
                val path = node.path(parent)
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
 * Compares [oldRoot] with [newRoot] and returns a [DirNode] with the differences.
 * [Node.copiedPaths] is set accordingly if there are copied nodes.
 * Empty directories are ignored in [Node.copiedPaths] (they would otherwise match every other empty directory).
 * Precondition: All the nodes of [oldRoot] have state deleted ([FileState.DeletedFile] or [DirState.DeletedDir]).
 */
fun diff(oldRoot: DirNode, newRoot: DirNode): DirNode {
    fun Node.requireDeleted() = when (this) {
        is FileNode -> require(state == FileState.DeletedFile)
        is DirNode -> {
            require(state == DirState.DeletedDir)
            children.forEach(Node::requireDeleted)
        }
    }
    oldRoot.requireDeleted()

    val signatureIds = SignatureIds()
    val oldPathMaps = PathMaps(oldRoot, signatureIds)

    fun diffChildren(newDir: DirNode, parent: Path, debugIndent: Int): List<Node> {
        fun debug(message: String) = println("${"|   ".repeat(debugIndent)}$message")
        if (DEBUG) debug("diffChildren.enter: parent=`$parent` newDir=$newDir")
        return newDir.children.mapNotNull { new ->
            if (DEBUG) debug("mapNotNull.enter: new=$new")
            val path = new.path(parent)

            fun FileNode.diff(): Node? {
                val newSignatureId: Id = with(signatureIds) { fileSignatureId() }
                val oldSignatureId: Id? = oldPathMaps.filePathToSignatureId[path]
                if (oldSignatureId == newSignatureId) return null // unchanged
                return (
                    if (oldPathMaps.dirPathToSignatureId[path] == null)
                        FileNode(name, if (oldSignatureId == null) FileState.NewFile else FileState.ChangedFile) else
                        DirNode(name, DirState.DirToFile, (oldRoot.find(path) as DirNode).children)
                    ).also { it.copiedPaths = oldPathMaps.fileSignatureIdToPaths[newSignatureId] }
            }

            fun DirNode.diff(): DirNode? { // TODO: review
                /*
                - If the old tree has the same signature at the same path, it is unchanged. It is skipped, and so is everything under it.
                - Otherwise, if the signature exists elsewhere in the old tree, it is a moved directory.
                  It is emitted with movedPaths set to those old paths and no children.
                - Otherwise, the walk descends into it.
                  The directory is kept in the result only if something below it moved, and its movedPaths stays null.
                */
                val old = oldRoot.find(path)
                val dirState = when {
                    old == null -> DirState.NewDir
                    oldPathMaps.filePathToSignatureId[path] != null -> DirState.FileToDir
                    else -> DirState.KeptDir
                }
                if (children.isEmpty()) return DirNode(
                    name,
                    dirState,
                    if (dirState == DirState.NewDir) emptyList() else (old as DirNode).children.map { it },
                ).let { if (it.state == DirState.KeptDir && it.children.isEmpty()) null else it }
                val newSignatureId: Id = with(signatureIds) { dirSignatureId() }
                val oldSignatureId: Id? = oldPathMaps.dirPathToSignatureId[path]
                if (oldSignatureId == newSignatureId) return null // unchanged
                val copiedPaths: List<Path>? = oldPathMaps.dirSignatureIdToPaths[newSignatureId]
                if (copiedPaths != null) return DirNode(name, dirState, emptyList()).also { it.copiedPaths = copiedPaths }
                val diffChildren = diffChildren(this, path, debugIndent + 1) // TODO: if is never taken, add testcase
                return if (diffChildren.isEmpty()) null else DirNode(name, dirState, diffChildren)
            }

            when (new) {
                is FileNode -> new.diff()
                is DirNode -> new.diff()
            }.apply { if (DEBUG) debug("mapNotNull.exit: $this") }
        }.let { diffChildren ->
            val oldDir = oldRoot.find(parent)
            if (oldDir !is DirNode) return@let diffChildren
            if (DEBUG) debug("addDeleted: diff=${diffChildren.names()} old=${oldDir.children.names()} new=${newDir.children.names()}")
            (diffChildren + oldDir.children.filter { newDir.findChild(it.name) == null }).sortedBy(Node::name)
        }.apply { if (DEBUG) debug("diffChildren.exit: $this") }
    }
    return DirNode("", DirState.KeptDir, diffChildren(newRoot, "", 0))
}
