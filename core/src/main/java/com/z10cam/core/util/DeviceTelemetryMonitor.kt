package com.z10cam.core.util

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlin.math.abs
import kotlin.math.roundToInt

data class CpuCoreSample(
    val index: Int,
    val curMhz: Int,
    val maxMhz: Int,
) {
    val ratio: Float
        get() = if (maxMhz > 0) (curMhz.toFloat() / maxMhz.toFloat()).coerceIn(0f, 1f) else 0f
}

data class DeviceTelemetrySnapshot(
    val rootMode: Boolean = false,
    val cpuUsagePct: Int = 0,
    val socTempC: Float? = null,
    val cores: List<CpuCoreSample> = emptyList(),
    val gpuUsagePct: Int? = null,
    val gpuClockMhz: Int? = null,
    val gpuMaxMhz: Int? = null,
    val gpuTempC: Float? = null,
    val ramUsedMb: Long = 0L,
    val ramTotalMb: Long = 0L,
    val ramAvailMb: Long = 0L,
    val zramUsedMb: Long = 0L,
    val zramTotalMb: Long = 0L,
    val batteryLevelPct: Int = 0,
    val batteryWatts: Float = 0f,
    val batteryCurrentMa: Float = 0f,
    val batteryVoltageV: Float = 0f,
    val batteryTempC: Float? = null,
    val isCharging: Boolean = false,
    val cpuHistory: List<Float> = emptyList(),
    val gpuHistory: List<Float> = emptyList(),
    val powerHistory: List<Float> = emptyList(),
) {
    val ramUsedPct: Int
        get() = if (ramTotalMb > 0L) ((ramUsedMb * 100f) / ramTotalMb).roundToInt().coerceIn(0, 100) else 0

    val zramUsedPct: Int
        get() = if (zramTotalMb > 0L) ((zramUsedMb * 100f) / zramTotalMb).roundToInt().coerceIn(0, 100) else 0
}

/**
 * Strictly read-only, zero-fork-per-tick hardware telemetry reader (like DevCheck).
 * - Uses ONE persistent `su` stdin/stdout shell with POSIX `read < file` builtins (0 process forks/tick!)
 *   and cleanly destroys it the millisecond the app pauses (`ON_PAUSE`).
 * - Falls back cleanly to direct No-Root Java/Android APIs when root is unavailable.
 * - Never writes files, never modifies sysfs, never logs.
 */
object DeviceTelemetryMonitor {

    private const val MAX_HISTORY = 24
    private const val SENTINEL = "__Z10_TELEM_END__"

    class PersistentSuSession {
        private var proc: Process? = null
        private var writer: BufferedWriter? = null
        private var reader: BufferedReader? = null

        @Synchronized
        fun open(): Boolean {
            if (proc != null && isAlive()) return true
            close()
            return runCatching {
                val p = ProcessBuilder("su").redirectErrorStream(false).start()
                val w = BufferedWriter(OutputStreamWriter(p.outputStream))
                val r = BufferedReader(InputStreamReader(p.inputStream))
                w.write("id -u; echo $SENTINEL\n")
                w.flush()
                var isRoot = false
                while (true) {
                    val line = r.readLine() ?: break
                    if (line == SENTINEL) break
                    if (line.trim() == "0") isRoot = true
                }
                if (isRoot) {
                    proc = p
                    writer = w
                    reader = r
                    true
                } else {
                    runCatching { p.destroyForcibly() }
                    false
                }
            }.getOrDefault(false)
        }

        @Synchronized
        fun exec(cmd: String): String? {
            if (proc == null || !isAlive()) return null
            return runCatching {
                val w = writer ?: return null
                val r = reader ?: return null
                w.write(cmd)
                w.write("\necho $SENTINEL\n")
                w.flush()
                val sb = StringBuilder(512)
                while (true) {
                    val line = r.readLine() ?: return null
                    if (line == SENTINEL) break
                    sb.append(line).append('\n')
                }
                sb.toString()
            }.getOrNull()
        }

