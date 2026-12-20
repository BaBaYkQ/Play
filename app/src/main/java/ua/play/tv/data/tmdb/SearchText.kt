package ua.play.tv.data.tmdb

/**
 * Нечіткий пошук: українська, російська і латиниця дають однаковий «фонетичний ключ»,
 * тому «гарі», «гари», «gari» і «harry» знаходять одне й те саме.
 */
object SearchText {
    private val map = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "h", 'ґ' to "g", 'д' to "d", 'е' to "e", 'є' to "ye",
        'ж' to "zh", 'з' to "z", 'и' to "y", 'і' to "i", 'ї' to "yi", 'й' to "y", 'к' to "k", 'л' to "l",
        'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
        'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ь' to "", 'ъ' to "",
        'ю' to "yu", 'я' to "ya", 'ы' to "y", 'э' to "e", 'ё' to "yo", '\'' to "", 'ʼ' to "",
    )

    private fun isCyrillic(c: Char) = c in 'а'..'я' || c in "іїєґёъыэ"

    fun translit(s: String, gAsG: Boolean = false): String = buildString {
        for (c in s.lowercase()) {
            when {
                c == 'г' && gAsG -> append('g')
                isCyrillic(c) -> append(map[c] ?: "")
                else -> append(c)
            }
        }
    }

    /** Ключ для порівняння: g→h, y→i, w→v, без подвоєних літер і розділових знаків. */
    fun key(s: String): String {
        val t = translit(s).filter { it.isLetterOrDigit() || it == ' ' }
        val sb = StringBuilder()
        for (c in t) {
            val m = when (c) {
                'g' -> 'h'
                'y' -> 'i'
                'w' -> 'v'
                'c' -> 'k'
                else -> c
            }
            if (m != ' ' && sb.isNotEmpty() && sb.last() == m) continue
            sb.append(m)
        }
        return sb.toString()
    }

    /** Варіанти запиту для TMDB: оригінал, транслітерація (g/h), «и/і→y», обрізані основи. */
    fun variants(query: String): List<String> {
        val q = query.trim().replace(Regex("\\s+"), " ")
        val out = LinkedHashSet<String>()
        out += q
        val h = translit(q)
        val g = translit(q, gAsG = true)
        out += h; out += g
        // «гарі» → «hary»: українська «і» наприкінці слова часто відповідає англійській «y»
        out += h.replace(Regex("i\\b"), "y")
        out += g.replace(Regex("i\\b"), "y")
        // Основи слів: TMDB знаходить за початком слова
        for (v in listOf(h, g)) {
            val first = v.split(' ').first()
            if (first.length >= 4) out += first.dropLast(1)
            if (first.length >= 3) out += first.take(3)
        }
        return out.filter { it.length >= 2 }.take(8)
    }

    /** Чим більше, тим краще збігається назва із запитом. */
    fun score(query: String, vararg titles: String?): Int {
        val qk = key(query).replace(" ", "")
        if (qk.isEmpty()) return 0
        var best = 0
        for (t in titles) {
            if (t.isNullOrBlank()) continue
            val tk = key(t)
            val tkn = tk.replace(" ", "")
            val s = when {
                tkn == qk -> 6
                tkn.startsWith(qk) -> 5
                tk.split(' ').any { it.startsWith(key(query).substringBefore(' ')) } -> 4
                tkn.length >= qk.length && lev(tkn.take(qk.length), qk) <= 1 -> 3
                tk.split(' ').any { w -> w.length >= qk.length && lev(w.take(qk.length), qk) <= 1 } -> 2
                tkn.contains(qk) -> 1
                else -> 0
            }
            if (s > best) best = s
        }
        return best
    }

    private fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]
            d[0] = i
            for (j in 1..b.length) {
                val tmp = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return d[b.length]
    }
}
