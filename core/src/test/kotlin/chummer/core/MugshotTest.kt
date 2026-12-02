package chummer.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

/** The portrait the character list shows: the main one of the stored mugshots, or nothing. Needs no Chummer files. */
class MugshotTest {
    private val first = byteArrayOf(1, 2, 3, 4)
    private val second = byteArrayOf(9, 8, 7)
    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)

    private fun character(index: String, vararg mugshots: String): CharacterFile {
        val list = if (mugshots.isEmpty()) "<mugshots />" else "<mugshots>" + mugshots.joinToString("") { "<mugshot>$it</mugshot>" } + "</mugshots>"
        return CharacterIo.read("<character><mainmugshotindex>$index</mainmugshotindex>$list</character>".byteInputStream())
    }

    @Test
    fun theMainMugshotIsTheOneTheIndexPointsAt() {
        assertArrayEquals(first, character("0", b64(first), b64(second)).mainMugshot())
        assertArrayEquals(second, character("1", b64(first), b64(second)).mainMugshot())
    }

    @Test
    fun lineBreaksInTheTextDoNotMatter() {
        val text = b64(first)
        assertArrayEquals(first, character("0", text.substring(0, 3) + "\n    " + text.substring(3)).mainMugshot())
    }

    @Test
    fun noMugshotGivesNull() {
        assertNull(character("-1").mainMugshot())
        assertNull(character("-1", b64(first)).mainMugshot())
        assertNull(character("3", b64(first)).mainMugshot())
        assertNull(character("0", "").mainMugshot())
        assertNull(character("0", "!!not base64!!").mainMugshot())
        assertNull(CharacterIo.read("<character />".byteInputStream()).mainMugshot())
    }
}
