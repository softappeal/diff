package ch.softappeal.diff

import java.nio.file.LinkOption
import java.security.MessageDigest
import kotlin.io.path.Path
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes

actual fun DigestAlgorithm(name: String) = object : DigestAlgorithm {
    private fun messageDigest() = MessageDigest.getInstance(name)
    override val length get() = messageDigest().digestLength
    override fun digest(bytes: ByteArray) = messageDigest().digest(bytes)
}

actual fun FilePath(path: NodePath): FilePath = object : FilePath {
    override fun toString() = path
    private val filePath = Path(path)
    override val name get() = filePath.name
    override fun exists() = filePath.exists()
    override fun delete() = filePath.deleteExisting()
    override fun isFile() = filePath.isRegularFile(LinkOption.NOFOLLOW_LINKS)
    override fun isDir() = filePath.isDirectory(LinkOption.NOFOLLOW_LINKS)
    override fun readBytes() = filePath.readBytes()
    override fun writeBytes(bytes: ByteArray) = filePath.writeBytes(bytes)
    override fun forEachEntry(entry: (path: FilePath) -> Unit) =
        filePath.listDirectoryEntries().forEach { entry(FilePath(it.toString())) }
}


