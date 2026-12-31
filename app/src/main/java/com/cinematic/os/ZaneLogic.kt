package com.cinematic.os

// How Zane understands a sentence. No network and no language model: lists of words, spelling distance and rules. Pure Kotlin, so it can be checked on its own.

enum class ZaneDo { AIR, TIMER, THEME, SCENE, SILENT, SOUND, LIGHT, SONG, ASK_BATTERY, ASK_TIME, ASK_DATE, ASK_SPACE, ASK_AIR, APP, NOTE, NOTES, HOME, TAB, PANEL, WORK, TEACH, ROUTINE, FORGET, TELL, ASK, HELP, SLEEP, YES, NO, LOST }
/** One thing to do. [to] is a name, [n] an amount to set, [by] a step; [carry] is put before the next sentence when something is still missing. */
data class Errand(val what: ZaneDo, val tell: String = "", val to: String = "", val n: Double? = null, val by: Int = 0, val on: Boolean? = null, val carry: String = "")

/** What the person taught him: words that stand for others, and what follows on a scene. */
data class ZaneMind(val words: Map<String, String> = emptyMap(), val routines: Map<String, String> = emptyMap(), /** The person agreed to the tablet's speech recognition */ val ear: Boolean = false, /** Listens for his name while the launcher is in front */ val call: Boolean = false, /** Two fingers held still call him */ val hold: Boolean = true, /** How the recognition writes his name when this person says it */ val names: Set<String> = emptySet(), /** One of [ZaneTalk.voices], or empty: he answers in writing only */ val voice: String = "george", /** A recording of the person's own that is played when he wakes */ val greet: String = "", /** Speaks when the tablet is on silent too */ val bold: Boolean = false) {
    fun encode() = (listOf("e\t${if (ear) 1 else 0}", "c\t${if (call) 1 else 0}", "h\t${if (hold) 1 else 0}") + words.map { "w\t${it.key}\t${it.value}" } + routines.map { "r\t${it.key}\t${it.value}" } + names.map { "n\t$it" } + listOf("v\t$voice", "g\t$greet", "b\t${if (bold) 1 else 0}")).joinToString("\n")
    fun teach(word: String, means: String) = copy(words = (words - word + (word to means)).entries.toList().takeLast(60).associate { it.key to it.value })
    companion object { fun decode(text: String): ZaneMind { val l = text.split("\n").map { it.split("\t") }; fun flag(k: String, d: Boolean) = l.find { it[0] == k }?.getOrNull(1)?.let { it == "1" } ?: d
        fun all(k: String) = l.filter { it[0] == k && it.size == 3 }.associate { it[1] to it[2] }
        return ZaneMind(all("w"), all("r"), flag("e", false), flag("c", false), flag("h", true), l.filter { it[0] == "n" && it.size == 2 }.map { it[1] }.toSet(), l.find { it[0] == "v" && it.size == 2 }?.get(1) ?: "george", l.find { it[0] == "g" && it.size == 2 }?.get(1).orEmpty(), flag("b", false)) } }
}

