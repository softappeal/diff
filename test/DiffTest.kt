package ch.softappeal.diff

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private fun assertDiff(old: DirNode, new: DirNode, expected: String, expandDeleted: Boolean = false) {
    assertString(expected) { printNode(diff(old, new, expandDeleted)) }
}

class DiffTest {
    @Test
    fun bothRootsEmpty() = assertDiff(
        root {
        },
        root {
        },
        """
            - ``
        """,
    )

    @Test
    fun nonDeletedNodesInOldTreeAreRejected() {
        val empty = root {}
        // file at top level
        assertFailsWith<IllegalArgumentException> {
            diff(DirNode("", DirState.DeletedDir, listOf(FileNode("a", FileState.NewFile))), empty)
        }
        // file nested in a deleted dir
        assertFailsWith<IllegalArgumentException> {
            diff(
                DirNode("", DirState.DeletedDir, listOf(
                    DirNode("d", DirState.DeletedDir, listOf(FileNode("a", FileState.ChangedFile))),
                )),
                empty,
            )
        }
        // nested dir with wrong state
        assertFailsWith<IllegalArgumentException> {
            diff(DirNode("", DirState.DeletedDir, listOf(DirNode("d", DirState.KeptDir, listOf()))), empty)
        }
        // root itself
        assertFailsWith<IllegalArgumentException> {
            diff(DirNode("", DirState.KeptDir, listOf()), empty)
        }
    }

    @Test
    fun dirContainingFileDoesNotMatchDirContainingDirWithSameContent() = assertDiff(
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
            - ``
                - `a` DeletedDir
                - `n` NewDir
                    - `x` NewDir < `/a`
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
            - ``
                - `a`
                    - `b`
                        - `c`
                            - `j` NewFile < `/a/b/h`
                        - `g` ChangedFile
                        - `h` DeletedFile
                    - `k` NewFile
        """,
    )

    @Test
    fun emptyDirToFile() = assertDiff(
        root {
            dir("x")
        },
        root {
            file("x", 1)
        },
        """
            - ``
                - `x` DirToFile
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
            - ``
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
            - ``
                - `d` < `/e`
                    - `a` DeletedFile
                    - `b` NewFile < `/e/b`
        """,
    )

    @Test
    fun fileToEmptyDir() = assertDiff(
        root {
            file("x", 1)
        },
        root {
            dir("x")
        },
        """
            - ``
                - `x` FileToDir
        """,
    )

    @Test
    fun changedFile() = assertDiff(
        root {
            file("file", 1)
        },
        root {
            file("file", 2)
        },
        """
            - ``
                - `file` ChangedFile
        """,
    )

    @Test
    fun changedFileWithCopyOfDeletedFile() = assertDiff(
        root {
            file("file", 1)
            file("deleted", 2)
        },
        root {
            file("file", 2)
        },
        """
            - ``
                - `deleted` DeletedFile
                - `file` ChangedFile < `/deleted`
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
            - ``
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
            - ``
                - `dir1` NewDir
                    - `dir2` NewDir
                        - `file2` NewFile
                    - `file1` NewFile
                - `file0` NewFile
        """,
    )

    @Test
    fun deletedTree() = assertDiff(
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
            - ``
                - `dir1` DeletedDir
                - `file0` DeletedFile
        """,
    )

    @Test
    fun movedFiles() = assertDiff(
        root {
            file("a1", 1)
            file("a2", 1)
        },
        root {
            file("x1", 1)
            file("x2", 1)
        },
        """
            - ``
                - `a1` DeletedFile
                - `a2` DeletedFile
                - `x1` NewFile < `/a1` `/a2`
                - `x2` NewFile < `/a1` `/a2`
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
            - ``
                - `a` ChangedFile < `/b`
                - `b` ChangedFile < `/a`
        """,
    )

    @Test
    fun emptyDirectoriesAreIgnored() = assertDiff(
        root {
            file("file", 1)
            dir("deleted")
        },
        root {
            file("file", 1)
            dir("new")
        },
        """
            - ``
                - `deleted` DeletedDir
                - `new` NewDir
        """,
    )

