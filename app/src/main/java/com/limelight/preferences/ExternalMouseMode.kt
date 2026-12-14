package com.limelight.preferences

internal enum class ExternalMouseMode {
    OTHER_PRESET, SYSTEM_POINTER, RELATIVE_CAPTURE, ABSOLUTE_CAPTURE;

    companion object {
        fun resolve(
            externalMouseSelected: Boolean,
            desktopModeSupported: Boolean,
            desktopModeEnabled: Boolean,
            lockPointer: Boolean = false
        ) = when {
            !externalMouseSelected -> OTHER_PRESET
            desktopModeSupported && desktopModeEnabled && lockPointer -> ABSOLUTE_CAPTURE
            // Preserve the native pointer on devices which don't expose the switch.
            desktopModeEnabled || !desktopModeSupported -> SYSTEM_POINTER
            else -> RELATIVE_CAPTURE
        }
    }
}
