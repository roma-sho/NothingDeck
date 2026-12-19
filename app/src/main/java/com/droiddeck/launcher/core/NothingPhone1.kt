package com.droiddeck.launcher.core

import android.content.Context
import android.os.Build

/** Starting settings for the Nothing Phone (1): Snapdragon 778G+, Adreno 642L, four A78 and four A55 cores. */
object NothingPhone1 {
    private const val APPLIED = "nothingPhone1ProfileV1"
    private const val SYSTEM_SHOCK = "482400"

    /** The A55 cores top out at 1.9 GHz and the A78 cores start at 2.4 GHz. */
    private const val FAST_CORE_GHZ = 2.2

    private val gameDefaults: Map<String, Map<String, String?>> = mapOf(
        SYSTEM_SHOCK to mapOf("DXVK_FRAME_RATE" to "30"),
    )

    fun matches(device: String? = Build.DEVICE, model: String? = Build.MODEL): Boolean =
        device.equals("Spacewar", ignoreCase = true) || model.equals("A063", ignoreCase = true)

    /** Writes the profile once, and only where the user has not chosen a value. */
    fun applyDefaults(context: Context) {
        if (!matches()) return
        val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
        if (prefs.getBoolean(APPLIED, false)) return
        val edit = prefs.edit().putBoolean(APPLIED, true)
        if (!prefs.contains("gpuClockPin")) edit.putBoolean("gpuClockPin", true)
        val cores = fastCores(CpuCores.all.associateWith(CpuCores::maxGhz))
        if (!prefs.contains("gameCpus") && cores.isNotEmpty()) edit.putString("gameCpus", CpuCores.format(cores))
        edit.apply()
    }

    /** Empty when the speeds are unreadable or every core is alike, which leaves games on every core. */
    internal fun fastCores(speeds: Map<Int, Double?>): Set<Int> {
        val fast = speeds.filterValues { it != null && it >= FAST_CORE_GHZ }.keys
        return if (fast.size == speeds.size) emptySet() else fast
    }

    /** [config] with this phone's per-game defaults under the player's own settings. */
    fun withGameDefaults(config: GameEnvironment.Config, phone: Boolean = matches()): GameEnvironment.Config =
        if (!phone) config
        else config.copy(games = config.games + gameDefaults.mapValues { (scope, values) -> values + config.games[scope].orEmpty() })
}
