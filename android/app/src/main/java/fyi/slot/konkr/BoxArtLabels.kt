package fyi.slot.konkr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/*
 * Labels cut from a game's front box (Settings > Systems > <system> >
 * Labels: BOX ART). Each system's rule says which band of its boxes is
 * packaging rather than art (the DS's "NINTENDO DS" strip, the Genesis's
 * GAME GEAR band along the bottom), where to find that band's edge, and which part of the
 * rest to keep; the cut then has the label well's own shape, so the shelf
 * shows it unsqueezed. The rules are data, the cut is deterministic: no
 * guess beyond the strongest straight edge where the rule says the band ends.
 */
internal object BoxArtLabels {
    /** ScreenScraper's (and the art set's) front box. */
    const val BOX = "box-2D"

    enum class Side { LEFT, TOP, RIGHT, BOTTOM }

    /**
     * A band of packaging along one side: its edge is the strongest
     * straight line between [from] and [to] (fractions of the box's width
     * for LEFT and RIGHT, of its height for TOP and BOTTOM). Without a
     * clear one the box is cut at [fallback], or not at all when that is
     * null (a band only some of the system's boxes have). [pad] more is
     * cut past the edge, so its line doesn't show. [outermost]: the band
     * has lines of its own (lettering, a border inside it), so its edge is
     * the clear line farthest from the side, not the strongest.
     */
    data class Band(
        val side: Side,
        val from: Float,
        val to: Float,
        val fallback: Float?,
        val pad: Float = 0.012f,
        val outermost: Boolean = false,
    )

    /**
     * A system's boxes: the bands to cut off, then where the well-shaped
     * cut sits in what is left (0 = left / top, 0.5 = centre), and how
     * much of it the cut must keep (less: the box is no label for this
     * well, and the cart keeps its real label).
     */
    data class Rule(
        val bands: List<Band> = emptyList(),
        val anchorX: Float = 0.5f,
        val anchorY: Float = 0.5f,
        val minKeep: Float = MIN_KEEP,
    )

    data class Cut(val x: Int, val y: Int, val w: Int, val h: Int)

    /** Less of the box than this, and it is not the game's box any more. */
    const val MIN_KEEP = 0.5f
    /** Smaller boxes are thumbnails: not worth a label. */
    const val MIN_SIDE = 120
    /** A box's own shape: anything else is not a flat front. */
    const val MIN_ASPECT = 0.4f
    const val MAX_ASPECT = 2.6f
    /** A band's edge must stand out this much from the box's usual lines. */
    const val EDGE_CONTRAST = 2.5f

    /** Every system whose Labels row offers the box (settings.rs
     *  BOX_ART_PLATFORMS; a test checks both lists agree), by platform,
     *  with region overrides keyed "<platform>/<region>". */
    //
    // Not offered: the Master System (its western carts' well is a strip
    // seven times wider than tall), the WonderSwan (2.7 wide against
    // portrait boxes: a quarter of the box), the Pokémon mini (its boxes
    // are mostly a photo of the cart itself) and the Neo Geo (arcade sets,
    // no one box, and a small landscape well). Game Boy, GBA, PICO-8 and
    // Android carts have their own art paths.
    val RULES: Map<String, Rule> = mapOf(
        // Portrait boxes, 0.73; the NES well is portrait too. Famicom carts
        // (the fc shell, 2.0 wide) keep their real label: no box fits.
        Systems.NES to Rule(),
        // US and PAL boxes are landscape (1.37) with a "SUPER NINTENDO"
        // band along the bottom on most; the title sits high. Super
        // Famicom boxes are portrait (0.55) and fall back.
        Systems.SNES to Rule(listOf(Band(Side.BOTTOM, 0.10f, 0.24f, null)), anchorY = 0.3f),
        // Later Genesis and western Mega Drive boxes carry the system's
        // name down the left (7-14 %); early ones a band across the top and
        // "16-BIT CARTRIDGE" along the bottom, which the landscape cut,
        // a little above the middle, leaves out. Japanese ones have neither.
        // The strip has a border and lettering inside it: its outer edge.
        Systems.MD to Rule(
            listOf(Band(Side.LEFT, 0.06f, 0.18f, null, pad = 0.03f, outermost = true)),
            anchorY = 0.3f,
            minKeep = 0.45f,
        ),
        // "SEGA GAME GEAR" along the bottom of western boxes (about 18 %).
        Systems.GG to Rule(listOf(Band(Side.BOTTOM, 0.10f, 0.24f, null))),
        // "NEOGEO POCKET" along the bottom (about 7 %); a nearly square box
        // in a 1.8-wide well keeps half of it.
        Systems.NGP to Rule(listOf(Band(Side.BOTTOM, 0.04f, 0.12f, null)), minKeep = 0.45f),
        Systems.LYNX to Rule(),
        // HuCard jewel cases are square, TurboGrafx boxes portrait.
        Systems.PCE to Rule(),
        // The "NINTENDO DS" strip down the left, 12-14 % of the width.
        Systems.NDS to Rule(listOf(Band(Side.LEFT, 0.07f, 0.16f, 0.13f))),
    )

