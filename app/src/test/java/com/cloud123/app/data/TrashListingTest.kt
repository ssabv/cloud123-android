package com.cloud123.app.data

import com.cloud123.app.core.ApiException
import com.cloud123.app.data.remote.ApiEnvelope
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TrashListingTest {
    private fun response(data: String) = ApiEnvelope(0, "", Json.parseToJsonElement(data).jsonObject)
    private val folder = """{"FileId":1,"FileName":"目录","Type":1,"ParentFileId":0}"""
    private val file = """{"fileId":"2","fileName":"文档.pdf","type":0,"size":"4096","trashedAt":"2026-01-02 15:04:05 +0800 CST"}"""

    @Test fun filesFollowingAFolderPageUseTheServerCursorAndAllTypes() {
        val first = TrashQuery()
        val request = first.parameters()
        assertEquals("recycleListFile", request["event"])
        assertEquals("true", request["trashed"])
        assertEquals("0", request["fileTypes[]"])
        assertEquals("1", request["operateType"])
        assertEquals("trashed_at", request["orderBy"])
        assertEquals("desc", request["orderDirection"])
        assertEquals("1", request["Page"])
        assertEquals("0", request["next"])
        val page = first.parse(response("""{"InfoList":[$folder],"Next":"0:314159","Total":2}"""))
        val next = requireNotNull(page.next)
        assertEquals("2", next.parameters()["Page"])
        assertEquals("0:314159", next.parameters()["next"])
        val last = next.parse(response("""{"InfoList":[$folder,$file],"Next":"-1"}"""))
        assertNull(last.next)
        val rows = last.appendTo(page.files)
        assertEquals(listOf("1", "2"), rows.map { it.id })
        assertTrue(rows.first().isFolder)
        assertFalse(rows.last().isFolder)
        assertTrue(rows.last().trashed)
        assertEquals(4096L, rows.last().size)
        assertEquals("", rows.last().parentId)
        assertEquals(Instant.parse("2026-01-02T07:04:05Z").toEpochMilli(), rows.last().trashedAt)
        assertThrows(IllegalArgumentException::class.java) { last.appendTo(rows) }
    }

    @Test fun sortAndDirectionSurvivePagination() {
        for (sort in TrashSort.entries) {
            for (ascending in listOf(true, false)) {
                val first = TrashQuery(sort, ascending)
                val page = first.parse(response("""{"InfoList":[$file],"Next":161803}"""))
                val next = requireNotNull(page.next).parameters()
                assertEquals(if (sort == TrashSort.SIZE) "size" else "trashed_at", next["orderBy"])
                assertEquals(if (ascending) "asc" else "desc", next["orderDirection"])
                assertEquals("161803", next["next"])
            }
        }
    }

    @Test fun blankCursorKeepsFoldersAndLoadsFilesByPageUntilTotalIsReached() {
        val query = TrashQuery(TrashSort.SIZE, ascending = true)
        val first = query.parse(response("""{"Total":3,"InfoList":[$folder],"Next":""}"""))
        val next = requireNotNull(first.next)
        assertEquals(query.parameters() + ("Page" to "2"), next.parameters())
        val second = next.parse(response("""{"total":"3","infoList":[$file],"next":"  "}"""))
        val third = requireNotNull(second.next)
        assertEquals(query.parameters() + ("Page" to "3"), third.parameters())
        val last = third.parse(response("""{"Total":3,"InfoList":[{"FileId":3,"FileName":"图.jpg","Type":0}],"Next":""}"""))
        assertEquals(listOf("1", "2", "3"), last.appendTo(second.appendTo(first.files)).map { it.id })
        assertNull(last.next)
    }

    @Test fun unusableCursorDoesNotDiscardRowsOrGetSentBackToTheServer() {
        val query = TrashQuery()
        val tooLong = "x".repeat(4097)
        for (value in listOf("null", "false", "true", "{}", "[]", "\"$tooLong\"")) {
            val page = query.parse(response("""{"InfoList":[$file],"Next":$value,"Total":2}"""))
            assertEquals("2", page.files.single().id)
            assertEquals(query.parameters() + ("Page" to "2"), page.next?.parameters())
        }
        val alternate = query.parse(response("""{"InfoList":[$file],"Next":"","next":"0:314159"}"""))
        assertEquals("0:314159", alternate.next?.marker)
    }

    @Test fun emptyCursorWithoutReliableTotalOnlyAdvancesFromAFullPage() {
        val query = TrashQuery()
        val rows = (1..100).joinToString(",") { """{"FileId":$it,"FileName":"$it.pdf","Type":0}""" }
        val page = query.parse(response("""{"InfoList":[$rows],"Next":""}"""))
        assertEquals(TrashQuery(page = 2), page.next)
        assertEquals(page.next, query.parse(response("""{"InfoList":[$rows],"Next":"","Total":0}""")).next)
        assertNull(query.parse(response("""{"InfoList":[$rows],"Next":"","Total":100}""")).next)
        assertNull(query.parse(response("""{"InfoList":[$rows],"Next":-1}""")).next)
        assertNull(query.parse(response("""{"InfoList":[$file],"Next":""}""")).next)
        assertEquals(TrashPage(emptyList(), null), query.parse(response("""{"Total":0,"InfoList":null,"Next":""}""")))
    }

    @Test fun pageNumberFallbackRevisitsAPartialPageAfterARestore() {
        val batch = TrashQuery().parse(response("""{"Total":2,"InfoList":[$folder],"Next":0}"""))
        val next = requireNotNull(batch.next)
        assertEquals(2, next.page)
        assertEquals(1, next.afterRemoval(99).page)
        assertEquals(2, next.afterRemoval(100).page)
        val cursor = TrashQuery(page = 2, marker = "opaque")
        val afterRestore = cursor.afterRemoval(99)
        assertEquals(cursor.parameters(), afterRestore.parameters())
        val page = afterRestore.parse(response("""{"Total":101,"InfoList":[$file],"Next":""}"""))
        assertEquals(3, page.next?.page)
    }

    @Test fun validEmptyPagesAreDistinctFromErrorsAndMalformedData() {
        val query = TrashQuery()
        for (body in listOf("""{"InfoList":[],"Next":0}""", """{"InfoList":[]}""", """{"Total":0,"InfoList":null}""")) {
            assertEquals(TrashPage(emptyList(), null), query.parse(response(body)))
        }
        assertTrue(query.parse(ApiEnvelope(5007, "", null)).files.isEmpty())
        assertThrows(ApiException::class.java) { query.parse(ApiEnvelope(403, "权限不足", null)) }
        assertThrows(IllegalStateException::class.java) { query.parse(response("{}")) }
        assertThrows(IllegalArgumentException::class.java) { query.parse(response("""{"InfoList":[],"Next":"cursor"}""")) }
        assertThrows(IllegalArgumentException::class.java) {
            query.parse(response("""{"InfoList":[{"FileId":0,"FileName":"bad","Type":0}]}"""))
        }
    }

    @Test fun deletionTimeKeepsOffsetAndFractionAndDoesNotUseFileModificationTime() {
        val instant = Instant.parse("2026-01-02T07:04:05.123Z").toEpochMilli()
        val stamps = listOf(
            """{"TrashedAt":"2026-01-02 15:04:05.123000000 +0800 CST"}""",
            """{"TrashedAt":"2026-01-02T07:04:05.123Z"}""",
            """{"TrashedAt":"","TrashAt":"2026-01-02T02:04:05.123-0500"}""",
            """{"trashed_at":$instant}""",
            """{"TrashedAt":null,"DeleteTime":"$instant"}""",
        )
        for (stamp in stamps) {
            val row = Json.parseToJsonElement(stamp).jsonObject
            assertEquals(stamp, instant, FileResponse.trashState(row, inTrash = true).trashedAt)
        }
        val missing = Json.parseToJsonElement("""{"TrashedAt":"0001-01-01T00:00:00Z","UpdateAt":$instant}""").jsonObject
        assertEquals(0L, FileResponse.trashState(missing, inTrash = true).trashedAt)
    }
}
