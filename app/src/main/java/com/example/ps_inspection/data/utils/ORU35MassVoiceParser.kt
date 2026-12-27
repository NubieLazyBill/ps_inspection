package com.example.ps_inspection.data.utils

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Parcelize
data class VoiceParsedResult(
    val fieldName: String,
    val value: String
) : Parcelable

/**
 * Разбор диктовки для ОРУ-35.
 *
 * Фраза разбивается на блоки оборудования (ТТ-35 2ТСН, В-35 3ТСН и т.п.),
 * поэтому показания разных блоков не перемешиваются. Внутри блока понимаются
 * пары «фаза + значение», а для ТСН — одно значение уровня масла.
 *
 * Поддерживаются:
 *  - «ТТ-35 2ТСН А 0.5 В 0.6 С 0.7» и «фаза А ноль пять»;
 *  - несколько блоков в одной фразе в любом порядке;
 *  - «2 ТСН минус пятнадцать», «3 ТСН ноль целых пять десятых»;
 *  - обычные числа, запятая/точка, отрицательные значения, простые дроби.
 */
object ORU35MassVoiceParser {

    private data class Anchor(val start: Int, val end: Int, val kind: String, val number: Int)

    private val ttGroupRegex = Regex(
        """(?<![\p{L}\p{N}])тт\s*-?\s*(?:35\s*[,\s]*)?(2|3)(?!\d)""",
        RegexOption.IGNORE_CASE
    )
    private val vGroupRegex = Regex(
        """(?<![\p{L}\p{N}])в\s*-?\s*(?:35\s*[,\s]*)?(2|3)(?!\d)""",
        RegexOption.IGNORE_CASE
    )
    private val reversedTtGroupRegex = Regex(
        """(?<![\p{L}\p{N}])(2|3)\s*тсн\s*тт(?:\s*-?\s*35)?(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE
    )
    private val tsnNumberFirstRegex = Regex(
        """(?<![\p{L}\p{N}])(2|3|4)\s*тсн(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE
    )
    private val tsnNumberLastRegex = Regex(
        """(?<![\p{L}\p{N}])тсн\s*(2|3|4)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE
    )

    private val phaseValueRegex = Regex(
        """(?<![\p{L}\p{N}])(?:фаза\s*)?(а|б|бэ|в|вэ|с|эс|ц|a|b|c)(?![\p{L}])"""
            + """\s*(?:[-:=]|равно)?\s*(-?\d+(?:[.,]\d+)?|\d+\s*/\s*\d+)""",
        RegexOption.IGNORE_CASE
    )

    private val numberValueRegex = Regex("""-?\d+(?:[.,]\d+)?|\d+\s*/\s*\d+""")

    private val unitWords = linkedMapOf(
        "ноль" to 0, "один" to 1, "одна" to 1,
        "два" to 2, "две" to 2, "три" to 3, "четыре" to 4,
        "пять" to 5, "шесть" to 6, "семь" to 7, "восемь" to 8, "девять" to 9
    )

    private val numberWords = linkedMapOf(
        "ноль" to 0, "один" to 1, "одна" to 1,
        "два" to 2, "две" to 2, "три" to 3, "четыре" to 4,
        "пять" to 5, "шесть" to 6, "семь" to 7, "восемь" to 8, "девять" to 9,
        "десять" to 10, "одиннадцать" to 11, "двенадцать" to 12,
        "тринадцать" to 13, "четырнадцать" to 14, "пятнадцать" to 15,
        "шестнадцать" to 16, "семнадцать" to 17, "восемнадцать" to 18,
        "девятнадцать" to 19, "двадцать" to 20, "тридцать" to 30,
        "сорок" to 40, "пятьдесят" to 50, "шестьдесят" to 60,
        "семьдесят" to 70, "восемьдесят" to 80, "девяносто" to 90,
        "сто" to 100, "двести" to 200, "триста" to 300,
        "четыреста" to 400, "пятьсот" to 500, "шестьсот" to 600,
        "семьсот" to 700, "восемьсот" to 800, "девятьсот" to 900
    )

    private val unitAlternation = unitWords.keys.sortedByDescending { it.length }.joinToString("|")
    private val numberAlternation = numberWords.keys.sortedByDescending { it.length }.joinToString("|")

    private val minusDigitsRegex = Regex(
        """(?<![\p{L}\p{N}])минус\s+(\d+(?:[.,]\d+)?)""",
        RegexOption.IGNORE_CASE
    )
    private val spokenDecimalRegex = Regex(
        """(?<![\p{L}\p{N}])(?:(минус)\s+)?($unitAlternation)(?![\p{L}\p{N}])"""
            + """\s+(?:целых?|целая)\s+($unitAlternation)(?![\p{L}\p{N}])"""
            + """(?:\s+(?:десятых|десятые|десятая))?""",
        RegexOption.IGNORE_CASE
    )
    private val tenthsRegex = Regex(
        """(?<![\p{L}\p{N}])(?:(минус)\s+)?($unitAlternation)(?![\p{L}\p{N}])"""
            + """\s+(?:десятых|десятые|десятая)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE
    )
    private val zeroPointRegex = Regex(
        """(?<![\p{L}\p{N}])(?:(минус)\s+)?ноль\s+($unitAlternation)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE
    )
    private val numberSequenceRegex = Regex(
        """(?<![\p{L}\p{N}])(?:минус\s+)?(?:$numberAlternation)(?![\p{L}\p{N}])"""
            + """(?:\s+(?:$numberAlternation)(?![\p{L}\p{N}]))*""",
        RegexOption.IGNORE_CASE
    )

    fun parse(spokenText: String): List<VoiceParsedResult> {
        val normalized = normalizeText(spokenText)
        if (normalized.isBlank()) return emptyList()

        val anchors = findAnchors(normalized)
        val results = mutableListOf<VoiceParsedResult>()

        anchors.forEachIndexed { index, anchor ->
            val segmentEnd = anchors.getOrNull(index + 1)?.start ?: normalized.length
            val segment = collapseSpokenNumbers(normalized.substring(anchor.end, segmentEnd))

            when (anchor.kind) {
                "TSN" -> {
                    val rawValue = numberValueRegex.find(segment)?.value ?: return@forEachIndexed
                    val value = convertToNumber(rawValue) ?: return@forEachIndexed
                    results.add(VoiceParsedResult("tsn${anchor.number}", value))
                }
                else -> {
                    val prefix = when (anchor.kind) {
                        "TT" -> "tt35${anchor.number}tsn"
                        "V" -> "v35${anchor.number}tsn"
                        else -> return@forEachIndexed
                    }
                    val explicitMatches = phaseValueRegex.findAll(segment).toList()
                    for (match in explicitMatches) {
                        val phase = normalizePhase(match.groupValues[1]) ?: continue
                        val value = convertToNumber(match.groupValues[2]) ?: continue
                        results.add(VoiceParsedResult("$prefix$phase", value))
                    }
                    // «ТТ-35 2АТГ 0.6, 0.5, 0.5» — три значения без фаз идут
                    // по порядку фаз А, В, С. Если фазы названы явно — берём их.
                    if (explicitMatches.isEmpty()) {
                        val bareValues = numberValueRegex.findAll(segment).take(3).toList()
                        bareValues.forEachIndexed { index, match ->
                            val value = convertToNumber(match.value) ?: return@forEachIndexed
                            val suffix = listOf("A", "B", "C")[index]
                            results.add(VoiceParsedResult("$prefix$suffix", value))
                        }
                    }
                }
            }
        }

        // Один и тот же показатель берём один раз (первое упоминание).
        return results.distinctBy { it.fieldName }
    }

    private fun normalizeText(text: String): String {
        var result = text.lowercase()
            .replace('ё', 'е')
            .replace('−', '-')
            .replace('–', '-')
            .replace('—', '-')
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])(?:т[эе]\s*[сц]\s*[эе]{1,2}\s*н)(?![\p{L}\p{N}])"""),
            "тсн"
        )

