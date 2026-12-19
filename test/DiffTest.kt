package ch.softappeal.diff

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

private val SEPARATOR = "-".repeat(80)

private fun assertDiffPrintDiff(oldRoot: DirNode, newRoot: DirNode, expandDeleted: Boolean): String {
    val debug = false
    if (debug) {
        println(SEPARATOR)
        println("expandDeleted: $expandDeleted")
        println()
        println(toString { printNode(oldRoot) })
        println(toString { printNode(newRoot) })
    }
    val diff = diff(oldRoot, newRoot, expandDeleted, debug)
    val printDiff = toString { printDiff(diff) }
    if (debug) {
        println()
        println(printDiff)
    }
    val refDiff = refDiff(oldRoot, newRoot, expandDeleted)
    assertString(diff.toRefDiff().toString(), refDiff.toString())
    return printDiff
}

private fun assertDiff(oldRoot: DirNode, newRoot: DirNode, expected: String, expandDeleted: Boolean = false) {
    val printDiff = assertDiffPrintDiff(oldRoot, newRoot, expandDeleted)
    assertString(expected, printDiff)
}

/** Parses a tree in the format of [printNode], but without backticks: `- dir` and `- file:digest` (digest is a [Byte]). */
private fun parseRoot(lines: List<String>): DirNode {
    require(lines.first() == "- $ROOT") { "tree must start with `- $ROOT`" }
    var pos = 1
    fun indentOf(line: String) = (line.length - line.trimStart().length) / 4
    fun NodeBuilder.parseChildren(indent: Int) {
        while (pos < lines.size && indentOf(lines[pos]) == indent) {
            val text = lines[pos++].trim().removePrefix("- ")
            if (':' in text) file(text.substringBefore(':'), text.substringAfter(':').toByte())
            else dir(text) { parseChildren(indent + 1) }
        }
    }

    val root = root { parseChildren(1) }
    require(pos == lines.size) { "bad indentation in line `${lines[pos]}`" }
    return root
}

/**
 * [oldRootNewRootDiffRoot] contains three trees, each starting with the line `- <root>`: the old tree, the new tree and the expected diff.
 * The old and the new tree use the format `- dir` and `- file:digest`; the expected diff is in the format of [printDiff].
 */
private fun assertDiffNew(oldRootNewRootDiffRoot: String, expandDeleted: Boolean = false) {
    val lines = "$oldRootNewRootDiffRoot\n".trimIndent().lines()
    val starts = lines.indices.filter { lines[it] == "- $ROOT" }
    require(starts.size == 3 && starts[0] == 0) { "expected exactly three trees, each starting with `- $ROOT`" }
    val [oldLines, newLines, diffLines] = listOf(
        lines.subList(starts[0], starts[1]),
        lines.subList(starts[1], starts[2]),
        lines.subList(starts[2], lines.size),
    )
    assertDiff(parseRoot(oldLines), parseRoot(newLines), diffLines.joinToString("\n"), expandDeleted)
}

private fun assertDiffBothModes(oldRoot: DirNode, newRoot: DirNode, expected: String, expectedExpanded: String = expected) {
    assertDiff(oldRoot, newRoot, expected)
    assertDiff(oldRoot, newRoot, expectedExpanded, expandDeleted = true)
}

class DiffTest {
    // region Whole trees

    @Test
    fun bothRootsEmpty() = assertDiff(
        root {
        },
        root {
        },
        """
            - <root>
        """,
    )

    @Test
    fun unchangedTree() = assertDiff(
        root {
            dir("dir1") {
                dir("dir2") {
                    file("file2", 2)
                }
                file("file1", 1)
            }
            file("file0", 0)
        },
        root {
            dir("dir1") {
                dir("dir2") {
                    file("file2", 2)
                }
                file("file1", 1)
            }
            file("file0", 0)
        },
        """
            - <root>
        """,
    )

    @Test
    fun newTree() = assertDiff(
        root {
        },
        root {
            dir("dir1") {
                dir("dir2") {
                    file("file2", 2)
                }
                file("file1", 1)
            }
            file("file0", 0)
        },
        """
            - <root>
                - `dir1` NewDir
                    - `dir2` NewDir
                        - `file2` NewFile
                    - `file1` NewFile
                - `file0` NewFile
        """,
    )

