package fyi.slot.konkr

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BoxArtLabelsTest {
    @After fun reset() { BoxArtLabels.systems = emptySet() }

    /** A box: [band] pixels of flat colour along the left, then busy art. */
    private fun box(w: Int, h: Int, band: Int = 0, side: BoxArtLabels.Side = BoxArtLabels.Side.LEFT): IntArray =
        IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val inBand = when (side) {
                BoxArtLabels.Side.LEFT -> x < band
                BoxArtLabels.Side.TOP -> y < band
                BoxArtLabels.Side.RIGHT -> x >= w - band
                BoxArtLabels.Side.BOTTOM -> y >= h - band
            }
            if (inBand) 0xfff0f0f0.toInt()
            else {
                // Soft art: a slow gradient with gentle texture, no lines.
                val v = (96 + (x * 3 + y * 2) % 48 + ((x / 7 + y / 5) % 3) * 4).coerceIn(0, 255)
                (0xff shl 24) or (v shl 16) or ((v / 2) shl 8) or (255 - v)
            }
        }

    private fun aspect(cut: BoxArtLabels.Cut) = cut.w.toFloat() / cut.h

    private fun near(message: String, expected: Int, actual: Int, within: Int) =
        assertTrue("$message: $actual, not $expected ± $within", kotlin.math.abs(expected - actual) <= within)

    @Test
    fun theDsStripIsCutAtItsEdgeAndTheRestFillsTheWell() {
        val rule = BoxArtLabels.RULES.getValue(Systems.NDS)
        val well = BoxArtLabels.wellAspect("nds")!!
        val cut = BoxArtLabels.cut(box(500, 460, band = 66), 500, 460, rule, well)!!
        // Edge at 66, 6 px past it, then the scan's 2 px.
        assertTrue("cut starts after the strip: ${cut.x}", cut.x in 66 + 6..66 + 14)
        assertEquals(well, aspect(cut), 0.01f)
        // What is left after the strip is nearly square: little is lost.
        assertTrue(cut.w * cut.h >= 0.85f * (500 - cut.x) * 456)
    }

    @Test
    fun aBoxWithNoClearStripEdgeIsCutWhereTheStripUsuallyEnds() {
        val rule = BoxArtLabels.RULES.getValue(Systems.NDS)
        val flat = IntArray(500 * 460) { 0xff808080.toInt() }
        val cut = BoxArtLabels.cut(flat, 500, 460, rule, BoxArtLabels.wellAspect("nds")!!)!!
        val inner = 500 - 4
        val fallback = (0.13f * inner).toInt() + (0.012f * inner).toInt()
        // Then centred across what is left, at the well's shape.
        val left = 2 + fallback
        val centred = left + ((496 - fallback) - (456 * BoxArtLabels.wellAspect("nds")!!).toInt()) / 2
        near("fallback cut", centred, cut.x, 3)
    }

    @Test
    fun theStripEdgeIsLookedForOnlyWhereTheRuleSays() {
        // An edge at 40 % (art, not packaging) is never taken for the strip.
        val band = BoxArtLabels.Band(BoxArtLabels.Side.LEFT, 0.07f, 0.16f, 0.13f)
        val profile = FloatArray(499) { 1f }.also { it[199] = 50f; it[59] = 4f }
        assertEquals(60, BoxArtLabels.bandEdge(profile, band))
        // A weak edge alone is no edge: the fallback.
        val weak = FloatArray(499) { 1f }.also { it[59] = 2f }
        assertEquals((0.13f * 500).toInt(), BoxArtLabels.bandEdge(weak, band))
    }

    @Test
    fun aBandOnlySomeBoxesHaveIsCutOnlyWhenItsEdgeIsThere() {
        // Genesis boxes have the strip, Japanese Mega Drive boxes don't.
        val rule = BoxArtLabels.RULES.getValue(Systems.MD)
        val band = rule.bands.single()
        assertNull(BoxArtLabels.bandEdge(FloatArray(499) { 1f }, band))
        val well = BoxArtLabels.wellAspect("md")!!
        val plain = BoxArtLabels.cut(box(360, 500), 360, 500, rule, well)!!
        val strip = BoxArtLabels.cut(box(360, 500, band = 40), 360, 500, rule, well)!!
        // Without the strip the full width is kept; with it, none of it.
        assertEquals(356, plain.w)
        assertTrue("past the strip: ${strip.x}", strip.x >= 40)
        assertEquals(well, aspect(strip), 0.02f)
    }

    /** Each system's usual boxes (width over height, measured on
     *  ScreenScraper's), and whether its usual cart's well takes them. */
    private val usualBoxes = listOf(
        Triple(Systems.NES, "nes", 0.73f) to true,
        Triple(Systems.NES, "fc", 0.73f) to false,
        // US and PAL boxes less their bottom band; Super Famicom boxes.
        Triple(Systems.SNES, "snes_us", 1.61f) to true,
        Triple(Systems.SNES, "snes", 1.61f) to true,
        Triple(Systems.SNES, "snes", 0.55f) to false,
        Triple(Systems.MD, "md", 0.62f) to true,
        Triple(Systems.MD, "md_jp", 0.71f) to true,
        Triple(Systems.MD, "md_ea", 0.62f) to true,
        Triple(Systems.GG, "gg", 0.89f) to true,
        Triple(Systems.NGP, "ngp", 0.92f) to true,
        Triple(Systems.LYNX, "lynx", 0.81f) to true,
        Triple(Systems.PCE, "pce", 1.0f) to true,
        Triple(Systems.PCE, "pce", 0.7f) to true,
        Triple(Systems.NDS, "nds", 0.78f) to true,
    )

    @Test
    fun eachSystemsUsualBoxFitsItsUsualWell() {
        for ((case, fits) in usualBoxes) {
            val (platform, shell, box) = case
            val rule = BoxArtLabels.RULES.getValue(platform)
            assertEquals("$platform $shell $box", fits, BoxArtLabels.fits(rule, box, BoxArtLabels.wellAspect(shell)!!))
        }
        // Offered systems all appear here.
        assertEquals(BoxArtLabels.RULES.keys, usualBoxes.map { it.first.first }.toSet())
    }

    @Test
    fun systemsWhoseWellsTakeNoBoxDoNotOfferIt() {
        // Western Master System strip, WonderSwan, Neo Geo: a quarter of a
        // box or less. Pokémon mini boxes are a photo of the cart.
        val sms = BoxArtLabels.Rule()
        assertFalse(BoxArtLabels.fits(sms, 0.71f, BoxArtLabels.wellAspect("sms")!!))
        assertFalse(BoxArtLabels.fits(sms, 0.73f, BoxArtLabels.wellAspect("ws")!!))
        for (platform in listOf(Systems.SMS, Systems.WS, Systems.POKEMINI, Systems.NEOGEO))
            assertFalse(platform, platform in BoxArtLabels.RULES)
    }

    @Test
    fun bandsOnEverySideAreCutFromTheirOwnSide() {
        for (side in BoxArtLabels.Side.entries) {
            val band = BoxArtLabels.Band(side, 0.05f, 0.25f, 0.15f, pad = 0f)
            val rule = BoxArtLabels.Rule(listOf(band), minKeep = 0f)
            val vertical = side == BoxArtLabels.Side.LEFT || side == BoxArtLabels.Side.RIGHT
            val cut = BoxArtLabels.cut(box(400, 400, band = 60, side = side), 400, 400, rule, 1f)!!
            // The kept square never reaches into the band.
            when (side) {
                BoxArtLabels.Side.LEFT -> assertTrue("$side ${cut.x}", cut.x >= 60)
                BoxArtLabels.Side.TOP -> assertTrue("$side ${cut.y}", cut.y >= 60)
                BoxArtLabels.Side.RIGHT -> assertTrue("$side ${cut.x + cut.w}", cut.x + cut.w <= 340)
                BoxArtLabels.Side.BOTTOM -> assertTrue("$side ${cut.y + cut.h}", cut.y + cut.h <= 340)
            }
            // Square well: the side across the band is what is left of it.
            near(side.name, 340 - 2, if (vertical) cut.w else cut.h, 4)
        }
    }

    @Test
    fun everyCutHasItsWellsShape() {
        for ((shell, _) in BoxArtLabels.WELLS) {
            val well = BoxArtLabels.wellAspect(shell)!!
            val cut = BoxArtLabels.cut(box(600, 600), 600, 600, BoxArtLabels.Rule(minKeep = 0f), well) ?: continue
            assertEquals(shell, well, aspect(cut), 0.02f * well)
        }
    }

    @Test
    fun aBoxThatWouldLoseMostOfItselfIsNoLabel() {
        // A portrait box in the Super Nintendo's long landscape well: a sliver.
        val portrait = box(360, 500)
        assertNull(BoxArtLabels.cut(portrait, 360, 500, BoxArtLabels.Rule(), BoxArtLabels.wellAspect("snes")!!))
        assertFalse(BoxArtLabels.fits(BoxArtLabels.Rule(), 0.72f, BoxArtLabels.wellAspect("snes")!!))
        assertTrue(BoxArtLabels.fits(BoxArtLabels.Rule(), 0.72f, BoxArtLabels.wellAspect("nes")!!))
    }

    @Test
    fun tinyOddOrClearImagesAreNoBox() {
        val rule = BoxArtLabels.Rule()
        assertNull(BoxArtLabels.cut(box(100, 140), 100, 140, rule, 0.8f))
        // A banner, not a box front.
        assertNull(BoxArtLabels.cut(box(900, 200), 900, 200, rule, 2f))
        assertNull(BoxArtLabels.cut(IntArray(400 * 400), 400, 400, rule, 1f))
        // Fewer pixels than the size says.
        assertNull(BoxArtLabels.cut(IntArray(10), 400, 400, rule, 1f))
    }

    @Test
    fun aTransparentMarginIsNotPartOfTheBox() {
        val w = 500; val h = 500
        val art = box(w, h)
        for (i in art.indices) if (i % w < 50 || i / w < 30) art[i] = 0
        val cut = BoxArtLabels.cut(art, w, h, BoxArtLabels.Rule(minKeep = 0f), 1f)!!
        assertTrue(cut.x >= 50 && cut.y >= 30)
    }

    @Test
    fun anHtmlPageInsteadOfAnImageIsNoBox() {
        // ScreenScraper's image.php answers a missing file with HTTP 200 and this.
        assertFalse(BoxArtLabels.isImage("<br />\n<b>Warning</b>:  getimagesize(...)".toByteArray()))
        assertFalse(BoxArtLabels.isImage(ByteArray(0)))
        assertTrue(BoxArtLabels.isImage(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a)))
        assertTrue(BoxArtLabels.isImage(byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xe0.toByte())))
        assertTrue(BoxArtLabels.isImage("RIFF\u0000\u0000\u0000\u0000WEBPVP8L".toByteArray()))
    }

    @Test
    fun settingsAndAndroidOfferTheBoxForTheSameSystems() {
        val rust = File("../../crates/slot-android/src/settings.rs").readText()
        val block = Regex("""BOX_ART_PLATFORMS: \[slot_store::Platform; \d+] = \[(.*?)];""", RegexOption.DOT_MATCHES_ALL)
            .find(rust)!!.groupValues[1]
        val names = mapOf("Nes" to Systems.NES, "Snes" to Systems.SNES, "Md" to Systems.MD, "Sms" to Systems.SMS,
            "Gg" to Systems.GG, "Ngp" to Systems.NGP, "Ws" to Systems.WS, "Lynx" to Systems.LYNX,
            "Pokemini" to Systems.POKEMINI, "NeoGeo" to Systems.NEOGEO, "Pce" to Systems.PCE, "Nds" to Systems.NDS,
            "Gb" to Systems.GB, "Gbc" to Systems.GBC, "Gba" to Systems.GBA, "Pico8" to Systems.PICO8)
        val offered = Regex("""Platform::(\w+)""").findAll(block).map { names.getValue(it.groupValues[1]) }.toSet()
        assertEquals(offered, BoxArtLabels.RULES.keys)
        // Never the Game Boy family (its own art set), PICO-8 or Android.
        for (platform in listOf(Systems.GB, Systems.GBC, Systems.GBA, Systems.PICO8))
            assertFalse(platform in BoxArtLabels.RULES)
        // Every offered system's carts have a well the cut knows.
        assertTrue(offered.all { it in HomeCartLabels.LABEL_PLATFORMS })
    }

    @Test
    fun theSettingIsReadOnlyForSystemsThatOfferIt() {
        assertEquals(setOf(Systems.NDS, Systems.SNES), BoxArtLabels.parse("NDS, SNES,GB,PICO8,,nonsense"))
        assertEquals(emptySet<String>(), BoxArtLabels.parse(null))
        BoxArtLabels.systems = BoxArtLabels.parse("NDS")
        assertTrue(BoxArtLabels.on(Systems.NDS))
        assertFalse(BoxArtLabels.on(Systems.SNES))
    }
}
