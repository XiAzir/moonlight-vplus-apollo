package com.limelight.nvstream.http

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComputerDetailsApolloTest {

    @Test
    fun updateCopiesAllApolloTransientFieldsAndDetectsHost() {
        val src = ComputerDetails().apply {
            name = "DESKTOP-3CITPT4"
            uuid = "host-1"
            permission = 0x07131F00
            vDisplaySupported = true
            vDisplayDriverReady = true
            serverCommands = listOf("Cmd A", "Cmd B")
            runningGameUUID = "APP-UUID-1"
        }

        val dst = ComputerDetails()
        dst.update(src)

        assertTrue(dst.isApolloHost)
        assertEquals(0x07131F00, dst.permission)
        assertTrue(dst.vDisplaySupported)
        assertTrue(dst.vDisplayDriverReady)
        assertEquals(listOf("Cmd A", "Cmd B"), dst.serverCommands)
        assertEquals("APP-UUID-1", dst.runningGameUUID)
        assertTrue(dst.hasRunningApp())

        val matchingApp = NvApp("Desktop", 999, true).apply { appUUID = "APP-UUID-1" }
        val otherApp = NvApp("Other", 1000, false).apply { appUUID = "APP-UUID-2" }
        assertTrue(dst.isAppRunning(matchingApp))
        assertFalse(dst.isAppRunning(otherApp))
        assertTrue(dst.toString().contains("Apollo Virtual Display: Supported (Driver: Ready)"))
    }

    @Test
    fun nonApolloHostStaysClean() {
        val plain = ComputerDetails().apply {
            name = "FoundationPC"
            vddCapabilityVersion = 1
        }
        assertFalse(plain.isApolloHost)
        assertFalse(plain.hasRunningApp())
        assertFalse(plain.toString().contains("Apollo Virtual Display"))
    }
}