    @Test
    fun deletedTree() = assertDiffBothModes(
        root {
            dir("dir1") {
                dir("dir2") {
                    file("file2", 2)
                }
                file("file1", 1)
            }
            file("file0", 0)
        },
        root {
        },
        """
            - <root>
                - `dir1` DeletedDir
                - `file0` DeletedFile
        """,
        """
            - <root>
                - `dir1` DeletedDir
                    - `dir2` DeletedDir
                        - `file2` DeletedFile
                    - `file1` DeletedFile
                - `file0` DeletedFile
        """,
    )

    @Test
    fun changesAtSeveralDepths() = assertDiff(
        root {
            dir("a") {
                file("f", 1)
                dir("b") {
                    file("g", 2)
                    file("h", 3)
                    dir("c") {
                        file("i", 4)
                    }
                }
            }
            file("top", 5)
        },
        root {
            dir("a") {
                file("f", 1)
                dir("b") {
                    file("g", 9)
                    dir("c") {
                        file("i", 4)
                        file("j", 3)
                    }
                }
                file("k", 7)
            }
            file("top", 5)
        },
        """
            - <root>
                - `a`
                    - `b`
                        - `c`
                            - `j` NewFile < `/a/b/h`
                        - `g` ChangedFile
                        - `h` DeletedFile
                    - `k` NewFile
        """,
    )

    // endregion

    // region Files

    @Test
    fun changedFileIsCopyOfDeletedFile() = assertDiff(
        root {
            file("file", 1)
            file("deleted", 2)
        },
        root {
            file("file", 2)
        },
        """
            - <root>
                - `deleted` DeletedFile
                - `file` ChangedFile < `/deleted`
        """,
    )

    @Test
    fun swappedFiles() = assertDiff(
        root {
            file("a", 1)
            file("b", 2)
        },
        root {
            file("a", 2)
            file("b", 1)
        },
        """
            - <root>
                - `a` ChangedFile < `/b`
                - `b` ChangedFile < `/a`
        """,
    )

    @Test
    fun duplicateFilesListAllSources() = assertDiff(
        root {
            file("a1", 1)
            file("a2", 1)
        },
        root {
            file("x1", 1)
            file("x2", 1)
        },
        """
            - <root>
                - `a1` DeletedFile
                - `a2` DeletedFile
                - `x1` NewFile < `/a1` `/a2`
                - `x2` NewFile < `/a1` `/a2`
        """,
    )

    @Test
    fun fileMovedOutOfDirectory() = assertDiff(
        root {
            dir("d") {
                file("a", 1)
                file("b", 2)
            }
        },
        root {
            file("a", 1)
            dir("d") {
                file("b", 2)
            }
        },
        """
            - <root>
                - `a` NewFile < `/d/a`
                - `d`
                    - `a` DeletedFile
        """,
    )

    @Test
    fun fileMovedOutOfDirectoryNew() = assertDiffNew("""
        - <root>
            - d
                - a:1
                - b:2
        - <root>
            - a:1
            - d
                - b:2
        - <root>
            - `a` NewFile < `/d/a`
            - `d`
                - `a` DeletedFile
    """)

    // endregion

    // region Empty directories

    @Test
    fun emptyDirectoriesAreReportedOnlyIfNewOrDeleted() = assertDiff(
        root {
            file("file", 1)
            dir("deleted")
            dir("dir")
        },
        root {
            file("file", 1)
            dir("new")
            dir("dir")
        },
        """
            - <root>
                - `deleted` DeletedDir
                - `new` NewDir
        """,
    )

    @Test
    fun directoriesBecomeEmpty() = assertDiff(
        root {
            dir("dir1") {
                dir("dir2") {
                    file("file2", 2)
                }
                file("file1", 1)
            }
            file("file0", 0)
        },
        root {
            dir("dir1") {
                dir("dir2")
            }
        },
        """
            - <root>
                - `dir1`
                    - `dir2`
                        - `file2` DeletedFile
                    - `file1` DeletedFile
                - `file0` DeletedFile
        """,
    )

