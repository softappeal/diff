package ch.softappeal.diff

// TODO: implement distinction between move and rename of dir/files?

private typealias Id = Int // TODO: check for overflows, Long?

/**
 * Each [Node] gets a signature. [Node.name] is not part of it, so a rename counts as a move.
 * Signatures are interned to [Id], so comparing two subtrees is constant time.
 */
private class Ids {
    private val digestToId = mutableMapOf<Digest, Id>()

    fun FileNode.id(): Id = digestToId.getOrPut(digest) { digestToId.size }

    private data class Signature(val name: String, val isDir: Boolean, val id: Id)

    private val signaturesToId = mutableMapOf<List<Signature>, Id>()
    private val dirNodeToId = mutableMapOf<DirNode, Id>()

    fun DirNode.id(): Id = dirNodeToId.getOrPut(this) {
        val signatures = children.map { child ->
            when (child) {
                is FileNode -> Signature(child.name, false, child.id())
                is DirNode -> Signature(child.name, true, child.id())
            }
        }
        signaturesToId.getOrPut(signatures) { signaturesToId.size }
    }
}

private fun Node.path(parent: Path): Path = "$parent$DIR_SEP$name"

/** There are two maps for each node type: one for the paths of the node itself and one for the paths of its children. */ // TODO: is comment ok?
private class PathMaps(node: DirNode, ids: Ids) {
    val dirIdToPaths = mutableMapOf<Id, MutableList<Path>>()
    val dirPathToId = mutableMapOf<Path, Id>()

    val fileIdToPaths = mutableMapOf<Id, MutableList<Path>>()
    val filePathToId = mutableMapOf<Path, Id>()

    init {
        fun Ids.map(dir: DirNode, path: Path) {
            for (child in dir.children) {
                val path = child.path(path)
                when (child) {
                    is FileNode -> {
                        val id = child.id()
                        fileIdToPaths.getOrPut(id) { mutableListOf() }.add(path)
                        filePathToId[path] = id
                    }
                    is DirNode -> {
                        if (child.children.isNotEmpty()) { // TODO: it seems to work without this if, add a test case. why?
                            val id = child.id()
                            dirIdToPaths.getOrPut(id) { mutableListOf() }.add(path)
                            dirPathToId[path] = id
                        }
                        map(child, path) // TODO: bug? should be moved into if? add testcase
                    }
                }
            }
        }
        ids.map(node, "")
    }
}

/* TODO
The new tree is walked top-down. For each non-empty directory:
- If the old tree has the same signature at the same path, it is unchanged. It is skipped, and so is everything under it.
- Otherwise, if the signature exists elsewhere in the old tree, it is a moved directory.
  It is emitted with movedPaths set to those old paths and no children.
- Otherwise, the walk descends into it.
  The directory is kept in the result only if something below it moved, and its movedPaths stays null.

 // Walk the new tree top-down; stop descending at the first moved (or unchanged) directory.

nodes that change type are handled:
The old tree is indexed with separate maps for files (fileDigestByPath) and directories (dirSignatureByPath).
If /x was a file in the old tree and is a directory in the new one, the "unchanged" lookup for directories finds nothing at /x.
So the new directory is not skipped as unchanged, and the walk either matches it as a moved directory or descends into it.
The same holds the other way round for a directory that became a file.
A parent directory's signature includes the isDirectory flag for each child,
so a type change inside a directory makes its signature different, as it should.
 */
/**
 * Compares the trees [old] and [new] and returns a tree that describes the moved nodes of [new].
 *
 * The result has the name of [new]. It contains the moved nodes, which have [Node.movedPaths] set,
 * and their ancestor directories, which have it set to null. Everything else is left out. A moved
 * directory is returned without children.
 *
 * Details:
 * - A node that exists unchanged at the same path in [old] is not a move, and nothing inside it is reported.
 * - A node whose type changed (file to directory or vice versa) is new at its path, so it is never "unchanged".
 *   It can still be reported as a move if its content matches nodes of the same type elsewhere in [old].
 * - Empty directories are ignored (they would otherwise match every other empty directory).
 * - Only the topmost moved node is reported, not nodes inside a moved directory.
 * - A copy is reported like a move, even if the original still exists unchanged.
 */
