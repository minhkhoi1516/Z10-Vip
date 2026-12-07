package com.z10cam.xposed.gallery

import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.z10cam.core.model.GalleryConfig
import com.z10cam.core.model.HookEntryState
import com.z10cam.core.model.HookStatusEntry
import com.z10cam.core.model.HookTelemetryReport
import com.z10cam.core.model.Z10CamConstants
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Lightweight, self-contained execution context for Vivo Album (`com.vivo.gallery`) hooks.
 * Zero DexKit / native memory overhead — every target is resolved directly via ClassLoader
 * and all init buffers are released immediately via [releaseAfterInit].
 */
class GalleryHookContext(
    val xposed: XposedInterface,
    val classLoader: ClassLoader,
    val dataDir: String,
    val config: GalleryConfig,
    val customWatermarkDevice: String,
    val safeModeActive: Boolean,
    val crashCount: Int,
    val lastCrashReason: String,
) {
    val productModel: String = Build.PRODUCT
    private val initStartMs: Long = SystemClock.elapsedRealtime()

    private val entries = CopyOnWriteArrayList<HookStatusEntry>()
    private val logs = CopyOnWriteArrayList<String>()
    private val hookedMethods: MutableSet<Executable> =
        Collections.synchronizedSet(HashSet())

    fun findClassOrNull(fqcn: String): Class<*>? = runCatching {
        Class.forName(fqcn, false, classLoader)
    }.getOrNull()

    fun logInfo(msg: String) {
        appendLog("I", msg)
        runCatching { xposed.log(Log.INFO, Z10CamConstants.LOG_TAG, "[Album] $msg") }
        Log.i(Z10CamConstants.LOG_TAG, "[Album] $msg")
    }

    fun logWarn(msg: String) {
        appendLog("W", msg)
        runCatching { xposed.log(Log.WARN, Z10CamConstants.LOG_TAG, "[Album] $msg") }
        Log.w(Z10CamConstants.LOG_TAG, "[Album] $msg")
    }

    fun logError(msg: String, tr: Throwable? = null) {
        appendLog("E", if (tr != null) "$msg: ${tr.message}" else msg)
        runCatching { xposed.log(Log.ERROR, Z10CamConstants.LOG_TAG, "[Album] $msg", tr) }
        Log.e(Z10CamConstants.LOG_TAG, "[Album] $msg", tr)
    }

    private fun appendLog(level: String, msg: String) {
        val elapsed = SystemClock.elapsedRealtime() - initStartMs
        logs.add("+${elapsed}ms [$level] $msg")
        while (logs.size > MAX_LOG_LINES) {
            logs.removeAt(0)
        }
    }

    fun recordStatus(group: String, target: String, state: HookEntryState, detail: String = "") {
        entries.add(HookStatusEntry(group = group, target = target, state = state, detail = detail))
    }

    fun hookSafe(
        group: String,
        targetLabel: String,
        executable: Executable,
        hookId: String? = null,
        detail: String = "",
        hooker: XposedInterface.Hooker,
    ): Boolean {
        if (!hookedMethods.add(executable)) {
            return true
        }
        return runCatching {
            val builder = xposed.hook(executable)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
            if (hookId != null) {
                builder.setId(hookId)
            }
            builder.intercept(hooker)
            recordStatus(group, targetLabel, HookEntryState.HOOKED, detail)
            true
        }.getOrElse { tr ->
            hookedMethods.remove(executable)
            recordStatus(group, targetLabel, HookEntryState.FAILED, tr.message.orEmpty())
            logError("Hook failed [$group] $targetLabel", tr)
            false
        }
    }

    /**
     * Hooks declared methods matching [methodName] and optional exact [paramCount] / [returnType]
     * to return [constantValue]. Uses [Class.getDeclaredMethods] so private/internal Kotlin object
     * methods are matched reliably alongside public static methods.
     */
    fun hookMethodConstant(
        group: String,
        fqcn: String,
        methodName: String,
        constantValue: Any?,
        paramCount: Int? = null,
        requiredReturnType: Class<*>? = null,
        requiredFirstParam: Class<*>? = null,
    ): Int {
        val clazz = findClassOrNull(fqcn)
        if (clazz == null) {
            recordStatus(group, "${fqcn.substringAfterLast('.')}.$methodName", HookEntryState.SKIPPED, "Class not found")
            return 0
        }
        val declared = runCatching { clazz.declaredMethods }.getOrNull().orEmpty()
        val matched = declared.filter { m -> matches(m, methodName, paramCount, requiredReturnType, requiredFirstParam) }
        if (matched.isEmpty()) {
            recordStatus(group, "${clazz.simpleName}.$methodName", HookEntryState.SKIPPED, "Method not found")
            return 0
        }
        var count = 0
        for (method in matched) {
            val label = "${clazz.simpleName}.${method.name}(${method.parameterCount})"
            if (hookSafe(group, label, method, detail = "-> $constantValue") { _ -> constantValue }) {
                count++
            }
        }
        return count
    }

    private fun matches(
        m: Method,
        methodName: String,
        paramCount: Int?,
        requiredReturnType: Class<*>?,
        requiredFirstParam: Class<*>?,
    ): Boolean {
        if (m.name != methodName) return false
        if (Modifier.isAbstract(m.modifiers)) return false
        if (paramCount != null && m.parameterCount != paramCount) return false
        if (requiredReturnType != null && m.returnType != requiredReturnType) return false
        if (requiredFirstParam != null) {
            if (m.parameterCount == 0 || m.parameterTypes[0] != requiredFirstParam) return false
        }
        return true
    }

    fun buildTelemetryReport(
        galleryVersionName: String,
        galleryVersionCode: Long,
    ): HookTelemetryReport {
        val snapshot = entries.toList()
        return HookTelemetryReport(
            targetPackage = Z10CamConstants.GALLERY_PACKAGE,
            timestampMs = System.currentTimeMillis(),
            cameraVersionName = galleryVersionName,
            cameraVersionCode = galleryVersionCode,
            productModel = productModel,
            hookedCount = snapshot.count { it.state == HookEntryState.HOOKED },
            deoptimizedCount = 0,
            failedCount = snapshot.count { it.state == HookEntryState.FAILED },
            safeModeActive = safeModeActive,
            crashCount = crashCount,
            lastCrashReason = lastCrashReason,
            entries = snapshot,
            logs = logs.toList(),
        )
    }

    fun releaseAfterInit() {
        entries.clear()
        logs.clear()
        hookedMethods.clear()
    }

    companion object {
        private const val MAX_LOG_LINES = 120
    }
}
