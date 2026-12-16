package com.example.games

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.os.Build
import com.example.data.local.GameProfileEntity
import com.example.data.model.CrosshairStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class KnownGameApp(
    val packageName: String,
    val title: String,
    val genre: String,
    val suggestedRoutine: LivePracticeRoutine = LivePracticeRoutine.CORNER_PRE_AIM
)

data class ScannedAppInfo(
    val packageName: String,
    val title: String,
    val genre: String,
    val isGameCategory: Boolean,
    val suggestedRoutine: LivePracticeRoutine
) {
    fun toDefaultGameProfile(
        defaultCrosshairStyle: CrosshairStyle = CrosshairStyle.CLASSIC_CROSS,
        defaultCrosshairColorArgb: Long = 0xFF00E5FFL
    ): GameProfileEntity = GameProfileEntity(
        packageName = packageName,
        title = title,
        genre = genre,
        isAutoDetected = isGameCategory,
        defaultRoutine = suggestedRoutine.name,
        defaultDurationMinutes = 5,
        crosshairStyle = defaultCrosshairStyle.name,
        crosshairColorArgb = defaultCrosshairColorArgb,
        enableHudOnLaunch = true,
        enableCenterReticle = true,
        enableCastOnLaunch = false,
        applyGameBoost = false,
        brightnessLevel = 215,
        dndOnLaunch = true,
        setupCompleted = true
    )
}

enum class LivePracticeRoutine(
    val title: String,
    val shortLabel: String,
    val summary: String,
    val hudCues: List<String>
) {
    CORNER_PRE_AIM(
        title = "Corner Pre-Aim & Crosshair Placement",
        shortLabel = "Pre-Aim",
        summary = "Keep your center reticle at head height while clearing doorways and peek angles in-game.",
        hudCues = listOf(
            "Pre-Aim: Hold reticle at head level",
            "Pre-Aim: Slice corners wide, don't hug walls",
            "Pre-Aim: Anticipate enemy peek before ADS",
            "Pre-Aim: Never let reticle drift to floor"
        )
    ),
    RECOIL_CONTROL(
        title = "Recoil & Spray Control",
        shortLabel = "Recoil",
        summary = "Practice steady downward thumb pull during 6–10 round bursts and reset bloom between targets.",
        hudCues = listOf(
            "Recoil: Pull down smoothly on burst start",
            "Recoil: Fire 6-8 rounds, pause to reset",
            "Recoil: Counter horizontal sway late in mag",
            "Recoil: Crouch-strafe to tighten spread"
        )
    ),
    HIPFIRE_TRACKING(
        title = "Close-Range Hipfire Tracking",
        shortLabel = "Hipfire",
        summary = "Track strafing opponents smoothly at close range using your center reticle without over-flicking.",
        hudCues = listOf(
            "Hipfire: Match enemy strafe speed smoothly",
            "Hipfire: Keep center dot on upper chest",
            "Hipfire: Relax thumb grip to avoid jitter",
            "Hipfire: Counter-strafe during target swaps"
        )
    ),
    SNIPER_RESET(
        title = "Quick-Scope & Target Reset",
        shortLabel = "Sniper",
        summary = "Align your center crosshair on target BEFORE scoping in, take the shot, and reset cleanly.",
        hudCues = listOf(
            "Sniper: Center dot on target BEFORE ADS",
            "Sniper: Unscope immediately after shot",
            "Sniper: Jiggle-peek to bait enemy shots",
            "Sniper: Micro-adjust only inside scope"
        )
    )
}

data class LivePracticeSessionState(
    val isActive: Boolean = false,
    val routine: LivePracticeRoutine = LivePracticeRoutine.CORNER_PRE_AIM,
    val gameTitle: String = "Any Installed Game",
    val gamePackage: String? = null,
    val durationMinutes: Int = 5,
    val startedAtMs: Long = 0L,
    val endsAtMs: Long = 0L
)

object RealTimePracticeManager {

