package com.limelight.binding.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MtkLowLatencyPolicyTest {

    @Test
    fun legacyModePreservesOriginalConservativeTiering() {
        val try0 = MtkLowLatencyPolicy.resolvePlan(
            tryNumber = 0,
            artemideModeEnabled = false,
            enableVendorUll = true,
            allowMaxOperatingRate = false,
            isDolbyVision = false,
        )
        assertTrue(try0.hasOptions)
        assertEquals(0, try0.integerOptions["vendor.mtk.vdec.ultra-low-latency"])
        assertEquals(1, try0.integerOptions["vendor.mtk.vdec.preload.frame.count"])
        assertEquals(3, try0.integerOptions["vendor.mtk.vdec.input.max.queue.depth"])
        assertEquals(3, try0.integerOptions["vendor.mtk.vdec.output.max.queue.depth"])
        assertEquals(4, try0.integerOptions["vendor.mtk.vdec.buffer.fetch.timeout.ms"])
        assertFalse(try0.setOperatingRateMax)

        val try4 = MtkLowLatencyPolicy.resolvePlan(
            tryNumber = 4,
            artemideModeEnabled = false,
            enableVendorUll = true,
            allowMaxOperatingRate = true,
            isDolbyVision = false,
        )
        assertFalse(try4.hasOptions)
    }

    @Test
    fun artemideTryZeroAppliesAggressiveZeroPreloadAndShallowQueue() {
        val plan = MtkLowLatencyPolicy.resolvePlan(
            tryNumber = 0,
            artemideModeEnabled = true,
            enableVendorUll = true,
            allowMaxOperatingRate = false,
            isDolbyVision = false,
        )
        assertTrue(plan.hasOptions)
        assertEquals(0, plan.integerOptions["vendor.mtk.vdec.preload.frame.count"])
        assertEquals(2, plan.integerOptions["vendor.mtk.vdec.input.max.queue.depth"])
        assertEquals(2, plan.integerOptions["vendor.mtk.vdec.output.max.queue.depth"])
        assertEquals(2, plan.integerOptions["vendor.mtk.vdec.buffer.fetch.timeout.ms"])
        assertEquals(2, plan.integerOptions["vendor.mtk.vdec.buffer.fetch.timeout.ms.value"])
        assertEquals(2, plan.integerOptions["vendor.mtk.vdec.bq.guard.interval.time"])
        assertEquals(2, plan.integerOptions["vendor.mtk.vdec.bq.guard.interval.time.value"])
        assertEquals(1, plan.integerOptions["vendor.mtk.vdec.ultra-low-latency"])
        assertEquals(1, plan.integerOptions["media.low-latency.enable"])
        assertEquals(1, plan.integerOptions["vendor.low-latency.enable"])
        assertTrue(plan.setOperatingRateMax)
        assertTrue(plan.setRealtimePriority)
    }

    @Test
    fun artemideOmitsUllKeyWhenVendorUllDisabledInsteadOfSettingZero() {
        val plan = MtkLowLatencyPolicy.resolvePlan(
            tryNumber = 0,
            artemideModeEnabled = true,
            enableVendorUll = false,
            allowMaxOperatingRate = false,
            isDolbyVision = false,
        )
        assertFalse(plan.integerOptions.containsKey("vendor.mtk.vdec.ultra-low-latency"))
        assertEquals(0, plan.integerOptions["vendor.mtk.vdec.preload.frame.count"])
    }

    @Test
    fun artemideOmitsUllKeyForDolbyVisionOnTryZero() {
        val plan = MtkLowLatencyPolicy.resolvePlan(
            tryNumber = 0,
            artemideModeEnabled = true,
            enableVendorUll = true,
            allowMaxOperatingRate = false,
            isDolbyVision = true,
        )
        assertFalse(plan.integerOptions.containsKey("vendor.mtk.vdec.ultra-low-latency"))
        assertEquals(0, plan.integerOptions["vendor.mtk.vdec.preload.frame.count"])
    }

    @Test
    fun artemideProgressiveFallbackLadderTerminatesCleanly() {
        val try1 = MtkLowLatencyPolicy.resolvePlan(1, true, true, false, false)
        assertTrue(try1.hasOptions)
        assertFalse(try1.integerOptions.containsKey("vendor.mtk.vdec.ultra-low-latency"))
        assertEquals(3, try1.integerOptions["vendor.mtk.vdec.input.max.queue.depth"])
        assertEquals(1, try1.integerOptions["vendor.mtk.vdec.preload.frame.count"])
        assertFalse(try1.setOperatingRateMax)

        val try2 = MtkLowLatencyPolicy.resolvePlan(2, true, true, true, false)
        assertTrue(try2.hasOptions)
        assertTrue(try2.integerOptions.isEmpty())
        assertFalse(try2.setOperatingRateMax)
        assertTrue(try2.setRealtimePriority)

        val try3 = MtkLowLatencyPolicy.resolvePlan(3, true, true, true, false)
        assertTrue(try3.hasOptions)
        assertTrue(try3.integerOptions.isEmpty())
        assertTrue(try3.setRealtimePriority)

        val try4 = MtkLowLatencyPolicy.resolvePlan(4, true, true, true, false)
        assertFalse(try4.hasOptions)

        val neg = MtkLowLatencyPolicy.resolvePlan(-1, true, true, true, false)
        assertFalse(neg.hasOptions)
    }

    @Test
    fun postStartLowLatencyRequiresApi30AndMediaTekDecoder() {
        assertFalse(MtkLowLatencyPolicy.shouldApplyPostStartLowLatency(29, true, true))
        assertFalse(MtkLowLatencyPolicy.shouldApplyPostStartLowLatency(34, false, true))
        assertFalse(MtkLowLatencyPolicy.shouldApplyPostStartLowLatency(34, true, false))
        assertTrue(MtkLowLatencyPolicy.shouldApplyPostStartLowLatency(30, true, true))
        assertTrue(MtkLowLatencyPolicy.shouldApplyPostStartLowLatency(35, true, true))
    }

    @Test
    fun highEndArmGpuDetectsMaliG710PlusAndDimensityImmortalis() {
        assertTrue(MtkLowLatencyPolicy.isHighEndArmGpu("Immortalis-G925 MC12"))
        assertTrue(MtkLowLatencyPolicy.isHighEndArmGpu("Immortalis-G720 MC12"))
        assertTrue(MtkLowLatencyPolicy.isHighEndArmGpu("Mali-G715-Immortalis MC11"))
        assertTrue(MtkLowLatencyPolicy.isHighEndArmGpu("Mali-G710 MC10"))
        assertFalse(MtkLowLatencyPolicy.isHighEndArmGpu("Mali-G610 MC6"))
        assertFalse(MtkLowLatencyPolicy.isHighEndArmGpu("Mali-G57 MC2"))
        assertFalse(MtkLowLatencyPolicy.isHighEndArmGpu("Adreno (TM) 750"))
    }
}