fun move(old: DirNode, new: DirNode): DirNode = with(Ids()) {
    with(PathMaps(old, this)) {
        fun moved(dir: DirNode, path: Path): List<Node> = dir.children.mapNotNull { child ->
            val path = child.path(path)
            // TODO: why twice toList below?
            when (child) {
                is FileNode -> {
                    val id = child.id()
                    if (filePathToId[path] == id) return@mapNotNull null // unchanged
                    val paths = fileIdToPaths[id] ?: return@mapNotNull null
                    FileNode(child.name, FileState.NewFile).also { it.movedPaths = paths.toList() }
                }
                is DirNode -> {
                    if (child.children.isEmpty()) return@mapNotNull null
                    val id = child.id()
                    if (dirPathToId[path] == id) return@mapNotNull null // unchanged
                    val paths = dirIdToPaths[id]
                    if (paths != null) {
                        DirNode(child.name, DirState.NewDir, emptyList()).also { it.movedPaths = paths.toList() }
                    } else {
                        val moved = moved(child, path)
                        if (moved.isEmpty()) null else DirNode(child.name, DirState.NewDir, moved)
                    }
                }
            }
        }
        DirNode("", DirState.KeptDir, moved(new, ""))
    }
}

private fun DirNode.createChildren(new: Boolean) = buildList {
    children.forEach { addChild(it, new) }
}

private fun MutableList<Node>.addChild(node: Node, new: Boolean) {
    add(when (node) {
        is FileNode -> FileNode(node.name, if (new) FileState.NewFile else FileState.DeletedFile)
        is DirNode -> DirNode(node.name, if (new) DirState.NewDir else DirState.DeletedDir, node.createChildren(new))
    })
}

fun diff(old: DirNode, new: DirNode): DirNode {
    fun diffChildren(oldDir: DirNode, newDir: DirNode): List<Node> = buildList {
        fun Iterator<Node>.nextOrNull() = if (hasNext()) next() else null
        val oldIter = oldDir.children.iterator()
        val newIter = newDir.children.iterator()
        var old = oldIter.nextOrNull()
        var new = newIter.nextOrNull()
        while (true) {
            val compareTo = when {
                old == null -> if (new == null) return@buildList else 1
                new == null -> -1
                else -> old.name.compareTo(new.name)
            }
            when {
                compareTo == 0 -> {
                    when (old!!) {
                        is FileNode -> when (new!!) {
                            is FileNode -> if (old.digest == new.digest) null else FileNode(new.name, FileState.ChangedFile)
                            is DirNode -> DirNode(new.name, DirState.FileToDir, new.createChildren(true))
                        }
                        is DirNode -> when (new!!) {
                            is FileNode -> DirNode(old.name, DirState.DirToFile, old.createChildren(false))
                            is DirNode -> DirNode(new.name, DirState.KeptDir, diffChildren(old, new))
                        }
                    }?.let { add(it) }
                    old = oldIter.nextOrNull()
                    new = newIter.nextOrNull()
                }
                compareTo < 0 -> {
                    addChild(old!!, false)
                    old = oldIter.nextOrNull()
                }
                else -> {
                    addChild(new!!, true)
                    new = newIter.nextOrNull()
                }
            }
        }
    }
    return DirNode("", DirState.KeptDir, diffChildren(old, new))
}

fun Node.prune(): Node = when (this) {
    is FileNode -> this
    is DirNode -> DirNode(
        name,
        state,
        children.map { it.prune() }.filterNot { it is DirNode && it.state == DirState.KeptDir && it.children.isEmpty() },
    )
}
