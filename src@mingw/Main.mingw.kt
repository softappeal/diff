package ch.softappeal.diff

import okio.FileSystem
import okio.Path.Companion.toPath

private val FS = FileSystem.SYSTEM

actual fun FilePath(path: NodePath): FilePath = object : FilePath {
    override fun toString() = path
    private val filePath = path.toPath()
    override val name get() = filePath.name
    override fun exists() = FS.exists(filePath)
    override fun delete() = FS.delete(filePath)
    override fun isFile() = FS.metadata(filePath).run { isRegularFile && symlinkTarget == null }
    override fun isDir() = FS.metadata(filePath).run { isDirectory && symlinkTarget == null }
    override fun readBytes() = FS.read(filePath) { readByteArray() }
    override fun writeBytes(bytes: ByteArray): Unit = FS.write(filePath) { write(bytes) }
    override fun forEachEntry(entry: (path: FilePath) -> Unit) =
        FS.list(filePath).forEach { entry(FilePath(it.toString())) }
}
