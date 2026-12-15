package com.seerflix.tv.feature.iptv

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

private const val CANVAS_TOP_ARGB = 0xFF0D1320
private const val CANVAS_BOTTOM_ARGB = 0xFF070A11
private const val RAIL_BG_ARGB = 0xF20A0F1A
private const val PANEL_BG_ARGB = 0xE6101726
private const val PANEL_GLASS_ARGB = 0xD90E1522
private const val CARD_SURFACE_ARGB = 0xFF131C2C
private const val CARD_ELEVATED_ARGB = 0xFF1A2538
private const val ROW_FOCUSED_ARGB = 0xFF21314A
private const val GUIDE_ON_AIR_ARGB = 0xFF182438
private const val GUIDE_PAST_ARGB = 0xFF0E1522
private const val GUIDE_FUTURE_ARGB = 0xFF131B2A
private const val EPG_OVERLAY_BG_ARGB = 0xCC090F1B
private const val EPG_OVERLAY_HEADER_ARGB = 0xD90D1524
private const val EPG_BLOCK_ON_AIR_ARGB = 0xB818263C
private const val EPG_BLOCK_PAST_ARGB = 0x990D1420
private const val EPG_BLOCK_FUTURE_ARGB = 0xA6131D2E
private const val EPG_BLOCK_FOCUSED_ARGB = 0xE6223552
private const val HAIRLINE_ARGB = 0x1AFFFFFF
private const val HAIRLINE_STRONG_ARGB = 0x30FFFFFF
private const val LOGO_PLATE_ARGB = 0xFF182234
private const val TEXT_PRIMARY_ARGB = 0xFFF3F6FC
private const val TEXT_SECONDARY_ARGB = 0xFF9FB0C8
private const val TEXT_MUTED_ARGB = 0xFF6B7D96
private const val LIVE_RED_ARGB = 0xFFEF4444
private const val GOLD_ARGB = 0xFFF5B82E
private const val BADGE_BG_ARGB = 0x22FFFFFF

/**
 * TiviMate-inspired deep midnight slate & translucent glass tokens for the IPTV experience.
 * Uses Lumen's active preset accent for focus highlights and live indicators
 * so the IPTV hub feels cohesive with the user's chosen preset while keeping a sleek broadcast-TV aesthetic.
 */
internal object TiviPalette {
    val canvasTop = Color(CANVAS_TOP_ARGB)
    val canvasBottom = Color(CANVAS_BOTTOM_ARGB)
    val railBg = Color(RAIL_BG_ARGB)
    val panelBg = Color(PANEL_BG_ARGB)
    val panelGlass = Color(PANEL_GLASS_ARGB)
    val cardSurface = Color(CARD_SURFACE_ARGB)
    val cardElevated = Color(CARD_ELEVATED_ARGB)
    val rowFocused = Color(ROW_FOCUSED_ARGB)
    val guideOnAir = Color(GUIDE_ON_AIR_ARGB)
    val guidePast = Color(GUIDE_PAST_ARGB)
    val guideFuture = Color(GUIDE_FUTURE_ARGB)
    val epgOverlayBg = Color(EPG_OVERLAY_BG_ARGB)
    val epgOverlayHeader = Color(EPG_OVERLAY_HEADER_ARGB)
    val epgBlockOnAir = Color(EPG_BLOCK_ON_AIR_ARGB)
    val epgBlockPast = Color(EPG_BLOCK_PAST_ARGB)
    val epgBlockFuture = Color(EPG_BLOCK_FUTURE_ARGB)
    val epgBlockFocused = Color(EPG_BLOCK_FOCUSED_ARGB)
    val hairline = Color(HAIRLINE_ARGB)
    val hairlineStrong = Color(HAIRLINE_STRONG_ARGB)
    val logoPlate = Color(LOGO_PLATE_ARGB)
    val textPrimary = Color(TEXT_PRIMARY_ARGB)
    val textSecondary = Color(TEXT_SECONDARY_ARGB)
    val textMuted = Color(TEXT_MUTED_ARGB)
    val liveRed = Color(LIVE_RED_ARGB)
    val gold = Color(GOLD_ARGB)
    val badgeBg = Color(BADGE_BG_ARGB)

    val canvasBrush: Brush
        get() = Brush.verticalGradient(listOf(canvasTop, canvasBottom))
}
