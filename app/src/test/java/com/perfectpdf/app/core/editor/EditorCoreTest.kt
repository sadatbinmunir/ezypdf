package com.perfectpdf.app.core.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorCoreTest {

    @Test
    fun `maps normalized top-left coords to PDF bottom-left coords`() {
        assertEquals(100f, PdfCoordMapper.toPdfX(0.2f, 500f), 0.01f)
        assertEquals(600f, PdfCoordMapper.toPdfY(0.25f, 800f), 0.01f)

        val rect = PdfCoordMapper.toPdfRect(
            left = 0.1f, top = 0.2f, width = 0.4f, height = 0.1f,
            pageWidthPt = 500f, pageHeightPt = 1000f
        )
        assertEquals(50f, rect[0], 0.01f)   // x
        assertEquals(700f, rect[1], 0.01f)  // y (bottom of rect: 1 - (0.2 + 0.1) = 0.7)
        assertEquals(200f, rect[2], 0.01f)  // w
        assertEquals(100f, rect[3], 0.01f)  // h
    }

    @Test
    fun `history stack supports undo redo and clears redo on new edit`() {
        val stack = EditorHistoryStack<Int>(maxDepth = 3)
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)

        stack.pushUndoSnapshot(1)
        stack.pushUndoSnapshot(2)
        assertTrue(stack.canUndo)

        assertEquals(2, stack.undo(current = 3))
        assertTrue(stack.canRedo)
        assertEquals(3, stack.redo(current = 2))

        // New edit clears redo branch
        stack.undo(current = 3)
        stack.pushUndoSnapshot(10)
        assertFalse(stack.canRedo)
        assertEquals(10, stack.undo(current = 11))
        assertEquals(1, stack.undo(current = 10))
        assertNull(stack.undo(current = 1))
    }

    @Test
    fun `signature background removal turns white paper transparent and preserves dark ink`() {
        assertEquals(0, SignatureProcessor.computeInkAlpha(255, 255, 255))
        assertEquals(0, SignatureProcessor.computeInkAlpha(220, 220, 215))
        assertEquals(255, SignatureProcessor.computeInkAlpha(15, 20, 30))
        val midAlpha = SignatureProcessor.computeInkAlpha(160, 160, 160)
        assertTrue(midAlpha in 1..254)
    }
}
