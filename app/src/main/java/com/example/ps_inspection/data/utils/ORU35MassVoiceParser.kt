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
 *  - «ТТ-35 3ТСН 05 08 04» и «ТТ-35 2ТСН 0304» — значения без фаз
 *    по порядку А, В, С (в том числе склеенные распознавателем);
 *  - латинская v вместо «в» и искажённые распознавателем «фзб»/«fc»;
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
            + """\s*(?:[-:=]|равно|и)?\s*(-?\d+(?:[.,]\d+)?|\d+\s*/\s*\d+)""",
        RegexOption.IGNORE_CASE
    )

    private val numberValueRegex = Regex("""\d+\s*/\s*\d+|-?\d+(?:[.,]\d+)?""")

    private val allowedPhaseValues = setOf(
        "0.0", "0.1", "0.2", "0.3", "0.4", "0.5",
        "0.6", "0.7", "0.8", "0.9", "1.0"
    )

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
            // SpeechRecognizer часто ставит дефис вместо пробела:
            // «тсн-05-06-07», «03-04-05». Это разделители, а не минус.
            val rawSegment = normalized.substring(anchor.end, segmentEnd)
                .replace(Regex("""(?<=[\p{L}])[-–—](?=\s*\d)"""), " ")
                .replace(Regex("""(?<=\d)[-–—](?=\d)"""), " ")
            val segment = collapseSpokenNumbers(rawSegment)

            when (anchor.kind) {
                "TSN" -> {
                    // «4 ТСН - 15»: после сокращения ТСН дефис с пробелом — знак минус.
                    val valueSegment = segment.replace(
                        Regex("""^\s*[-–—]\s+(?=\d)"""),
                        "-"
                    )
                    val rawValue = numberValueRegex.find(valueSegment)?.value
                        ?: return@forEachIndexed
                    val value = convertTsnNumber(rawValue) ?: return@forEachIndexed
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
                        val value = convertPhaseValueNumber(match.groupValues[2]) ?: continue
                        results.add(VoiceParsedResult("$prefix$phase", value))
                    }
                    // «ТТ-35 2АТГ 0.6, 0.5, 0.5» — три значения без фаз идут
                    // по порядку фаз А, В, С. Если фазы названы явно — берём их.
                    if (explicitMatches.isEmpty()) {
                        val bareValues = extractBarePhaseValues(segment).take(3)
                        bareValues.forEachIndexed { index, value ->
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
        // Android SpeechRecognizer иногда возвращает латинскую v вместо
        // русской «в» и TCH вместо «тсн»: «v35 3 TCH 07 07 08».
        result = result.replace("tch", "тсн")
        result = result.replace('v', 'в')
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])(?:[тt][сc][нn]|[сc][тt][нn]|[тt][шщ][нn]|[тt][чc][нn])(?![\p{L}\p{N}])"""),
            "тсн"
        )
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])(?:т[эе]\s*[сц]\s*[эе]{1,2}\s*н)(?![\p{L}\p{N}])"""),
            "тсн"
        )
        // «3сен», «3зен» и подобные сокращения «ТСН» после цифры.
        result = result.replace(
            Regex("""(?<![\p{L}])[сcs][эеe]\s*[нn](?![\p{L}\p{N}])"""),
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
        // ТСН иногда «съедает» последние буквы: «3 ТСН 30» → «37 30»,
        // «4 ТСН» → «400 ТСН», «уровень масла 3ТСН 25» → «…37 25».
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])(?:уровень\s+)?масл[оа]\s+(2|3|4)7\s+(?=\d)"""),
            "$1 тсн "
        )
        result = result.replace(
            Regex("""^\s*(2|3|4)7\s+(?=\d)"""),
            "$1 тсн "
        )
        result = result.replace(
            Regex("""(?<!\d)(2|3|4)00(?=\s*тсн)"""),
            "$1"
        )
        result = result.replace(
            Regex(
                """(?<![\p{L}\p{N}])(?:уровень\s+)?масл[оа](?![\p{L}\p{N}])"""
                    + """(?!\s+(?:2|3|4)\s*тсн)"""
            ),
            "тт"
        )
        // Распознаватель склеивает «фаза Б» в «фзб», а «фаза С» — в «фс»/«fc».
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])фз\s*([абвсabc])(?![\p{L}])"""),
            "фаза $1"
        )
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])[фf][сc](?=\s*\d)"""),
            "фаза с "
        )

        // Неудачные расшифровки оборудования, которые встречались на телефоне:
        // «вы 35» → В-35, «35%» / «35-37» / «35 втсн» → В-35 3ТСН,
        // «35 20 тн» → В-35 2ТСН, «35205…» → В-35 2ТСН 05…,
        // «тт-35 27…» → ТТ-35 2ТСН…
        result = result.replace(
            Regex("""(?<![\p{L}\p{N}])вы(?=\s*-?\s*35)"""),
            "в"
        )
        result = result.replace(
            Regex("""(?<=35)\s*%"""),
            " 3 тсн"
        )
        result = result.replace(
            Regex("""(?<=35)\s*[-–—]?\s*(2|3)7(?!\d)"""),
            " $1 тсн"
        )
        result = result.replace(
            Regex("""(?<=35)\s*(2|3)\s*0?\s*тн(?![\p{L}])"""),
            " $1 тсн"
        )
        result = result.replace(
            Regex("""(?<=35)\s*(?:в\s*)?тсн(?![\p{L}])"""),
            " 3 тсн"
        )
        result = result.replace(
            Regex("""(?<=35)\s*(2|3)(?=0\d)"""),
            " $1 "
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

    /**
     * Значения без фаз: «05 08 04», «0304», «0.5 0.8 0.4».
     *
     * «05» здесь — это 0.5, а не 5. По две цифры в одном токене SpeechRecognizer
     * часто склеивает: «0,3 0,4» приходит как «0304».
     */
    private fun extractBarePhaseValues(segment: String): List<String> {
        var prepared = segment
            .replace(Regex("""(?<=\d)[-–—](?=\d)"""), " ")
        // «06.08.09», «09.0908», «03.03-04» — распознаватель потерял пробелы
        // и поставил точки. Двузначные группы с ведущим нулём — это 0,6 / 0,8 / 0,9.
        prepared = prepared.replace(Regex("""(?<!\d)(0\d)[.,]"""), "$1 ")

        val matches = numberValueRegex.findAll(prepared).toList()
        val directTokens = matches.map { it.value }
        val direct = expandBarePhaseTokens(directTokens)

        val mergedTokens = mutableListOf<String>()
        var index = 0
        while (index < matches.size) {
            val current = matches[index]
            if (current.value == "0" && index + 1 < matches.size) {
                val next = matches[index + 1]
                val gap = prepared.substring(current.range.last + 1, next.range.first)
                if (gap.all { it.isWhitespace() } && next.value.length == 1 &&
                    next.value[0].isDigit()
                ) {
                    mergedTokens.add("0${next.value}")
                    index += 2
                    continue
                }
            }
            mergedTokens.add(current.value)
            index++
        }
        val merged = expandBarePhaseTokens(mergedTokens)

        // «0 5 10» — это 0.0 / 0.5 / 1.0, а не 0.5 / 1.0.
        // А «1 0 9 1» — наоборот, 1.0 / 0.9 / 1.0: здесь 0 и 9 — одна десятая.
        val chosen = when {
            merged.size == 3 -> merged
            direct.size == 3 -> direct
            else -> if (merged.size > direct.size) merged else direct
        }
        return chosen.take(3)
    }

    private fun expandBarePhaseTokens(tokens: List<String>): List<String> {
        val result = mutableListOf<String>()
        for (token in tokens) {
            result.addAll(expandBarePhaseToken(token))
        }
        return result
    }

    private fun expandBarePhaseToken(raw: String): List<String> {
        val token = raw.trim()
        if (token.isEmpty()) return emptyList()
        if (token.contains('/')) {
            return listOfNotNull(convertPhaseValueNumber(token))
        }
        if (token.contains(',') || token.contains('.')) {
            val value = convertPhaseValueNumber(token)
            if (value in allowedPhaseValues) return listOfNotNull(value)
            val separator = token.indexOfFirst { it == '.' || it == ',' }
            if (separator > 0) {
                return expandBarePhaseToken(token.substring(0, separator)) +
                    expandBarePhaseToken(token.substring(separator + 1))
            }
            return listOfNotNull(value)
        }
        if (token.startsWith('-')) return listOfNotNull(convertPhaseValueNumber(token))
        if (token.all { it.isDigit() }) {
            if (token == "10") return listOf("1.0")
            if (token.length == 1) return listOfNotNull(convertPhaseValueNumber(token))
            if (token[0] == '0') {
                // «0304» → 0.3, 0.4; «091» → 0.9, 1.0; «050804» → 0.5, 0.8, 0.4.
                return token.chunked(2).mapNotNull { convertPhaseValueNumber(it) }
            }
            // «111» / «77» — это несколько однозначных показаний, а не 111 и 77.
            return token.mapNotNull { convertPhaseValueNumber(it.toString()) }
        }
        return listOfNotNull(convertPhaseValueNumber(token))
    }

    private fun convertPhaseValueNumber(raw: String): String? {
        val lower = raw.trim().replace('−', '-')
        if (lower.contains('/') || lower.contains('.') || lower.contains(',') ||
            lower.startsWith('-')
        ) {
            return convertToNumber(lower)
        }
        if (lower.isEmpty() || !lower.all { it.isDigit() }) return null
        return when {
            lower == "0" -> "0.0"
            lower == "1" -> "1.0"
            lower.length == 1 -> "0.$lower"
            lower.length == 2 && lower[0] == '0' -> "0.${lower[1]}"
            lower == "10" -> "1.0"
            else -> convertToNumber(lower)
        }
    }

    private fun convertTsnNumber(raw: String): String? {
        val normal = convertToNumber(raw) ?: return null
        val value = normal.toDoubleOrNull() ?: return normal
        if (value in InputValidator.ORU35.OIL_LEVEL_MIN..InputValidator.ORU35.OIL_LEVEL_MAX) {
            return normal
        }
        // «83» вместо «8,3»: если целое не проходит по пределам ТСН,
        // пробуем прочитать последнюю цифру как десятые.
        val compact = raw.trim().replace(',', '.')
        if (Regex("""-?\d{2}""").matches(compact)) {
            val asTenths = (compact.dropLast(1) + "." + compact.last()).toDoubleOrNull()
            if (asTenths != null &&
                asTenths in InputValidator.ORU35.OIL_LEVEL_MIN..InputValidator.ORU35.OIL_LEVEL_MAX
            ) {
                return asTenths.toString()
            }
        }
        return normal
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
