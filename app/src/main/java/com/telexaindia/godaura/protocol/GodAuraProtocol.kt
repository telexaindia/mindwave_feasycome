package com.telexaindia.godaura.protocol

import androidx.compose.ui.graphics.Color

data class LedPreset(
    val name: String,
    val r: Int,
    val g: Int,
    val b: Int
) {
    val color: Color get() = Color(r, g, b)
}

/**
 * Command protocol for God Aura MS51_32K + FSC-BT1026 firmware.
 * All commands are ASCII lines terminated with '\n'.
 */
object GodAuraProtocol {

    val presets = listOf(
        LedPreset("Red", 255, 0, 0),
        LedPreset("Green", 0, 255, 0),
        LedPreset("Blue", 0, 0, 255),
        LedPreset("White", 255, 255, 255),
        LedPreset("Cyan", 0, 255, 255),
        LedPreset("Magenta", 255, 0, 255),
        LedPreset("Yellow", 255, 255, 0),
        LedPreset("Orange", 255, 128, 0),
        LedPreset("Purple", 128, 0, 255)
    )

    fun motorOn(durationMs: Int): String {
        val ms = durationMs.coerceIn(1, 65535)
        return "MOTOR:ON,$ms\n"
    }

    fun motorOff(): String = "MOTOR:OFF\n"

    fun ledOn(
        r: Int,
        g: Int,
        b: Int,
        durationMs: Int = 0,
        brightness: Int = 255
    ): String {
        val cr = r.coerceIn(0, 255)
        val cg = g.coerceIn(0, 255)
        val cb = b.coerceIn(0, 255)
        val ms = durationMs.coerceIn(0, 65535)
        val bri = brightness.coerceIn(0, 255)

        return when {
            ms == 0 && bri == 255 -> "LED:ON,$cr,$cg,$cb\n"
            bri == 255 -> "LED:ON,$cr,$cg,$cb,$ms\n"
            else -> "LED:ON,$cr,$cg,$cb,$ms,$bri\n"
        }
    }

    fun ledOff(): String = "LED:OFF\n"

    fun ledBright(brightness: Int): String {
        val bri = brightness.coerceIn(0, 255)
        return "LED:BRIGHT,$bri\n"
    }
}
