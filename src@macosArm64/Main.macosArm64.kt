@file:OptIn(ExperimentalForeignApi::class)

package ch.softappeal.diff

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH

actual fun DigestAlgorithm(name: String) = object : DigestAlgorithm {
    init {
        require(name == "SHA-256") { "only digest algorithm `SHA-256` is supported" }
    }

    override val length get() = CC_SHA256_DIGEST_LENGTH

    override fun digest(bytes: ByteArray): ByteArray {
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
}
