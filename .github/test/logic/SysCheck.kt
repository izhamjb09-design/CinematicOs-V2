package com.cinematic.os
var wrong = 0
fun same(what: String, a: Any?, b: Any?) { if (a != b) { wrong++; println("FAIL $what: got $a, wanted $b") } }
fun main() {
    val c = SysConfig(3, 120, 80, 110, Moving.REDUCED, 0, 3, true, false, 2, false, false, setOf("b.c", "a.b"), true, false)
    same("round trip", SysConfig.decode(c.encode()), c); same("empty", SysConfig.decode(""), SysConfig()); same("default trip", SysConfig.decode(SysConfig().encode()), SysConfig())
    same("bad values", SysConfig.decode("accent=99;radius=9999;zoom=1;motion=XX;blur=-4;edge=x;hide=7;keys=2;=;q"), SysConfig(accent = ACCENTS.size, radius = 150, zoom = 85, blur = 0, hide = 2))
    val w = 1280f
    same("left", EdgeRule.side(2, 200f, 10f, 5f, 50f, w), Side.LEFT); same("right", EdgeRule.side(2, 900f, 10f, 5f, 50f, w), Side.RIGHT); same("too short", EdgeRule.side(2, 900f, 10f, 5f, 40f, w), null)
    same("not the edge", EdgeRule.side(2, 900f, 90f, 0f, 200f, w), null); same("sideways", EdgeRule.side(2, 900f, 10f, 60f, 50f, w), null); same("two fingers", EdgeRule.side(2, 900f, 10f, 0f, 90f, w, 2), null)
    same("off", EdgeRule.side(0, 900f, 0f, 0f, 500f, w), null); same("firm", listOf(50f, 80f).map { EdgeRule.side(1, 900f, 5f, 0f, it, w) }, listOf(null, Side.RIGHT)); same("light", EdgeRule.side(3, 10f, 50f, 10f, 30f, w), Side.LEFT)
    same("portrait", EdgeRule.side(2, 500f, 10f, 0f, 60f, 800f), Side.RIGHT)
    class N(val a: String, val k: String, val t: Long)
    val n = listOf(N("x", "1", 5), N("y", "2", 9), N("x", "3", 7))
    same("grouped", grouped(n, true, { it.a }, { it.k }, { it.t }).map { g -> g.first + g.second.joinToString("") { it.k } }, listOf("y2", "x31")); same("single", grouped(n, false, { it.a }, { it.k }, { it.t }).map { it.first }, listOf("2", "3", "1"))
    same("hidden", listOf(textHidden(0, 0, false), textHidden(1, 0, false), textHidden(1, 1, false), textHidden(2, 1, false), textHidden(0, 0, true), textHidden(0, 1, true)), listOf(false, true, false, true, true, false))
    val l = CcLayout(GlassQuality.MEDIUM, QUICK_TILES.reversed(), setOf("cast"), 20, false, 5, setOf("focus"))
    same("layout trip", CcLayout.decode(l.encode()), l); same("layout default", CcLayout.decode(CcLayout().encode()), CcLayout())
    val old = CcLayout.decode("HIGH;eq,rotate,cast,torch,camera,bell,timer,record,screenshot,focus,battery;cast,bell;22")
    same("old order", old.order, listOf("wifi", "bluetooth", "plane", "location", "hotspot", "eq", "rotate", "cast", "torch", "camera", "bell", "timer", "record", "screenshot", "focus", "battery")); same("old hidden", old.hidden, setOf("cast", "bell")); same("old tint", old.opacity, 22)
    same("very old", CcLayout.decode("MEDIUM;a,b;c"), CcLayout(GlassQuality.MEDIUM))
    val v = CcLayout(hidden = setOf("plane")); same("move", v.move("wifi", 2).visible.take(4), listOf("bluetooth", "rotate", "wifi", "focus")); same("move hidden stays", v.move("wifi", 2).order.indexOf("plane"), 2)
    same("move part", CcLayout().move("rotate", 1, CcLayout().visible.filter { it !in NET_TILES }).order.take(5), listOf("wifi", "bluetooth", "plane", "focus", "rotate"))
    same("cells", cells(listOf("a", "b", "c", "d", "e"), setOf("b", "d"), 3).map { "${it.id}${it.column}${it.row}${it.span}" }, listOf("a001", "b102", "c011", "d112", "e021"))
    same("cells gap", cells(listOf("a", "b", "c"), setOf("b"), 2).map { "${it.id}${it.column}${it.row}" }, listOf("a00", "b01", "c10"))
    same("target", cellTarget(cells(listOf("a", "b", "c"), setOf(), 3), 2.4f, .5f), 2)
    println(if (wrong == 0) "SISTEM: SEMUA LULUS" else "SISTEM: $wrong GAGAL")
}