    private val knownShooterCatalog = listOf(
        KnownGameApp("com.tencent.ig", "PUBG Mobile", "Battle Royale", LivePracticeRoutine.RECOIL_CONTROL),
        KnownGameApp("com.pubg.imobile", "BGMI", "Battle Royale", LivePracticeRoutine.RECOIL_CONTROL),
        KnownGameApp("com.pubg.krmobile", "PUBG Mobile KR", "Battle Royale", LivePracticeRoutine.RECOIL_CONTROL),
        KnownGameApp("com.rekoo.pubgm", "PUBG Mobile TW", "Battle Royale", LivePracticeRoutine.RECOIL_CONTROL),
        KnownGameApp("com.vng.pubgmobile", "PUBG Mobile VN", "Battle Royale", LivePracticeRoutine.RECOIL_CONTROL),
        KnownGameApp("com.dts.freefireth", "Free Fire", "Battle Royale", LivePracticeRoutine.HIPFIRE_TRACKING),
        KnownGameApp("com.dts.freefiremax", "Free Fire MAX", "Battle Royale", LivePracticeRoutine.HIPFIRE_TRACKING),
        KnownGameApp("com.activision.callofduty.shooter", "Call of Duty: Mobile", "FPS / BR", LivePracticeRoutine.CORNER_PRE_AIM),
        KnownGameApp("com.garena.game.codm", "COD Mobile Garena", "FPS / BR", LivePracticeRoutine.CORNER_PRE_AIM),
        KnownGameApp("com.activision.callofduty.warzone", "COD: Warzone Mobile", "Battle Royale", LivePracticeRoutine.RECOIL_CONTROL),
        KnownGameApp("com.netease.newspike", "Blood Strike", "FPS / BR", LivePracticeRoutine.HIPFIRE_TRACKING),
        KnownGameApp("com.proximabeta.mf.uamo", "Arena Breakout", "Extraction FPS", LivePracticeRoutine.CORNER_PRE_AIM),
        KnownGameApp("com.farlightgames.farlight84.gp", "Farlight 84", "Hero Shooter", LivePracticeRoutine.HIPFIRE_TRACKING),
        KnownGameApp("com.axlebolt.standoff2", "Standoff 2", "Tactical FPS", LivePracticeRoutine.CORNER_PRE_AIM),
        KnownGameApp("com.criticalforceentertainment.criticalops", "Critical Ops", "Tactical FPS", LivePracticeRoutine.CORNER_PRE_AIM),
        KnownGameApp("com.pubg.newstate", "NEW STATE Mobile", "Battle Royale", LivePracticeRoutine.RECOIL_CONTROL),
        KnownGameApp("com.proxima.dfm", "Delta Force", "Tactical Shooter", LivePracticeRoutine.RECOIL_CONTROL),
        KnownGameApp("com.sozap.armajet", "Armajet", "Arena Shooter", LivePracticeRoutine.HIPFIRE_TRACKING),
        KnownGameApp("com.alfa.bravo.combatmaster", "Combat Master", "Fast FPS", LivePracticeRoutine.SNIPER_RESET),
        KnownGameApp("com.madfingergames.legends", "Shadowgun Legends", "Sci-Fi FPS", LivePracticeRoutine.HIPFIRE_TRACKING),
        KnownGameApp("com.edkongames.mops", "Modern Ops", "Arena FPS", LivePracticeRoutine.CORNER_PRE_AIM),
        KnownGameApp("com.gamedevltd.wwh", "World War Heroes", "WW2 FPS", LivePracticeRoutine.SNIPER_RESET),
        KnownGameApp("com.xd.t3arena", "T3 Arena", "Hero Shooter", LivePracticeRoutine.HIPFIRE_TRACKING),
        KnownGameApp("com.supercell.brawlstars", "Brawl Stars", "Arena Brawler", LivePracticeRoutine.HIPFIRE_TRACKING),
        KnownGameApp("com.mobile.legends", "Mobile Legends", "MOBA", LivePracticeRoutine.CORNER_PRE_AIM),
        KnownGameApp("com.riotgames.league.wildrift", "Wild Rift", "MOBA", LivePracticeRoutine.CORNER_PRE_AIM),
        KnownGameApp("com.miHoYo.GenshinImpact", "Genshin Impact", "Action RPG", LivePracticeRoutine.CORNER_PRE_AIM),
        KnownGameApp("com.roblox.client", "Roblox", "Sandbox", LivePracticeRoutine.HIPFIRE_TRACKING),
        KnownGameApp("com.mojang.minecraftpe", "Minecraft", "Sandbox", LivePracticeRoutine.CORNER_PRE_AIM)
    )

    private val catalogByPackage = knownShooterCatalog.associateBy { it.packageName }

    private val _sessionState = MutableStateFlow(LivePracticeSessionState())
    val sessionState: StateFlow<LivePracticeSessionState> = _sessionState.asStateFlow()

