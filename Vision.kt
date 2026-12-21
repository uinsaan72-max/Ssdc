package com.nutbot.auto

import android.graphics.Bitmap
import android.graphics.Color

class Bolt(val cx: Int, val baseY: Int, val scale: Float)
class Board(val bolts: List<Bolt>, val stacks: List<List<Int>>)

/**
 * Screen se board padhta hai.
 *  - Har bolt ka neela gol "base" (light-blue disc) dhundhta hai.
 *  - Base ke upar har nut-slot ka color sample karta hai.
 * Colors: 0=red 1=pink 2=yellow 3=green 4=blue, HIDDEN(-1)= "?" wala kala nut.
 * Reference resolution 720px wide (aapki recording); baaki sab scale ho jata hai.
 */
object Vision {
    const val HIDDEN = -1
    private const val STEP = 4

    private fun isBase(p: Int): Boolean {
        val r = Color.red(p); val g = Color.green(p); val b = Color.blue(p)
        return b > 220 && g in 191..234 && r in 141..199
    }

    fun classify(r: Int, g: Int, b: Int): Int? {
        val hsv = FloatArray(3)
        Color.RGBToHSV(r, g, b, hsv)
        val h = hsv[0]; val s = hsv[1]; val v = hsv[2]
        if (v < 0.30f) return HIDDEN
        if (s < 0.40f) return null            // lakdi / rod / khali
        return when {
            h < 15 || h > 345 -> 0
            h < 45 -> null                    // orange glow effect
            h < 75 -> 2
            h < 170 -> 3
            h < 260 -> 4
            h < 345 -> 1
            else -> null
        }
    }

    private fun medianColor(px: IntArray, w: Int, h: Int, x: Int, y: Int, rad: Int): IntArray? {
        val rs = ArrayList<Int>(); val gs = ArrayList<Int>(); val bs = ArrayList<Int>()
        for (yy in (y - rad)..(y + rad)) for (xx in (x - rad)..(x + rad)) {
            if (xx < 0 || yy < 0 || xx >= w || yy >= h) continue
            val p = px[yy * w + xx]
            rs.add(Color.red(p)); gs.add(Color.green(p)); bs.add(Color.blue(p))
        }
        if (rs.isEmpty()) return null
        rs.sort(); gs.sort(); bs.sort()
        val m = rs.size / 2
        return intArrayOf(rs[m], gs[m], bs[m])
    }

    private fun readStack(px: IntArray, w: Int, h: Int, b: Bolt, maxN: Int = 7): List<Int> {
        val out = ArrayList<Int>()
        for (i in 0 until maxN) {
            val y = (b.baseY - 28 * b.scale - 42 * b.scale * i).toInt()
            val x = (b.cx - 30 * b.scale).toInt()
            if (y < 6) break
            val c = medianColor(px, w, h, x, y, 4) ?: break
            val cls = classify(c[0], c[1], c[2]) ?: break
            out.add(cls)
        }
        return out
    }

    /** Game board nahi dikha (ad / next screen / loading) to null. */
    fun readBoard(px: IntArray, w: Int, h: Int): Board? {
        val s = w / 720f
        val gw = w / STEP; val gh = h / STEP
        val mask = BooleanArray(gw * gh)
        for (gy in 0 until gh) for (gx in 0 until gw)
            mask[gy * gw + gx] = isBase(px[(gy * STEP) * w + gx * STEP])
        val seen = BooleanArray(gw * gh)
        val stack = IntArray(gw * gh)
        val minCells = (150 * s * s).toInt()
        val bolts = ArrayList<Bolt>()
        for (start in mask.indices) {
            if (!mask[start] || seen[start]) continue
            var sp = 0
            stack[sp++] = start; seen[start] = true
            var n = 0; var sx = 0L; var maxY = 0
            while (sp > 0) {
                val cur = stack[--sp]
                val cx = cur % gw; val cy = cur / gw
                n++; sx += cx; if (cy > maxY) maxY = cy
                if (cx > 0 && mask[cur - 1] && !seen[cur - 1]) { seen[cur - 1] = true; stack[sp++] = cur - 1 }
                if (cx < gw - 1 && mask[cur + 1] && !seen[cur + 1]) { seen[cur + 1] = true; stack[sp++] = cur + 1 }
                if (cy > 0 && mask[cur - gw] && !seen[cur - gw]) { seen[cur - gw] = true; stack[sp++] = cur - gw }
                if (cy < gh - 1 && mask[cur + gw] && !seen[cur + gw]) { seen[cur + gw] = true; stack[sp++] = cur + gw }
            }
            if (n < minCells) continue
            bolts.add(Bolt(((sx / n) * STEP + STEP / 2).toInt(), (maxY * STEP - 45 * s).toInt(), s))
        }
        if (bolts.size < 3 || bolts.size > 20) return null
        bolts.sortWith(compareBy<Bolt>({ Math.round(it.baseY / (150 * s)) }, { it.cx }))
        return Board(bolts, bolts.map { readStack(px, w, h, it) })
    }

    /** Chhota template-matching (Next button ke liye). null = nahi mila. */
    fun findTemplate(px: IntArray, w: Int, h: Int, tpl: Bitmap, maxDiff: Int = 22): Pair<Int, Int>? {
        val f = 4
        val sw = w / f; val sh = h / f
        val tw = tpl.width / f; val th = tpl.height / f
        if (tw < 4 || th < 4 || tw > sw || th > sh) return null
        val scr = IntArray(sw * sh)
        for (y in 0 until sh) for (x in 0 until sw) scr[y * sw + x] = gray(px[(y * f) * w + x * f])
        val t = IntArray(tw * th)
        val tp = IntArray(tpl.width * tpl.height)
        tpl.getPixels(tp, 0, tpl.width, 0, 0, tpl.width, tpl.height)
        for (y in 0 until th) for (x in 0 until tw) t[y * tw + x] = gray(tp[(y * f) * tpl.width + x * f])
        val limit = maxDiff * tw * th
        var best = Int.MAX_VALUE; var bx = -1; var by = -1
        for (oy in 0..(sh - th)) for (ox in 0..(sw - tw)) {
            var sad = 0
            var y = 0
            while (y < th && sad < best) {
                val rowS = (oy + y) * sw + ox; val rowT = y * tw
                for (x in 0 until tw) sad += Math.abs(scr[rowS + x] - t[rowT + x])
                y++
            }
            if (y == th && sad < best) { best = sad; bx = ox; by = oy }
        }
        if (bx < 0 || best > limit) return null
        return Pair((bx + tw / 2) * f, (by + th / 2) * f)
    }

    private fun gray(p: Int) = (Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11) / 100
}
