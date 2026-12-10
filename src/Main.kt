package ch.softappeal.diff

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

interface DigestAlgorithm {
    val length: Int
    fun digest(bytes: ByteArray): ByteArray
}

expect fun DigestAlgorithm(name: String): DigestAlgorithm

abstract class FilePath(private val path: NodePath) {
    override fun toString() = path
    val name get() = path.name()
    abstract fun exists(): Boolean
    abstract fun delete()
    abstract fun isFile(): Boolean
    abstract fun isDir(): Boolean
    abstract fun readBytes(): ByteArray
    abstract fun writeBytes(bytes: ByteArray)
    abstract fun forEachEntry(entry: (path: FilePath) -> Unit)
}

expect fun filePath(path: NodePath): FilePath

private const val VERSION = "<unknown>" // will be set to actual version by build script

/** Creates a node tree from the filesystem starting at [rootDir]. */
private fun createNode(rootDir: FilePath, digestAlgorithm: DigestAlgorithm) = runBlocking(Dispatchers.Default) {
    fun DirNode(name: String, parentDir: FilePath): DirNode = DirNode(
        name,
        DirState.DeletedDir,
        buildList {
            parentDir.forEachEntry { path ->
                add(when {
                    path.isFile() -> FileNode(path.name, FileState.DeletedFile).apply {
                        launch { digest = Digest(digestAlgorithm.digest(path.readBytes())) }
                    }
                    path.isDir() -> DirNode(path.name, path)
                    else -> error("path `$path` is not a regular file or directory; it's probably a symlink or special file")
                })
            }
        }.sortedBy(Node::name),
    )
    DirNode("", rootDir)
}

private fun Appendable.tool(rootPath: NodePath, digestName: String, snapshotPath: NodePath, expandDeleted: Boolean) {
    appendLine()
    appendLine("diff $VERSION")
    appendLine()
    val digestAlgorithm = DigestAlgorithm(digestName)
    val newNode = createNode(filePath(rootPath), digestAlgorithm)
    printDuplicates(newNode)
    val snapshot = filePath(snapshotPath)
    if (!snapshot.exists()) {
        appendLine("snapshot:")
        printNode(newNode, false)
    } else {
        appendLine("changes:")
        val oldNode = snapshot.readBytes().fromByteArray(digestAlgorithm.length)
        printNode(diff(oldNode, newNode, expandDeleted))
    }
    snapshot.writeBytes(newNode.toByteArray())
    appendLine()
}

fun Appendable.tool(vararg args: String) {
    if (!(args.size == 3 || (args.size == 4 && args[3] == "--expand-deleted"))) throw IllegalArgumentException(
        "usage: <root-path> <digest-algorithm> <snapshot-path> [--expand-deleted]"
    )
    tool(args[0], args[1], args[2], args.size == 4)
}

fun main(vararg args: String) {
    object : Appendable {
        override fun append(value: CharSequence?): Appendable {
            print(value)
            return this
        }

        override fun append(value: CharSequence?, startIndex: Int, endIndex: Int): Appendable {
            if (value === null) {
                print(null)
                return this
            }
            for (c in startIndex..<endIndex) print(value[c])
            return this
        }

        override fun append(value: Char): Appendable {
            print(value)
            return this
        }
    }.tool(*args)
}
