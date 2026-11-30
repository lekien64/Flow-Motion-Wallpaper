package com.flowmotion

/**
 * JNI boundary for the Rust motion engine.
 * Native calls are optional at runtime so the UI can still open if the .so is absent.
 */
object MotionNative {
    val available: Boolean = try {
        System.loadLibrary("motion_engine")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    external fun nativeCreate(): Long
    external fun nativeSetEffect(handle: Long, effectId: Int)
    external fun nativeUpdate(handle: Long, deltaTime: Float): FloatArray
    external fun nativeDestroy(handle: Long)
}