        private fun isAlive(): Boolean = runCatching { proc?.isAlive == true }.getOrDefault(false)

        @Synchronized
        fun close() {
            runCatching { writer?.write("exit\n"); writer?.flush() }
            runCatching { writer?.close() }
            runCatching { reader?.close() }
            runCatching { proc?.destroy() }
            writer = null
            reader = null
            proc = null
        }
    }

    class SamplerState {
        var rootChecked: Boolean = false
        var hasRoot: Boolean = false
        var staticInitDone: Boolean = false
        val session: PersistentSuSession = PersistentSuSession()
        val maxMhzByCore: IntArray = IntArray(8)
        var gpuMaxMhz: Int = 0
        var socThermalPath: String? = null
        var gpuThermalPath: String? = null
        var prevCpuTotal: Long = 0L
        var prevCpuIdle: Long = 0L
        val cpuHist: ArrayDeque<Float> = ArrayDeque(MAX_HISTORY)
        val gpuHist: ArrayDeque<Float> = ArrayDeque(MAX_HISTORY)
        val powerHist: ArrayDeque<Float> = ArrayDeque(MAX_HISTORY)

        /** Immediately kills persistent su shell when app leaves RESUMED (0% bg CPU/battery). */
        fun onPause() {
            session.close()
        }
    }

