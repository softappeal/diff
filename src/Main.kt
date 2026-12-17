package ch.softappeal.diff

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

interface DigestAlgorithm {
    val length: Int
    fun digest(bytes: ByteArray): ByteArray
}

expect fun DigestAlgorithm(name: String): DigestAlgorithm

interface FilePath {
    val name: String
    fun exists(): Boolean
    fun delete()
    fun isFile(): Boolean
    fun isDir(): Boolean
    fun readBytes(): ByteArray
    fun writeBytes(bytes: ByteArray)
    fun forEachEntry(entry: (path: FilePath) -> Unit)
}

expect fun FilePath(path: NodePath): FilePath

private const val VERSION = "<unknown>" // will be set to actual version by build script

private val NO_DIGEST = Digest(byteArrayOf())

/** Creates a node tree from the filesystem starting at [rootDir]. */
private fun createNode(rootDir: FilePath, digestAlgorithm: DigestAlgorithm) = runBlocking(Dispatchers.Default) {
    fun DirNode(name: String, parentDir: FilePath): DirNode = DirNode(
        name,
        buildList {
            parentDir.forEachEntry { path ->
                add(when {
                    path.isFile() -> FileNode(path.name, NO_DIGEST).apply {
                        launch { digest = Digest(digestAlgorithm.digest(path.readBytes())) }
                    }
                    path.isDir() -> DirNode(path.name, path)
                    else -> error("path `$path` is not a regular file or directory; it's probably a symlink or special file")
                })
            }
        }.sortedChildren(),
    )
    DirNode("", rootDir)
}

private fun Appendable.tool(rootPath: NodePath, digestName: String, snapshotPath: NodePath, expandDeleted: Boolean) {
    appendLine()
    appendLine("diff $VERSION")
    appendLine()
    val digestAlgorithm = DigestAlgorithm(digestName)
    val newRoot = createNode(FilePath(rootPath), digestAlgorithm)
    printDuplicates(newRoot)
    val snapshot = FilePath(snapshotPath)
    if (!snapshot.exists()) {
        appendLine("snapshot:")
        printNode(newRoot)
    } else {
        appendLine("changes:")
        val oldRoot = snapshot.readBytes().fromByteArray(digestAlgorithm.length)
        printDiff(diff(oldRoot, newRoot, expandDeleted))
    }
    snapshot.writeBytes(newRoot.toByteArray())
    appendLine()
}

fun Appendable.tool(vararg args: String) {
    if (!(args.size == 3 || (args.size == 4 && args[3] == "--expand-deleted"))) throw IllegalArgumentException(
        "usage of diff $VERSION: <root-path> <digest-algorithm> <snapshot-path> [--expand-deleted]"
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