    @Test
    fun emptyDirectoriesGetContent() = assertDiff(
        root {
            dir("dir1") {
                dir("dir2")
            }
        },
        root {
            dir("dir1") {
                dir("dir2") {
                    file("file2", 2)
                }
                file("file1", 1)
            }
            file("file0", 0)
        },
        """
            - <root>
                - `dir1`
                    - `dir2`
                        - `file2` NewFile
                    - `file1` NewFile
                - `file0` NewFile
        """,
    )

    @Test
    fun deletedSubdirectoryInDirectoryThatBecomesEmpty() = assertDiffBothModes(
        root {
            dir("d") {
                dir("sub") {
                    file("a", 1)
                }
                file("b", 2)
            }
        },
        root {
            dir("d")
        },
        """
            - <root>
                - `d`
                    - `b` DeletedFile
                    - `sub` DeletedDir
        """,
        """
            - <root>
                - `d`
                    - `b` DeletedFile
                    - `sub` DeletedDir
                        - `a` DeletedFile
        """,
    )

    @Test
    fun emptySubdirectoryIsPartOfDirectoryContent() = assertDiffBothModes(
        root {
            dir("d") {
                file("a", 1)
                dir("e")
            }
        },
        root {
            dir("d2") {
                file("a", 1)
                dir("e")
            }
        },
        """
            - <root>
                - `d` DeletedDir
                - `d2` NewDir < `/d`
        """,
        """
            - <root>
                - `d` DeletedDir
                    - `a` DeletedFile
                    - `e` DeletedDir
                - `d2` NewDir < `/d`
        """,
    )

    @Test
    fun missingEmptyDirectoryPreventsDirectoryMatch() = assertDiff(
        root {
            dir("d") {
                file("a", 1)
                dir("e")
            }
        },
        root {
            dir("d2") {
                file("a", 1)
            }
        },
        """
            - <root>
                - `d` DeletedDir
                - `d2` NewDir
                    - `a` NewFile < `/d/a`
        """,
    )

    @Test
    fun formerlyEmptyDirectoryMatchesOtherDirectory() = assertDiff(
        root {
            dir("d")
            dir("e") {
                file("b", 2)
            }
        },
        root {
            dir("d") {
                file("b", 2)
            }
            dir("e") {
                file("b", 2)
            }
        },
        """
            - <root>
                - `d` < `/e`
                    - `b` NewFile < `/e/b`
        """,
    )

    // endregion

    // region Replacing files and directories

    @Test
    fun fileToEmptyDir() = assertDiff(
        root {
            file("x", 1)
        },
        root {
            dir("x")
        },
        """
            - <root>
                - `x` FileToDir
        """,
    )

    @Test
    fun emptyDirToFile() = assertDiffBothModes(
        root {
            dir("x")
        },
        root {
            file("x", 1)
        },
        """
            - <root>
                - `x` DirToFile
        """,
    )

    @Test
    fun fileToDir() = assertDiffBothModes(
        root {
            file("dir", 1)
        },
        root {
            dir("dir") {
                file("b", 10)
                dir("newDir") {
                    file("a", 1)
                }
            }
        },
        """
            - <root>
                - `dir` FileToDir
                    - `b` NewFile
                    - `newDir` NewDir
                        - `a` NewFile < `/dir`
        """,
    )

    @Test
    fun dirToFile() = assertDiffBothModes(
        root {
            dir("dir") {
                dir("deletedDir") {
                    file("deletedFile", 10)
                }
                file("deletedFile", 11)
                file("dir-file", 1)
            }
        },
        root {
            file("dir", 1)
        },
        """
            - <root>
                - `dir` DirToFile < `/dir/dir-file`
        """,
        """
            - <root>
                - `dir` DirToFile < `/dir/dir-file`
                    - `deletedDir` DeletedDir
                        - `deletedFile` DeletedFile
                    - `deletedFile` DeletedFile
                    - `dir-file` DeletedFile
        """,
    )

