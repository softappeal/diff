package ch.softappeal.diff

import java.nio.file.LinkOption
import java.security.MessageDigest
import kotlin.io.path.Path
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes

actual fun DigestAlgorithm(name: String) = object : DigestAlgorithm {
    override val length get() = MessageDigest.getInstance(name).digestLength
    override fun digest(bytes: ByteArray) = MessageDigest.getInstance(name).digest(bytes)
}

actual fun filePath(path: NodePath): FilePath = object : FilePath(path) {
    private val filePath = Path(path)
    override fun exists() = filePath.exists()
    override fun delete() = filePath.deleteExisting()
    override fun isFile() = filePath.isRegularFile(LinkOption.NOFOLLOW_LINKS)
    override fun isDir() = filePath.isDirectory(LinkOption.NOFOLLOW_LINKS)
    override fun readBytes() = filePath.readBytes()
    override fun writeBytes(bytes: ByteArray) = filePath.writeBytes(bytes)
    override fun forEachEntry(entry: (path: FilePath) -> Unit) =
        filePath.listDirectoryEntries().forEach { entry(filePath(it.toString())) }
}
