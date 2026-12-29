package com.example.ps_inspection

import com.example.ps_inspection.data.utils.ORU35MassVoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ORU35MassVoiceParserTest {

    @Test
    fun parsesSeveralPhaseGroupsWithoutMixingThem() {
        val results = ORU35MassVoiceParser.parse(
            "ТТ-35 2ТСН фаза А 0.5, В 0.6, С 0.7. " +
                "ТТ-35 3ТСН А 0.2 В 0.3 С 0.4"
        )

        val values = results.associate { it.fieldName to it.value }
        assertEquals(6, results.size)
        assertEquals("0.5", values["tt352tsnA"])
        assertEquals("0.6", values["tt352tsnB"])
        assertEquals("0.7", values["tt352tsnC"])
        assertEquals("0.2", values["tt353tsnA"])
        assertEquals("0.3", values["tt353tsnB"])
        assertEquals("0.4", values["tt353tsnC"])
    }

    @Test
    fun parsesAllThreeTsnValuesInOnePhrase() {
        val results = ORU35MassVoiceParser.parse(
            "2 ТСН минус пятнадцать, 3 ТСН минус десять, 4 ТСН пять"
        )

        val values = results.associate { it.fieldName to it.value }
        assertEquals("-15.0", values["tsn2"])
        assertEquals("-10.0", values["tsn3"])
        assertEquals("5.0", values["tsn4"])
    }

    @Test
    fun parsesSpokenDecimalsAndUnits() {
        val results = ORU35MassVoiceParser.parse(
            "В-35 2ТСН фаза А ноль пять, фаза В ноль целых семь десятых, фаза С один"
        )

        val values = results.associate { it.fieldName to it.value }
        assertEquals("0.5", values["v352tsnA"])
        assertEquals("0.7", values["v352tsnB"])
        assertEquals("1.0", values["v352tsnC"])
    }

    @Test
    fun groupsCanArriveInAnyOrder() {
        val results = ORU35MassVoiceParser.parse(
            "В-35 3ТСН А 0.9, В 0.8, С 0.7. ТТ-35 2ТСН А 0.1, В 0.2, С 0.3"
        )

        val values = results.associate { it.fieldName to it.value }
        assertEquals("0.9", values["v353tsnA"])
        assertEquals("0.8", values["v353tsnB"])
        assertEquals("0.7", values["v353tsnC"])
        assertEquals("0.1", values["tt352tsnA"])
        assertEquals("0.2", values["tt352tsnB"])
        assertEquals("0.3", values["tt352tsnC"])
    }

    @Test
    fun returnsNothingWithoutEquipmentAnchor() {
        assertTrue(ORU35MassVoiceParser.parse("просто какие-то слова 0.5").isEmpty())
    }

    @Test
    fun parsesPhasesWrittenTogether() {
        val results = ORU35MassVoiceParser.parse("ТТ352ТСН А0.5 В0.6 С0.7")

        val values = results.associate { it.fieldName to it.value }
        assertEquals("0.5", values["tt352tsnA"])
        assertEquals("0.6", values["tt352tsnB"])
        assertEquals("0.7", values["tt352tsnC"])
    }

    @Test
    fun bareValuesAfterEquipmentGoToAthenBthenC() {
        val results = ORU35MassVoiceParser.parse("ТТ-35 2АТГ 0.6, 0.5, 0.5")

        val values = results.associate { it.fieldName to it.value }
        assertEquals("0.6", values["tt352tsnA"])
        assertEquals("0.5", values["tt352tsnB"])
        assertEquals("0.5", values["tt352tsnC"])
    }

    @Test
    fun understandsSpokenEquipmentSynonyms() {
        val tt = ORU35MassVoiceParser.parse("масло тэтэшка 35 2АТГ фаза а 0,6 фаза бэ 0,5")
            .associate { it.fieldName to it.value }
        assertEquals("0.6", tt["tt352tsnA"])
        assertEquals("0.5", tt["tt352tsnB"])

        val breaker = ORU35MassVoiceParser.parse("выключатель 2ТСН 0.6 0.5 0.5")
            .associate { it.fieldName to it.value }
        assertEquals("0.6", breaker["v352tsnA"])
        assertEquals("0.5", breaker["v352tsnB"])
        assertEquals("0.5", breaker["v352tsnC"])
    }

    @Test
    fun understandsSpokenTsnNames() {
        val fourth = ORU35MassVoiceParser.parse("4й транс минус пятнадцать")
            .associate { it.fieldName to it.value }
        assertEquals("-15.0", fourth["tsn4"])

        val ownNeeds = ORU35MassVoiceParser.parse("трансформатор собственных нужд 4 минус 5")
            .associate { it.fieldName to it.value }
        assertEquals("-5.0", ownNeeds["tsn4"])

        val transformer = ORU35MassVoiceParser.parse("трансформатор тока 2АТГ 0.6 0.5 0.5")
            .associate { it.fieldName to it.value }
        assertEquals("0.6", transformer["tt352tsnA"])
    }

    @Test
    fun fillerAndRepeatedEquipmentDoNotBreakParsing() {
        val results = ORU35MassVoiceParser.parse("ээээ, 2 ТСН, дальше — 2 ТСН, минус пятнадцать")
        val values = results.associate { it.fieldName to it.value }
        assertEquals("-15.0", values["tsn2"])
    }

    @Test
    fun parsesSpaceSeparatedLeadingZeroReadingsWithoutPhases() {
        val results = ORU35MassVoiceParser.parse("тт-35 3 TCH 05 08 04")

        val values = results.associate { it.fieldName to it.value }
        assertEquals(3, results.size)
        assertEquals("0.5", values["tt353tsnA"])
        assertEquals("0.8", values["tt353tsnB"])
        assertEquals("0.4", values["tt353tsnC"])
    }

    @Test
    fun latinVInTranscriptIsStillBreakerV35() {
        val results = ORU35MassVoiceParser.parse("v35 3 TCH 07 07 08")

        val values = results.associate { it.fieldName to it.value }
        assertEquals(3, results.size)
        assertEquals("0.7", values["v353tsnA"])
        assertEquals("0.7", values["v353tsnB"])
        assertEquals("0.8", values["v353tsnC"])
    }

    @Test
    fun parsesGarbledPhaseWordsFromRealTranscripts() {
        val results = ORU35MassVoiceParser.parse("в 35 2 TCH фаза A1 фзб-1 fc1")

        val values = results.associate { it.fieldName to it.value }
        assertEquals(3, results.size)
        assertEquals("1.0", values["v352tsnA"])
        assertEquals("1.0", values["v352tsnB"])
        assertEquals("1.0", values["v352tsnC"])
    }

    @Test
    fun parsesGluedDigitsWithoutPhases() {
        val four = ORU35MassVoiceParser.parse("тт-35 два TCH 0304")
            .associate { it.fieldName to it.value }
        assertEquals("0.3", four["tt352tsnA"])
        assertEquals("0.4", four["tt352tsnB"])

        val six = ORU35MassVoiceParser.parse("тт-35 два TCH 030304")
            .associate { it.fieldName to it.value }
        assertEquals("0.3", six["tt352tsnA"])
        assertEquals("0.3", six["tt352tsnB"])
        assertEquals("0.4", six["tt352tsnC"])
    }

    @Test
    fun recoversReadingsFromSpeechRecognizerAlternatives() {
        for (transcript in listOf(
            "тт-35 два TCH 0303-04",
            "тт-35 два TCH 03.03-04"
        )) {
            val values = ORU35MassVoiceParser.parse(transcript)
                .associate { it.fieldName to it.value }
            assertEquals(transcript, "0.3", values["tt352tsnA"])
            assertEquals(transcript, "0.3", values["tt352tsnB"])
            assertEquals(transcript, "0.4", values["tt352tsnC"])
        }

        val spaced = ORU35MassVoiceParser.parse("тт-35 3 TCH 05.08 04")
            .associate { it.fieldName to it.value }
        assertEquals("0.5", spaced["tt353tsnA"])
        assertEquals("0.8", spaced["tt353tsnB"])
        assertEquals("0.4", spaced["tt353tsnC"])
    }

    @Test
    fun candidateAlternativesForGluedTranscriptsAllBecomeReadings() {
        val candidates = listOf(
            "тт-35 два TCH 0304",
            "тт-35 два TCH 0303-04",
            "тт-35 два TCH 03.03-04"
        )
        val counts = candidates.map { ORU35MassVoiceParser.parse(it).size }
        assertEquals(listOf(2, 3, 3), counts)

        val best = candidates
            .map { ORU35MassVoiceParser.parse(it) }
            .maxByOrNull { it.size }
            .orEmpty()
            .associate { it.fieldName to it.value }
        assertEquals("0.3", best["tt352tsnA"])
        assertEquals("0.3", best["tt352tsnB"])
        assertEquals("0.4", best["tt352tsnC"])
    }

    @Test
    fun parsesGarbledPhaseWordsWithFillerWord() {
        val results = ORU35MassVoiceParser.parse(
            "трансформатор тока 35 2 ТСН 0,5 а05 фзб и 0,7 фаза с"
        )

        val values = results.associate { it.fieldName to it.value }
        assertEquals("0.5", values["tt352tsnA"])
        assertEquals("0.7", values["tt352tsnB"])
    }

    @Test
    fun singleDigitsAndTenStayWithinPhaseScale() {
        val results = ORU35MassVoiceParser.parse("ТТ-35 3ТСН 0 5 10")

        val values = results.associate { it.fieldName to it.value }
        assertEquals("0.0", values["tt353tsnA"])
        assertEquals("0.5", values["tt353tsnB"])
        assertEquals("1.0", values["tt353tsnC"])
    }

    @Test
    fun parsesAdditionalRealPhoneTranscripts() {
        data class Case(val text: String, val prefix: String, val values: List<String>)

        val cases = listOf(
            Case("вы 35 втсн-06.08.09", "v353tsn", listOf("0.6", "0.8", "0.9")),
            Case("вы 35 втсн 06 08 09", "v353tsn", listOf("0.6", "0.8", "0.9")),
            Case("в 35% 05-07-08", "v353tsn", listOf("0.5", "0.7", "0.8")),
            Case("в 35% 0,5-07-08", "v353tsn", listOf("0.5", "0.7", "0.8")),
            Case("тт-35 27 07 04 03", "tt352tsn", listOf("0.7", "0.4", "0.3")),
            Case("тт-35 27 07 0403", "tt352tsn", listOf("0.7", "0.4", "0.3")),
            Case("тт-35 27 07.04-03", "tt352tsn", listOf("0.7", "0.4", "0.3")),
            Case("вы 35 3 тсн-05-06-77", "v353tsn", listOf("0.5", "0.6", "0.7")),
            Case("в 35% 111", "v353tsn", listOf("1.0", "1.0", "1.0")),
            Case("в 3520 тн-09.09.08", "v352tsn", listOf("0.9", "0.9", "0.8")),
            Case("в 3520 тн-09.0908", "v352tsn", listOf("0.9", "0.9", "0.8")),
            Case("в 35-37 1 0 9 1", "v353tsn", listOf("1.0", "0.9", "1.0")),
            Case("в 35-37 1 091", "v353tsn", listOf("1.0", "0.9", "1.0")),
            Case("в 35-37 1.091", "v353tsn", listOf("1.0", "0.9", "1.0")),
            Case("в 35205-05-6", "v352tsn", listOf("0.5", "0.5", "0.6")),
            Case("в 35205-05-06", "v352tsn", listOf("0.5", "0.5", "0.6")),
            Case("в 35 2 тсн-03-04-05", "v352tsn", listOf("0.3", "0.4", "0.5"))
        )

        for (case in cases) {
            val values = ORU35MassVoiceParser.parse(case.text)
                .associate { it.fieldName to it.value }
            for (index in 0 until 3) {
                assertEquals(
                    "${case.text} ${case.prefix}${"ABC"[index]}",
                    case.values[index],
                    values["${case.prefix}${"ABC"[index]}"]
                )
            }
        }
    }

    @Test
    fun parsesTsnTranscriptsFromPhone() {
        val cases = listOf(
            "37 30" to ("tsn3" to "30.0"),
            "400 TCH - 15" to ("tsn4" to "-15.0"),
            "400 TCH минус 15" to ("tsn4" to "-15.0"),
            "два TCH 35" to ("tsn2" to "35.0"),
            "масло 3sen 28" to ("tsn3" to "28.0"),
            "уровень масла 37 25" to ("tsn3" to "25.0"),
            "четвёртый TCH 83" to ("tsn4" to "8.3")
        )

        for ((text, expected) in cases) {
            val values = ORU35MassVoiceParser.parse(text)
                .associate { it.fieldName to it.value }
            assertEquals(text, expected.second, values[expected.first])
        }

        // Значения в этой попытке действительно не было — подставлять число нельзя.
        assertTrue(
            ORU35MassVoiceParser.parse(
                "второй трансформатор собственных нужд"
            ).isEmpty()
        )
    }
}