    @Test
    fun fileToDirThatCopiesDirectory() = assertDiff(
        root {
            file("x", 1)
            dir("old") {
                file("a", 1)
            }
        },
        root {
            dir("x") {
                file("a", 1)
            }
        },
        """
            - <root>
                - `old` DeletedDir
                - `x` FileToDir < `/old`
        """,
    )

    @Test
    fun fileToDirWithChildThatCopiesTheReplacedFile() = assertDiff(
        root {
            file("x", 1)
            file("y", 2)
        },
        root {
            dir("x") {
                file("a", 1)
                file("b", 3)
            }
            file("y", 2)
        },
        """
            - <root>
                - `x` FileToDir
                    - `a` NewFile < `/x`
                    - `b` NewFile
        """,
    )

    @Test
    fun dirToFileThatMatchesFileOutsideRemovedDirectory() = assertDiff(
        root {
            dir("d") {
                file("a", 1)
            }
            file("z", 5)
        },
        root {
            file("d", 5)
            file("z", 5)
        },
        """
            - <root>
                - `d` DirToFile < `/z`
        """,
    )

    @Test
    fun fileReplacedByDirWithSameContentIsNotUnchanged() = assertDiff(
        root {
            dir("d") {
                file("x", 1)
            }
        },
        root {
            dir("d") {
                dir("x") {
                    file("x", 1)
                }
            }
        },
        """
            - <root>
                - `d`
                    - `x` FileToDir < `/d`
        """,
    )

    // endregion

    // region Copies and moves

    @Test
    fun copyOfFileAndDirectory() = assertDiff(
        root {
            file("x", 5)
            dir("d") {
                file("b", 2)
            }
        },
        root {
            file("x", 5)
            dir("d") {
                file("b", 2)
            }
            dir("d2") {
                file("b", 2)
            }
            file("y", 5)
        },
        """
            - <root>
                - `d2` NewDir < `/d`
                - `y` NewFile < `/x`
        """,
    )

    @Test
    fun nestedCopyOfUnchangedDirectory() = assertDiff(
        root {
            dir("a") {
                dir("b") {
                    file("f", 1)
                }
            }
        },
        root {
            dir("a") {
                dir("b") {
                    file("f", 1)
                }
                dir("c") {
                    file("f", 1)
                }
            }
        },
        """
            - <root>
                - `a`
                    - `c` NewDir < `/a/b`
        """,
    )

    @Test
    fun copyOfChangedDirectory() = assertDiff(
        root {
            dir("d") {
                file("a", 1)
            }
        },
        root {
            dir("d") {
                file("a", 1)
                file("b", 2)
            }
            dir("e") {
                file("a", 1)
            }
        },
        """
            - <root>
                - `d`
                    - `b` NewFile
                - `e` NewDir < `/d`
        """,
    )

    @Test
    fun renamedDirectoryListsAllIdenticalSources() = assertDiff(
        root {
            dir("dir") {
                dir("toBeMoved") {
                    file("a", 1)
                    dir("dir") {
                        file("b", 2)
                    }
                }
            }
            dir("toBeMoved") {
                file("a", 1)
                dir("dir") {
                    file("b", 2)
                }
            }
        },
        root {
            dir("renamed") {
                file("a", 1)
                dir("dir") {
                    file("b", 2)
                }
            }
            dir("newDir")
        },
        """
            - <root>
                - `dir` DeletedDir
                - `newDir` NewDir
                - `renamed` NewDir < `/dir/toBeMoved` `/toBeMoved`
                - `toBeMoved` DeletedDir
        """,
    )

    @Test
    fun renamedNodesInKeptDirectory() = assertDiff(
        root {
            dir("keep") {
                file("f", 7)
                dir("sub") {
                    file("g", 8)
                }
            }
        },
        root {
            dir("keep") {
                file("f2", 7)
                dir("sub2") {
                    file("g", 8)
                }
            }
        },
        """
            - <root>
                - `keep`
                    - `f` DeletedFile
                    - `f2` NewFile < `/keep/f`
                    - `sub` DeletedDir
                    - `sub2` NewDir < `/keep/sub`
        """,
    )