    @Test
    fun movedSubTrees() = assertDiff(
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
            - ``
                - `dir` DeletedDir
                - `newDir` NewDir
                - `renamed` NewDir < `/dir/toBeMoved` `/toBeMoved`
                - `toBeMoved` DeletedDir
        """,
    )

    @Test
    fun copy() = assertDiff(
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
            - ``
                - `d2` NewDir < `/d`
                - `y` NewFile < `/x`
        """,
    )

    @Test
    fun emptyDirectoriesAreIgnored2() = assertDiff(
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
            - ``
                - `deleted` DeletedDir
                - `new` NewDir
        """,
    )

    @Test
    fun emptyNewTree2() = assertDiff(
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
            - ``
                - `dir1`
                    - `dir2`
                        - `file2` DeletedFile
                    - `file1` DeletedFile
                - `file0` DeletedFile
        """,
    )

    @Test
    fun deletedDirectoryInsideKeptDirectoryThatBecomesEmpty() = assertDiff(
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
            - ``
                - `d`
                    - `b` DeletedFile
                    - `sub` DeletedDir
        """,
    )

    @Test
    fun expandedDeletedTree() = assertDiff(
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
            - ``
                - `dir1` DeletedDir
                    - `dir2` DeletedDir
                        - `file2` DeletedFile
                    - `file1` DeletedFile
                - `file0` DeletedFile
        """,
        expandDeleted = true,
    )

    @Test
    fun expandedDirToFile() = assertDiff(
        root {
            dir("dir") {
                dir("deletedDir") {
                    file("deletedFile", 10)
                }
                file("dir-file", 1)
            }
        },
        root {
            file("dir", 1)
        },
        """
            - ``
                - `dir` DirToFile < `/dir/dir-file`
                    - `deletedDir` DeletedDir
                        - `deletedFile` DeletedFile
                    - `dir-file` DeletedFile
        """,
        expandDeleted = true,
    )

    @Test
    fun expandedDeletedDirectoryInsideKeptDirectoryThatBecomesEmpty() = assertDiff(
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
            - ``
                - `d`
                    - `b` DeletedFile
                    - `sub` DeletedDir
                        - `a` DeletedFile
        """,
        expandDeleted = true,
    )

    @Test
    fun expandedMovedDirectoryKeepsCopyInfo() = assertDiff(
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
            - ``
                - `d` DeletedDir
                    - `a` DeletedFile
                    - `e` DeletedDir
                - `d2` NewDir < `/d`
        """,
        expandDeleted = true,
    )

    @Test
    fun emptyOldTree2() = assertDiff(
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
            - ``
                - `dir1`
                    - `dir2`
                        - `file2` NewFile
                    - `file1` NewFile
                - `file0` NewFile
        """,
    )

    @Test
    fun fileToDir() = assertDiff(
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
            - ``
                - `dir` FileToDir
                    - `b` NewFile
                    - `newDir` NewDir
                        - `a` NewFile < `/dir`
        """,
    )

    @Test
    fun fileToDirAndMatchesMovedDirectory() = assertDiff(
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
            - ``
                - `old` DeletedDir
                - `x` FileToDir < `/old`
        """,
    )

    @Test
    fun dirToFile() = assertDiff(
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
            - ``
                - `dir` DirToFile < `/dir/dir-file`
        """,
    )

    @Test
    fun movedNodesInsideDirectoryThatStays() = assertDiff(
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
            - ``
                - `keep`
                    - `f` DeletedFile
                    - `f2` NewFile < `/keep/f`
                    - `sub` DeletedDir
                    - `sub2` NewDir < `/keep/sub`
        """,
    )

    @Test
    fun directoryModifiedInPlaceIsNotReported() = assertDiff(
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
        },
        """
            - ``
                - `d`
                    - `b` NewFile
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
            - ``
                - `a` NewFile < `/d/a`
                - `d`
                    - `a` DeletedFile
        """,
    )

    @Test
    fun emptyDirectoryInsideMovedDirectoryIsPartOfItsContent() = assertDiff(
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
            - ``
                - `d` DeletedDir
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
            - ``
                - `d` DeletedDir
                - `d2` NewDir
                    - `a` NewFile < `/d/a`
        """,
    )