    /** A region's boxes where they differ from the system's, keyed
     *  "<platform>/<region>" by the box's own region. */
    val REGION_RULES: Map<String, Rule> = mapOf(
        // US boxes add a black panel down the right (12-24 %), with the
        // seal and the blurb: its outer edge.
        "${Systems.SNES}/us" to Rule(
            listOf(
                Band(Side.BOTTOM, 0.10f, 0.24f, null),
                Band(Side.RIGHT, 0.12f, 0.24f, null, outermost = true),
            ),
            anchorY = 0.3f,
        ),
        // Some US boxes have "GAME GEAR" down the left (about 14 %) where
        // others have the band along the bottom.
        "${Systems.GG}/us" to Rule(
            listOf(
                Band(Side.BOTTOM, 0.10f, 0.24f, null),
                Band(Side.LEFT, 0.10f, 0.18f, null, pad = 0.02f, outermost = true),
            ),
            minKeep = 0.45f,
        ),
    )

    /** The label wells, as slot-ui draws them (home_art.rs), width to height. */
    val WELLS: Map<String, Pair<Int, Int>> = mapOf(
        "nes" to (145 to 239), "fc" to (269 to 133),
        "snes" to (269 to 92), "snes_us" to (185 to 84),
        "md" to (216 to 179), "md_jp" to (232 to 175), "md_ea" to (218 to 240),
        "md_accolade" to (229 to 221), "md_codemasters" to (214 to 211),
        "md_vr" to (248 to 118), "md_sk" to (276 to 29),
        "ngp" to (252 to 138), "ws" to (293 to 108), "gg" to (256 to 185),
        "gg_codemasters" to (231 to 295),
        "sms" to (296 to 42), "sms_jp" to (254 to 209), "sms_card" to (279 to 290),
        "lynx" to (302 to 211), "pokemini" to (274 to 149),
        "neogeo" to (145 to 97), "pce" to (284 to 243), "nds" to (256 to 283),
    )

    /** The systems the player set to box art (Settings > Systems > Labels),
     *  as Rust last told (MainActivity.nativeBoxArtLabels). */
    @Volatile var systems: Set<String> = emptySet()

    fun parse(list: String?): Set<String> =
        list.orEmpty().split(',').map { it.trim() }.filter { it in RULES }.toSet()

    fun on(platform: String): Boolean = platform in systems && platform in RULES

    fun rule(platform: String, region: String): Rule? = REGION_RULES["$platform/$region"] ?: RULES[platform]

    /** Width over height of a shell's label well, or null for a shell
     *  slot. knows no well for. */
    fun wellAspect(shell: String): Float? = WELLS[shell]?.let { (w, h) -> w.toFloat() / h }

    // ---------------------------------------------------------------- cut ---

