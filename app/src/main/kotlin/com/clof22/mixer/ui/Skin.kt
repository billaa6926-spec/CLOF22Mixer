package com.clof22.mixer.ui

import androidx.compose.ui.graphics.Color

enum class Skin(
    val title: String, val dark: Boolean,
    val background: Color, val panel: Color, val text: Color,
    val cyan: Color, val violet: Color, val pink: Color,
) {
    MOON("Blue Moonlight", true, Color(0xFF02040F), Color(0xF00A1130), Color(0xFFE4EEFF),
        Color(0xFF6FD6FF), Color(0xFF4F6DFF), Color(0xFFB28DFF)),
    NEON("Neon Cyber", true, Color(0xFF030618), Color(0xFF0A0F2C), Color(0xFFEAF0FF),
        Color(0xFF22E0FF), Color(0xFF8B5CFF), Color(0xFFFF3DCB)),
    STUDIO("Dark Studio", true, Color(0xFF0C0D0F), Color(0xFF181A1F), Color(0xFFE6E8EC),
        Color(0xFF4DA3FF), Color(0xFF7C8494), Color(0xFFFF5563)),
    CLASSIC("Classic Silver", false, Color(0xFFD5D9E0), Color(0xFFF4F5F8), Color(0xFF17191D),
        Color(0xFF1668E3), Color(0xFF5B4BC4), Color(0xFFD8345F)),
}
