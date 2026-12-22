package com.example

import com.example.chess.ai.ArrowType
import com.example.chess.ai.BoardArrow
import com.example.chess.analyzer.BoardBounds
import com.example.chess.analyzer.OverlayCoordinateMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayCoordinateMapperUnitTest {

    @Test
    fun mapsBoundsFromDownscaledFrameToFullScreenWithOffset() {
        // Capture frame 540x1200 scaled 2x to real screen 1080x2400
        val bounds = BoardBounds(left = 0, top = 200, right = 539, bottom = 739)
        val rect = OverlayCoordinateMapper.mapBoardBoundsToScreen(
            bounds = bounds,
            frameWidth = 540,
            frameHeight = 1200,
            screenWidth = 1080,
            screenHeight = 2400,
            offsetX = 0f,
            offsetY = -40f
        )
        assertNotNull(rect)
        assertEquals(0f, rect!!.left, 0.5f)
        assertEquals(360f, rect.top, 0.5f)
        assertEquals(1080f, rect.right, 0.5f)
        assertEquals(1440f, rect.bottom, 0.5f)
    }

    @Test
    fun mapsSquareCentersCorrectlyForWhiteAndBlackBottom() {
        val bounds = BoardBounds(left = 0, top = 0, right = 799, bottom = 799)
        val rect = OverlayCoordinateMapper.mapBoardBoundsToScreen(bounds, 800, 800, 800, 800)!!

        val e2 = (1 shl 3) or 4 // rank 2, file e
        val e4 = (3 shl 3) or 4 // rank 4, file e

        // White on bottom: e-file is col 4 (center = 450), rank 2 is row 6 (center = 650), rank 4 is row 4 (center = 450)
        val (e2wx, e2wy) = OverlayCoordinateMapper.squareCenterOnScreen(rect, e2, whiteOnBottom = true)
        val (e4wx, e4wy) = OverlayCoordinateMapper.squareCenterOnScreen(rect, e4, whiteOnBottom = true)
        assertEquals(450f, e2wx, 0.5f)
        assertEquals(650f, e2wy, 0.5f)
        assertEquals(450f, e4wx, 0.5f)
        assertEquals(450f, e4wy, 0.5f)

        // Black on bottom: e-file flips to col 3 (center = 350), rank 2 flips to row 1 (center = 150)
        val (e2bx, e2by) = OverlayCoordinateMapper.squareCenterOnScreen(rect, e2, whiteOnBottom = false)
        assertEquals(350f, e2bx, 0.5f)
        assertEquals(150f, e2by, 0.5f)
    }

    @Test
    fun mapArrowsReturnsPrimaryAndAlternativeAndRejectsInvalidBounds() {
        val bounds = BoardBounds(left = 0, top = 100, right = 399, bottom = 499)
        val e2 = (1 shl 3) or 4
        val e4 = (3 shl 3) or 4
        val d2 = (1 shl 3) or 3
        val d4 = (3 shl 3) or 3
        val arrows = listOf(
            BoardArrow(e2, e4, ArrowType.BEST, "e4"),
            BoardArrow(d2, d4, ArrowType.ALTERNATIVE, "d4"),
            BoardArrow(0, 0, ArrowType.TACTICAL, "invalid")
        )

        val mapped = OverlayCoordinateMapper.mapArrowsToScreen(
            arrows = arrows,
            bounds = bounds,
            frameWidth = 400,
            frameHeight = 800,
            screenWidth = 800,
            screenHeight = 1600,
            whiteOnBottom = true,
            maxArrows = 2
        )
        assertEquals(2, mapped.size)
        assertTrue(mapped[0].isPrimary)
        assertEquals("e4", mapped[0].label)
        assertEquals("d4", mapped[1].label)

        // Null bounds or zero frame size safely return null / empty list
        assertNull(OverlayCoordinateMapper.mapBoardBoundsToScreen(null, 400, 800, 800, 1600))
        assertTrue(
            OverlayCoordinateMapper.mapArrowsToScreen(
                arrows, bounds, 0, 800, 800, 1600, true
            ).isEmpty()
        )
    }
}
