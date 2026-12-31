package com.cinematic.os

/** Which recorded pieces make up an answer. The pieces are named by their own words, so an answer is cut into the longest pieces there are; names and notes that nobody recorded are left out. Pure Kotlin. */
object ZaneTalk {
    val voices = listOf("george" to "George", "daniel" to "Daniel", "lewis" to "Lewis", "fable" to "Fable")
    private fun words(t: String) = t.lowercase().replace("°", " darjah ").replace("%", " peratus ").replace(Regex("(?<=\\d)[.,](?=\\d)"), " perpuluhan ").replace(Regex("(^|\\s)-(?=\\d)"), " tolak ").replace(Regex("(?<=\\d):0(?=[1-9])"), " kosong ").replace(Regex(":00\\b"), " ").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().split(" ").filter { it.isNotEmpty() }
    fun number(n: Long): List<String> = when { n <= 100 -> listOf("$n"); n < 200 -> listOf("100") + number(n - 100); n < 1000 -> listOf("${n / 100}", "ratus") + if (n % 100 > 0) number(n % 100) else emptyList(); n < 1_000_000 -> number(n / 1000) + "ribu" + if (n % 1000 > 0) number(n % 1000) else emptyList()
        n < 1_000_000_000 -> number(n / 1_000_000) + "juta" + if (n % 1_000_000 > 0) number(n % 1_000_000) else emptyList(); else -> n.toString().map { "$it" } }
    /** [known]: the pieces of the voice. */
    fun pieces(said: String, known: Set<String>): List<String> { fun just(vararg k: String) = k.filter { it in known }
        when { said.isBlank() -> return emptyList(); said.startsWith("•") -> return just("ini nota terakhir"); said.startsWith("Aircond, pemasa, app") -> return just("ini antara yang aku boleh buat"); said.startsWith("Aku tak faham") -> return just("aku tak faham ayat ni"); said.startsWith("Aku tak dengar") -> return just("aku tak dengar apa apa")
            said.contains("maksudnya “") -> return just("perkataan baru disimpan"); said.startsWith("Rutin disimpan") -> return just("rutin disimpan"); said.startsWith("Dicatat") -> return just("dicatat"); said.startsWith("Membuka ") -> return just("membuka"); said.startsWith("Suasana mana") -> return just("suasana mana"); said.startsWith("Aku tak boleh tutup app") -> return just("aku tak boleh tutup app lain") }
        val w = words(said.replace(Regex("“[^”]*”"), " ")); val out = ArrayList<String>(); var i = 0; var met = 0; val long = known.maxOfOrNull { k -> k.count { it == ' ' } + 1 } ?: 1
        while (i < w.size) { var n = minOf(long, w.size - i); while (n > 0 && w.subList(i, i + n).joinToString(" ") !in known) n--
            if (n > 0) { out += w.subList(i, i + n).joinToString(" "); met += n; i += n } else { val v = w[i].toLongOrNull(); if (v != null) { out += number(v).filter { it in known }; met++ }; i++ } }
        // Half a sentence would be worse than a plain word
        return if (met * 2 < w.size) just("siap") else out }
}