    private fun luma(argb: Int): Int =
        (((argb shr 16) and 0xff) * 299 + ((argb shr 8) and 0xff) * 587 + (argb and 0xff) * 114) / 1000

    /** The opaque part of the box (a scan may come with a transparent
     *  margin), as x0, y0, x1, y1 inclusive; null when nearly all clear. */
    internal fun opaque(argb: IntArray, w: Int, h: Int): IntArray? {
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) if ((argb[y * w + x] ushr 24) > 128) {
            if (x < x0) x0 = x; if (x > x1) x1 = x
            if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        return if (x1 - x0 < w / 4 || y1 - y0 < h / 4) null else intArrayOf(x0, y0, x1, y1)
    }

    /**
     * Mean luminance step across each line between [a] and [b] inside the
     * box (columns for LEFT/RIGHT, rows for TOP/BOTTOM): index i is the
     * step from line i to line i + 1.
     */
    internal fun profile(argb: IntArray, w: Int, box: IntArray, vertical: Boolean): FloatArray {
        val (x0, y0, x1, y1) = box.toList()
        return if (vertical) FloatArray(x1 - x0) { i ->
            val x = x0 + i
            var sum = 0L
            for (y in y0..y1) sum += kotlin.math.abs(luma(argb[y * w + x + 1]) - luma(argb[y * w + x]))
            sum.toFloat() / (y1 - y0 + 1)
        } else FloatArray(y1 - y0) { i ->
            val y = y0 + i
            var sum = 0L
            for (x in x0..x1) sum += kotlin.math.abs(luma(argb[(y + 1) * w + x]) - luma(argb[y * w + x]))
            sum.toFloat() / (x1 - x0 + 1)
        }
    }

    /**
     * Where a band ends, as a distance in pixels from its side: the
     * strongest line in the band's range (the farthest, for an outermost
     * band) that stands out from the box's median line by EDGE_CONTRAST,
     * else the fallback (null: the box has no such band).
     */
    internal fun bandEdge(profile: FloatArray, band: Band): Int? {
        val n = profile.size + 1
        val sorted = profile.sorted()
        val median = sorted.getOrElse(sorted.size / 2) { 0f }
        val far = band.side == Side.RIGHT || band.side == Side.BOTTOM
        // Distance d from the side: the step between lines d - 1 and d.
        fun step(d: Int): Float = profile.getOrElse(if (far) n - 1 - d else d - 1) { 0f }
        val lo = (band.from * n).toInt().coerceAtLeast(1)
        val hi = (band.to * n).toInt().coerceAtMost(n - 2)
        val least = EDGE_CONTRAST * median.coerceAtLeast(1f)
        var best = -1
        if (band.outermost) {
            for (d in hi downTo lo) if (step(d) >= least) { best = d; break }
        } else {
            for (d in lo..hi) if (best < 0 || step(d) > step(best)) best = d
        }
        val clear = best >= 0 && step(best) >= least
        return if (clear) best else band.fallback?.let { (it * n).toInt() }
    }

