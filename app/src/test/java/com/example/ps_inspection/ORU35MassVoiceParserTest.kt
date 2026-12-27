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
}
