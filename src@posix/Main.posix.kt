@file:OptIn(ExperimentalForeignApi::class)

package ch.softappeal.diff

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UnsafeNumber
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import platform.posix.O_CREAT
import platform.posix.O_RDONLY
import platform.posix.O_TRUNC
import platform.posix.O_WRONLY
import platform.posix.S_IFDIR
import platform.posix.S_IFMT
import platform.posix.S_IFREG
import platform.posix.close
import platform.posix.closedir
import platform.posix.fstat
import platform.posix.lstat
import platform.posix.open
import platform.posix.opendir
import platform.posix.read
import platform.posix.readdir
import platform.posix.remove
import platform.posix.stat
import platform.posix.write

actual fun FilePath(path: NodePath): FilePath = object : FilePath {
    override fun toString() = path
    override val name get() = path.nodeName()

    private fun checkResult(value: Boolean) {
        check(value) { "operation on path `$path` failed" }
    }

    private fun fileType(): Int? = memScoped {
        val st = alloc<stat>()
        @OptIn(UnsafeNumber::class) // st_mode is mode_t: UShort on Apple, UInt on Linux; convert handles both
        if (lstat(path, st.ptr) == 0) st.st_mode.convert<Int>() and S_IFMT else null
    }

    override fun exists() = fileType() != null
    override fun isFile() = fileType() == S_IFREG
    override fun isDir() = fileType() == S_IFDIR

    override fun delete() {
        checkResult(remove(path) == 0)
    }

    override fun readBytes(): ByteArray {
        val file = open(path, O_RDONLY)
        checkResult(file >= 0)
        return try {
            val size = memScoped {
                val stat = alloc<stat>()
                checkResult(fstat(file, stat.ptr) == 0)
                stat.st_size
            }
            val buffer = ByteArray(size.convert())
            if (buffer.isNotEmpty()) buffer.usePinned { pinned ->
                checkResult(read(file, pinned.addressOf(0), size.convert()) == size)
            }
            buffer
        } finally {
            checkResult(close(file) == 0)
        }
    }

    override fun writeBytes(bytes: ByteArray) {
        val file = open(path, O_WRONLY or O_CREAT or O_TRUNC, 0b110110110)
        checkResult(file >= 0)
        try {
            if (bytes.isNotEmpty()) bytes.usePinned { pinned ->
                checkResult(write(file, pinned.addressOf(0), bytes.size.convert()) == bytes.size.toLong())
            }
        } finally {
            checkResult(close(file) == 0)
        }
    }

    override fun forEachEntry(entry: (path: FilePath) -> Unit) {
        val dir = opendir(path)
        checkResult(dir != null)
        buildList {
            try {
                while (true) {
                    val entry = readdir(dir) ?: break
                    val name = entry.pointed.d_name.toKString()
                    if (name != "." && name != "..") add(name)
                }
            } finally {
                checkResult(closedir(dir) == 0)
            }
        }.forEach { entry(FilePath("$path/$it")) }
    }
}
