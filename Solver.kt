package com.nutbot.auto

import java.util.PriorityQueue

/**
 * Nuts & Bolts solver.
 * Stack = bottom -> top. Vision.HIDDEN (-1) = "?" wala chhupa hua nut (hamesha neeche hota hai).
 * Plan tab tak banta hai jab tak koi naya "?" nut khul na jaye (tab naya color pata chalta hai,
 * isliye bot dobara screen padh ke dobara plan karta hai) ya puzzle solve na ho jaye.
 */
object Solver {
    private const val HIDDEN = Vision.HIDDEN

    private class Node(
        val st: List<List<Int>>, val g: Int, val f: Int,
        val parent: Node?, val a: Int, val b: Int
    )

    fun isDone(st: List<List<Int>>, cap: Int): Boolean = st.all {
        it.isEmpty() || (it.size == cap && it[0] != HIDDEN && it.all { c -> c == it[0] })
    }

    private fun h(st: List<List<Int>>): Int {
        var t = 0
        for (s in st) {
            if (s.isEmpty()) continue
            var k = 0
            while (k < s.size && s[k] == s[0]) k++
            t += s.size - k
        }
        return t
    }

    private fun key(st: List<List<Int>>) =
        st.map { it.joinToString(",") }.sorted().joinToString("|")

    private fun legalMoves(st: List<List<Int>>, cap: Int): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        for (a in st.indices) {
            val sa = st[a]
            if (sa.isEmpty()) continue
            val c = sa.last()
            if (c == HIDDEN) continue
            val uniform = sa.all { it == sa[0] }
            if (sa.size == cap && uniform) continue          // complete stack ko mat chedo
            for (b in st.indices) {
                if (a == b) continue
                val sb = st[b]
                if (sb.size >= cap) continue
                if (sb.isNotEmpty() && sb.last() != c) continue
                if (sb.isEmpty() && uniform) continue          // bekaar move
                out.add(a to b)
            }
        }
        return out
    }

    /** @return list of (from, to) moves ya null agar koi plan na mile */
    fun plan(start: List<List<Int>>, cap: Int, nodeCap: Int = 150_000, w: Int = 3): List<Pair<Int, Int>>? {
        val pq = PriorityQueue<Node>(Comparator { x, y -> x.f - y.f })
        pq.add(Node(start, 0, w * h(start), null, -1, -1))
        val seen = HashSet<String>()
        seen.add(key(start))
        var n = 0
        while (pq.isNotEmpty() && n < nodeCap) {
            val cur = pq.poll()!!
            n++
            if (cur.parent != null && isDone(cur.st, cap)) return path(cur)
            for ((a, b) in legalMoves(cur.st, cap)) {
                val ns = cur.st.map { it.toMutableList() }
                val c = ns[a].removeAt(ns[a].size - 1)
                ns[b].add(c)
                val reveal = ns[a].isNotEmpty() && ns[a].last() == HIDDEN
                if (reveal) return path(Node(ns, cur.g + 1, 0, cur, a, b))
                val k = key(ns)
                if (!seen.add(k)) continue
                pq.add(Node(ns, cur.g + 1, cur.g + 1 + w * h(ns), cur, a, b))
            }
        }
        return null
    }

    private fun path(end: Node): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        var n: Node? = end
        while (n != null && n.parent != null) { out.add(n.a to n.b); n = n.parent }
        out.reverse()
        return out
    }
}
