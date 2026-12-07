package ch.softappeal.diff

import kotlin.io.path.Path
import kotlin.io.path.deleteIfExists
import kotlin.test.Test

private const val SNAPSHOT = "build/snapshot.ser"

private fun assertScript(expected: String) {
    assertString(expected) { script(TEST_RESOURCES, "SHA3-256", SNAPSHOT) }
}

class MainTest {
    @Test
    fun scriptFailed() {
        assertFailsWithMessage<IllegalArgumentException>("usage: root digest snapshot") { main() }
    }

    @Test
    fun scriptDiff() {
        Path(SNAPSHOT).deleteIfExists()
        assertScript(
            """
                diff null
                - duplicates
                    - `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                        - `/a.txt`
                        - `/d/a.txt`
                - node
                    - ``
                        - `a.txt` `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                        - `d`
                            - `a.txt` `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                            - `b.txt` `Z7F2cFtGIGYUIZ9HoFrueuaj7b6FC7viFMU2uYmupNI=`
            """
        )
        assertScript(
            """
                diff null
                - duplicates
                    - `+eLqqkLZ/p5VipuO8b82bxkKrKqDutJkHuEG6QQQluQ=`
                        - `/a.txt`
                        - `/d/a.txt`
                - diff
                    - ``
            """
        )
    }
}