    suspend fun sample(context: Context, state: SamplerState): DeviceTelemetrySnapshot =
        withContext(Dispatchers.IO) {
            if (!state.rootChecked) {
                state.hasRoot = state.session.open()
                state.rootChecked = true
            } else if (state.hasRoot) {
                // Re-open persistent session seamlessly when returning from background
                if (!state.session.open()) {
                    state.hasRoot = false
                }
            }
            if (!state.staticInitDone) {
                initStaticHardwareMeta(state)
                state.staticInitDone = true
            }

            // 1. Battery & Power (always readable without root, zero forks)
            val bat = readBattery(context)

            var ramTotalMb = 0L
            var ramAvailMb = 0L
            var zramTotalMb = 0L
            var zramUsedMb = 0L
            var cpuUsagePct = 0
            var socTempC: Float? = null
            var gpuUsagePct: Int? = null
            var gpuClockMhz: Int? = null
            var gpuTempC: Float? = null
            val cores = ArrayList<CpuCoreSample>(8)

            // 2. Single zero-fork POSIX-builtin read over persistent `su` pipe (if rooted)
            if (state.hasRoot) {
                val socPath = state.socThermalPath
                val gpuPath = state.gpuThermalPath
                val cmd = buildString(640) {
                    append("echo '==STAT=='; read l < /proc/stat 2>/dev/null && echo \"\$l\"\n")
                    append("echo '==FREQ=='\n")
                    for (i in 0 until 8) {
                        append("v=0; read v < /sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq 2>/dev/null; echo \"\$v\"\n")
                    }
                    append("echo '==GPU=='\n")
                    append("v=NA; read v < /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage 2>/dev/null; echo \"\$v\"\n")
                    append("v=NA; read v < /sys/class/kgsl/kgsl-3d0/clock_mhz 2>/dev/null; echo \"\$v\"\n")
                    append("echo '==TEMP=='\n")
                    if (socPath != null) append("v=NA; read v < $socPath 2>/dev/null; echo \"\$v\"\n") else append("echo NA\n")
                    if (gpuPath != null) append("v=NA; read v < $gpuPath 2>/dev/null; echo \"\$v\"\n") else append("echo NA\n")
                    append("echo '==MEM=='\n")
                    append("while read k v _; do case \"\$k\" in MemTotal:|MemAvailable:|SwapTotal:|SwapFree:) echo \"\$k \$v\";; esac; done < /proc/meminfo 2>/dev/null")
                }
                val stdout = state.session.exec(cmd)
                if (!stdout.isNullOrEmpty()) {
                    val sections = parseSections(stdout)
                    val statLine = sections["STAT"]?.firstOrNull().orEmpty()
                    cpuUsagePct = computeCpuPctFromProcStat(statLine, state)

                    val freqLines = sections["FREQ"].orEmpty()
                    for (i in 0 until 8) {
                        val khz = freqLines.getOrNull(i)?.trim()?.toIntOrNull() ?: 0
                        val curMhz = if (khz > 10_000) khz / 1000 else khz
                        val maxMhz = state.maxMhzByCore.getOrElse(i) { 0 }.coerceAtLeast(curMhz)
                        cores.add(CpuCoreSample(i, curMhz, maxMhz))
                    }
                    if (cpuUsagePct <= 0 && cores.isNotEmpty()) {
                        cpuUsagePct = (cores.map { it.ratio }.average() * 100.0).roundToInt().coerceIn(0, 100)
                    }

                    val gpuLines = sections["GPU"].orEmpty()
                    gpuUsagePct = gpuLines.getOrNull(0)?.replace("%", "")?.trim()?.toIntOrNull()?.coerceIn(0, 100)
                    gpuClockMhz = gpuLines.getOrNull(1)?.trim()?.toIntOrNull()

                    val tempLines = sections["TEMP"].orEmpty()
                    socTempC = parseThermalC(tempLines.getOrNull(0))
                    gpuTempC = parseThermalC(tempLines.getOrNull(1))

                    val memMap = parseMemInfo(sections["MEM"].orEmpty())
                    ramTotalMb = (memMap["MemTotal"] ?: 0L) / 1024L
                    ramAvailMb = (memMap["MemAvailable"] ?: 0L) / 1024L
                    val swapTotalKb = memMap["SwapTotal"] ?: 0L
                    val swapFreeKb = memMap["SwapFree"] ?: 0L
                    zramTotalMb = swapTotalKb / 1024L
                    zramUsedMb = ((swapTotalKb - swapFreeKb).coerceAtLeast(0L)) / 1024L
                }
            }

            // 3. No-Root direct file / Android API fallback (zero forks)
            if (cores.isEmpty()) {
                for (i in 0 until 8) {
                    val khz = readSysInt("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq") ?: 0
                    val curMhz = if (khz > 10_000) khz / 1000 else khz
                    val maxMhz = state.maxMhzByCore.getOrElse(i) { 0 }.coerceAtLeast(curMhz)
                    cores.add(CpuCoreSample(i, curMhz, maxMhz))
                }
                val procStat = runCatching { File("/proc/stat").bufferedReader().use { it.readLine() } }.getOrNull().orEmpty()
                cpuUsagePct = computeCpuPctFromProcStat(procStat, state)
                if (cpuUsagePct <= 0 && cores.any { it.maxMhz > 0 }) {
                    cpuUsagePct = (cores.map { it.ratio }.average() * 100.0).roundToInt().coerceIn(0, 100)
                }
            }
            if (gpuUsagePct == null) {
                gpuUsagePct = runCatching {
                    File("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage").readText()
                        .replace("%", "").trim().toIntOrNull()?.coerceIn(0, 100)
                }.getOrNull()
            }
            if (gpuClockMhz == null) {
                gpuClockMhz = readSysInt("/sys/class/kgsl/kgsl-3d0/clock_mhz")
            }
            if (ramTotalMb <= 0L) {
                val memLines = runCatching { File("/proc/meminfo").readLines() }.getOrNull().orEmpty()
                if (memLines.isNotEmpty()) {
                    val memMap = parseMemInfo(memLines)
                    ramTotalMb = (memMap["MemTotal"] ?: 0L) / 1024L
                    ramAvailMb = (memMap["MemAvailable"] ?: 0L) / 1024L
                    val swapTotalKb = memMap["SwapTotal"] ?: 0L
                    val swapFreeKb = memMap["SwapFree"] ?: 0L
                    zramTotalMb = swapTotalKb / 1024L
                    zramUsedMb = ((swapTotalKb - swapFreeKb).coerceAtLeast(0L)) / 1024L
                }
                if (ramTotalMb <= 0L) {
                    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                    val mi = ActivityManager.MemoryInfo()
                    am?.getMemoryInfo(mi)
                    ramTotalMb = mi.totalMem / (1024L * 1024L)
                    ramAvailMb = mi.availMem / (1024L * 1024L)
                }
            }
            val ramUsedMb = (ramTotalMb - ramAvailMb).coerceAtLeast(0L)

            pushHistory(state.cpuHist, cpuUsagePct / 100f)
            pushHistory(state.gpuHist, (gpuUsagePct ?: 0) / 100f)
            pushHistory(state.powerHist, abs(bat.watts))

            DeviceTelemetrySnapshot(
                rootMode = state.hasRoot,
                cpuUsagePct = cpuUsagePct,
                socTempC = socTempC ?: bat.tempC,
                cores = cores,
                gpuUsagePct = gpuUsagePct,
                gpuClockMhz = gpuClockMhz,
                gpuMaxMhz = state.gpuMaxMhz.takeIf { it > 0 },
                gpuTempC = gpuTempC,
                ramUsedMb = ramUsedMb,
                ramTotalMb = ramTotalMb,
                ramAvailMb = ramAvailMb,
                zramUsedMb = zramUsedMb,
                zramTotalMb = zramTotalMb,
                batteryLevelPct = bat.levelPct,
                batteryWatts = bat.watts,
                batteryCurrentMa = bat.currentMa,
                batteryVoltageV = bat.voltageV,
                batteryTempC = bat.tempC,
                isCharging = bat.isCharging,
                cpuHistory = state.cpuHist.toList(),
                gpuHistory = state.gpuHist.toList(),
                powerHistory = state.powerHist.toList(),
            )
        }

