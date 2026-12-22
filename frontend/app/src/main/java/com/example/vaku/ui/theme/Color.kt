package com.example.vaku.ui.theme

import androidx.compose.ui.graphics.Color

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)

// ---- Vaku palette: navy first, one cool accent ----
val Navy950 = Color(0xFF121212)
val Navy900 = Color(0xFF07102F)
val Navy800 = Color(0xFF216EBE)
val Navy700 = Color(0xFF1B375D)
val Navy600 = Color(0xFF1C3FA0)
val Sky = Color(0xFF6BB3FF)
val Ice = Color(0xFFE9F0FF)
val Mint = Color(0xFF3DDBB0)
val Rose = Color(0xFFFF6B81)

/** Dark navy for text and icons on white or mint buttons that sit on the navy gradient. */
val OnNavy = Color(0xFF0A1F5C)
val ErrorColor = Color(0xFFFF3333)

// ---- Material colour schemes ----
val DarkSecondary = Color(0xFF8FB8FF)
val DarkSurface = Color(0xFF0A111C)
val DarkOnSurface = Color(0xFFE8EEFF)
val DarkSurfaceVariant = Color(0xFF0B131C)
val DarkOutline = Color(0xFF2A3C75)
val DarkSurfaceContainerLowest = Color(0xFF0A0A0A)
val DarkSurfaceContainerLow = Color(0xFF141414)
val DarkSurfaceContainer = Color(0xFF181818)
val DarkSurfaceContainerHigh = Color(0xFF1C1C1C)
val DarkSurfaceContainerHighest = Color(0xFF242424)
val LightBackground = Color(0xFFFAFAFA)
val LightSurfaceVariant = Color(0xFFE6ECFA)
val LightOutline = Color(0xFFC3CDE6)
val LightSurfaceContainerLow = Color(0xFFFCFCFD)
val LightSurfaceContainer = Color(0xFFF8F9FC)
val LightSurfaceContainerHighest = Color(0xFFF2F4F9)

// ---- Shared accents ----
val SuccessLight = Color(0xFF0F8F6F)
val MintOnLight = Color(0xFF08785A)
val SkyOnLight = Color(0xFF2D6FB8)
val StarGold = Color(0xFFFFC83D)
val Lavender = Color(0xFFB18CFF)
val Peach = Color(0xFFFFB27A)

// ---- Brand art (splash, logo, labels) ----
val SplashBg = Color(0xFF0A1230)   // also in res/values/colors.xml as vaku_splash_bg
val BrandAqua = Color(0xFF52E9D3)
val BrandViolet = Color(0xFF7B5CFF)
val BrandPink = Color(0xFFFF5C95)
val HandleSky = Color(0xFFBAE2FB)
val HandlePink = Color(0xFFF8A6E3)
val RingIce = Color(0xFFE6F4FC)
val LensNavy = Color(0xFF051D50)
val LensBlue = Color(0xFF2746B4)
val LensPink = Color(0xFFF34FA2)
val LogoRingOutline = Color(0xFF8AC7EE)
val LogoDot = Color(0xFFD2F5FC)
val ClassicLabelBase = Color(0xFF060D2B)

// ---- Dark panels and destructive actions ----
val DarkPanel = Color(0xFF1C1C1E)
val DangerRed = Color(0xFFFF453A)
val HideRed = Color(0xFFE5484D)
val DiscardRed = Color(0xFFFF6B6B)

// ---- Theme toggle ----
val DayTrack = Color(0xFF7CC4F8)
val NightTrack = Color(0xFF1E2547)
val SunColor = Color(0xFFFFB800)
val MoonColor = Color(0xFFEDEBDD)

// ---- Snackbar ----
val SnackbarInk = Color(0xFF1B211F)
val SnackbarError = Color(0xFFFF7A6B)
val SnackbarInfo = Color(0xFF8CB8FF)

// ---- Upload ----
val OrbBase = Color(0xFF142030)
val OnLiquid = Color(0xFF06382D)   // dark teal glyph where the mint liquid is behind it
val PausedLiquid = Color(0xFF8A9A96)

// ---- Single-screen accents ----
val LikePink = Color(0xFFF91880)
val MapDotBlue = Color(0xFF3B82F6)
val StrengthFair = Color(0xFFF2A100)
val StrengthGood = Color(0xFF7CB342)
val EmptyArtPaperOnBlack = Color(0xFF1E1E1E)