    @Test
    fun keptDirectoryThatWasEmptyMatchesOtherDirectory() = assertDiff(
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
            - ``
                - `d` < `/e`
                    - `b` NewFile < `/e/b`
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
            - ``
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
            - ``
                - `d` DirToFile < `/z`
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
            - ``
                - `a`
                    - `c` NewDir < `/a/b`
        """,
    )

    @Test
    fun wideTree() {
        fun tree(digestOfF1000: Byte) = DirNode("", DirState.DeletedDir, (0 until 2000).map {
            FileNode(
                "f${it.toString().padStart(4, '0')}",
                FileState.DeletedFile,
                Digest(byteArrayOf(if (it == 1000) digestOfF1000 else 0.toByte())),
            )
        })

        val result = diff(tree(0), tree(5))
        assertEquals("[f1000]", result.children.names())
        assertEquals(FileState.ChangedFile, (result.children[0] as FileNode).state)
        assertEquals(0, diff(tree(0), tree(0)).children.size)
    }

    @Test
    fun deepTree() {
        val depth = 200
        fun tree(leafDigest: Byte): DirNode {
            var node: Node = FileNode("f", FileState.DeletedFile, Digest(byteArrayOf(leafDigest)))
            repeat(depth) { node = DirNode("d", DirState.DeletedDir, listOf(node)) }
            return DirNode("", DirState.DeletedDir, listOf(node))
        }

        var node: Node = diff(tree(1), tree(2))
        repeat(depth + 1) {
            val dir = node as DirNode
            assertEquals(DirState.KeptDir, dir.state)
            assertEquals(1, dir.children.size)
            node = dir.children[0]
        }
        assertEquals(FileState.ChangedFile, (node as FileNode).state)
        assertEquals(0, diff(tree(1), tree(1)).children.size)
    }

    /**
     * Applies the diff to the old tree and checks that the new tree results.
     * Also checks every node of the diff with `verifyNodes` (states, minimality, exact copies, deleted children),
     * that the diff of a tree with itself is empty, and that `check` in [diff] never fires.
     */
    @Test
    fun randomTreesRoundTrip() {

        fun randomChildren(random: Random, depth: Int): List<Node> =
            listOf("a", "b", "c", "d").filter { random.nextInt(3) != 0 }.map { name -> // already sorted by name
                if (depth > 0 && random.nextInt(2) == 0)
                    DirNode(name, DirState.DeletedDir, randomChildren(random, depth - 1)) else
                    FileNode(name, FileState.DeletedFile, Digest(byteArrayOf(random.nextInt(3).toByte())))
            }

        fun render(node: Node, diff: Boolean = false) = StringBuilder().also { it.printNode(node, diff) }.toString()

        /** Maps every path below [node] to `D` for a directory (also empty ones) or to `F<digest>` for a file. */
        fun flatten(
            node: DirNode,
            parent: NodePath = "",
            out: MutableMap<NodePath, String> = mutableMapOf(),
        ): MutableMap<NodePath, String> {
            for (child in node.children) {
                val path = parent.append(child)
                when (child) {
                    is FileNode -> out[path] = "F${child.digest}"
                    is DirNode -> {
                        out[path] = "D"
                        flatten(child, path, out)
                    }
                }
            }
            return out
        }

        fun Map<NodePath, String>.subtree(path: NodePath) =
            filterKeys { it == path || it.startsWith("$path$DIR_SEP") }.mapKeys { it.key.removePrefix(path) }

        fun MutableMap<NodePath, String>.removeTree(path: NodePath) {
            keys.removeAll { it == path || it.startsWith("$path$DIR_SEP") }
        }

        fun MutableMap<NodePath, String>.copyTree(path: NodePath, from: Map<NodePath, String>) =
            putAll(from.subtree(path).mapKeys { path + it.key })

        /** [newFlat] provides the content of new and changed nodes, because the diff doesn't contain digests. */
        fun applyDiff(dir: DirNode, parent: NodePath, state: MutableMap<NodePath, String>, newFlat: Map<NodePath, String>) {
            for (node in dir.children) {
                val path = parent.append(node)
                when (node) {
                    is FileNode -> {
                        state.removeTree(path)
                        if (node.state != FileState.DeletedFile) state.copyTree(path, newFlat)
                    }
                    is DirNode -> when (node.state) {
                        DirState.DeletedDir -> state.removeTree(path)
                        DirState.DirToFile -> {
                            state.removeTree(path)
                            state.copyTree(path, newFlat)
                        }
                        DirState.NewDir, DirState.FileToDir -> {
                            state.removeTree(path)
                            if (node.children.isEmpty()) state.copyTree(path, newFlat) else { // empty: whole copy or empty dir
                                state[path] = "D"
                                applyDiff(node, path, state, newFlat)
                            }
                        }
                        DirState.KeptDir -> applyDiff(node, path, state, newFlat)
                    }
                }
            }
        }

        /**
         * Checks every node of the diff against the old and new tree:
         * - its state matches the nodes at its path in both trees (this also checks file vs dir),
         * - a node that isn't deleted really differs, so the diff is minimal,
         * - [Node.copiedPaths] is exactly the list of old paths with the same content, in pre-order
         *   (`null` if there are none, always `null` for deleted nodes and empty directories),
         * - deleted directories and [DirState.DirToFile] nodes have no children, or with `expandDeleted` exactly the old subtree.
         * [oldPathsByContent] maps the content of a subtree (see [subtree]) to all old paths with that content.
         */
        fun verifyNodes(
            dir: DirNode,
            parent: NodePath,
            oldFlat: Map<NodePath, String>,
            newFlat: Map<NodePath, String>,
            oldPathsByContent: Map<Map<NodePath, String>, List<NodePath>>,
            expandDeleted: Boolean,
            message: String,
        ) {
            for (node in dir.children) {
                val path = parent.append(node)
                val info = "$message\nat `$path`"
                val old = oldFlat[path]
                val new = newFlat[path]
                assertTrue(old != null || new != null, "$info\nnode is in neither tree")
                val expectedState = when (new) {
                    null -> if (old == "D") "DeletedDir" else "DeletedFile"
                    "D" -> when (old) {
                        null -> "NewDir"
                        "D" -> "KeptDir"
                        else -> "FileToDir"
                    }
                    else -> when (old) {
                        null -> "NewFile"
                        "D" -> "DirToFile"
                        else -> "ChangedFile"
                    }
                }
                val state = when (node) {
                    is FileNode -> node.state.name
                    is DirNode -> node.state.name
                }
                assertEquals(expectedState, state, "$info\nwrong state")
                if (new == null) {
                    assertEquals(null, node.copiedPaths, "$info\ndeleted node has copies")
                } else {
                    val content = newFlat.subtree(path)
                    assertNotEquals(oldFlat.subtree(path), content, "$info\nunchanged node is reported")
                    val isEmptyDir = new == "D" && content.size == 1
                    assertEquals(if (isEmptyDir) null else oldPathsByContent[content], node.copiedPaths, "$info\nwrong copies")
                }
                if (node !is DirNode) continue
                if (node.state == DirState.DeletedDir || node.state == DirState.DirToFile) {
                    val expectedChildren = if (expandDeleted) oldFlat.subtree(path) - "" else emptyMap()
                    assertEquals(expectedChildren, flatten(node), "$info\nwrong deleted children")
                } else {
                    verifyNodes(node, path, oldFlat, newFlat, oldPathsByContent, expandDeleted, message)
                }
            }
        }

        repeat(5000) { seed ->
            val random = Random(seed)
            val old = DirNode("", DirState.DeletedDir, randomChildren(random, 3))
            val new = DirNode("", DirState.DeletedDir, randomChildren(random, 3))
            val message = "seed=$seed\nold:\n${render(old)}new:\n${render(new)}"

            val oldFlat = flatten(old)
            val newFlat = flatten(new)
            val oldPathsByContent = oldFlat.keys.groupBy { oldFlat.subtree(it) } // keys of flatten are in pre-order
            for (expandDeleted in listOf(false, true)) {
                val result = diff(old, new, expandDeleted)
                val state = oldFlat.toMutableMap()
                applyDiff(result, "", state, newFlat)
                val info = "$message\nexpandDeleted=$expandDeleted\ndiff:\n${render(result, true)}"
                assertEquals(newFlat, state, info)
                assertEquals(DirState.KeptDir, result.state, info)
                verifyNodes(result, "", oldFlat, newFlat, oldPathsByContent, expandDeleted, info)
            }

            assertTrue(diff(old, old).children.isEmpty(), message)
            assertTrue(diff(new, new).children.isEmpty(), message)
        }
    }
}
