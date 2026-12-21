package com.vatt.gpc.model

enum class MotionType { NONE, ZOOM_IN, ZOOM_OUT, PAN_LEFT, PAN_RIGHT }

data class ClipMotion(
    val type: MotionType = MotionType.ZOOM_IN,
    val startScale: Float = 1.0f,
    val endScale: Float = 1.08f,
    val startOffsetX: Float = 0f,
    val endOffsetX: Float = 0f
) {
    fun sanitized(): ClipMotion = copy(
        startScale = startScale.coerceIn(1.0f, 1.25f),
        endScale = endScale.coerceIn(1.0f, 1.25f),
        startOffsetX = startOffsetX.coerceIn(-0.08f, 0.08f),
        endOffsetX = endOffsetX.coerceIn(-0.08f, 0.08f)
    )

    companion object {
        val NONE = ClipMotion(MotionType.NONE, 1.0f, 1.0f)
        fun forIndex(index: Int): ClipMotion = when (index % 4) {
            0 -> ClipMotion(MotionType.ZOOM_IN, 1.0f, 1.08f)
            1 -> ClipMotion(MotionType.PAN_RIGHT, 1.08f, 1.08f, -0.04f, 0.04f)
            2 -> ClipMotion(MotionType.ZOOM_OUT, 1.08f, 1.0f)
            else -> ClipMotion(MotionType.PAN_LEFT, 1.08f, 1.08f, 0.04f, -0.04f)
        }
    }
}
