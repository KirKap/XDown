package com.xdown.app.data

/**
 * Токен для резервного эндпоинта cdn.syndication.twimg.com:
 * ((Number(id) / 1e15) * Math.PI).toString(36).replace(/0+|\./g, '')
 *
 * Дробная часть воспроизводит алгоритм V8 DoubleToRadixCString (окружение и переносы),
 * чтобы строка совпадала с Number.prototype.toString(36) в JavaScript.
 */
object SyndicationToken {

    private const val CHARS = "0123456789abcdefghijklmnopqrstuvwxyz"

    fun generate(tweetId: String): String {
        val id = tweetId.toDoubleOrNull() ?: return ""
        val value = (id / 1e15) * Math.PI
        if (value <= 0.0 || value.isNaN() || value.isInfinite()) return ""
        return toBase36(value).replace(Regex("0+|\\."), "")
    }

    internal fun toBase36(value: Double): String {
        if (value == 0.0) return "0"
        var integer = Math.floor(value)
        var fraction = value - integer

        // delta = 0.5 * (nextUp(value) - value), не меньше минимального положительного double
        val nextUp = java.lang.Double.longBitsToDouble(java.lang.Double.doubleToRawLongBits(value) + 1L)
        var delta = 0.5 * (nextUp - value)
        if (delta < java.lang.Double.MIN_VALUE) delta = java.lang.Double.MIN_VALUE

        val fracDigits = ArrayList<Int>()
        if (fraction >= delta) {
            while (true) {
                fraction *= 36.0
                delta *= 36.0
                val digit = fraction.toInt()
                fraction -= digit
                fracDigits.add(digit)

                // Округление, как в V8: если остаток больше половины или ровно половина при нечётной цифре
                // и остаток с погрешностью перекрывает следующую цифру — переносим 1 в уже записанные цифры.
                if (fraction > 0.5 || (fraction == 0.5 && (digit and 1) == 1)) {
                    if (fraction + delta > 1.0) {
                        var i = fracDigits.size - 1
                        while (i >= 0) {
                            if (fracDigits[i] + 1 < 36) {
                                fracDigits[i] = fracDigits[i] + 1
                                while (fracDigits.size > i + 1) fracDigits.removeAt(fracDigits.size - 1)
                                break
                            }
                            i--
                        }
                        if (i < 0) {
                            fracDigits.clear()
                            integer += 1.0
                        }
                        break
                    }
                }
                if (fraction < delta) break
            }
        }

        val integerPart = integer.toLong().toString(36)
        if (fracDigits.isEmpty()) return integerPart
        val fractionPart = buildString(fracDigits.size) {
            for (d in fracDigits) append(CHARS[d])
        }
        return "$integerPart.$fractionPart"
    }
}
