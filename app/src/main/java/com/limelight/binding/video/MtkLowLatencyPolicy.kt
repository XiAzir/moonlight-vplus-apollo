package com.limelight.binding.video

import java.util.regex.Pattern

internal data class MtkLowLatencyPlan(
    val integerOptions: Map<String, Int>,
    val setOperatingRateMax: Boolean,
    val setRealtimePriority: Boolean,
    val hasOptions: Boolean,
)

internal object MtkLowLatencyPolicy {
    private val MALI_G_SERIES_PATTERN = Pattern.compile("mali[- ]?g(\\d+)", Pattern.CASE_INSENSITIVE)
    private val IMMORTALIS_G_SERIES_PATTERN = Pattern.compile("immortalis[- ]?g(\\d+)", Pattern.CASE_INSENSITIVE)

    /**
     * Detects high-end ARM GPUs used on Dimensity 8000/9000+ SoCs:
     * Mali-G710+ as well as Immortalis-G715 / G720 (Dimensity 9300) / G925 (Dimensity 9400).
     */
    fun isHighEndArmGpu(glRenderer: String): Boolean {
        val immortalisMatcher = IMMORTALIS_G_SERIES_PATTERN.matcher(glRenderer)
        if (immortalisMatcher.find()) {
            val modelNumber = immortalisMatcher.group(1)?.toIntOrNull() ?: return false
            return modelNumber >= 715
        }
        if (!glRenderer.contains("mali", ignoreCase = true)) {
            return false
        }
        val maliMatcher = MALI_G_SERIES_PATTERN.matcher(glRenderer)
        if (maliMatcher.find()) {
            val modelNumber = maliMatcher.group(1)?.toIntOrNull() ?: return false
            return modelNumber >= 710
        }
        return false
    }

    fun shouldApplyPostStartLowLatency(
        sdkInt: Int,
        enabled: Boolean,
        isMediaTekDecoder: Boolean,
    ): Boolean = sdkInt >= 30 && enabled && isMediaTekDecoder

