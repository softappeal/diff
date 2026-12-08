package ch.softappeal.diff

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.io.path.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.notExists
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes

/** Creates a node tree from the filesystem starting at [rootDir]. */
private fun createNode(rootDir: Path, digestAlgorithm: String) = runBlocking(Dispatchers.Default) {
    fun DirNode(name: String, parentDir: Path): DirNode = DirNode(
        name,
        DirState.DeletedDir,
        buildList {
            Files.newDirectoryStream(Path(parentDir)).forEach { path ->
                add(when {
                    path.isRegularFile() -> FileNode(path.name, FileState.DeletedFile).apply {
                        launch { digest = Digest(MessageDigest.getInstance(digestAlgorithm).digest(path.readBytes())) }
                    }
                    path.isDirectory() -> DirNode(path.name, path.toString())
                    else -> error("path '$path' has unexpected type")
                })
            }
        }.sortedBy(Node::name),
    )
    DirNode("", rootDir)
}

private fun Appendable.tool(rootPath: String, digestAlgorithm: String, snapshotPath: String, expandDeleted: Boolean) {
    appendLine()
    appendLine("diff ${Node::class.java.`package`.implementationVersion}")
    appendLine()
    val newNode = createNode(rootPath, digestAlgorithm)
    printDuplicates(newNode)
    val snapshot = Path(snapshotPath)
    if (snapshot.notExists()) {
        printNode(newNode, false)
    } else {
        val oldNode = snapshot.readBytes().fromByteArray(MessageDigest.getInstance(digestAlgorithm).digestLength)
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
    System.out.tool(*args)
}
