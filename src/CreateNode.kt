package ch.softappeal.diff

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.io.path.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.isSymbolicLink
import kotlin.io.path.name
import kotlin.io.path.readBytes

/** Creates a node tree from the filesystem starting at [rootDir]. */
fun createNode(rootDir: Path, digestAlgorithm: String) = runBlocking(Dispatchers.Default) {
    fun DirNode(name: String, parentDir: Path): DirNode = DirNode(
        name,
        DirState.DeletedDir,
        buildList {
            Files.newDirectoryStream(Path(parentDir)).forEach { path ->
                require(!path.isSymbolicLink()) { "path '$path' is a symbolic link" }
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