    /**
     * Play-Policy-compliant game discovery:
     * 1) Checks the declared shooter/game packages in <queries>.
     * 2) Queries launcher activities visible under the manifest LAUNCHER <queries> filter
     *    and keeps apps tagged as ApplicationInfo.CATEGORY_GAME (or FLAG_IS_GAME).
     *    Optionally returns all user-launchable apps when [includeAllLauncherApps] is enabled
     *    so players can manually pick any game whose APK omitted CATEGORY_GAME.
     */
    fun scanInstalledGames(
        context: Context,
        includeAllLauncherApps: Boolean = false
    ): List<ScannedAppInfo> {
        val pm = context.packageManager
        val discovered = linkedMapOf<String, ScannedAppInfo>()

        // Pass 1: Known game catalog
        knownShooterCatalog.forEach { known ->
            if (pm.getLaunchIntentForPackage(known.packageName) != null) {
                discovered[known.packageName] = ScannedAppInfo(
                    packageName = known.packageName,
                    title = known.title,
                    genre = known.genre,
                    isGameCategory = true,
                    suggestedRoutine = known.suggestedRoutine
                )
            }
        }

        // Pass 2: Launcher query for CATEGORY_GAME (and optionally other user apps)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveList = runCatching { pm.queryIntentActivities(launcherIntent, 0) }.getOrDefault(emptyList())

        resolveList.forEach { info ->
            val pkg = info.activityInfo?.packageName ?: return@forEach
            if (pkg == context.packageName || discovered.containsKey(pkg)) return@forEach

            val appInfo = info.activityInfo.applicationInfo
            val isCategoryGame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appInfo.category == ApplicationInfo.CATEGORY_GAME
            } else {
                @Suppress("DEPRECATION")
                (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            }
            val catalogHit = catalogByPackage[pkg]
            val isGame = isCategoryGame || catalogHit != null
            val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0

            if (isGame || (includeAllLauncherApps && !isSystemApp)) {
                val label = info.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrBlank() } ?: pkg
                discovered[pkg] = ScannedAppInfo(
                    packageName = pkg,
                    title = catalogHit?.title ?: label,
                    genre = catalogHit?.genre ?: if (isGame) "Installed Game" else "Launcher App",
                    isGameCategory = isGame,
                    suggestedRoutine = catalogHit?.suggestedRoutine ?: LivePracticeRoutine.CORNER_PRE_AIM
                )
            }
        }

        return discovered.values.sortedWith(
            compareByDescending<ScannedAppInfo> { it.isGameCategory }.thenBy { it.title.lowercase() }
        )
    }

    fun findInstalledGames(context: Context): List<KnownGameApp> =
        scanInstalledGames(context, includeAllLauncherApps = false).map {
            KnownGameApp(
                packageName = it.packageName,
                title = it.title,
                genre = it.genre,
                suggestedRoutine = it.suggestedRoutine
            )
        }

    fun lookupLaunchableAppTitle(context: Context, packageName: String): String? {
        val trimmed = packageName.trim()
        if (trimmed.isEmpty()) return null
        val pm = context.packageManager
        if (pm.getLaunchIntentForPackage(trimmed) == null) return null
        return runCatching {
            val appInfo = pm.getApplicationInfo(trimmed, 0)
            pm.getApplicationLabel(appInfo).toString()
        }.getOrNull() ?: trimmed
    }

    fun loadAppIcon(context: Context, packageName: String): Drawable? =
        runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()

    fun startLivePractice(
        routine: LivePracticeRoutine,
        gameTitle: String,
        gamePackage: String?,
        durationMinutes: Int
    ) {
        val now = System.currentTimeMillis()
        val durationMs = durationMinutes.coerceIn(1, 60) * 60_000L
        _sessionState.value = LivePracticeSessionState(
            isActive = true,
            routine = routine,
            gameTitle = gameTitle,
            gamePackage = gamePackage,
            durationMinutes = durationMinutes,
            startedAtMs = now,
            endsAtMs = now + durationMs
        )
    }

    fun stopLivePractice() {
        _sessionState.value = LivePracticeSessionState()
    }

    fun launchGameOrHome(context: Context, packageName: String?): Boolean {
        val pm = context.packageManager
        if (!packageName.isNullOrBlank()) {
            val launchIntent = pm.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return true
            }
        }
        val playGames = pm.getLaunchIntentForPackage("com.google.android.play.games")
        if (playGames != null) {
            playGames.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching {
                context.startActivity(playGames)
                return true
            }
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(homeIntent)
        return false
    }
}
