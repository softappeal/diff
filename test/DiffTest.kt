package ch.softappeal.diff

import kotlin.test.Test
import kotlin.test.assertEquals

private fun assertDiff(old: DirNode, new: DirNode, expected: String, expandDeleted: Boolean = false) {
    assertString(expected) { printDiff(old, new, expandDeleted) }
}

/** Checks both modes; [expectedExpanded] is the result for `expandDeleted = true` (by default the same as [expected]). */
private fun assertDiffBothModes(old: DirNode, new: DirNode, expected: String, expectedExpanded: String = expected) {
    assertDiff(old, new, expected)
    assertDiff(old, new, expectedExpanded, expandDeleted = true)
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
}