object ZaneWords {
    private val apps = mapOf("youtube" to listOf("youtube", "yt", "utube"), "netflix" to listOf("netflix", "netflik"), "whatsapp" to listOf("whatsapp", "wasap", "wassap", "ws"), "tiktok" to listOf("tiktok", "tik tok"), "camera" to listOf("kamera", "camera"), "gallery" to listOf("galeri", "gallery", "gambar"), "browser" to listOf("browser", "pelayar"), "calculator" to listOf("kalkulator", "calculator"), "iqiyi" to listOf("iqiyi", "iqiy"), "calendar" to listOf("kalendar", "calendar"))
    private val scenes = mapOf("film" to listOf("filem", "movie", "wayang"), "game" to listOf("permainan", "gaming", "game"), "study" to listOf("belajar", "study"), "work" to listOf("produktif", "kerja", "work"), "fun" to listOf("hiburan", "entertainment"), "daily" to listOf("harian", "biasa", "daily"))
    val sceneNames = mapOf("film" to "Filem", "game" to "Permainan", "study" to "Belajar", "work" to "Produktif", "fun" to "Hiburan", "daily" to "Harian")
    private val themes = mapOf("cinematic_original" to listOf("original", "cinematicos", "cinematic", "asal"), "samsung_one_ui_8" to listOf("one ui", "oneui", "samsung"), "nothing_os" to listOf("nothing"), "ios_27" to listOf("ios", "iphone"))
    private val tabs = mapOf("Movies" to listOf("filem", "movies"), "Kids" to listOf("kids", "budak"), "Music" to listOf("lagu"), "Gaming" to listOf("permainan", "gaming"), "Apps" to listOf("aplikasi", "apps"), "Home" to listOf("utama", "bilik"))
    private val numbers = mapOf("satu" to 1, "dua" to 2, "tiga" to 3, "empat" to 4, "ppat" to 4, "lima" to 5, "limo" to 5, "enam" to 6, "tujuh" to 7, "lapan" to 8, "sembilan" to 9, "sepuluh" to 10, "sebelas" to 11, "seminit" to 1, "sejam" to 1)
    private fun table(t: String) = t.split(" ").filter { '=' in it }.associate { val p = it.split("="); p[0] to p[1].replace('_', ' ') }
    /** The speech of Terengganu. */
    private val east = table("sejukkan=aircond_turun sejukan=aircond_turun panaskan=aircond_naik nok=nak guane=macam_mana bakpe=kenapa mung=kau ambe=aku kite=aku hok=yang gok=juga sokmo=selalu tra=cuba kaba=beritahu tubik=keluar panah=panas ppanah=panas sejok=sejuk ssejuk=sejuk tutuk=tutup hiduk=hidup ceghoh=cerah gelak=gelap gi=pergi bukok=buka buko=buka laguh=lagu pasangg=pasang filing=filem wayaang=wayang mmaing=permainan maing=main mainggang=main kuak=kuat slow=perlahan jang=jam tubek=keluar ttido=tidur tido=tidur bnyi=suara jupo=cari llaju=laju")
    private val short = table("bka=buka buke=buka tutp=tutup ttp=tutup tukr=tukar tkr=tukar nk=nak tlg=tolong lgu=lagu mnit=minit min=minit jm=jam aircon=aircond ekon=aircond ac=aircond penyaman=aircond penghawa=aircond psg=pasang psang=pasang on=hidup off=tutup hidupkan=hidup matikan=tutup mati=tutup tutupkan=tutup next=seterusnya skip=seterusnya pause=henti jeda=henti stop=henti berhenti=henti hentikan=henti play=main mainkan=main volume=suara bunyi=suara kuatkan=naik naikkan=naik tinggikan=naik besarkan=naik cerahkan=naik perlahankan=turun turunkan=turun kecikkan=turun kecilkan=turun gelapkan=turun brightness=cahaya kecerahan=cahaya skrin=cahaya timer=pemasa set=pasang battery=bateri  brape=berapa bape=berapa brp=berapa mode=mod suasana=mod theme=tema open=buka music=lagu muzik=lagu song=lagu bukak=buka bukakan=buka pegi=pergi gerak=pergi settings=tetapan setting=tetapan storage=storan notification=notifikasi notifications=notifikasi noti=notifikasi noty=notifikasi workspace=ruang recent=terkini senyapkan=senyap silent=senyap batalkan=batal yela=ya ye=ya yes=ya ok=ya oky=ya okay=ya boleh=ya betul=ya no=tidak x=tidak tak=tidak dok=tidak tukarkan=tukar cari=cari")

