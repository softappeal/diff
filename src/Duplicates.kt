package ch.softappeal.diff

fun Appendable.printDuplicates(node: DirNode) {
    val digestToPaths = buildMap {
        fun Node.visit(parent: Path) {
            val path = if (name.isEmpty()) "" else "$parent$DIR_SEP$name"
            when (this) {
                is FileNode -> getOrPut(digest) { mutableListOf() }.add(path)
                is DirNode -> children.forEach { it.visit(path) }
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
    appendLine()
}