        // Разговорные названия оборудования ОРУ-35.
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])т\s*э\s*т\s*э(?:\s*т?шк[а-я]{0,2})?(?![\p{L}\p{N}])"""),
            "тт"
        )
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])трансформатор(?:а|ы|ов)?\s+тока(?![\p{L}\p{N}])"""),
            "тт"
        )
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])(?:трансформатор|транс)(?![\p{L}\p{N}])"""),
            "тсн"
        )
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])собственных\s+нужд(?![\p{L}\p{N}])"""),
            ""
        )
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])выключател[ья]?(?![\p{L}\p{N}])"""),
            "в"
        )
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])(?:вэ|продувка)(?![\p{L}\p{N}])"""),
            "в"
        )
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])(?:уровень\s+)?масло(?![\p{L}\p{N}])"""),
            "тт"
        )

        // «4-й», «4й», «4ый» → 4.
        result = result.replace(
            Regex("""(\d)\s*[- ]?\s*(?:й|ый|ой)(?![\p{L}])"""),
            "$1"
        )
        // «два/три/четыре ТСН» — это номер блока, а не значение.
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])(?:два|две|второй)(?![\p{L}\p{N}])(?=\s*(?:тсн|атг))"""),
            "2"
        )
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])(?:три|третий)(?![\p{L}\p{N}])(?=\s*(?:тсн|атг))"""),
            "3"
        )
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])(?:четыре|четвертый)(?![\p{L}\p{N}])(?=\s*(?:тсн|атг))"""),
            "4"
        )
        // Запятая-разделитель не должна склеивать слова; десятичная запятая остаётся.
        result = result.replace(Regex("""(?<!\d),|,(?!\d)"""), " ")
        result = result.replace(Regex("""\s+"""), " ").trim()
        return result
    }

    private fun findAnchors(text: String): List<Anchor> {
        val all = mutableListOf<Anchor>()

        fun addGroupMatches(regex: Regex, kind: String) {
            regex.findAll(text).forEach { match ->
                val number = match.groupValues[1].toIntOrNull() ?: return@forEach
                all.add(Anchor(match.range.first, match.range.last + 1, kind, number))
            }
        }

        addGroupMatches(ttGroupRegex, "TT")
        addGroupMatches(vGroupRegex, "V")
        addGroupMatches(reversedTtGroupRegex, "TT")
        tsnNumberFirstRegex.findAll(text).forEach { match ->
            val number = match.groupValues[1].toIntOrNull() ?: return@forEach
            all.add(Anchor(match.range.first, match.range.last + 1, "TSN", number))
        }
        tsnNumberLastRegex.findAll(text).forEach { match ->
            val number = match.groupValues[1].toIntOrNull() ?: return@forEach
            all.add(Anchor(match.range.first, match.range.last + 1, "TSN", number))
        }

        // Сортируем по началу; при совпадении начала берём более длинный anchor.
        // Пересекающиеся (например «2 ТСН» внутри «ТТ 35 2 ТСН») отбрасываем.
        val picked = mutableListOf<Anchor>()
        var lastEnd = 0
        for (anchor in all.sortedWith(compareBy<Anchor> { it.start }.thenByDescending { it.end })) {
            if (anchor.start >= lastEnd) {
                picked.add(anchor)
                lastEnd = anchor.end
            }
        }
        return picked
    }

    private fun normalizePhase(token: String): String? = when (token.lowercase()) {
        "а", "a" -> "A"
        "в", "вэ", "б", "бэ", "b" -> "B"
        "с", "эс", "ц", "c" -> "C"
        else -> null
    }

    private fun collapseSpokenNumbers(text: String): String {
        var result = text
        result = minusDigitsRegex.replace(result) { match ->
            "-" + match.groupValues[1].replace(',', '.')
        }
        result = spokenDecimalRegex.replace(result) { match ->
            val sign = if (match.groupValues[1].isNotBlank()) "-" else ""
            val whole = unitWords[match.groupValues[2]] ?: 0
            val tenths = unitWords[match.groupValues[3]] ?: 0
            "$sign$whole.$tenths"
        }
        result = tenthsRegex.replace(result) { match ->
            val sign = if (match.groupValues[1].isNotBlank()) "-" else ""
            val tenths = unitWords[match.groupValues[2]] ?: 0
            "${sign}0.$tenths"
        }
        result = zeroPointRegex.replace(result) { match ->
            val sign = if (match.groupValues[1].isNotBlank()) "-" else ""
            val tenths = unitWords[match.groupValues[2]] ?: 0
            "${sign}0.$tenths"
        }
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])(?:полтора|полторы)(?![\p{L}\p{N}])"""),
            "1.5"
        )
        result = result.replace(Regex("""(?<![\p{L}\p{N}])пол(?![\p{L}\p{N}])"""), "0.5")
        result = numberSequenceRegex.replace(result) { match ->
            val raw = match.value
            val negative = raw.startsWith("минус")
            val words = raw.removePrefix("минус").trim().split(Regex("""\s+"""))
            val total = words.sumOf { word -> numberWords[word] ?: 0 }
            val sign = if (negative && total != 0) "-" else ""
            "$sign$total"
        }
        return result
    }

    private fun convertToNumber(raw: String): String? {
        val lower = raw.lowercase().trim().replace('−', '-')
        if (lower.contains('/')) {
            val parts = lower.split('/')
            if (parts.size == 2) {
                val numerator = parts[0].trim().replace(',', '.').toDoubleOrNull()
                val denominator = parts[1].trim().replace(',', '.').toDoubleOrNull()
                if (numerator != null && denominator != null && denominator != 0.0) {
                    return (numerator / denominator).toString()
                }
            }
            return null
        }
        return lower.replace(',', '.').toDoubleOrNull()?.toString()
    }

    fun formatConfirmationMessage(results: List<VoiceParsedResult>): String {
        if (results.isEmpty()) return "Не удалось распознать показания"
        val sb = StringBuilder("🎤 Распознано:\n\n")
        for (r in results) sb.append("• ${prettyName(r.fieldName)} → ${r.value}\n")
        sb.append("\nПрименить все изменения?")
        return sb.toString()
    }

    fun prettyName(fieldName: String): String = when (fieldName) {
        "tsn2" -> "2ТСН"
        "tsn3" -> "3ТСН"
        "tsn4" -> "4ТСН"
        "tt352tsnA" -> "ТТ-35 2ТСН А"
        "tt352tsnB" -> "ТТ-35 2ТСН В"
        "tt352tsnC" -> "ТТ-35 2ТСН С"
        "tt353tsnA" -> "ТТ-35 3ТСН А"
        "tt353tsnB" -> "ТТ-35 3ТСН В"
        "tt353tsnC" -> "ТТ-35 3ТСН С"
        "v352tsnA" -> "В-35 2ТСН А"
        "v352tsnB" -> "В-35 2ТСН В"
        "v352tsnC" -> "В-35 2ТСН С"
        "v353tsnA" -> "В-35 3ТСН А"
        "v353tsnB" -> "В-35 3ТСН В"
        "v353tsnC" -> "В-35 3ТСН С"
        else -> fieldName
    }
}
