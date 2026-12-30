package com.example.promo70.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Tokens oficiales de identidad visual de Karsys Motriz (Manual de Software v1.1).
 * Prohibido dispersar valores hexadecimales fuera de este archivo.
 */
val KarsysTurquoise = Color(0xFF007A93)
val KarsysBurgundy = Color(0xFF6B0F1A)
val KarsysSilverGray = Color(0xFF9BA3AB)
val KarsysWhite = Color(0xFFFFFFFF)
val KarsysBlack = Color(0xFF0A0A0A)

/**
 * Superficies, bordes y matices derivados exclusivamente de la paleta oficial de 5 colores.
 */
val KarsysSurfaceBackdrop: Color = lerp(KarsysWhite, KarsysSilverGray, 0.16f)
val KarsysSurfaceApp: Color = lerp(KarsysWhite, KarsysSilverGray, 0.08f)
val KarsysSurfaceSubtle: Color = lerp(KarsysWhite, KarsysSilverGray, 0.12f)
val KarsysSurfaceControl: Color = lerp(KarsysWhite, KarsysSilverGray, 0.26f)
val KarsysSurfaceElevated: Color = KarsysWhite

val KarsysSurfacePrimarySoft: Color = lerp(KarsysWhite, KarsysTurquoise, 0.09f)
val KarsysSurfacePrimaryMid: Color = lerp(KarsysWhite, KarsysTurquoise, 0.16f)
val KarsysSurfacePrimaryHover: Color = lerp(KarsysBlack, KarsysTurquoise, 0.86f)

val KarsysSurfaceSecondarySoft: Color = lerp(KarsysWhite, KarsysBurgundy, 0.08f)
val KarsysSurfaceSecondaryHover: Color = lerp(KarsysBlack, KarsysBurgundy, 0.86f)

val KarsysBorderHairline: Color = lerp(KarsysWhite, KarsysSilverGray, 0.24f)
val KarsysBorderDefault: Color = lerp(KarsysWhite, KarsysSilverGray, 0.34f)
val KarsysBorderStrong: Color = lerp(KarsysWhite, KarsysSilverGray, 0.62f)
val KarsysBorderPrimary: Color = lerp(KarsysWhite, KarsysTurquoise, 0.34f)
val KarsysBorderSecondary: Color = lerp(KarsysWhite, KarsysBurgundy, 0.38f)

val KarsysTextSecondary: Color = lerp(KarsysWhite, KarsysBlack, 0.62f)
val KarsysTextMuted: Color = lerp(KarsysWhite, KarsysBlack, 0.44f)
val KarsysModalOverlay: Color = KarsysBlack.copy(alpha = 0.54f)

// Tokens para modo oscuro derivados de KarsysBlack y la paleta oficial
val KarsysDarkBackground: Color = KarsysBlack
val KarsysDarkSurface: Color = lerp(KarsysBlack, KarsysSilverGray, 0.08f)
val KarsysDarkSurfaceSubtle: Color = lerp(KarsysBlack, KarsysSilverGray, 0.16f)
val KarsysDarkPrimary: Color = lerp(KarsysTurquoise, KarsysWhite, 0.22f)
val KarsysDarkSecondary: Color = lerp(KarsysBurgundy, KarsysWhite, 0.28f)