    private fun initStaticHardwareMeta(state: SamplerState) {
        if (state.hasRoot) {
            val cmd = buildString(512) {
                append("echo '==MAX=='\n")
                for (i in 0 until 8) {
                    append("v=0; read v < /sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq 2>/dev/null; echo \"\$v\"\n")
                }
                append("echo '==GMAX=='\n")
                append("v=0; read v < /sys/class/kgsl/kgsl-3d0/max_gpuclk 2>/dev/null; echo \"\$v\"\n")
                append("echo '==TZ=='\n")
                append("for z in /sys/class/thermal/thermal_zone*; do t=''; read t < \"\$z/type\" 2>/dev/null; echo \"\$z:\$t\"; done")
            }
            val stdout = state.session.exec(cmd)
            if (!stdout.isNullOrEmpty()) {
                val sec = parseSections(stdout)
                val maxLines = sec["MAX"].orEmpty()
                for (i in 0 until 8) {
                    val khz = maxLines.getOrNull(i)?.trim()?.toIntOrNull() ?: 0
                    state.maxMhzByCore[i] = if (khz > 10_000) khz / 1000 else khz
                }
                val gMaxRaw = sec["GMAX"]?.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                state.gpuMaxMhz = when {
                    gMaxRaw > 10_000_000L -> (gMaxRaw / 1_000_000L).toInt()
                    gMaxRaw > 10_000L -> (gMaxRaw / 1_000L).toInt()
                    else -> gMaxRaw.toInt()
                }
                for (line in sec["TZ"].orEmpty()) {
                    val idx = line.indexOf(':')
                    if (idx <= 0) continue
                    val path = line.substring(0, idx)
                    val type = line.substring(idx + 1).lowercase()
                    if (state.socThermalPath == null &&
                        (type.contains("cpu-0-0") || type.contains("cpuss") || type == "soc" || type.startsWith("cpu"))
                    ) {
                        state.socThermalPath = "$path/temp"
                    }
                    if (state.gpuThermalPath == null && (type.contains("gpuss") || type.startsWith("gpu"))) {
                        state.gpuThermalPath = "$path/temp"
                    }
                }
            }
        } else {
            for (i in 0 until 8) {
                val khz = readSysInt("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq") ?: 0
                state.maxMhzByCore[i] = if (khz > 10_000) khz / 1000 else khz
            }
        }
    }

