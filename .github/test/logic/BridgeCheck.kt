package com.cinematic.os
var bad = 0
fun eq(what: String, a: Any?, b: Any?) { if (a == b) println("ok   $what") else { bad++; println("FAIL $what: got $a, wanted $b") } }
class T(val o: String, val i: String, val n: String, val p: Boolean)
fun main() {
    eq("gbox package", containerOf("com.gbox.android", "Apa saja"), Place.GBOX); eq("gspace name", containerOf("x.y", "G Space"), Place.GSPACE); eq("other app", containerOf("com.gboxy", "GBox Helper"), null)
    for (id in listOf("a,b/c d", "com.google.android.youtube_0", "日本 100%", "", "x+y&z=1")) { val k = shortcutKey(GBOX, id); eq("key '$id'", shortcutId(k), id); eq("no comma '$id'", ',' in k, false); eq("owner '$id'", ownerOf(k), GBOX) }
    eq("native owner", ownerOf(YT_MUSIC), YT_MUSIC)
    eq("id kids", appBehind("0:com.google.android.apps.youtube.kids", "Apa"), YT_KIDS); eq("id suffix", appBehind("com.google.android.apps.youtube.kids_0", ""), YT_KIDS)
    eq("id youtube not kids", appBehind("com.google.android.youtube", "x"), "com.google.android.youtube"); eq("id longer package", appBehind("com.google.android.youtube.tv", "x"), ""); eq("id glued", appBehind("com.vuclip.viuplus", "x"), ""); eq("id prefixed", appBehind("my.com.vuclip.viu", "x"), "")
    eq("name kids", appBehind("17", "YouTube Kids"), YT_KIDS); eq("name copy", appBehind("17", "YouTube Kids 2"), YT_KIDS); eq("name yt music", appBehind("9", "YT Music"), YT_MUSIC); eq("name disney", appBehind("9", "Disney+"), "com.disney.disneyplus")
    eq("helper package", containerOf("com.gbox.android.arm32", ""), Place.GBOX); eq("near name", appBehind("9", "YouTube Kids Videos"), ""); eq("unknown", appBehind("feedback", "Maklum balas"), "")
    val l = listOf(T("g", "1", "YouTube", true), T("g", "2", "YouTube", false), T("g", "3", "YouTube", true), T("s", "1", "YouTube", false), T("s", "9", "youtube", false), T("g", "1", "YouTube", true))
    eq("duplicates", oncePerApp(l, { it.p }, { it.o }, { it.n }, { it.i }).map { it.o + it.i }, listOf("g1", "g3", "s1"))
    eq("found, opened", gradeApp(true, true, true, true), Grade.SUPPORTED); eq("found, never opened", gradeApp(true, null, true, true), Grade.PARTLY); eq("found, failed", gradeApp(true, false, true, true), Grade.NOT_SUPPORTED)
    eq("not found, container", gradeApp(false, null, true, true), Grade.NOT_TESTED); eq("nowhere", gradeApp(false, null, false, true), Grade.NOT_SUPPORTED)
    eq("finding never full", gradeFinding(true, true, 9), Grade.PARTLY); eq("finding no home", gradeFinding(true, false, 9), Grade.NOT_TESTED)
    eq("start", listOf(gradeStart(emptyList()), gradeStart(listOf(true)), gradeStart(listOf(true, false)), gradeStart(listOf(false))), listOf(Grade.NOT_TESTED, Grade.SUPPORTED, Grade.PARTLY, Grade.NOT_SUPPORTED))
    eq("media all", gradeMedia(true, MEDIA_PARTS.toSet(), true), Grade.SUPPORTED); eq("media some", gradeMedia(true, setOf("title"), true), Grade.PARTLY); eq("media silent", gradeMedia(true, null, false), Grade.NOT_TESTED); eq("media loud", gradeMedia(true, null, true), Grade.NOT_SUPPORTED); eq("media closed", gradeMedia(false, MEDIA_PARTS.toSet(), true), Grade.NOT_TESTED)
    for (id in listOf(legacyId("ab12"), entryId("com.x.Second"))) { val k = shortcutKey(GBOX, id); eq("own id", shortcutId(k), id); eq("own id shortcut", isShortcut(k) && ownerOf(k) == GBOX, true) }
    eq("ways", listOf(ownWay(legacyId("a")), ownWay(entryId("b")), ownWay("app:kids")), listOf(Way.LEGACY, Way.ENTRY, null)); eq("activity", entryActivity(entryId("com.x.Y")), "com.x.Y")
    eq("link", appBehind("intent:#Intent;component=com.gbox.android/.Go;S.pkg=com.google.android.apps.youtube.kids;end", "x"), YT_KIDS)
    eq("refusals", listOf(refusal("android.intent.action.CALL", "a", "me"), refusal(null, null, "me"), refusal("x", "me", "me"), refusal("x", "a", "me")), listOf(Refusal.CALL, Refusal.NO_TARGET, Refusal.OWN_APP, Refusal.NONE))
    eq("way grades", listOf(gradeWay(true, null, false), gradeWay(true, true, false), gradeWay(true, false, false), gradeWay(true, false, true), gradeWay(false, null, false)), listOf(Grade.NOT_TESTED, Grade.SUPPORTED, Grade.NOT_SUPPORTED, Grade.SUPPORTED, Grade.NOT_TESTED))
    println(if (bad == 0) "SEMUA LULUS" else "$bad GAGAL")
}
