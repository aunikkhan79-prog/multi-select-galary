package com.example

import com.example.data.media.BatchPickerHelper
import com.example.data.model.BatchSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchPickerHelperTest {

    private val sampleIds = (1L..1000L).toList()

    @Test
    fun selectFirstN_selectsExpectedRange() {
        val result = BatchPickerHelper.selectFirstN(sampleIds, 300)
        assertEquals(300, result.size)
        assertTrue(1L in result)
        assertTrue(300L in result)
        assertTrue(301L !in result)
    }

    @Test
    fun selectLastN_selectsExpectedRange() {
        val result = BatchPickerHelper.selectLastN(sampleIds, 50)
        assertEquals(50, result.size)
        assertTrue(951L in result)
        assertTrue(1000L in result)
        assertTrue(950L !in result)
    }

    @Test
    fun selectRange_handlesOrderedAndReversedBounds() {
        val normal = BatchPickerHelper.selectRange(sampleIds, 301, 600)
        val reversed = BatchPickerHelper.selectRange(sampleIds, 600, 301)
        assertEquals(300, normal.size)
        assertEquals(normal, reversed)
        assertTrue(301L in normal)
        assertTrue(600L in normal)
    }

    @Test
    fun invertSelection_flipsSelectionSet() {
        val subset = (1L..400L).toSet()
        val inverted = BatchPickerHelper.invertSelection(sampleIds, subset)
        assertEquals(600, inverted.size)
        assertTrue(1L !in inverted)
        assertTrue(401L in inverted)
    }

    @Test
    fun batchSession_chunks500ItemsInto100Chunks() {
        val ids = (1L..500L).toList()
        val session = BatchSession(
            folderKey = "camera",
            folderName = "Camera",
            itemIds = ids,
            chunkSize = 100,
            currentChunkIndex = 0,
            completedChunkIndices = setOf(0, 1),
        )
        assertEquals(5, session.totalChunks)
        assertEquals(2, session.nextPendingChunkIndex())
        assertEquals((201L..300L).toList(), session.chunkItemIds(2))
        val finished = session.copy(completedChunkIndices = setOf(0, 1, 2, 3, 4))
        assertTrue(finished.isAllDone)
        assertNull(finished.nextPendingChunkIndex())
    }

    @Test
    fun resolveRenamedDisplayName_preservesExtension() {
        assertEquals("vacation_01.jpg", BatchPickerHelper.resolveRenamedDisplayName("IMG_1234.jpg", "vacation_01"))
        assertEquals("clip.mp4", BatchPickerHelper.resolveRenamedDisplayName("VID_1.mp4", "clip.mp4"))
    }
}
