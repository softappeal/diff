@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package ch.softappeal.diff

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileType
import platform.Foundation.NSFileTypeDirectory
import platform.Foundation.NSFileTypeRegular
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

private fun sha256(bytes: ByteArray): ByteArray {
    val digest = UByteArray(CC_SHA256_DIGEST_LENGTH)
    digest.usePinned { pinnedDigest ->
        if (bytes.isEmpty()) {
            CC_SHA256(null, 0.convert(), pinnedDigest.addressOf(0))
        } else bytes.usePinned { pinnedBytes ->
            CC_SHA256(pinnedBytes.addressOf(0), bytes.size.convert(), pinnedDigest.addressOf(0))
        }
    }
    return digest.asByteArray()
}

actual fun DigestAlgorithm(name: String) = object : DigestAlgorithm {
    init {
        require(name == "SHA-256") { "only digest algorithm `SHA-256` is supported" }
    }

    override val length get() = CC_SHA256_DIGEST_LENGTH
    override fun digest(bytes: ByteArray) = sha256(bytes)
}

/**
 * Runs an NSError-out-parameter style Foundation call.
 * The block must return null (or take `.takeIf { it }` for Boolean results) on failure.
 */
private fun <T : Any> nsCall(block: (CPointer<ObjCObjectVar<NSError?>>) -> T?): T = memScoped {
    val error = alloc<ObjCObjectVar<NSError?>>()
    block(error.ptr) ?: throw RuntimeException(error.value?.localizedDescription ?: "unknown error")
}

private val FM = NSFileManager.defaultManager

actual fun filePath(path: NodePath): FilePath = object : FilePath(path) {
    override fun exists() = FM.fileExistsAtPath(path)

    override fun delete() {
        nsCall { error -> FM.removeItemAtPath(path, error).takeIf { it } }
    }

    private fun fileType() = FM.attributesOfItemAtPath(path, null)?.get(NSFileType) as? String
    override fun isFile() = fileType() == NSFileTypeRegular
    override fun isDir() = fileType() == NSFileTypeDirectory

    override fun readBytes(): ByteArray {
        val data = nsCall { error -> NSData.dataWithContentsOfFile(path, 0u, error) }
        val bytes = ByteArray(data.length.toInt())
        if (bytes.isNotEmpty()) bytes.usePinned { pinned -> memcpy(pinned.addressOf(0), data.bytes, data.length) }
        return bytes
    }

    override fun writeBytes(bytes: ByteArray) {
        val data = if (bytes.isEmpty()) NSData() else
            bytes.usePinned { pinned -> NSData.create(pinned.addressOf(0), bytes.size.toULong()) }
        nsCall { error -> data.writeToFile(path, 0u, error).takeIf { it } }
    }

    override fun forEachEntry(entry: (path: FilePath) -> Unit) {
        val names = nsCall { error -> FM.contentsOfDirectoryAtPath(path, error) }
        names.forEach { name -> entry(filePath("$path$DIR_SEP$name")) }
    }
}
