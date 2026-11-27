package com.limelight.nvstream.http

internal data class ApolloLaunchParams(
    val modeWidth: Int,
    val modeHeight: Int,
    val appUuid: String?,
    val scaleFactor: Int?,
    val virtualDisplay: Boolean?,
) {
    fun appendToQuery(baseQuery: String): String = buildString {
        append(baseQuery)
        scaleFactor?.let { append("&scaleFactor=").append(it) }
        virtualDisplay?.let { append("&virtualDisplay=").append(if (it) 1 else 0) }
    }

    companion object {
        fun resolve(
            isApolloHost: Boolean,
            negotiatedWidth: Int,
            negotiatedHeight: Int,
            reqWidth: Int,
            reqHeight: Int,
            resolutionScale: Int,
            apolloScaleFactor: Int,
            appUuid: String?,
            explicitVirtualDisplay: Boolean?,
            useVdd: Boolean?,
        ): ApolloLaunchParams {
            val clampedScale = apolloScaleFactor.coerceIn(20, 200)
            // Avoid double-scaling when the user already changed V+'s host resolutionScale.
            val useApolloNativeScale = isApolloHost && resolutionScale == 100 && clampedScale != 100
            val modeWidth = if (useApolloNativeScale) negotiatedWidth else reqWidth
            val modeHeight = if (useApolloNativeScale) negotiatedHeight else reqHeight
            val effectiveScaleFactor = if (isApolloHost) {
                if (useApolloNativeScale) clampedScale else 100
            } else {
                null
            }
            val effectiveVirtualDisplay = if (isApolloHost || explicitVirtualDisplay != null) {
                explicitVirtualDisplay ?: useVdd ?: false
            } else {
                null
            }
            return ApolloLaunchParams(
                modeWidth = modeWidth,
                modeHeight = modeHeight,
                appUuid = appUuid?.takeIf { it.isNotEmpty() },
                scaleFactor = effectiveScaleFactor,
                virtualDisplay = effectiveVirtualDisplay,
            )
        }
    }
}
