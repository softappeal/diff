package ch.softappeal.diff

import okio.ByteString.Companion.toByteString

actual fun DigestAlgorithm(name: String) = object : DigestAlgorithm {
    init {
        require(name == "SHA-256") { "only digest algorithm `SHA-256` is supported" }
    }

    override val length get() = 32
    override fun digest(bytes: ByteArray) = bytes.toByteString().sha256().toByteArray()
}
