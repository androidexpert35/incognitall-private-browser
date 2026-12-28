package com.tony.incognitall.presentation.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Palette of the app (dark theme only).
 *
 * Components read these through `MaterialTheme.colorScheme`, except [Wipe] and [OnWipe], which
 * have no Material role and are used directly.
 */

/** Screen background. */
val Ground = Color(0xFF171311)

/** Bars, sheets, menus, dialogs and inactive tabs. */
val Chrome = Color(0xFF231D1A)

/** Fields and cards. */
val Raised = Color(0xFF352C27)

/** Dividers. */
val Line = Color(0xFF3D322C)

/** Primary text and icons. */
val TextPrimary = Color(0xFFF1E9E2)

/** Secondary text. */
val TextMuted = Color(0xFFC9BDB3)

/** Icons of unavailable actions; also the only border tone that stays visible on [Raised]. */
val DisabledIcon = Color(0xFF8F837A)

/** Protection: shield, selection and primary button. */
val Protection = Color(0xFFA8D3E0)

/** Content on a [Protection] fill, and the fill behind a [Protection] mark. */
val OnProtection = Color(0xFF10262D)

/** Warnings: reduced protection, something not blocked. */
val Warning = Color(0xFFE8C27A)

/** The wipe action, and nothing else. */
val Wipe = Color(0xFFFF7A55)

/** Content on a [Wipe] fill. */
val OnWipe = Color(0xFF2A0E05)

/** Protection ring arc of a protection that runs at its basic strength. */
val ProtectionBasic = Color(0xFF5F8794)

/** Protection ring arc of a protection that is off. */
val ProtectionOffArc = Color(0xFF4A3E37)

/** Dims a screen while another one covers it, at its darkest. */
val ScreenDim = Color(0x990F0B09)

/** Dims the screen behind the protection summary. */
val SheetScrim = Color(0xB80F0B09)

/** Frames of the film strip on the new tab, which lies on a [Line] band. */
/** Track of a switch that is on and off. */
val SwitchOn = Color(0xFF3E7F92)
val SwitchOff = Color(0xFF6B5D54)

val FilmFrame = Color(0xFF2B2320)

/** Letter squares of the tab list. */
val TabTints = listOf(Color(0xFFD9DEDA), Color(0xFFE8C27A), Color(0xFFB9C98F))

/** The made-up web page of the text size preview: light paper, as most pages are. */
val PreviewPaper = Color(0xFFF4F5F3)
val PreviewInk = Color(0xFF1D2321)
