package ch.softappeal.diff

fun Appendable.printDuplicates(node: DirNode) {
    val digestToPaths = buildMap {
        fun Node.visit(current: Path) {
            val next = if (name.isEmpty()) "" else "$current$DIR_SEP$name"
            when (this) {
                is FileNode -> getOrPut(digest) { mutableListOf() }.add(next)
                is DirNode -> children.forEach { it.visit(next) }
            }
        }
        node.visit("")
    }
    val duplicates = digestToPaths.filter { it.value.size != 1 }
    if (duplicates.isEmpty()) return
    appendLine("- duplicates")
    duplicates.forEach { [digest, paths] ->
        appendLine("    - `$digest`")
        paths.forEach { appendLine("        - `$it`") }
    }
}
