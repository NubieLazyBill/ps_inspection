package com.example.ps_inspection

import com.example.ps_inspection.data.models.Comment
import com.example.ps_inspection.data.utils.CommentSheetCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentSheetCodecTest {

    @Test
    fun newLayoutRoundTripKeepsDateIdAndVersion() {
        val timestamp = 1_787_488_044_583L
        val source = Comment(
            text = "Замечаний нет",
            timestamp = timestamp,
            author = "ДИП Иванов И.И.",
            id = "comment-1",
            updatedAt = timestamp + 50,
            syncedAt = timestamp + 50
        )
        val record = CommentSheetCodec.toSheetRecord("ОРУ-35", "ТТ-35 2ТСН", source)

        val parsed = CommentSheetCodec.parseSheetValues(CommentSheetCodec.toSheetMatrix(listOf(record)))

        assertEquals(listOf(record), parsed)
        assertEquals(9, CommentSheetCodec.HEADERS.size)
    }

    @Test
    fun legacyLayoutSplitsDateAndTimeAndGeneratesStableId() {
        val expectedTimestamp = 1_781_935_322_909L
        val rows = listOf(
            listOf("Секция", "Оборудование", "Комментарий", "Дата создания", "Автор", "Timestamp"),
            listOf("ОРУ-500", "В-500 Р-500 2С", "Текст", "20.06.2026 10:28:42", "Давыдова И.В.", expectedTimestamp.toString())
        )

        val parsed = CommentSheetCodec.parseSheetValues(rows)

        assertEquals(1, parsed.size)
        with(parsed.single()) {
            assertEquals("20.06.2026", date)
            assertEquals("20.06.2026", CommentSheetCodec.formatDate(expectedTimestamp))
            assertEquals("10:28:42", time)
            assertEquals(expectedTimestamp, timestamp)
            assertEquals(expectedTimestamp, updatedAt)
            assertEquals("Давыдова И.В.", author)
            assertEquals(
                CommentSheetCodec.legacyCommentId("ОРУ-500", "В-500 Р-500 2С", expectedTimestamp, "Текст", "Давыдова И.В."),
                id
            )
        }
    }

    @Test
    fun legacyLayoutFallsBackToDateWhenTimestampColumnMissing() {
        val secondsTimestamp = 1_780_000_000_000L
        val rows = listOf(
            listOf("Секция", "Оборудование", "Комментарий", "Дата создания", "Автор"),
            listOf(
                "АТГ", "2 АТГ ф.С", "Текст",
                "${CommentSheetCodec.formatDate(secondsTimestamp)} ${CommentSheetCodec.formatTime(secondsTimestamp)}",
                "ДИП Иванов И.И."
            )
        )

        val parsed = CommentSheetCodec.parseSheetValues(rows)

        assertEquals(1, parsed.size)
        assertEquals(secondsTimestamp, parsed.single().timestamp)
        assertEquals("2 АТГ ф.С", parsed.single().equipment)
        assertTrue(parsed.single().id.startsWith("legacy-"))
    }

    @Test
    fun normalizationAssignsIdsAndIsIdempotent() {
        val timestamp = 1_790_000_000_000L
        val local = mapOf(
            "ORU220_Мирная" to listOf(Comment("Проверить уровень масла", timestamp, "ДИП Иванов И.И.")),
            "BUILDINGS_Баллоная №2" to listOf(Comment("Замечание", timestamp + 1, "ДЭМ Петров П.П."))
        )

        val once = CommentSheetCodec.normalizeLocalStorage(local)
        val twice = CommentSheetCodec.normalizeLocalStorage(once)

        assertEquals(once, twice)
        assertTrue(once.values.flatten().all { it.id?.startsWith("legacy-") == true })
        assertTrue(once.values.flatten().all { it.updatedAt == it.timestamp })
    }

    @Test
    fun reconcileKeepsNewLocalAndAddsServerComments() {
        val localNew = Comment(
            "Новый локальный", 1000L, "ДИП Иванов И.И.",
            id = "new-local", updatedAt = 1000L, syncedAt = null
        )
        val serverSource = Comment(
            "С другого устройства", 2000L, "ДЭМ Петров П.П.",
            id = "server-1", updatedAt = 2000L, syncedAt = 2000L
        )
        val server = listOf(CommentSheetCodec.toSheetRecord("ОРУ-35", "ТСН", serverSource))

        val merged = CommentSheetCodec.reconcileLocalWithServer(
            mapOf("ORU35_ТСН" to listOf(localNew)),
            server
        )
        val byId = merged.getValue("ORU35_ТСН").associateBy { it.id }

        assertEquals(setOf("new-local", "server-1"), byId.keys)
        assertNull(byId.getValue("new-local").syncedAt)
        assertEquals(2000L, byId.getValue("server-1").syncedAt)
    }

    @Test
    fun newerServerEditWinsOverSyncedLocalCopy() {
        val local = Comment(
            "Старый текст", 100L, "Автор",
            id = "same-id", updatedAt = 100L, syncedAt = 100L
        )
        val serverSource = Comment(
            "Отредактировано на другом устройстве", 100L, "Автор",
            id = "same-id", updatedAt = 200L, syncedAt = 200L
        )
        val server = listOf(CommentSheetCodec.toSheetRecord("ОРУ-35", "ТСН", serverSource))

        val merged = CommentSheetCodec.reconcileLocalWithServer(
            mapOf("ORU35_ТСН" to listOf(local)),
            server
        ).getValue("ORU35_ТСН").single()

        assertEquals("Отредактировано на другом устройстве", merged.text)
        assertEquals(200L, merged.updatedAt)
        assertEquals(200L, merged.syncedAt)
    }

    @Test
    fun newerLocalUnsyncedEditWinsAndWaitsForUpload() {
        val local = Comment(
            "Локальная правка", 100L, "Автор",
            id = "same-id", updatedAt = 300L, syncedAt = 100L
        )
        val serverSource = Comment(
            "Старый текст", 100L, "Автор",
            id = "same-id", updatedAt = 100L, syncedAt = 100L
        )
        val server = listOf(CommentSheetCodec.toSheetRecord("ОРУ-35", "ТСН", serverSource))

        val merged = CommentSheetCodec.reconcileLocalWithServer(
            mapOf("ORU35_ТСН" to listOf(local)),
            server
        ).getValue("ORU35_ТСН").single()

        assertEquals("Локальная правка", merged.text)
        assertEquals(300L, merged.updatedAt)
        assertEquals(100L, merged.syncedAt)
    }

    @Test
    fun pendingDeleteSuppressesServerCommentUntilSync() {
        val serverSource = Comment(
            "Удалён локально", 100L, "Автор",
            id = "to-delete", updatedAt = 100L, syncedAt = 100L
        )
        val server = listOf(CommentSheetCodec.toSheetRecord("ОРУ-35", "ТСН", serverSource))

        val merged = CommentSheetCodec.reconcileLocalWithServer(
            emptyMap(),
            server,
            pendingDeleteIds = setOf("to-delete")
        )

        assertTrue(merged.isEmpty())
    }

    @Test
    fun missingServerCommentDropsSyncedCopyButKeepsUnsyncedNewOne() {
        val synced = Comment(
            "Удалён на сервере", 100L, "Автор",
            id = "synced", updatedAt = 100L, syncedAt = 100L
        )
        val newLocal = Comment(
            "Ещё не отправлен", 200L, "Автор",
            id = "new", updatedAt = 200L, syncedAt = null
        )

        val merged = CommentSheetCodec.reconcileLocalWithServer(
            mapOf("ORU35_ТСН" to listOf(synced, newLocal)),
            emptyList()
        ).getValue("ORU35_ТСН")

        assertEquals(1, merged.size)
        assertEquals("new", merged.single().id)
    }

    @Test
    fun legacyIdNormalizesSurroundingWhitespace() {
        val a = CommentSheetCodec.legacyCommentId("ОРУ-35", "ТСН", 123L, "Текст", "Автор")
        val b = CommentSheetCodec.legacyCommentId(" ОРУ-35 ", "ТСН ", 123L, " Текст\u00A0", " Автор ")

        assertEquals(a, b)
        // Значение совпадает с миграцией Google-листа (Node.js crypto SHA-256).
        assertEquals("legacy-61a0ba8e74083444992f846e", a)
    }

    @Test
    fun unknownSheetFormatIsIgnoredInsteadOfThrowing() {
        val parsed = CommentSheetCodec.parseSheetValues(
            listOf(listOf("Что-то", "другое"), listOf("1", "2"))
        )

        assertTrue(parsed.isEmpty())
    }
}
