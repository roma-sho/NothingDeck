package com.droiddeck.launcher.session

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.annotation.StringRes
import com.droiddeck.launcher.R
import com.droiddeck.launcher.core.CpuCores
import com.droiddeck.launcher.core.FileUtils
import com.droiddeck.launcher.core.NothingPhone1
import com.droiddeck.launcher.frontend.Library
import java.io.File
import java.io.RandomAccessFile

/** Adds the crash verdict, GPU state and the game's own Unreal logs to a session folder before it is shared. */
object NothingReport {
    private const val TAG = "NothingReport"
    const val FILE = "nothing-report.txt"
    private const val UNREAL_DIR = "ue4"
    private const val KGSL = "/sys/class/kgsl/kgsl-3d0"
    private const val MAX_COPY = 2L * 1024 * 1024
    private const val MAX_SCAN = 8L * 1024 * 1024
    private const val EXIT_WINDOW_MS = 5L * 60 * 1000
    private val STEAM_LOG = Regex("""steam-(\d+)\.log""")
    private val GAME_FOLDER = Regex(""".*-(\d+)""")
    private val KGSL_NODES = listOf(
        "gpu_model", "gpu_chipid", "gpu_available_frequencies", "max_gpuclk", "gpuclk", "gpu_busy_percentage",
        "temp", "thermal_pwrlevel", "devfreq/governor", "devfreq/min_freq", "devfreq/max_freq",
    )

    /** Runs off the main thread. */
    fun addTo(context: Context, folder: File): CrashVerdict.Finding {
        // Read before this report adds files, which would move the session's end time.
        val ended = SessionLogShare.details(folder).modifiedAt
        runCatching { copyUnrealLogs(context, folder) }.onFailure { Log.w(TAG, "could not copy the game's own logs", it) }
        val finding = find(context, folder, ended)
        runCatching { File(folder, FILE).writeText(text(context, finding)) }.onFailure { Log.w(TAG, "could not write $FILE", it) }
        return finding
    }

    @StringRes
    fun message(verdict: CrashVerdict): Int = when (verdict) {
        CrashVerdict.GPU_HANG -> R.string.nd_verdict_gpu
        CrashVerdict.MEMORY -> R.string.nd_verdict_memory
        CrashVerdict.DRIVER -> R.string.nd_verdict_driver
        CrashVerdict.GAME -> R.string.nd_verdict_game
        CrashVerdict.UNKNOWN -> R.string.nd_verdict_unknown
    }

    private fun find(context: Context, folder: File, ended: Long): CrashVerdict.Finding {
        val logs = folder.walkTopDown().filter { it.isFile && isGameLog(folder, it) }
        val found = logs.map { CrashVerdict.find(tail(it, MAX_SCAN).lineSequence()) }
            .minByOrNull { it.verdict } ?: CrashVerdict.Finding(CrashVerdict.UNKNOWN)
        if (found.verdict == CrashVerdict.GPU_HANG) return found
        return lowMemoryExit(context, ended)?.let { CrashVerdict.Finding(CrashVerdict.MEMORY, it) } ?: found
    }

    internal fun isGameLog(folder: File, file: File): Boolean =
        STEAM_LOG.matches(file.name) || file.parentFile?.name == UNREAL_DIR ||
            (file.name == "session.log" && file.parentFile == folder)

    private fun lowMemoryExit(context: Context, ended: Long): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            context.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(context.packageName, 0, 5)
                .firstOrNull {
                    it.reason == ApplicationExitInfo.REASON_LOW_MEMORY &&
                        it.timestamp in ended - EXIT_WINDOW_MS..ended + EXIT_WINDOW_MS
                }
                ?.let { "Android closed ${it.processName}: LOW_MEMORY" }
        }.getOrNull()
    }

    internal fun appIds(folder: File): Set<Long> = folder.walkTopDown().mapNotNull { file ->
        val match = if (file.isFile) STEAM_LOG.matchEntire(file.name)
            else GAME_FOLDER.matchEntire(file.name)?.takeIf { file.parentFile?.name == "games" }
        match?.groupValues?.get(1)?.toLongOrNull()?.takeIf { it > 0 }
    }.toSet()

    private fun copyUnrealLogs(context: Context, folder: File) {
        val out = File(folder, UNREAL_DIR)
        for (app in appIds(folder)) {
            val local = Library.protonPrefix(context, app)?.let { File(it, "drive_c/users/steamuser/AppData/Local") } ?: continue
            val saved = local.listFiles().orEmpty().map { File(it, "Saved") }.filter { it.isDirectory }
            saved.flatMap { File(it, "Logs").listFiles { f -> f.isFile && f.name.endsWith(".log") }.orEmpty().toList() }
                .sortedByDescending { it.lastModified() }.take(3)
                .forEachIndexed { index, log -> copy(log, File(out, "ue4-$app-$index.log")) }
            saved.flatMap { File(it, "Crashes").listFiles().orEmpty().toList() }
                .map { File(it, "CrashContext.runtime-xml") }.filter { it.isFile }
                .maxByOrNull { it.lastModified() }?.let { copy(it, File(out, "ue4-crash-$app.txt")) }
        }
    }

    private fun copy(source: File, target: File) {
        target.parentFile?.mkdirs()
        target.writeText(tail(source, MAX_COPY))
    }

    internal fun tail(file: File, limit: Long): String = runCatching {
        RandomAccessFile(file, "r").use { input ->
            val from = (input.length() - limit).coerceAtLeast(0)
            input.seek(from)
            val bytes = ByteArray((input.length() - from).toInt())
            input.readFully(bytes)
            // Unreal writes UTF-16 logs when they hold anything beyond ASCII; dropping the zero bytes keeps them searchable.
            String(if (bytes.size > 1 && bytes.count { it == 0.toByte() } > bytes.size / 4) bytes.filter { it != 0.toByte() }.toByteArray() else bytes)
        }
    }.getOrDefault("")

    private fun text(context: Context, finding: CrashVerdict.Finding): String = buildString {
        appendLine("NothingDeck report")
        appendLine("verdict: ${finding.verdict}")
        if (finding.line.isNotEmpty()) appendLine("evidence: ${finding.line}")
        appendLine("phone (1) profile: ${NothingPhone1.matches()}")
        appendLine("game cores: ${CpuCores.restrictionOrEmpty(SessionPrefs.gameCpus(context)).ifEmpty { "every core" }}")
        appendLine("gpu clock held: ${SessionPrefs.gpuClockPin(context)}")
        appendLine("kernel: ${System.getProperty("os.version")}")
        appendLine("cpu ceilings: " + CpuCores.all.joinToString(", ") { "cpu$it ${CpuCores.maxGhz(it) ?: "?"} GHz" })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appendLine("thermal status when shared: ${context.getSystemService(PowerManager::class.java)?.currentThermalStatus}")
        }
        appendLine()
        appendLine("kgsl when shared:")
        KGSL_NODES.forEach { node ->
            appendLine("  $node: ${FileUtils.readString(File(KGSL, node))?.trim()?.ifEmpty { null } ?: "unreadable"}")
        }
    }
}
