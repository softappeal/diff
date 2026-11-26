package ch.softappeal.diff

import kotlin.io.path.Path
import kotlin.io.path.deleteIfExists
import kotlin.test.Test

private fun assertScript(expected: String, snapshot: String? = null) {
    assertString(expected) { script(TEST_DATA, "SHA3-256", snapshot) }
}

class MainTest {
    @Test
    fun scriptFailed() {
        assertFailsWithMessage<IllegalArgumentException>("usage: root digest [ snapshot ]") { main() }
    }

    @Test
    fun scriptDuplicates() {
        assertScript(
            """
                diff null
                - `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                    - `/a.txt`
                    - `/d/a.txt`
            """
        )
    }

    @Test
    fun scriptDiff() {
        val snapshot = "build/snapshot.ser"
        Path(snapshot).deleteIfExists()
        assertScript(
            """
                diff null
                - ``
                    - `a.txt` `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                    - `d`
                        - `a.txt` `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                        - `b.txt` `Z7F2cFtGIGYUIZ9HoFrueuaj7b6FC7viFMU2uYmupNI=`
            """,
            snapshot,
        )
        assertScript(
            """
                diff null
                - ``
            """,
            snapshot,
        )
    }
}
