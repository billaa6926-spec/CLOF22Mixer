package com.clof22.mixer.ui

import androidx.compose.ui.graphics.Color

enum class Skin(
    val title: String, val dark: Boolean,
    val bodyTop: Color, val bodyBottom: Color, val strip: Color,
    val text: Color, val accent: Color, val glow: Color, val oled: Color,
) {
    CLASSIC("Classic Silver", false, Color(0xFFEEF0F3), Color(0xFFB9BEC7), Color(0xFF141416),
        Color(0xFF17191D), Color(0xFF1668E3), Color(0xFFFF4D6A), Color(0xFF52C8FF)),
    NEON("Neon Cyber", true, Color(0xFF171033), Color(0xFF070514), Color(0xFF020208),
        Color(0xFFE9E4FF), Color(0xFF00E5FF), Color(0xFFFF2BD6), Color(0xFF3DFFF2)),
    STUDIO("Dark Studio", true, Color(0xFF2B2E34), Color(0xFF15171A), Color(0xFF08090A),
        Color(0xFFE6E8EC), Color(0xFF3D8BFF), Color(0xFFFF5563), Color(0xFF6FB8FF)),
}
