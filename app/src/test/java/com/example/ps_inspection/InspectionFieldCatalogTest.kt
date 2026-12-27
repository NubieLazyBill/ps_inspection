package com.example.ps_inspection

import com.example.ps_inspection.data.models.InspectionATGData
import com.example.ps_inspection.data.models.InspectionBuildingsData
import com.example.ps_inspection.data.models.InspectionORU220Data
import com.example.ps_inspection.data.models.InspectionORU35Data
import com.example.ps_inspection.data.models.InspectionORU500Data
import com.example.ps_inspection.data.repositories.InspectionArchiveData
import com.example.ps_inspection.data.utils.InspectionFieldCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InspectionFieldCatalogTest {

    @Test
    fun viewerContainsEveryValueFieldOfAllSections() {
        val archive = InspectionArchiveData(
            timestamp = 1L,
            displayDate = "01.01.2026 12:00",
            oru35 = InspectionORU35Data(tsn2 = "-15"),
            oru220 = InspectionORU220Data(purgingMirnayaA = "0.5"),
            atg = InspectionATGData(atg2_c_oil_tank = "10"),
            oru500 = InspectionORU500Data(gasPressureVsht31A = "0.8"),
            buildings = InspectionBuildingsData(
                compressor1Valve = "+",
                waterTankFillPercent = "42",
                pipelineOru500 = "+"
            )
        )

        val sections = InspectionFieldCatalog.sections(archive)

        assertEquals(listOf(15, 74, 120, 93, 33, 7), sections.map { it.fields.size })
        assertEquals("-15", sections[0].fields.first { it.label == "ОРУ-35 2ТСН" }.value)
        assertEquals("0.5", sections[1].fields.first { it.label == "Мирная прод А" }.value)
        assertEquals("0.8", sections[2].fields.first { it.label == "ВШТ-31 газ А" }.value)
        assertEquals("10", sections[3].fields.first { it.label == "2 АТГ С бак" }.value)
        assertEquals("+", sections[4].fields.first { it.label == "Компр1 арматура" }.value)
        assertEquals(
            "42",
            sections[4].fields.first { it.label.contains("процент заполнения") }.value
        )
        assertEquals(
            "+",
            sections[5].fields.first { it.label == "Трубопроводы ОРУ-500" }.value
        )
        assertTrue(sections.flatMap { it.fields }.all { it.label.isNotBlank() })
    }
}