    private data class BatteryReading(
        val levelPct: Int,
        val watts: Float,
        val currentMa: Float,
        val voltageV: Float,
        val tempC: Float?,
        val isCharging: Boolean,
    )

    private fun readBattery(context: Context): BatteryReading {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val pct = if (level >= 0) (level * 100 / scale).coerceIn(0, 100) else 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltageV = if (voltageMv > 100) voltageMv / 1000f else voltageMv.toFloat()
        val tempRaw = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (tempRaw != Int.MIN_VALUE && tempRaw > 0) tempRaw / 10f else null

        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val rawCurrent = runCatching {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        }.getOrDefault(0)
        val magMa = when {
            rawCurrent == Int.MIN_VALUE -> 0f
            abs(rawCurrent) > 25_000 -> abs(rawCurrent) / 1000f
            else -> abs(rawCurrent).toFloat()
        }
        val signedMa = if (isCharging) magMa else -magMa
        val watts = voltageV * (signedMa / 1000f)
        return BatteryReading(
            levelPct = pct,
            watts = watts,
            currentMa = signedMa,
            voltageV = voltageV,
            tempC = tempC,
            isCharging = isCharging,
        )
    }

    private fun computeCpuPctFromProcStat(line: String, state: SamplerState): Int {
        if (!line.startsWith("cpu ")) return 0
        val parts = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
        if (parts.size < 4) return 0
        val idle = parts[3] + (parts.getOrNull(4) ?: 0L)
        val total = parts.sum()
        val prevT = state.prevCpuTotal
        val prevI = state.prevCpuIdle
        state.prevCpuTotal = total
        state.prevCpuIdle = idle
        if (prevT <= 0L || total <= prevT) return 0
        val dt = total - prevT
        val di = (idle - prevI).coerceAtLeast(0L)
        return (((dt - di).toFloat() / dt.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }

    private fun parseSections(stdout: String): Map<String, List<String>> {
        val out = HashMap<String, MutableList<String>>()
        var cur: MutableList<String>? = null
        stdout.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.startsWith("==") && line.endsWith("==") && line.length > 4) {
                val key = line.substring(2, line.length - 2)
                cur = out.getOrPut(key) { ArrayList() }
            } else if (line.isNotEmpty()) {
                cur?.add(line)
            }
        }
        return out
    }

    private fun parseMemInfo(lines: List<String>): Map<String, Long> {
        val map = HashMap<String, Long>(4)
        for (line in lines) {
            val idx = line.indexOf(':')
            if (idx <= 0) continue
            val key = line.substring(0, idx).trim()
            val num = line.substring(idx + 1).trim().split(' ').firstOrNull()?.toLongOrNull()
            if (num != null) map[key] = num
        }
        return map
    }

    private fun parseThermalC(raw: String?): Float? {
        val v = raw?.trim()?.toFloatOrNull() ?: return null
        val c = when {
            v > 1000f -> v / 1000f
            v > 120f -> v / 10f
            else -> v
        }
        return c.takeIf { it in 5f..115f }
    }

    private fun readSysInt(path: String): Int? = runCatching {
        File(path).readText().trim().toIntOrNull()
    }.getOrNull()

    private fun pushHistory(deque: ArrayDeque<Float>, value: Float) {
        if (deque.size >= MAX_HISTORY) deque.removeFirst()
        deque.addLast(value)
    }
}
