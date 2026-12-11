package ch.softappeal.diff

import kotlin.test.Test
import kotlin.test.assertFailsWith

private const val TEST_RESOURCES = "testResources"
private const val SNAPSHOT = "build/snapshot"

private fun assertTool(expected: String, expandDeleted: Boolean = false) {
    assertString(expected) {
        if (expandDeleted)
            tool(TEST_RESOURCES, "SHA-256", SNAPSHOT, "--expand-deleted")
        else
            tool(TEST_RESOURCES, "SHA-256", SNAPSHOT)
    }
}

class MainTest {
    @Test
    fun toolFailed() {
        assertFailsWith<IllegalArgumentException> { StringBuilder().tool() }
        assertFailsWith<IllegalArgumentException> { StringBuilder().tool("dummy", "dummy", "dummy", "dummy") }
    }

    @Test
    fun toolOk() {
        val snapshot = FilePath(SNAPSHOT)
        if (snapshot.exists()) snapshot.delete()

        /* TODO
            diff <unknown>
            - duplicates:
                - `X+zrZv/IbzjZUnhsbWlsecLbwjndTpG0ZynXOif7V+k=`
                    - `/testResources\a.txt`
                    - `/testResources\d/testResources\d\a.txt`
            snapshot:
            - ``
                - `testResources\a.txt` `X+zrZv/IbzjZUnhsbWlsecLbwjndTpG0ZynXOif7V+k=`
                - `testResources\d`
                    - `testResources\d\a.txt` `X+zrZv/IbzjZUnhsbWlsecLbwjndTpG0ZynXOif7V+k=`
                    - `testResources\d\b.txt` `a4ayc/80/OGda4BO/1o/V0etpOqiLx1JwB5S3beHW0s=`
         */

        assertTool(
            """

                diff <unknown>
                
                - duplicates:
                    - `X+zrZv/IbzjZUnhsbWlsecLbwjndTpG0ZynXOif7V+k=`
                        - `/a.txt`
                        - `/d/a.txt`
                
                snapshot:
                - ``
                    - `a.txt` `X+zrZv/IbzjZUnhsbWlsecLbwjndTpG0ZynXOif7V+k=`
                    - `d`
                        - `a.txt` `X+zrZv/IbzjZUnhsbWlsecLbwjndTpG0ZynXOif7V+k=`
                        - `b.txt` `a4ayc/80/OGda4BO/1o/V0etpOqiLx1JwB5S3beHW0s=`

            """
        )
        assertTool(
            """

                diff <unknown>
                
                - duplicates:
                    - `X+zrZv/IbzjZUnhsbWlsecLbwjndTpG0ZynXOif7V+k=`
                        - `/a.txt`
                        - `/d/a.txt`
                
                changes:
                - ``

            """
        )
        assertTool(
            """

                diff <unknown>
                
                - duplicates:
                    - `X+zrZv/IbzjZUnhsbWlsecLbwjndTpG0ZynXOif7V+k=`
                        - `/a.txt`
                        - `/d/a.txt`
                
                changes:
                - ``

            """,
            expandDeleted = true,
        )
    }
}
