package ch.softappeal.diff

import kotlin.test.Test

private fun assertDiff(old: DirNode, new: DirNode, expected: String) {
    assertString(expected) { printNode(diff(old, new)) }
}

class DiffTest {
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
                    - `dir2` DeletedDir
                        - `file2` DeletedFile
                    - `file1` DeletedFile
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
                    - `toBeMoved` DeletedDir
                        - `a` DeletedFile
                        - `dir` DeletedDir
                            - `b` DeletedFile
                - `newDir` NewDir
                - `renamed` NewDir < `/dir/toBeMoved` `/toBeMoved`
                - `toBeMoved` DeletedDir
                    - `a` DeletedFile
                    - `dir` DeletedDir
                        - `b` DeletedFile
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
                    - `a` DeletedFile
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
                    - `deletedDir` DeletedDir
                        - `deletedFile` DeletedFile
                    - `deletedFile` DeletedFile
                    - `dir-file` DeletedFile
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
                        - `g` DeletedFile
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
            - ``
                - `d` DeletedDir
                    - `a` DeletedFile
                    - `e` DeletedDir
                - `d2` NewDir
                    - `a` NewFile < `/d/a`
        """,
    )
}
