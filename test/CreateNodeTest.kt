package ch.softappeal.diff

import kotlin.test.Test

const val TEST_DATA = "testData"

class FileSystemTest {
    @Test
    fun createNode() {
        assertString(
            """
                - ``
                    - `a.txt` `z80ghJXVZe9m59/5+Ydk2g==`
                    - `d`
                        - `a.txt` `z80ghJXVZe9m59/5+Ydk2g==`
                        - `b.txt` `xMpCOKC5I4INzFCab3WEmw==`
            """
        ) { printNode(createNode(TEST_DATA, "MD5"), false) }
    }
}
