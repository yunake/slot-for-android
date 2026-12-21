package fyi.slot.konkr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * Real boxes, cut as the shelf cuts them: the DS strip and the Genesis
 * strip go, the Super Nintendo's band stays out, a Super Famicom box and
 * a Famicom cart get no box label. The boxes are the publishers' art, so
 * they are not in the repository: tools/home-art/box_fixtures.py fetches
 * the ones box-fixtures.tsv lists, and without them this test is skipped.
 */
class BoxArtFixturesTest {
    private val manifest = File("../../tools/home-art/box-fixtures.tsv")
    private val boxes = File("build/box-fixtures")

    /** box_fixtures.file_name. */
    private fun fileName(platform: String, name: String): String {
        val sha = MessageDigest.getInstance("SHA-1").digest(name.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return "$platform-${sha.take(12)}.png"
    }

    @Test
    fun realBoxesAreCutWhereTheirArtIs() {
        val rows = manifest.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }
        assumeTrue("run tools/home-art/box_fixtures.py first", rows.all { File(boxes, fileName(it[0], it[4])).exists() })
        for ((platform, region, shell, _, name, expect) in rows.map { it.toRow() }) {
            val (w, h, argb) = decode(File(boxes, fileName(platform, name)))
            val rule = BoxArtLabels.rule(platform, region)!!
            val cut = BoxArtLabels.cut(argb, w, h, rule, BoxArtLabels.wellAspect(shell)!!)
            if (expect == "none") {
                assertNull(name, cut)
                continue
            }
            assertNotNull(name, cut)
            val (left, top, right, bottom) = expect.split(',').map { it.toFloat() }
            assertEquals("$name left", left, cut!!.x.toFloat() / w, 0.01f)
            assertEquals("$name top", top, cut.y.toFloat() / h, 0.01f)
            assertEquals("$name right", right, (cut.x + cut.w).toFloat() / w, 0.01f)
            assertEquals("$name bottom", bottom, (cut.y + cut.h).toFloat() / h, 0.01f)
        }
    }

    /**
     * The box's pixels as ARGB, like Bitmap.getPixels. Unit tests run on
     * the desktop JVM, whose ImageIO decodes PNG; Android's API, which
     * they compile against, has no ImageIO, so it is looked up by name.
     */
    private fun decode(file: File): Triple<Int, Int, IntArray> {
        val image = Class.forName("javax.imageio.ImageIO").getMethod("read", File::class.java).invoke(null, file)!!
        val type = image.javaClass
        val w = type.getMethod("getWidth").invoke(image) as Int
        val h = type.getMethod("getHeight").invoke(image) as Int
        val getRgb = type.getMethod(
            "getRGB", Int::class.java, Int::class.java, Int::class.java, Int::class.java,
            IntArray::class.java, Int::class.java, Int::class.java,
        )
        return Triple(w, h, getRgb.invoke(image, 0, 0, w, h, null, 0, w) as IntArray)
    }

    private data class Row(
        val platform: String,
        val region: String,
        val shell: String,
        val repo: String,
        val name: String,
        val expect: String,
    )

    private fun List<String>.toRow() = Row(this[0], this[1], this[2], this[3], this[4], this[5])
}
