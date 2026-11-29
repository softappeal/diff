package ch.softappeal.diff

import java.security.MessageDigest
import kotlin.io.path.Path
import kotlin.io.path.notExists
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes

fun Appendable.script(root: Path, digest: String, snapshot: Path) {
    appendLine("diff ${Node::class.java.`package`.implementationVersion}")
    val newNode = createNode(root, digest)
    printDuplicates(newNode)
    val snapshotPath = Path(snapshot)
    if (snapshotPath.notExists()) {
        appendLine("- node")
        printNode(newNode, false, 1)
    } else {
        val oldNode = snapshotPath.readBytes().fromByteArray(MessageDigest.getInstance(digest).digestLength)
        appendLine("- diff")
        printNode(diff(oldNode, newNode).prune(), indent = 1) // TODO
    }
    snapshotPath.writeBytes(newNode.toByteArray())
}

fun main(vararg args: String) {
    if (args.size != 3) throw IllegalArgumentException("usage: root digest snapshot")
    System.out.script(args[0], args[1], args[2])
}