    @Test // `/d/a` is new relative to the old `/d`; `d < /d/x` additionally says it's a copy
    fun keptDirectoryThatMatchesItsOwnDescendant() = assertDiff(
        root {
            dir("d") {
                dir("x") {
                    file("a", 1)
                }
            }
        },
        root {
            dir("d") {
                file("a", 1)
            }
        },
        """
            - <root>
                - `d` < `/d/x`
                    - `a` NewFile < `/d/x/a`
                    - `x` DeletedDir
        """,
    )

    @Test
    fun keptDirectoryThatMatchesOtherDirectoryListsItsChildren() = assertDiff(
        root {
            dir("d") {
                file("a", 1)
            }
            dir("e") {
                file("b", 2)
            }
        },
        root {
            dir("d") {
                file("b", 2)
            }
            dir("e") {
                file("b", 2)
            }
        },
        """
            - <root>
                - `d` < `/e`
                    - `a` DeletedFile
                    - `b` NewFile < `/e/b`
        """,
    )

    @Test
    fun fileAndDirectoryWithSameNameDoNotMatch() = assertDiff(
        root {
            dir("a") {
                file("x", 1)
            }
        },
        root {
            dir("n") {
                dir("x") {
                    file("x", 1)
                }
            }
        },
        """
            - <root>
                - `a` DeletedDir
                - `n` NewDir
                    - `x` NewDir < `/a`
        """,
    )

    @Test // pre-order: `/a/f` comes before `/a-b` (plain string order would give the opposite)
    fun copiedPathsArePreOrder() = assertDiff(
        root {
            dir("a") {
                file("f", 1)
            }
            file("a-b", 1)
        },
        root {
            file("z", 1)
        },
        """
            - <root>
                - `a` DeletedDir
                - `a-b` DeletedFile
                - `z` NewFile < `/a/f` `/a-b`
        """,
    )

    // endregion

    // region Debugging

    @Test
    fun diffToString() {
        val result = diff(
            root {
                file("a", 1)
                dir("d") {
                    file("g", 2)
                }
            },
            root {
                file("a", 2)
                dir("e") {
                    file("g", 2)
                }
            },
            expandDeleted = false,
        )
        assertEquals("<root>:KeptDir[a, d, e]", result.toString())
        assertEquals("a:ChangedFile<[/d/g]", result.children[0].toString())
        assertEquals("d:DeletedDir[]", result.children[1].toString())
        assertEquals("e:NewDir[]<[/d]", result.children[2].toString())
    }

    // endregion

    // region Random Trees

    @Test
    fun randomTreesAgreeWithReferenceImplementation() {
        val random = Random(1234)

        fun randomTree(): DirNode {
            val maxDepth = 3
            val maxChildren = 5
            val dirProbability = 4
            val numberOfDigests: Byte = 8
            fun makeDir(name: String, depth: Int): DirNode {
                val numberOfChildren = random.nextInt(0, maxChildren)
                val childrenNames = (0 until numberOfChildren).map { "${depth}_$it" }
                return DirNode(
                    name,
                    childrenNames.map { childName ->
                        if (depth < maxDepth && random.nextInt(dirProbability) == 0) makeDir(childName, depth + 1) else {
                            FileNode(childName, Digest(byteArrayOf(random.nextInt(0, numberOfDigests.toInt()).toByte())))
                        }
                    }.sortedBy(Node::name)
                )
            }
            return makeDir("", 0)
        }

        repeat(10_000) {
            val oldRoot = randomTree()
            val newRoot = randomTree()
            for (expandDeleted in listOf(false, true)) {
                val _ = assertDiffPrintDiff(oldRoot, newRoot, expandDeleted)
            }
        }
    }

    // endregion

}

/** note: node type (file or dir) is not needed because the names of the states in file/diff are disjunct */
private data class RefDiff(val name: String, val state: String, val copiedPaths: List<String>?, val children: List<RefDiff>)

