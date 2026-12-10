package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.draw.PixelFont

/**
 * A store's formatted price made drawable in the pixel font (#31). Play formats a price for the
 * player's locale ("$4.99", "4,99 €", "4,99 zł", "₹420.00", "١٨٫٩٩ ر.س."), and the font has Latin
 * letters, ASCII digits and `$ € £ ¥` but not every currency sign or script. So:
 * - a price the font covers ([PixelFont.covers]: no-break and narrow no-break spaces count, they draw as
 *   spaces; bidi marks draw as nothing) is kept as the store wrote it;
 * - else each run of non-digit, non-space characters holding a character the font lacks (a currency
 *   sign or word) becomes the ISO code: "₹420.00" is "INR 420.00", "4,99 zł" is "4,99 PLN";
 * - and if that still leaves something the font lacks (digits of another script), the price is
 *   written again from its amount: the code, a space, the amount with ASCII digits ("SAR 18.99").
 * With no code to use, a run it can't draw is dropped (the amount stays readable).
 */
object PriceText {
    /** [formatted] (the store's text), drawable in the pixel font; [currencyCode] (ISO 4217) and [amountMicros] for the fallbacks. */
    fun forFont(formatted: String?, currencyCode: String?, amountMicros: Long? = null): String? {
        if (formatted == null) return null
        if (PixelFont.covers(formatted)) return formatted
        val code = currencyCode?.trim()?.uppercase()?.takeIf { it.length == 3 && it.all { c -> c in 'A'..'Z' } }
        val out = StringBuilder()
        var k = 0
        while (k < formatted.length) {
            val ch = formatted[k]
            if (ch.isDigit() || isSpace(ch) || ch == '.' || ch == ',') {
                out.append(ch)
                k++
                continue
            }
            var end = k
            var drawable = true
            while (end < formatted.length && !(formatted[end].isDigit() || isSpace(formatted[end]))) {
                if (!PixelFont.covers(formatted[end])) drawable = false
                end++
            }
            if (drawable) {
                out.append(formatted, k, end)
            } else if (code != null) {
                // The code, a space from the amount on whichever side it stands.
                if (out.isNotEmpty() && !isSpace(out.last())) out.append(' ')
                out.append(code)
                if (end < formatted.length && !isSpace(formatted[end])) out.append(' ')
            }
            k = end
        }
        val swapped = out.toString().trim()
        if (PixelFont.covers(swapped) && swapped.any { it in '0'..'9' }) return swapped
        if (code != null && amountMicros != null && amountMicros >= 0) return "$code ${amount(amountMicros)}"
        return swapped.filter { PixelFont.covers(it) }.trim().ifEmpty { null }
    }

    /** [micros] millionths as ASCII: whole units alone, else two decimals ("18.99"). */
    fun amount(micros: Long): String {
        val units = micros / 1_000_000
        val cents = (micros % 1_000_000 + 5_000) / 10_000
        return when {
            micros % 1_000_000 == 0L -> "$units"
            cents >= 100 -> "${units + 1}.00"
            else -> "$units.${if (cents < 10) "0" else ""}$cents"
        }
    }

    private fun isSpace(ch: Char) = ch == ' ' || ch == ' ' || ch == ' ' || ch == ' ' || ch == ' '
}