    /** Close enough for a slip of one letter in a word of five or more. */
    fun near(a: String, b: String): Boolean { if (a == b) return true; if (minOf(a.length, b.length) < 5 || kotlin.math.abs(a.length - b.length) > 1) return false; val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) { var p = d[0]; d[0] = i; for (j in 1..b.length) { val t = d[j]; d[j] = minOf(d[j] + 1, d[j - 1] + 1, p + if (a[i - 1] == b[j - 1]) 0 else 1); p = t } }; return d[b.length] <= 1 }
    /** Ways in which the recognition writes some words. */
    private val heard = listOf(Regex("\\b(ai|air|ay|e|i)\\s?(cond?|kon|kond?|chun|chon|kun)\\b") to "aircond", Regex("\\b(you|yu|yo)\\s?tub[ei]?\\b") to "youtube", Regex("\\bpemasa[rh]\\b") to "pemasa", Regex("\\bfilm\\b") to "filem", Regex("\\b(mut|mot|mud|mort|model)\\s(?=(belajar|filem|harian|hiburan|kerja|permainan|senyap)\\b)") to "mod ")
    private fun split(t: String) = heard.fold(t.lowercase()) { a, (r, to) -> r.replace(a, to) }.replace(Regex("(\\d)\\s*°\\s*c?\\b|(\\d)c\\b")) { m -> m.value.first().toString() + " " }.replace(Regex("[^a-z0-9%.,\\s]"), " ").split(Regex("[\\s,]+|\\.(?!\\d)")).filter { it.isNotEmpty() }
    fun norm(t: String, taught: Map<String, String> = emptyMap()): List<String> { var s = " " + split(t).joinToString(" ") + " "; taught.entries.sortedByDescending { it.key.length }.forEach { (k, v) -> s = s.replace(" $k ", " ${v.lowercase()} ") }
        return s.trim().split(" ").filter { it.isNotEmpty() }.flatMap { (east[it] ?: it).split(" ") }.map { short[it] ?: it } }
    private fun find(w: List<String>, map: Map<String, List<String>>): String? { var best: String? = null; var long = 0; for ((k, all) in map) for (a in all) { val n = a.count { it == ' ' } + 1; for (i in 0..w.size - n) if (a.length > long && near(w.subList(i, i + n).joinToString(" "), a)) { best = k; long = a.length } }; return best }
    private fun number(w: List<String>): Double? { w.firstNotNullOfOrNull { Regex("^\\d+([.,]\\d+)?").find(it)?.value?.replace(',', '.')?.toDoubleOrNull() }?.let { return it }
        w.forEachIndexed { i, x -> if (x == "setengah") return .5; val n = numbers[x] ?: return@forEachIndexed; return when (w.getOrNull(i + 1)) { "belas" -> n + 10.0; "puluh" -> n * 10.0 + (numbers[w.getOrNull(i + 2)] ?: 0).let { if (it > 9) 0 else it }; else -> n.toDouble() } }; return null }
    private fun neat(d: Double) = if (d == Math.floor(d) && kotlin.math.abs(d) < 1e12) d.toLong().toString() else (Math.round(d * 1e4) / 1e4).toString()
    /** Words with a meaning of their own are never a slip in the name of an app: "filem" is not "Files". */
    private val known by lazy { (scenes.values + themes.values + tabs.values).flatten().toSet() + east.values + short.values }
    /** The name of the app that is meant, out of [names]. */
    fun app(w: List<String>, names: List<String>): String? { val low = names.associateWith { n -> n.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex(" +"), " ").trim() }; val said = w.joinToString(" ")
        val exact = low.filter { (_, l) -> l.length > 1 && " $said ".contains(" $l ") }.maxByOrNull { it.value.length }?.key; if (exact != null) return exact
        val sign = find(w, apps); if (sign != null) { val all = apps.getValue(sign); low.entries.filter { (_, l) -> all.any { a -> l == a || l.split(" ").contains(a) || l.replace(" ", "") == a } }.minByOrNull { it.value.length }?.let { return it.key } }
        return low.entries.firstOrNull { (_, l) -> val n = l.count { it == ' ' } + 1; (0..w.size - n).any { i -> w.subList(i, i + n).joinToString(" ").let { it !in known && near(it, l) } } }?.key
            ?: low.entries.filter { (_, l) -> l.split(" ").any { p -> p.length > 3 && w.any { it == p } } }.minByOrNull { it.value.length }?.key }
    private val sum = Regex("^\\D*?(\\d+(?:[.,]\\d+)?)\\s*([+\\-*/])\\s*(\\d+(?:[.,]\\d+)?)\\D*$")
    private fun reckon(t: String): Errand? { val m = sum.find(t.lowercase().replace(Regex("(?<=\\d)\\s*(x|×|darab|kali)\\s*(?=\\d)"), "*").replace(Regex("\\s(campur|tambah)\\s"), "+").replace(Regex("\\stolak\\s"), "-").replace(Regex("\\sbahagi\\s|÷"), "/")) ?: return null
        val a = m.groupValues[1].replace(',', '.').toDouble(); val b = m.groupValues[3].replace(',', '.').toDouble(); if (m.groupValues[2] == "/" && b == 0.0) return Errand(ZaneDo.TELL, "Tak boleh bahagi dengan sifar"); return Errand(ZaneDo.TELL, "Jawapannya " + neat(when (m.groupValues[2]) { "+" -> a + b; "-" -> a - b; "*" -> a * b; else -> a / b })) }
    private val name = Regex("^\\s*((hey|hei|hai|hi|oi|weh|eh|ok|okay|wei)\\s+)?(zane|zen|zain|zein|zayn|zan)\\b[\\s,.!?]*", RegexOption.IGNORE_CASE)
    fun called(t: String) = name.containsMatchIn(t)
    fun bare(t: String) = t.replace(name, "").trim()
    // His name as the recognition may write it. The second list are also ordinary words and names, so they count only after "hey": "Zane" sounds much like "apa"
    private val sure = Regex("^((hello|helo|hallo|hey|hei|hai|hi|oi|weh|eh|ok|okay|wei|dia|day)\\s+)?(zane|zen|zain|zein|zayn|zan|zani|zana|zanya|zanet|zanes)\\b"); private val calls = setOf("hello", "helo", "hallo", "ok", "okay", "hey", "hei", "hai", "hi", "oi", "pay", "pi", "hay", "he"); private val likely = setOf("jane", "jain", "jen", "jin", "zin", "sain", "saint", "sayne", "sane", "dain", "xin", "zing", "seng", "sin", "zion", "zhen")
    /** What is left of a spoken sentence without his name, "" when it was only the name, or null when it is not meant for him. */
    fun summoned(text: String, apps: List<String>, mind: ZaneMind = ZaneMind()): String? { val low = text.lowercase().replace(Regex("[^\\p{L}\\p{N}\\s]"), " ").replace(Regex("\\s+"), " ").trim(); if (low.isEmpty()) return null; val w = low.split(" ")
        fun known(s: String) = s.isNotEmpty() && hear(s, apps, mind).none { it.what in setOf(ZaneDo.LOST, ZaneDo.ASK) && it.carry.isEmpty() }
        fun rest(n: Int) = w.drop(n).joinToString(" ").let { if (it.isEmpty() || known(it)) it else "" }
        mind.names.sortedByDescending { it.length }.firstOrNull { low == it || low.startsWith("$it ") }?.let { val left = low.removePrefix(it).trim(); if (left.isEmpty() || known(left)) return left }
        sure.find(low)?.let { m -> return rest(m.value.count { it == ' ' } + 1) }
        val n = if (w[0] in calls && (w.getOrNull(1) in likely || w.getOrNull(1) in setOf("same", "sains"))) 2 else if (w[0] in likely) 1 else return null; val left = w.drop(n).joinToString(" "); return if (left.isEmpty()) "" else if (known(left)) left else null }
    /** The name as this person says it, or null when what was heard is no good as a name: empty, long, or an order. */
    fun asName(text: String, mind: ZaneMind): String? { val low = text.lowercase().replace(Regex("[^\\p{L}\\p{N}\\s]"), " ").replace(Regex("\\s+"), " ").trim(); return low.takeIf { it.length in 2..14 && it.count { c -> c == ' ' } < 2 && it !in setOf("hey", "hai", "ya", "ok", "eh", "apa", "ada", "abah", "awak", "ayah", "macam mana", "jangan", "yes", "dia", "dan", "dah") && hear(it, emptyList(), ZaneMind()).first().what in setOf(ZaneDo.LOST, ZaneDo.TELL) } }

    /** A sentence with "dan" or a comma may hold several orders. It is only taken apart when every part is understood. */
    fun hear(text: String, names: List<String>, mind: ZaneMind = ZaneMind(), carry: String = ""): List<Errand> { val t = bare(text); if (t.isEmpty()) return listOf(Errand(ZaneDo.TELL, "Ya, nak apa?")); val whole = one(if (carry.isEmpty()) t else "$carry $t", names, mind)
        if (whole.what in setOf(ZaneDo.NOTE, ZaneDo.TEACH, ZaneDo.ROUTINE, ZaneDo.FORGET)) return listOf(whole)
        val parts = t.split(Regex("\\s+(?:dan|lepas tu|pastu|lepastu|then)\\s+|\\s*[,;]\\s+", RegexOption.IGNORE_CASE)).filter { it.isNotBlank() }
        if (parts.size in 2..4) { val all = parts.map { one(it, names, mind) }; if (all.none { it.what in setOf(ZaneDo.ASK, ZaneDo.LOST, ZaneDo.YES, ZaneDo.NO, ZaneDo.SLEEP) }) return all }
        return listOf(if (carry.isNotEmpty() && whole.what in setOf(ZaneDo.LOST, ZaneDo.ASK)) one(t, names, mind) else whole) }

    private fun one(text: String, names: List<String>, mind: ZaneMind): Errand {
        Regex("^(?:ajar\\s+)?bila\\s+(?:aku|saya|kite|ambe)\\s+(?:kata|sebut|cakap)\\s+[\"“]?(.+?)[\"”]?\\s*,?\\s+(?:buat|maksudnya|maksud)\\s+(.+)$|^ajar\\s+(.+?)\\s+(?:maksudnya|maksud|=|ialah)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)?.let { m -> val g = m.groupValues; val a = split(g[1].ifEmpty { g[3] }).joinToString(" "); val b = g[2].ifEmpty { g[4] }.trim()
            return if (a.isEmpty() || b.isEmpty()) Errand(ZaneDo.ASK, "Cakap macam ni: ajar tido maksudnya mod filem") else Errand(ZaneDo.TEACH, "Ok, “$a” maksudnya “$b”" + if (one(b, names, mind).what == ZaneDo.LOST) ". Tapi “$b” sendiri bukan arahan yang aku faham" else "", "$a\t$b") }
        Regex("^bila\\s+(?:mod|suasana|mode)\\s+(\\S+?)\\s*,?\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)?.let { m -> val s = find(norm(m.groupValues[1]), scenes) ?: return Errand(ZaneDo.ASK, "Suasana mana: Filem, Permainan, Belajar, Produktif, Hiburan atau Harian?"); val then = m.groupValues[2].trim(); val d = one(then, names, mind)
            return if (d.what in setOf(ZaneDo.LOST, ZaneDo.ASK, ZaneDo.ROUTINE, ZaneDo.TEACH, ZaneDo.SCENE, ZaneDo.YES, ZaneDo.NO)) Errand(ZaneDo.TELL, "Aku tak faham bahagian “$then”, jadi rutin tak disimpan") else Errand(ZaneDo.ROUTINE, "Rutin disimpan: bila ${sceneNames[s]}, $then", "$s\t$then") }
        Regex("^(?:lupakan|padam|buang)\\s+(?:perkataan\\s+|rutin\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(text)?.let { m -> val a = split(m.groupValues[1]).joinToString(" "); val r = find(norm(a), scenes); if (a in mind.words) return Errand(ZaneDo.FORGET, "“$a” dilupakan", "w\t$a"); if (text.contains("rutin", true) && r != null && r in mind.routines) return Errand(ZaneDo.FORGET, "Rutin ${sceneNames[r]} dipadam", "r\t$r") }
        Regex("^(?:tolong\\s+)?(?:catat(?:kan)?|nota|tulis nota)\\s*:?\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)?.let { return Errand(ZaneDo.NOTE, "Dicatat: " + it.groupValues[1].trim(), it.groupValues[1].trim()) }
        reckon(text)?.let { return it }
        if (Regex("^(?:(?:baca|tunjuk|buka|apa)\\s+)?nota(?:\\s+(?:aku|saya))?$", RegexOption.IGNORE_CASE).matches(text.trim())) return Errand(ZaneDo.NOTES)
        val w = norm(text, mind.words); if (w.isEmpty()) return Errand(ZaneDo.LOST); fun has(vararg a: String) = a.any { it in w }
        val n = number(w)
        val saying = split(text).joinToString(" "); if (saying in setOf("tidur", "pergi tidur", "terima kasih", "tq", "thanks", "bye", "dah", "takpe", "takde apa", "tido", "gi tido")) return Errand(ZaneDo.SLEEP, "Ok")
        if (w.size <= 3 && has("ya") && w.all { it in setOf("ya", "la", "lah", "buat", "jalan", "hidup") }) return Errand(ZaneDo.YES); if (w.size <= 2 && has("tidak", "batal", "jangan") && !has("pemasa")) return Errand(ZaneDo.NO)
        if (saying in setOf("hai", "hi", "hello", "helo", "assalamualaikum", "salam")) return Errand(ZaneDo.TELL, if (saying.endsWith("alaikum") || saying == "salam") "Waalaikumussalam. Nak apa?" else "Hai. Nak apa?")
        if (has("bantuan", "tolong", "help") && w.size == 1 || has("apa") && has("ya", "pandai") && w.size <= 6) return Errand(ZaneDo.HELP)
        val off = has("tutup", "henti", "batal"); val feels = has("sejuk", "panas") && !has("video")
        // Aircond
        if (has("aircond", "suhu") || feels) { if (has("berapa") || has("status")) return Errand(ZaneDo.ASK_AIR)
            if (off) return Errand(ZaneDo.AIR, on = false)
            if (has("kipas", "fan")) return Errand(ZaneDo.AIR, to = if (has("laju", "kuat", "naik", "max")) "fan:HIGH" else if (has("perlahan", "turun", "senyap")) "fan:LOW" else if (has("sederhana")) "fan:MID" else "fan:AUTO")
            if (has("mod")) { val m = if (has("kering", "dry")) "DRY" else if (has("kipas", "fan")) "FAN" else if (has("auto")) "AUTO" else if (has("cool", "sejuk")) "COOL" else ""; if (m.isNotEmpty()) return Errand(ZaneDo.AIR, to = "mode:$m") }
            if (n != null && n > 9) return Errand(ZaneDo.AIR, n = n); val step = n?.toInt()?.coerceIn(1, 5) ?: 1
            if (has("aircond", "suhu")) { if (has("naik", "panas")) return Errand(ZaneDo.AIR, by = step); if (has("turun", "sejuk")) return Errand(ZaneDo.AIR, by = -step) }
            else { if (has("naik")) return Errand(ZaneDo.AIR, by = step); if (has("turun")) return Errand(ZaneDo.AIR, by = -step); if (has("kurang") || has("tidak")) return Errand(ZaneDo.AIR, by = if (has("panas")) step else -step); if (has("lagi") && has("sejuk")) return Errand(ZaneDo.AIR, by = -step); return Errand(ZaneDo.AIR, by = if (has("panas")) -step else step) }
            if (has("hidup", "pasang", "buka")) return Errand(ZaneDo.AIR, on = true); return Errand(ZaneDo.ASK, "Nak hidupkan, tutup, atau tukar suhu aircond?", carry = "aircond") }
        if (has("kipas") && !has("buka")) return Errand(ZaneDo.AIR, to = if (has("laju", "kuat", "naik")) "fan:HIGH" else if (has("perlahan", "turun")) "fan:LOW" else "fan:AUTO")
        // Timer
        if (has("pemasa") || has("minit", "saat", "seminit", "sejam") && !has("lagu") || has("jam") && n != null && has("pasang")) { if (off) return Errand(ZaneDo.TIMER, "Pemasa dihentikan", n = 0.0); if (n == null || n <= 0) return Errand(ZaneDo.ASK, "Berapa minit?", carry = "pemasa")
            val unit = if (has("jam", "sejam")) "jam" else if (has("saat")) "saat" else "minit"; val s = n * (if (unit == "jam") 3600 else if (unit == "saat") 1 else 60); if (s > 86_400) return Errand(ZaneDo.TELL, "Paling lama 24 jam"); return Errand(ZaneDo.TIMER, "Pemasa ${if (n == .5) "setengah" else neat(n)} $unit bermula", n = s) }
        if (has("tema")) { val t = find(w, themes); return if (t != null) Errand(ZaneDo.THEME, to = t) else Errand(ZaneDo.ASK, "Tema mana: Original, One UI, Nothing atau iOS?", carry = "tema") }
        if (has("senyap")) return Errand(ZaneDo.SILENT, on = !off && !has("tidak"))
        if (has("mod") || has("tukar") && find(w, scenes) != null && !has("tab")) { val s = find(w, scenes); return if (s != null) Errand(ZaneDo.SCENE, to = s) else Errand(ZaneDo.ASK, "Suasana mana: Filem, Permainan, Belajar, Produktif, Hiburan atau Harian?", carry = "mod") }
        // Places in the launcher
        if (has("desktop", "destop")) return Errand(ZaneDo.HOME, "Desktop", "desk"); if (has("home", "utama") && has("normal", "cinematic", "aircond")) return Errand(ZaneDo.HOME, if (has("normal")) "Home Normal" else "Cinematic Home", if (has("normal")) "normal" else "cinematic")
        if (has("tab")) { val t = find(w, tabs); return if (t != null) Errand(ZaneDo.TAB, to = t) else Errand(ZaneDo.ASK, "Tab mana: Utama, Filem, Kids, Muzik, Permainan atau Aplikasi?", carry = "tab") }
        if (has("ruang") && !has("kosong")) { val i = w.indexOf("ruang"); val to = w.drop(i + 1).filter { it != "kerja" || w.size - i <= 2 }.joinToString(" "); return if (to.isEmpty() || to == "kerja") Errand(ZaneDo.ASK, "Ruang kerja yang mana?", carry = "ruang") else Errand(ZaneDo.WORK, to = to) }
        if (has("notifikasi", "mesej") && !off) return Errand(ZaneDo.PANEL, "Notifikasi", "notes"); if (has("control", "kawalan") && !off) return Errand(ZaneDo.PANEL, "Control Center", "controls"); if (has("terkini")) return Errand(ZaneDo.PANEL, "App terkini", "recents")
        if (has("suara")) { if (n != null) return Errand(ZaneDo.SOUND, n = n.coerceIn(0.0, 100.0)); if (has("naik", "kuat")) return Errand(ZaneDo.SOUND, by = 10); if (has("turun", "perlahan")) return Errand(ZaneDo.SOUND, by = -10); if (off) return Errand(ZaneDo.SOUND, n = 0.0); return Errand(ZaneDo.ASK, "Suara nak berapa peratus?", carry = "suara") }
        if (has("cahaya", "cerah", "gelap")) { if (n != null) return Errand(ZaneDo.LIGHT, n = n.coerceIn(1.0, 100.0)); if (has("gelap") && !has("naik")) return Errand(ZaneDo.LIGHT, by = if (has("cahaya") && !has("turun")) -15 else if (has("sangat", "terlalu")) 15 else -15); if (has("turun")) return Errand(ZaneDo.LIGHT, by = -15); if (has("cerah") && has("sangat", "terlalu")) return Errand(ZaneDo.LIGHT, by = -15); if (has("naik", "cerah")) return Errand(ZaneDo.LIGHT, by = 15); return Errand(ZaneDo.ASK, "Kecerahan nak berapa peratus?", carry = "cahaya") }
        if (text.trim().lowercase().let { it.startsWith("gelapkan") || it.startsWith("cerahkan") }) return Errand(ZaneDo.LIGHT, by = if (text.trim().startsWith("g", true)) -15 else 15)
        if (has("perlahan") && w.size <= 2) return Errand(ZaneDo.SOUND, by = -10); if (has("kuat") && w.size <= 2) return Errand(ZaneDo.SOUND, by = 10)
        if (has("seterusnya")) return Errand(ZaneDo.SONG, "Lagu seterusnya", "next"); if (has("sebelum", "previous")) return Errand(ZaneDo.SONG, "Lagu sebelum", "prev")
        if (has("bateri") && !has("buka")) return Errand(ZaneDo.ASK_BATTERY); if (has("storan") || has("ruang") && has("kosong")) return Errand(ZaneDo.ASK_SPACE)
        if (has("pukul") || has("jam") && has("berapa")) return Errand(ZaneDo.ASK_TIME); if (has("tarikh") || has("hari") && has("ini", "berapa", "apa", "ni")) return Errand(ZaneDo.ASK_DATE)
        if (has("nak", "jom") && has("tengok", "main", "belajar", "kerja")) { val s = find(w, scenes); if (s != null && app(w, names) == null) return Errand(ZaneDo.SCENE, to = s) }
        if (has("lagu") && (off || has("sambung", "main", "pasang")) || off && w.size == 1 || has("sambung") && w.size == 1) return if (off) Errand(ZaneDo.SONG, "Lagu dijeda", "pause") else Errand(ZaneDo.SONG, "Lagu dimainkan", "play")
        if (off) return Errand(ZaneDo.TELL, "Aku tak boleh tutup app lain. Android tak benarkan launcher buat begitu")
        val a = app(w.filter { it !in setOf("buka", "pergi", "nak", "tolong", "app", "main", "aku", "kau", "ke", "tengok") }, names); if (a != null && (has("buka", "pergi", "nak", "tengok", "main", "cari") || w.size <= 3)) return Errand(ZaneDo.APP, to = a)
        if (has("tetapan")) return Errand(ZaneDo.PANEL, "Tetapan", "settings"); if (has("lagu") && has("buka", "pergi")) return Errand(ZaneDo.TAB, to = "Music")
        if (has("buka")) return Errand(ZaneDo.TELL, "App tu tak dijumpai dalam tablet"); return Errand(ZaneDo.LOST) }
}