private fun DirDiff.toRefDiff(): RefDiff = RefDiff(
    name, state.name, copiedPaths,
    children.map { child ->
        when (child) {
            is FileDiff -> RefDiff(child.name, child.state.name, child.copiedPaths, emptyList())
            is DirDiff -> child.toRefDiff()
        }
    },
)

/**
 * This implementation is not fast, but correct. That's ok for the small trees in the tests.
 * By intention, this implementation does not share the mechanisms under test, so a bug in it would show up as a mismatch.
 */
private fun refDiff(oldRoot: DirNode, newRoot: DirNode, expandDeleted: Boolean): RefDiff {
    fun fileSignature(file: FileNode) = "F:${file.digest}"

    fun dirSignature(dir: DirNode): String =
        "D:[" + dir.children.joinToString("|") { child ->
            when (child) {
                is FileNode -> "${child.name}:${fileSignature(child)}"
                is DirNode -> "${child.name}:${dirSignature(child)}"
            }
        } + "]"

    fun allOldFilePaths(root: DirNode): Map<String, List<String>> {
        val result = linkedMapOf<String, MutableList<String>>()
        fun visit(dir: DirNode, parent: String) {
            dir.children.forEach { child ->
                val path = "$parent/${child.name}"
                when (child) {
                    is FileNode -> result.getOrPut(fileSignature(child)) { mutableListOf() }.add(path)
                    is DirNode -> visit(child, path)
                }
            }
        }
        visit(root, "")
        return result
    }

    fun allOldDirPaths(root: DirNode): Map<String, List<String>> {
        val result = linkedMapOf<String, MutableList<String>>()
        fun visit(dir: DirNode, parent: String) {
            dir.children.forEach { child ->
                if (child !is DirNode) return@forEach
                val path = "$parent/${child.name}"
                if (child.children.isNotEmpty()) result.getOrPut(dirSignature(child)) { mutableListOf() }.add(path)
                visit(child, path)
            }
        }
        visit(root, "")
        return result
    }

    val oldFiles = allOldFilePaths(oldRoot)
    val oldDirs = allOldDirPaths(oldRoot)

    fun deleted(node: Node): RefDiff = when (node) {
        is FileNode -> RefDiff(node.name, FileState.DeletedFile.name, null, emptyList())
        is DirNode -> RefDiff(
            node.name, DirState.DeletedDir.name, null,
            if (expandDeleted) node.children.map(::deleted) else emptyList(),
        )
    }

    fun children(oldDir: DirNode?, newDir: DirNode, parent: String): List<RefDiff> {
        val result = newDir.children.mapNotNull { new ->
            val old = oldDir?.children?.firstOrNull { it.name == new.name }
            val path = "$parent/${new.name}"
            when (new) {
                is FileNode -> {
                    if (old is FileNode && fileSignature(old) == fileSignature(new)) null else when (old) {
                        null -> RefDiff(new.name, FileState.NewFile.name, oldFiles[fileSignature(new)], emptyList())
                        is FileNode -> RefDiff(new.name, FileState.ChangedFile.name, oldFiles[fileSignature(new)], emptyList())
                        is DirNode -> RefDiff(
                            new.name, DirState.DirToFile.name, oldFiles[fileSignature(new)],
                            if (expandDeleted) old.children.map(::deleted) else emptyList(),
                        )
                    }
                }
                is DirNode -> {
                    val signature = dirSignature(new)
                    if (old is DirNode && dirSignature(old) == signature) null else {
                        val state = when (old) {
                            null -> DirState.NewDir
                            is FileNode -> DirState.FileToDir
                            is DirNode -> DirState.KeptDir
                        }
                        val copies = if (new.children.isEmpty()) null else oldDirs[signature]
                        RefDiff(
                            new.name, state.name, copies,
                            if (state != DirState.KeptDir && copies != null) emptyList() else children(old as? DirNode, new, path)
                        )
                    }
                }
            }
        }.toMutableList()
        oldDir?.children
            ?.filter { old -> newDir.children.none { it.name == old.name } }
            ?.mapTo(result, ::deleted)
        return result.sortedBy(RefDiff::name)
    }
    return RefDiff("", DirState.KeptDir.name, null, children(oldRoot, newRoot, ""))
}
