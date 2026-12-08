package ch.softappeal.diff

import kotlin.io.path.Path
import kotlin.io.path.deleteIfExists
import kotlin.test.Test
import kotlin.test.assertFailsWith

private const val TEST_RESOURCES = "testResources"
private const val SNAPSHOT = "build/snapshot"

private fun assertTool(expected: String, expandDeleted: Boolean = false) {
    assertString(expected) {
        if (expandDeleted)
            tool(TEST_RESOURCES, "SHA3-256", SNAPSHOT, "--expand-deleted")
        else
            tool(TEST_RESOURCES, "SHA3-256", SNAPSHOT)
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
        Path(SNAPSHOT).deleteIfExists()
        assertTool(
            """

                diff null

                - duplicates
                    - `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                        - `/a.txt`
                        - `/d/a.txt`

                - ``
                    - `a.txt` `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                    - `d`
                        - `a.txt` `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                        - `b.txt` `Z7F2cFtGIGYUIZ9HoFrueuaj7b6FC7viFMU2uYmupNI=`

            """
        )
        assertTool(
            """

                diff null

                - duplicates
                    - `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                        - `/a.txt`
                        - `/d/a.txt`

                - ``

            """
        )
        assertTool(
            """

                diff null

                - duplicates
                    - `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                        - `/a.txt`
                        - `/d/a.txt`

                - ``

            """,
            expandDeleted = true,
        )
    }
}
