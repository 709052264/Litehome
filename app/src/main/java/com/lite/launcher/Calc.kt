package com.lite.launcher

import java.math.BigDecimal
import java.math.MathContext

/** Tiny safe calculator for the drawer search: + - * / ^ and brackets. Returns null when the text is not a sum. */
object Calc {
    private class P(val s: String) {
        var i = 0
        var binary = false
        var bad = false
        fun peek(): Char = if (i < s.length) s[i] else '\u0000'
        fun ws() { while (peek() == ' ') i++ }
        fun expr(): Double {
            var v = term()
            while (true) {
                ws(); val c = peek()
                if (c == '+' || c == '-') { i++; binary = true; val r = term(); v = if (c == '+') v + r else v - r } else return v
            }
        }
        fun term(): Double {
            var v = power()
            while (true) {
                ws(); val c = peek()
                if (c == '*' || c == '/') { i++; binary = true; val r = power(); v = if (c == '*') v * r else v / r } else return v
            }
        }
        fun power(): Double {
            val b = unary(); ws()
            if (peek() == '^') { i++; binary = true; val e = power(); return Math.pow(b, e) }
            return b
        }
        fun unary(): Double {
            ws()
            val c = peek()
            if (c == '-') { i++; return -unary() }
            if (c == '+') { i++; return unary() }
            return primary()
        }
        fun primary(): Double {
            ws()
            if (peek() == '(') { i++; val v = expr(); ws(); if (peek() == ')') i++ else bad = true; return v }
            val st = i
            while (peek().isDigit() || peek() == '.') i++
            if (st == i) { bad = true; return 0.0 }
            return s.substring(st, i).toDoubleOrNull() ?: run { bad = true; 0.0 }
        }
    }

    fun eval(raw: String): String? {
        val s = raw.trim().replace('\u00D7', '*').replace('\u00F7', '/')
        if (s.isEmpty() || s.length > 60 || !s.any { it.isDigit() } || !s.all { it in "0123456789.+-*/^() " }) return null
        val p = P(s)
        val v = try { p.expr() } catch (_: Exception) { return null }
        p.ws()
        if (p.bad || p.i != s.length || !p.binary || v.isNaN() || v.isInfinite()) return null
        val bd = BigDecimal(v).round(MathContext(12)).stripTrailingZeros()
        return if (bd.scale() < 0) bd.setScale(0).toPlainString() else bd.toPlainString()
    }
}
