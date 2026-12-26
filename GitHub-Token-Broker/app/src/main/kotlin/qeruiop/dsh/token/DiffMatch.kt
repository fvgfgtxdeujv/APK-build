package qeruiop.dsh.token

/**
 * 复刻 Python difflib.SequenceMatcher.ratio() 与 get_close_matches()。
 * 用于对拼错的 GitHub 权限名给出最相近的候选（cutoff=0.4，取前 3）。
 */
object DiffMatch {

    private data class Match(val a: Int, val b: Int, val size: Int)

    fun ratio(a: String, b: String): Double {
        val total = a.length + b.length
        if (total == 0) return 1.0
        var m = 0
        for (blk in matchingBlocks(a, b)) m += blk.size
        return 2.0 * m / total
    }

    fun getCloseMatches(
        word: String,
        possibilities: Collection<String>,
        n: Int = 3,
        cutoff: Double = 0.6
    ): List<String> {
        val scored = ArrayList<Pair<Double, String>>()
        for (x in possibilities) {
            val r = ratio(x, word)
            if (r >= cutoff) scored.add(r to x)
        }
        // 稳定排序：分数降序，等分保持原顺序（等价 difflib._nlargest 的稳定语义）
        scored.sortWith(compareByDescending { it.first })
        return scored.take(n).map { it.second }
    }

    private fun matchingBlocks(a: String, b: String): List<Match> {
        val b2j = HashMap<Char, MutableList<Int>>()
        for (j in b.indices) b2j.getOrPut(b[j]) { ArrayList() }.add(j)

        val la = a.length
        val lb = b.length
        val queue = ArrayDeque<IntArray>()
        queue.add(intArrayOf(0, la, 0, lb))
        val blocks = ArrayList<Match>()

        while (queue.isNotEmpty()) {
            val q = queue.removeLast()
            val alo = q[0]; val ahi = q[1]; val blo = q[2]; val bhi = q[3]
            val m = findLongestMatch(a, b, b2j, alo, ahi, blo, bhi)
            if (m.size > 0) {
                blocks.add(m)
                if (alo < m.a && blo < m.b)
                    queue.add(intArrayOf(alo, m.a, blo, m.b))
                if (m.a + m.size < ahi && m.b + m.size < bhi)
                    queue.add(intArrayOf(m.a + m.size, ahi, m.b + m.size, bhi))
            }
        }

        blocks.sortWith(compareBy({ it.a }, { it.b }))

        // 合并相邻的匹配块
        val nonAdjacent = ArrayList<Match>()
        var i1 = 0; var j1 = 0; var k1 = 0
        for (m in blocks) {
            if (i1 + k1 == m.a && j1 + k1 == m.b) {
                k1 += m.size
            } else {
                if (k1 > 0) nonAdjacent.add(Match(i1, j1, k1))
                i1 = m.a; j1 = m.b; k1 = m.size
            }
        }
        if (k1 > 0) nonAdjacent.add(Match(i1, j1, k1))
        nonAdjacent.add(Match(la, lb, 0))
        return nonAdjacent
    }

    private fun findLongestMatch(
        a: String, b: String, b2j: Map<Char, List<Int>>,
        alo: Int, ahi: Int, blo: Int, bhi: Int
    ): Match {
        var besti = alo
        var bestj = blo
        var bestsize = 0
        var j2len = HashMap<Int, Int>()

        for (i in alo until ahi) {
            val newj2len = HashMap<Int, Int>()
            for (j in (b2j[a[i]] ?: emptyList())) {
                if (j < blo) continue
                if (j >= bhi) break
                val k = (j2len[j - 1] ?: 0) + 1
                newj2len[j] = k
                if (k > bestsize) {
                    besti = i - k + 1
                    bestj = j - k + 1
                    bestsize = k
                }
            }
            j2len = newj2len
        }
        // 无 isjunk，做左右延展
        while (besti > alo && bestj > blo && a[besti - 1] == b[bestj - 1]) {
            bestsize++; besti--; bestj--
        }
        while (besti + bestsize < ahi && bestj + bestsize < bhi &&
            a[besti + bestsize] == b[bestj + bestsize]
        ) {
            bestsize++
        }
        return Match(besti, bestj, bestsize)
    }
}