    /**
     * Resolves MediaTek vendor low-latency format options for [tryNumber].
     *
     * When [artemideModeEnabled] is false, preserves the original conservative Moonlight V+
     * behavior verbatim. When true, uses an aggressive-to-safe progressive fallback ladder
     * (try 0 full Artemide profile -> try 1 safe baseline -> try 2 framework-only ->
     * try 3 priority-only -> try 4+ terminate).
     */
    fun resolvePlan(
        tryNumber: Int,
        artemideModeEnabled: Boolean,
        enableVendorUll: Boolean,
        allowMaxOperatingRate: Boolean,
        isDolbyVision: Boolean,
    ): MtkLowLatencyPlan {
        if (tryNumber < 0 || tryNumber >= 4) {
            return MtkLowLatencyPlan(
                integerOptions = emptyMap(),
                setOperatingRateMax = false,
                setRealtimePriority = false,
                hasOptions = false,
            )
        }

        if (!artemideModeEnabled) {
            val qDepth = when {
                tryNumber >= 2 -> 1
                tryNumber >= 1 -> 2
                else -> 3
            }
            val fetchTimeoutMs = if (tryNumber >= 1) 2 else 4
            val options = linkedMapOf(
                "vendor.mtk.vdec.cpu.boost.mode" to 1,
                "vendor.mtk.vdec.cpu.boost.mode.value" to 2,
                "vendor.mtk.ext.dolby.vision.cpu-boost" to 1,
                "vendor.mtk.vdec.dvfs.mode" to 1,
                "vendor.mtk.vdec.dvfs.level" to 1,
                "vendor.mtk.vdec.bq.guard.interval.time.value" to 2,
                "vendor.mtk.vdec.buffer.fetch.timeout.ms.value" to 2,
                "vendor.mtk.vdec.vsync.adjust.enable" to 0,
                "vendor.mtk.vdec.buffer.fetch.timeout.ms" to fetchTimeoutMs,
                "vendor.mtk.vdec.bq.guard.interval.time" to fetchTimeoutMs,
                "vendor.mtk.vdec.input.max.queue.depth" to qDepth,
                "vendor.mtk.vdec.output.max.queue.depth" to qDepth,
                "vendor.mtk.vdec.low-latency.mode" to 1,
                "vendor.mtk.vdec.ultra-low-latency" to 0,
                "vendor.mtk.vdec.disable-idle" to 1,
                "vendor.mtk.vdec.preload.frame.count" to if (tryNumber >= 1) 0 else 1,
                "vendor.mtk.vdec.realtime.priority" to 1,
                "vendor.mtk.vdec.no-reorder" to 1,
                "vendor.mtk.vdec.decode-immediately" to 1,
                "vendor.mtk.vdec.force-max-freq" to 1,
            )
            return MtkLowLatencyPlan(
                integerOptions = options,
                setOperatingRateMax = allowMaxOperatingRate,
                setRealtimePriority = false,
                hasOptions = true,
            )
        }

        return when (tryNumber) {
            0 -> {
                val options = linkedMapOf(
                    "media.low-latency.enable" to 1,
                    "vendor.low-latency.enable" to 1,
                    "vendor.mtk.vdec.low-latency.mode" to 1,
                    "vendor.mtk.vdec.disable-idle" to 1,
                    "vendor.mtk.vdec.vsync.adjust.enable" to 0,
                    "vendor.mtk.vdec.preload.frame.count" to 0,
                    "vendor.mtk.vdec.input.max.queue.depth" to 2,
                    "vendor.mtk.vdec.output.max.queue.depth" to 2,
                    "vendor.mtk.vdec.buffer.fetch.timeout.ms" to 2,
                    "vendor.mtk.vdec.buffer.fetch.timeout.ms.value" to 2,
                    "vendor.mtk.vdec.bq.guard.interval.time" to 2,
                    "vendor.mtk.vdec.bq.guard.interval.time.value" to 2,
                    "vendor.mtk.vdec.cpu.boost.mode" to 1,
                    "vendor.mtk.vdec.cpu.boost.mode.value" to 2,
                    "vendor.mtk.ext.dolby.vision.cpu-boost" to 1,
                    "vendor.mtk.vdec.dvfs.mode" to 1,
                    "vendor.mtk.vdec.dvfs.level" to 1,
                    "vendor.mtk.vdec.realtime.priority" to 1,
                    "vendor.mtk.vdec.no-reorder" to 1,
                    "vendor.mtk.vdec.decode-immediately" to 1,
                    "vendor.mtk.vdec.force-max-freq" to 1,
                )
                // Omit ultra-low-latency rather than setting 0 when disabled or on Dolby Vision.
                if (enableVendorUll && !isDolbyVision) {
                    options["vendor.mtk.vdec.ultra-low-latency"] = 1
                }
                MtkLowLatencyPlan(
                    integerOptions = options,
                    setOperatingRateMax = true,
                    setRealtimePriority = true,
                    hasOptions = true,
                )
            }
            1 -> {
                val options = linkedMapOf(
                    "vendor.mtk.vdec.low-latency.mode" to 1,
                    "vendor.mtk.vdec.disable-idle" to 1,
                    "vendor.mtk.vdec.vsync.adjust.enable" to 0,
                    "vendor.mtk.vdec.preload.frame.count" to 1,
                    "vendor.mtk.vdec.input.max.queue.depth" to 3,
                    "vendor.mtk.vdec.output.max.queue.depth" to 3,
                    "vendor.mtk.vdec.buffer.fetch.timeout.ms" to 4,
                    "vendor.mtk.vdec.bq.guard.interval.time" to 4,
                )
                MtkLowLatencyPlan(
                    integerOptions = options,
                    setOperatingRateMax = allowMaxOperatingRate,
                    setRealtimePriority = true,
                    hasOptions = true,
                )
            }
            2 -> MtkLowLatencyPlan(
                integerOptions = emptyMap(),
                setOperatingRateMax = false,
                setRealtimePriority = true,
                hasOptions = true,
            )
            else -> MtkLowLatencyPlan(
                integerOptions = emptyMap(),
                setOperatingRateMax = false,
                setRealtimePriority = true,
                hasOptions = true,
            )
        }
    }
}
