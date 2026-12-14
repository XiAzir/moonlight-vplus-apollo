package com.limelight

import org.junit.Assert.assertEquals
import org.junit.Test

class CapturedMousePositionTest {
    @Test
    fun startsAtCenterAndRetainsFractionalMotionAcrossResizes() {
        val cursor = CapturedMousePosition()
        assertEquals(50, cursor.pixelX(101))
        repeat(4) { cursor.move(0.25f, -0.25f, 101, 101) }
        assertEquals(51, cursor.pixelX(101))
        assertEquals(49, cursor.pixelY(101))
        assertEquals(102, cursor.pixelX(201))
        assertEquals(98, cursor.pixelY(201))
    }

    @Test
    fun clampsAtEdgesWithoutBuildingUpOvershoot() {
        val cursor = CapturedMousePosition()
        cursor.move(5000f, -5000f, 3096, 2064)
        assertEquals(3095, cursor.pixelX(3096))
        assertEquals(0, cursor.pixelY(2064))
        cursor.move(-1f, 1f, 3096, 2064)
        assertEquals(3094, cursor.pixelX(3096))
        assertEquals(1, cursor.pixelY(2064))
        cursor.move(-5000f, 5000f, 3096, 2064)
        assertEquals(0, cursor.pixelX(3096))
        assertEquals(2063, cursor.pixelY(2064))
    }
}
