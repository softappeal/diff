package ch.softappeal.diff

import kotlin.io.path.Path
import kotlin.io.path.readBytes

private fun DirNode.writeToStdOut() = System.out.writeBytes(toByteArray())
private fun readFromStdIn() = System.`in`.readAllBytes().fromByteArray()
private fun Path.readFromFile() = Path(this).readBytes().fromByteArray()

private val InvalidUsage = IllegalArgumentException(
    """


        Command Line Interface:
            'create' rootDirectory digestAlgorithm > snapshot
            'print' < snapshot
            'duplicates' < snapshot
            ( 'diff' | 'diffExpDel' ) oldSnapshot < newSnapshot
            
    """.trimIndent()
)

fun main(vararg args: String) {
    if (args.isEmpty()) throw InvalidUsage
    val command = args[0]
    if (command != "create") println("diff ${Node::class.java.`package`.implementationVersion}: $command")
    when {
        command == "create" && args.size == 3 -> createNode(rootDir = args[1], digestAlgorithm = args[2]).writeToStdOut()
        command == "print" && args.size == 1 -> System.out.printNode(readFromStdIn(), diff = false)
        command == "duplicates" && args.size == 1 -> System.out.printDuplicates(readFromStdIn())
        (command == "diff" || command == "diffExpDel") && args.size == 2 -> System.out.printNode(
            diff(oldRoot = args[1].readFromFile(), newRoot = readFromStdIn(), expandDeleted = command == "diffExpDel")
        )
        else -> throw InvalidUsage
    }
}
