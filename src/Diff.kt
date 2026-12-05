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

private fun Node.requireDeleted() {
    when (this) {
        is FileNode -> require(state == FileState.DeletedFile)
        is DirNode -> {
            require(state == DirState.DeletedDir)
            children.forEach(Node::requireDeleted)
        }
    }
}

private const val DEBUG = true // TODO: set to false

/**
 * Compares [oldRoot] with [newRoot] and returns a [DirNode] with the differences.
 * [Node.copiedPaths] is set accordingly if there are copied nodes.
 * Empty directories are ignored in [Node.copiedPaths] (they would otherwise match every other empty directory).
 * Precondition: All the nodes of [oldRoot] have state deleted ([FileState.DeletedFile] or [DirState.DeletedDir]).
 */
fun diff(oldRoot: DirNode, newRoot: DirNode): DirNode = with(SignatureIds()) {
    oldRoot.requireDeleted()
    val oldPathMaps = PathMaps(oldRoot, this)

    fun diffChildren(newDir: DirNode, parent: Path, debugIndent: Int): List<Node> {
        /* TODO: review this fun
         - If the old tree has the same signature at the same path, it is unchanged. It is skipped, and so is everything under it.
         - Otherwise, if the signature exists elsewhere in the old tree, it is a copied directory.
           It is emitted with copiedPaths set to those old paths and no children.
         - Otherwise, the walk descends into it.
           The directory is kept in the result only if something below it copied, and its copiedPaths stays null.
          Walk the new tree top-down; stop descending at the first moved (or unchanged) directory.
        */
        fun debug(message: String) = println("${"|   ".repeat(debugIndent)}$message")
        if (DEBUG) debug(">  `$parent` $newDir")
        return newDir.children.mapNotNull { new ->
            if (DEBUG) debug(">> $new")
            val path = new.path(parent)
            when (new) {
                is FileNode -> {
                    val newSignatureId: Id = new.fileSignatureId()
                    val oldSignatureId: Id? = oldPathMaps.filePathToSignatureId[path]
                    if (oldSignatureId == newSignatureId) return@mapNotNull null // unchanged
                    val node = if (oldPathMaps.dirPathToSignatureId[path] == null)
                        FileNode(new.name, if (oldSignatureId == null) FileState.NewFile else FileState.ChangedFile) else
                        DirNode(new.name, DirState.DirToFile, (oldRoot.find(path) as DirNode).children)
                    node.also { it.copiedPaths = oldPathMaps.fileSignatureIdToPaths[newSignatureId] }
                }
                is DirNode -> run {
                    val old = oldRoot.find(path)
                    val state = when {
                        old == null -> DirState.NewDir
                        oldPathMaps.filePathToSignatureId[path] != null -> DirState.FileToDir
                        else -> DirState.KeptDir
                    }
                    if (new.children.isEmpty()) return@run DirNode(
                        new.name,
                        state,
                        if (state == DirState.NewDir) emptyList() else (old as DirNode).children.map { it },
                    )
                    val newSignatureId: Id = new.dirSignatureId()
                    val oldSignatureId: Id? = oldPathMaps.dirPathToSignatureId[path]
                    if (oldSignatureId == newSignatureId) return@run null // unchanged
                    val copiedPaths: List<Path>? = oldPathMaps.dirSignatureIdToPaths[newSignatureId]
                    if (copiedPaths != null) return@run DirNode(new.name, state, emptyList())
                        .also { it.copiedPaths = copiedPaths }
                    val diffChildren = diffChildren(new, path, debugIndent + 1)
                    if (diffChildren.isEmpty()) null else DirNode(new.name, state, diffChildren)
                }.run {
                    if (this != null && state == DirState.KeptDir && children.isEmpty()) null else this
                }
            }.apply { if (DEBUG) debug("<< $this") }
        }.let { diffChildren ->
            val oldDir = oldRoot.find(parent)
            if (oldDir !is DirNode) return@let diffChildren
            if (DEBUG) debug("adding deleted: diff=${diffChildren.names()} old=${oldDir.children.names()} new=${newDir.children.names()}")
            (diffChildren + oldDir.children.filter { newDir.findChild(it.name) == null }).sortedBy(Node::name)

            /*
            val nodes = diffChildren.toMutableList()
            for (oldChild in oldDir.children) {
                val newChild = newDir.findChild(oldChild.name)
                if (newChild != null) continue
                if (DEBUG) debug("adding: $oldChild")
                nodes.add(oldChild)
            }
            nodes.sortedBy(Node::name)
            |   adding deleted: diff=[f2, sub2] old=[f, sub] new=[f2, sub2]
            |   adding: `f`:DeletedFile
            |   adding: `sub`:DeletedDir:[g]
            |   <  [`f`:DeletedFile, `f2`:NewFile<[/keep/f], `sub`:DeletedDir:[g], `sub2`:NewDir:[]<[/keep/sub]]
             */


        }.apply { if (DEBUG) debug("<  $this") }
    }

    DirNode("", DirState.KeptDir, diffChildren(newRoot, "", 0))
}
