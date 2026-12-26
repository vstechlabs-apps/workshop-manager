package com.vstechlabs.crewroof.logic

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** A theme is three colours; every other shade is mixed from them. PaletteTest keeps all text readable. */
enum class Palette(val deep: Int, val main: Int, val accent: Int) {
    STEEL(0x16202E, 0x1E4E8C, 0xF5A623),
    INDIGO(0x262C6B, 0x3A43A8, 0xFFC857),
    OCEAN(0x0B3C49, 0x0B6477, 0xFF9F6B),
    FOREST(0x1E4230, 0x2C6A4A, 0xF4C95D),
    PLUM(0x4A1F4F, 0x7E3587, 0xFFB3C7),
    BRICK(0x5E2419, 0xA0412D, 0xFFD08A),
    GRAPHITE(0x23262B, 0x3D434D, 0xB9F05A),
    COPPER(0x3B2417, 0x8A4B22, 0x8FD6C8);

    fun shades(dark: Boolean): Shades = if (dark) Shades(
        back = mix(deep, BLACK, 0.78f), card = mix(deep, BLACK, 0.52f), tint = mix(deep, WHITE, 0.08f), line = mix(main, WHITE, 0.18f),
        ink = mix(main, WHITE, 0.93f), soft = mix(main, WHITE, 0.70f), main = mix(main, WHITE, 0.62f), onMain = mix(deep, BLACK, 0.4f),
        hero = deep, onHero = WHITE, accent = accent, onAccent = mix(deep, BLACK, 0.4f),
    ) else Shades(
        back = mix(main, WHITE, 0.945f), card = WHITE, tint = mix(main, WHITE, 0.86f), line = mix(main, WHITE, 0.72f),
        ink = mix(deep, BLACK, 0.35f), soft = mix(mix(deep, BLACK, 0.3f), WHITE, 0.24f), main = main, onMain = WHITE,
        hero = deep, onHero = WHITE, accent = accent, onAccent = mix(deep, BLACK, 0.4f),
    )

    companion object {
        const val WHITE = 0xFFFFFF
        const val BLACK = 0x000000

        /** [part] of [b] mixed into [a]. */
        fun mix(a: Int, b: Int, part: Float): Int {
            fun ch(s: Int) = ((a shr s and 255) * (1 - part) + (b shr s and 255) * part).roundToInt() shl s
            return ch(16) or ch(8) or ch(0)
        }

        /** WCAG contrast, 1 to 21. Small text needs 4.5. */
        fun contrast(a: Int, b: Int): Double {
            fun light(c: Int): Double {
                fun ch(s: Int) = ((c shr s and 255) / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
                return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
            }
            val x = light(a); val y = light(b)
            return (max(x, y) + 0.05) / (min(x, y) + 0.05)
        }

        fun find(name: String?) = entries.find { it.name == name } ?: STEEL
    }
}

/** All as 0xRRGGBB. */
class Shades(
    val back: Int, val card: Int, val tint: Int, val line: Int, val ink: Int, val soft: Int, val main: Int, val onMain: Int,
    val hero: Int, val onHero: Int, val accent: Int, val onAccent: Int,
)
