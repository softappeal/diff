package ch.softappeal.diff

import kotlin.test.Test

class DuplicatesTest {
    @Test
    fun noDuplicates() {
        assertString(
            ""
        ) {
            printDuplicates(
                root {
                    file("a", 0)
                    file("b", 1)
                }
            )
        }
    }

    @Test
    fun duplicates() {
        assertString(
            """
                - duplicates:
                    - `AQ==`
                        - `/a1`
                        - `/dir/a2`
                        - `/dir/a3`
                    - `Ag==`
                        - `/b1`
                        - `/dir/b2`

            """
        ) { printDuplicates(TestRoot) }
    }
}
