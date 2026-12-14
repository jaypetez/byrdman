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
 *
 * Without a code and an amount (a store that gives only its text, as StoreKit's `displayPrice`
 * reaches [OneTimeProduct.loadPrice], #90), the price can't be written again from its amount, so:
 * - digits of another script become ASCII ("١٨٫٩٩" is "18.99", "۴۹۹" is "499", "४९९" is "499");
 * - a well-known sign or word the font lacks stands for its code ([SIGNS]: "₹499.00" is "INR 499.00",
 *   "18.99 ر.س." is "18.99 SAR"); an unknown one is dropped.
 * Its result is drawable, so applying it again changes nothing.
 */
object PriceText {
    /** [storeText] (the store's text), drawable in the pixel font; [currencyCode] (ISO 4217) and [amountMicros] for the fallbacks. */
    fun forFont(storeText: String?, currencyCode: String?, amountMicros: Long? = null): String? {
        // Japan's full-width yen (CLDR ja-JP) is the yen sign the font has; keeping the sign beats its code.
        val formatted = storeText?.replace(FULL_WIDTH_YEN, '¥') ?: return null
        if (PixelFont.covers(formatted)) return formatted
        val code = currencyCode?.trim()?.uppercase()?.takeIf { it.length == 3 && it.all { c -> c in 'A'..'Z' } }
        val rewritable = code != null && amountMicros != null && amountMicros >= 0
        // With no amount to write the price again from, the store's own digits are made ASCII.
        val swapped = swap(if (rewritable) formatted else asciiDigits(formatted), code)
        if (PixelFont.covers(swapped) && swapped.any { it in '0'..'9' }) return swapped
        if (rewritable) return "$code ${amount(amountMicros!!)}"
        return swapped.filter { PixelFont.covers(it) }.trim().ifEmpty { null }
    }

    /**
     * [formatted] with each run of non-digit, non-space characters the font can't draw written as
     * [code], or else as the code its sign stands for ([SIGNS]), or else dropped.
     */
    private fun swap(formatted: String, code: String?): String {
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
            val runCode = if (drawable) null else code ?: signCode(formatted.substring(k, end))
            if (drawable) {
                out.append(formatted, k, end)
            } else if (runCode != null) {
                // The code, a space from the amount on whichever side it stands.
                if (out.isNotEmpty() && !isSpace(out.last())) out.append(' ')
                out.append(runCode)
                if (end < formatted.length && !isSpace(formatted[end])) out.append(' ')
            }
            k = end
        }
        return out.toString().trim()
    }

    /** [s] with every decimal digit (any script) as its ASCII digit, and the Arabic decimal and thousands separators as '.' and ','. */
    fun asciiDigits(s: String): String {
        val out = StringBuilder(s.length)
        for (ch in s) {
            out.append(
                when {
                    ch in '0'..'9' -> ch
                    ch.isDigit() -> '0' + ch.digitToInt()
                    ch.code == 0x066B -> '.' // Arabic decimal separator
                    ch.code == 0x066C -> ',' // Arabic thousands separator
                    else -> ch
                },
            )
        }
        return out.toString()
    }

    /** The ISO code a currency sign or word stands for, with bidi marks and edge dots ignored ("ر.س." is SAR); null if unknown. */
    fun signCode(run: String): String? = SIGNS[run.filter { PixelFont.map(it) != -1 }.trim('.')]

    /**
     * Signs and words a store writes that the font lacks, each standing for one currency only. A
     * shared sign (the rupee sign U+20A8, used by several countries) is left out: it is dropped instead.
     * Written as code points: they are matched against a store's text, never drawn (UiCharactersCoveredTest).
     */
    val SIGNS: Map<String, String> = mapOf(
        cps(0x20B9) to "INR", // rupee sign
        cps(0x20A9) to "KRW", // won sign
        cps(0x20AB) to "VND", // dong sign
        cps(0x20BA) to "TRY", // lira sign
        cps(0x20B1) to "PHP", // peso sign
        cps(0x20AA) to "ILS", // new shekel sign
        cps(0x0E3F) to "THB", // baht sign
        cps(0x20B4) to "UAH", // hryvnia sign
        cps(0x20B8) to "KZT", // tenge sign
        cps(0x20A6) to "NGN", // naira sign
        cps(0x20BD) to "RUB", // ruble sign
        cps(0x20BE) to "GEL", // lari sign
        cps(0x20BC) to "AZN", // manat sign
        cps(0x20AD) to "LAK", // kip sign
        cps(0x20AE) to "MNT", // tugrik sign
        cps(0x17DB) to "KHR", // riel sign
        cps(0x09F3) to "BDT", // taka sign
        cps(0x20B2) to "PYG", // guarani sign
        cps(0x20B5) to "GHS", // cedi sign
        cps(0x060B) to "AFN", // afghani sign
        cps('z'.code, 0x0142) to "PLN", // zl
        cps(0x043B, 0x0432) to "BGN", // lv (Cyrillic)
        cps(0x0434, 0x0435, 0x043D) to "MKD", // den (Cyrillic)
        arabic(0x0631, 0x0633) to "SAR", // r.s
        arabic(0x062F, 0x0625) to "AED", // d.e
        arabic(0x0631, 0x0642) to "QAR", // r.q
        arabic(0x062F, 0x0643) to "KWD", // d.k
        arabic(0x062C, 0x0645) to "EGP", // g.m
        arabic(0x062F, 0x0628) to "BHD", // d.b
        arabic(0x0631, 0x0639) to "OMR", // r.o
        arabic(0x062F, 0x0623) to "JOD", // d.a
        arabic(0x062F, 0x0645) to "MAD", // d.m
        arabic(0x062F, 0x062C) to "DZD", // d.j
        arabic(0x062F, 0x062A) to "TND", // d.t
        arabic(0x0631, 0x064A) to "YER", // r.y
        arabic(0x0644, 0x0644) to "LBP", // l.l
        arabic(0x062F, 0x0639) to "IQD", // d.i
    )

    /** U+FFE5, written as a code point: it is matched, never drawn (UiCharactersCoveredTest). */
    private val FULL_WIDTH_YEN = Char(0xFFE5)

    private fun cps(vararg codePoints: Int) = CharArray(codePoints.size) { codePoints[it].toChar() }.concatToString()

    /** An Arabic-script abbreviation: two letters with a dot between them. */
    private fun arabic(first: Int, second: Int) = cps(first, '.'.code, second)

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
