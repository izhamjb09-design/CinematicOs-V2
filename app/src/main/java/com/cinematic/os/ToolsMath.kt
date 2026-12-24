package com.cinematic.os

/** + - * / and brackets. Returns null for anything that is not a valid finite sum. */
fun solve(input: String): Double? {
    val tokens = Regex("\\d*\\.?\\d+|[-+*/()]").findAll(input).map { it.value }.toList()
    if (tokens.joinToString("") != input) return null
    var i = 0
    var bad = false
    fun sum(): Double {
        fun factor(): Double {
            val t = tokens.getOrNull(i++)
            return when (t) {
                "-" -> -factor()
                "+" -> factor()
                "(" -> sum().also { if (tokens.getOrNull(i++) != ")") bad = true }
                else -> t?.toDoubleOrNull() ?: run { bad = true; 0.0 }
            }
        }
        fun term(): Double {
            var v = factor()
            while (tokens.getOrNull(i) == "*" || tokens.getOrNull(i) == "/") v = if (tokens[i++] == "*") v * factor() else v / factor()
            return v
        }
        var v = term()
        while (tokens.getOrNull(i) == "+" || tokens.getOrNull(i) == "-") v = if (tokens[i++] == "+") v + term() else v - term()
        return v
    }
    val result = sum()
    return result.takeIf { !bad && i == tokens.size && !it.isNaN() && !it.isInfinite() }
}

val lengthUnits = linkedMapOf("m" to 1.0, "km" to 1000.0, "cm" to .01, "ft" to .3048, "in" to .0254, "mile" to 1609.344)
val weightUnits = linkedMapOf("kg" to 1.0, "g" to .001, "lb" to .45359237, "oz" to .028349523)
val temperatureUnits = listOf("°C", "°F", "K")

fun convert(value: Double, from: String, to: String): Double {
    if (from in temperatureUnits) {
        val c = when (from) { "°C" -> value; "°F" -> (value - 32) / 1.8; else -> value - 273.15 }
        return when (to) { "°C" -> c; "°F" -> c * 1.8 + 32; else -> c + 273.15 }
    }
    val table = if (from in lengthUnits) lengthUnits else weightUnits
    return value * table.getValue(from) / table.getValue(to)
}

fun number(value: Double): String = java.math.BigDecimal(value).round(java.math.MathContext(10)).stripTrailingZeros().toPlainString()