    /**
     * The part of a box to keep as a label for a well of [aspect] (width
     * over height): the box without its scan margin and packaging bands,
     * then cut to the well's shape. Null when the box is too small, of no
     * box's shape, or would lose more than the rule allows.
     */
    fun cut(argb: IntArray, w: Int, h: Int, rule: Rule, aspect: Float): Cut? {
        if (w < MIN_SIDE || h < MIN_SIDE || aspect <= 0f || argb.size < w * h) return null
        val box = opaque(argb, w, h) ?: return null
        // A few pixels of the scan's own edge (paper, shadow) go first.
        val trim = maxOf(2, (minOf(box[2] - box[0], box[3] - box[1]) * 0.004f).toInt())
        box[0] += trim; box[1] += trim; box[2] -= trim; box[3] -= trim
        val outer = (box[2] - box[0] + 1).toFloat() / (box[3] - box[1] + 1)
        if (outer !in MIN_ASPECT..MAX_ASPECT) return null
        for (band in rule.bands) {
            val vertical = band.side == Side.LEFT || band.side == Side.RIGHT
            val span = if (vertical) box[2] - box[0] + 1 else box[3] - box[1] + 1
            val edge = bandEdge(profile(argb, w, box, vertical), band) ?: continue
            val cut = (edge + band.pad * span).toInt().coerceIn(0, span / 2)
            when (band.side) {
                Side.LEFT -> box[0] += cut
                Side.TOP -> box[1] += cut
                Side.RIGHT -> box[2] -= cut
                Side.BOTTOM -> box[3] -= cut
            }
        }
        val rw = box[2] - box[0] + 1
        val rh = box[3] - box[1] + 1
        if (rw < MIN_SIDE / 2 || rh < MIN_SIDE / 2) return null
        val (cw, ch) = if (rw.toFloat() / rh > aspect) (rh * aspect).toInt() to rh
            else rw to (rw / aspect).toInt()
        if (cw < 16 || ch < 16) return null
        if (cw.toFloat() * ch / (rw.toFloat() * rh) < rule.minKeep) return null
        val x = box[0] + ((rw - cw) * rule.anchorX).toInt()
        val y = box[1] + ((rh - ch) * rule.anchorY).toInt()
        return Cut(x, y, cw, ch)
    }

    /**
     * Whether a well can take this system's boxes at all: a box of the
     * usual [boxAspect] keeps at least the rule's share in it. Settings
     * offers BOX ART only for systems where the usual cart's well can.
     */
    fun fits(rule: Rule, boxAspect: Float, wellAspect: Float): Boolean {
        val keep = if (boxAspect > wellAspect) wellAspect / boxAspect else boxAspect / wellAspect
        return keep >= rule.minKeep
    }

    /** The bytes are an image (ScreenScraper answers a missing file with
     *  an HTML page and HTTP 200): PNG, JPEG, WebP or GIF. */
    fun isImage(bytes: ByteArray): Boolean {
        fun at(i: Int, vararg b: Int) = b.withIndex().all { (k, v) -> bytes.getOrNull(i + k)?.toInt()?.and(0xff) == v }
        return at(0, 0x89, 0x50, 0x4e, 0x47) || at(0, 0xff, 0xd8, 0xff) ||
            (at(0, 0x52, 0x49, 0x46, 0x46) && at(8, 0x57, 0x45, 0x42, 0x50)) || at(0, 0x47, 0x49, 0x46)
    }

    /** The box's label as stored for the shelf (a PNG at most [max] on its
     *  longer side), or null: then the cart takes its real label. */
    fun labelPng(bytes: ByteArray, platform: String, region: String, shell: String, max: Int): ByteArray? {
        if (!isImage(bytes)) return null
        val rule = rule(platform, region) ?: return null
        val aspect = wellAspect(shell) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in MIN_SIDE..4096 || bounds.outHeight !in MIN_SIDE..4096) return null
        val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        var cropped: Bitmap? = null
        var scaled: Bitmap? = null
        try {
            val argb = IntArray(source.width * source.height)
            source.getPixels(argb, 0, source.width, 0, 0, source.width, source.height)
            val cut = cut(argb, source.width, source.height, rule, aspect) ?: return null
            cropped = Bitmap.createBitmap(source, cut.x, cut.y, cut.w, cut.h)
            var image: Bitmap = cropped
            val k = minOf(1f, max.toFloat() / maxOf(image.width, image.height))
            if (k < 1f) {
                scaled = Bitmap.createScaledBitmap(image, (image.width * k).toInt().coerceAtLeast(1),
                    (image.height * k).toInt().coerceAtLeast(1), true)
                image = scaled
            }
            val out = ByteArrayOutputStream()
            return if (image.compress(Bitmap.CompressFormat.PNG, 100, out)) out.toByteArray() else null
        } finally {
            scaled?.recycle()
            if (cropped !== source) cropped?.recycle()
            source.recycle()
        }
    }
}