// ---- Picture art (welcome tiles and onboarding prints) ----
val SunCream = Color(0xFFFFE9B0)
val SunsetPurple = Color(0xFF8E4BC2)
val SailPink = Color(0xFFFFE3EA)
val ForestMint = Color(0xFFA8E6CF)
val ForestGreen = Color(0xFF2D6A4F)
val ForestSun = Color(0xFFFFF3C4)

// ---- Onboarding ----
/** Soft white used for body copy on navy. */
val OnNavySoft = Color.White.copy(alpha = 0.72f)
/** Fill of the frosted cards on navy. */
val OnNavyCard = Color.White.copy(alpha = 0.08f)

// ---- Logo gradients ----
val LogoSkyStops = arrayOf(
    0f to Color(0xFF4BB2FC),
    0.40f to Color(0xFF1E5CFB),
    0.75f to Color(0xFF1A2ACE),
    1f to Color(0xFF1921C1),
)
val LogoBlueStops = arrayOf(
    0f to Color(0xFF7DB6FB),
    0.30f to Color(0xFF4A62F3),
    0.65f to Color(0xFF4030DF),
    1f to Color(0xFF3A22D0),
)
val LogoPinkStops = arrayOf(
    0f to Color(0xFFFF8E98),
    0.35f to Color(0xFFF45BA8),
    0.70f to Color(0xFF8E2BA8),
    1f to Color(0xFF6A1F96),
)
val LogoMainStops = arrayOf(
    0f to Color(0xFF6AEBDA),
    0.12f to Color(0xFF49D5DA),
    0.30f to Color(0xFF2DBEDF),
    0.60f to Color(0xFF1D6FD0),
    1f to Color(0xFF6F3BFA),
)
val LogoHillStops = arrayOf(
    0f to Color(0xFF0F85B4),
    0.25f to Color(0xFF0A5A9A),
    0.55f to Color(0xFF1546A8),
    0.75f to Color(0xFF2438BF),
    1f to Color(0xFF5E35F8),
)
val LogoSunStops = arrayOf(
    0f to Color(0xFFE4FBF4),
    1f to Color(0xFFB4F2FA),
)
val LogoGlossStops = arrayOf(
    0f to Color(0x66FFFFFF),
    1f to Color(0x00FFFFFF),
)
val LogoShadowStops = arrayOf(
    0f to Color(0x99030A2E),
    0.73f to Color(0x8C030A2E),
    1f to Color(0x00030A2E),
)
val LogoHandleStops = arrayOf(
    0f to HandleSky,
    0.45f to Color(0xFFC9CCFB),
    1f to HandlePink,
)
val LogoRingStops = arrayOf(
    0f to Color(0xFFF8FEFF),
    0.5f to RingIce,
    1f to Color(0xFFBFE2FB),
)
val LogoDarkStops = arrayOf(
    0f to LensNavy,
    1f to Color(0xFF030A36),
)
val LogoLensStops = arrayOf(
    0f to BrandAqua,
    0.35f to Color(0xFF1966BD),
    0.55f to LensBlue,
    0.72f to Color(0xFF6E3CB2),
    0.90f to LensPink,
    1f to BrandPink,
)
val LogoShineStops = arrayOf(
    0f to Color(0x00FFFFFF),
    0.5f to Color(0x80FFFFFF),
    1f to Color(0x00FFFFFF),
)

// ---- Colour sets ----
val SplashProgressColors = listOf(
    BrandAqua,
    Sky,
    BrandViolet,
    BrandPink,
)
val LikeBurstColors = listOf(
    LikePink,
    Color(0xFFFFAD1F),
    Color(0xFF7856FF),
    Color(0xFF00BA7C),
    Color(0xFF1D9BF0),
)
val CelebrationColors = listOf(
    Mint,
    Color(0xFFFF7EB6),
    Color(0xFF5CB8FF),
    Color(0xFFFFD25F),
    Color(0xFFB794FF),
    Color(0xFFFF9A62),
)
/** Gradient and sun colours of the picture tiles on the welcome screen. */
class TilePalette(val top: Color, val bottom: Color, val sun: Color)

val WelcomeTilePalettes = listOf(
    TilePalette(Peach, SunsetPurple, SunCream),
    TilePalette(Navy600, Sky, Color(0xFFEAF4FF)),
    TilePalette(ForestGreen, ForestMint, ForestSun),
    TilePalette(Color(0xFF3B2A8F), Lavender, Color(0xFFFFE0F0)),
    TilePalette(Color(0xFF0F4C81), Mint, Color(0xFFE6FFF7)),
    TilePalette(Rose, Color(0xFF6A3DE8), SailPink),
)