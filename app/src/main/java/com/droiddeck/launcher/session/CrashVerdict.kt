package com.droiddeck.launcher.session

/** The most likely reason a game died, read from its logs. Ordered by how conclusive the evidence is. */
enum class CrashVerdict(private val evidence: Regex?) {
    GPU_HANG(Regex("""VK_ERROR_DEVICE_LOST|DXGI_ERROR_DEVICE_(?:HUNG|REMOVED)|kgsl.*(?:GPU hang|gpu fault)""", RegexOption.IGNORE_CASE)),
    MEMORY(Regex("""VK_ERROR_OUT_OF_(?:HOST|DEVICE)_MEMORY|Ran out of (?:video )?memory|Out of video memory""", RegexOption.IGNORE_CASE)),
    DRIVER(Regex("""VK_ERROR_(?:INITIALIZATION_FAILED|FEATURE_NOT_PRESENT|EXTENSION_NOT_PRESENT|INCOMPATIBLE_DRIVER)|Failed to create (?:Vulkan|D3D11) device|No adapters found|D3D11 Feature Level""", RegexOption.IGNORE_CASE)),
    GAME(Regex("""EXCEPTION_ACCESS_VIOLATION|Unhandled exception|virtual_setup_exception|LowLevelFatalError|Fatal error[:!]""", RegexOption.IGNORE_CASE)),
    UNKNOWN(null);

    data class Finding(val verdict: CrashVerdict, val line: String = "")

    companion object {
        private const val MAX_LINE = 300

        fun find(lines: Sequence<String>): Finding {
            var best = Finding(UNKNOWN)
            for (line in lines) {
                val hit = entries.firstOrNull { it < best.verdict && it.evidence?.containsMatchIn(line) == true } ?: continue
                best = Finding(hit, line.trim().take(MAX_LINE))
                if (hit == GPU_HANG) break
            }
            return best
        }
    }
}
