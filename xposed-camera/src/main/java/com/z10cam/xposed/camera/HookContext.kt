package com.z10cam.xposed.camera

import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.z10cam.core.model.CameraConfig
import com.z10cam.core.model.HookEntryState
import com.z10cam.core.model.HookStatusEntry
import com.z10cam.core.model.HookTelemetryReport
import com.z10cam.core.model.Z10CamConstants
import io.github.libxposed.api.XposedInterface
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Executable
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Shared execution context for all modular VivoCamera hooks.
 * Engineered for minimal RAM & zero memory leaks:
 * - Caches DexKit lookups on disk via [DexCacheStore] so normal boots never load libdexkit.so.
 * - Releases all reflection/log/status buffers immediately via [releaseAfterInit] once hooks are installed.
 */
class HookContext(
    val xposed: XposedInterface,
    val classLoader: ClassLoader,
    val apkPath: String,
    val dataDir: String,
    val config: CameraConfig,
    val safeModeActive: Boolean,
    val crashCount: Int,
    val lastCrashReason: String,
    val customLutPngB64: String? = null,
) {
    val productModel: String = Build.PRODUCT
    val dexCache = DexCacheStore(dataDir, apkPath, config.dexCacheSignature())
    private val initStartMs: Long = SystemClock.elapsedRealtime()

    private val entries = CopyOnWriteArrayList<HookStatusEntry>()
    private val logs = CopyOnWriteArrayList<String>()
    private val hookedMethods: MutableSet<Executable> =
        Collections.synchronizedSet(HashSet())
    private val deoptimizedMethods: MutableSet<Executable> =
        Collections.synchronizedSet(HashSet())
    private val pendingDeoptTargets: MutableSet<String> =
        Collections.synchronizedSet(LinkedHashSet())

    @Volatile
    private var dexKitBridge: DexKitBridge? = null

    @Volatile
    private var dexKitUnavailable: Boolean = false

    val featureConfigProductClass: Class<*>? by lazy {
        findClassOrNull("com.android.camera.featureconfig.FeatureConfig_meat_$productModel")
    }

    val featureConfigMeatDelegateClass: Class<*>? by lazy {
        findClassOrNull("com.android.camera.featureconfig.FeatureConfig_meat_${productModel}\$\$MEAT")
    }

    val featureConfigMeatBaseClass: Class<*>? by lazy {
        findClassOrNull("com.android.camera.featureconfig.configuration.loader.FeatureConfig_MEAT")
    }

    val featureConfigCommonClass: Class<*>? by lazy {
        findClassOrNull("com.android.camera.featureconfig.FeatureConfig_common")
    }

    val featureManagerClass: Class<*>? by lazy {
        findClassOrNull("com.android.camera.featureconfig.FeatureManager")
    }

    val allFeatureConfigClasses: List<Class<*>> by lazy {
        listOfNotNull(
            featureConfigProductClass,
            featureConfigMeatDelegateClass,
            featureConfigMeatBaseClass,
            featureConfigCommonClass,
        ).distinct()
    }

    fun findClassOrNull(fqcn: String): Class<*>? = runCatching {
        Class.forName(fqcn, false, classLoader)
    }.getOrNull()

    fun logInfo(msg: String) {
        appendLog("I", msg)
        runCatching { xposed.log(Log.INFO, Z10CamConstants.LOG_TAG, msg) }
        Log.i(Z10CamConstants.LOG_TAG, msg)
    }

    fun logWarn(msg: String) {
        appendLog("W", msg)
        runCatching { xposed.log(Log.WARN, Z10CamConstants.LOG_TAG, msg) }
        Log.w(Z10CamConstants.LOG_TAG, msg)
    }

    fun logError(msg: String, tr: Throwable? = null) {
        appendLog("E", if (tr != null) "$msg: ${tr.message}" else msg)
        runCatching { xposed.log(Log.ERROR, Z10CamConstants.LOG_TAG, msg, tr) }
        Log.e(Z10CamConstants.LOG_TAG, msg, tr)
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

    fun queueDeoptMethodName(methodName: String) {
        pendingDeoptTargets.add(methodName)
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

    fun deoptimizeSafe(group: String, targetLabel: String, executable: Executable): Boolean {
        if (!deoptimizedMethods.add(executable)) return false
        return runCatching {
            val ok = xposed.deoptimize(executable)
            if (ok) {
                recordStatus(group, targetLabel, HookEntryState.DEOPTIMIZED, "ART deoptimized")
            }
            ok
        }.getOrDefault(false)
    }

    fun hookFeatureConstant(
        group: String,
        methodName: String,
        constantValue: Any?,
        includeManager: Boolean = false,
        deoptimizeCallers: Boolean = true,
    ): Int {
        val classes = buildList {
            addAll(allFeatureConfigClasses)
            if (includeManager) featureManagerClass?.let { add(it) }
        }
        var count = 0
        for (clazz in classes) {
            val declared = runCatching { clazz.declaredMethods }.getOrNull() ?: continue
            for (method in declared) {
                if (method.name != methodName) continue
                if (Modifier.isAbstract(method.modifiers)) continue
                val ok = hookSafe(
                    group = group,
                    targetLabel = "${clazz.simpleName}.$methodName",
                    executable = method,
                    detail = "-> $constantValue",
                ) { _ -> constantValue }
                if (ok) count++
            }
        }
        if (count > 0 && deoptimizeCallers) {
            queueDeoptMethodName(methodName)
        } else if (count == 0) {
            recordStatus(group, methodName, HookEntryState.SKIPPED, "Method not found")
        }
        return count
    }

    fun hookFeatureIntercept(
        group: String,
        methodName: String,
        includeManager: Boolean = false,
        deoptimizeCallers: Boolean = false,
        detail: String = "custom",
        hooker: XposedInterface.Hooker,
    ): Int {
        val classes = buildList {
            addAll(allFeatureConfigClasses)
            if (includeManager) featureManagerClass?.let { add(it) }
        }
        var count = 0
        for (clazz in classes) {
            val declared = runCatching { clazz.declaredMethods }.getOrNull() ?: continue
            for (method in declared) {
                if (method.name != methodName) continue
                if (Modifier.isAbstract(method.modifiers)) continue
                val ok = hookSafe(
                    group = group,
                    targetLabel = "${clazz.simpleName}.$methodName",
                    executable = method,
                    detail = detail,
                    hooker = hooker,
                )
                if (ok) count++
            }
        }
        if (count > 0 && deoptimizeCallers) {
            queueDeoptMethodName(methodName)
        } else if (count == 0) {
            recordStatus(group, methodName, HookEntryState.SKIPPED, "Method not found")
        }
        return count
    }

    /**
     * Resolves a list of methods via [DexCacheStore] first; only loads libdexkit.so on cache miss.
     */
    fun resolveCachedOrDexKit(
        bucketName: String,
        scan: (DexKitBridge) -> List<Executable>,
    ): List<Executable> {
        dexCache.getBucket(bucketName)?.let { cachedRefs ->
            return cachedRefs.mapNotNull { DexCacheStore.resolve(it, classLoader) }
        }
        val bridge = getDexKit() ?: return emptyList()
        val found = runCatching { scan(bridge) }.getOrDefault(emptyList())
        dexCache.putBucket(bucketName, found.map { DexCacheStore.toRef(it) })
        return found
    }

    fun getDexKit(): DexKitBridge? {
        if (dexKitUnavailable) return null
        dexKitBridge?.let { return it }
        return synchronized(this) {
            if (dexKitUnavailable) return null
            dexKitBridge?.let { return it }
            runCatching {
                System.loadLibrary("dexkit")
                DexKitBridge.create(apkPath).also { dexKitBridge = it }
            }.getOrElse { tr ->
                dexKitUnavailable = true
                logWarn("DexKit unavailable in hooked process: ${tr.message}")
                null
            }
        }
    }

    /**
     * Resolves COLD config/init callers of queued getters via DexCacheStore (0ms cached) or DexKit,
     * then calls XposedInterface.deoptimize() so Android 16 ART AOT inlining cannot bypass hooks.
     *
     * CRITICAL FOR ZERO CAMERA LAG: Strictly skips hot per-frame preview/draw/render/touch/detect
     * methods so ART keeps all viewfinder & zoom-animation loops compiled in native ARM64!
     */
    fun flushCallerDeoptimizations() {
        val targets = pendingDeoptTargets.toList()
        if (targets.isEmpty()) return

        val callers = resolveCachedOrDexKit(BUCKET_DEOPT_CALLERS) { bridge ->
            val resolved = ArrayList<Executable>(20)
            val seen = HashSet<Executable>()
            val maxTotal = 20
            for (methodName in targets) {
                if (resolved.size >= maxTotal) break
                val found = bridge.findMethod {
                    searchPackages("com.android.camera")
                    matcher {
                        addInvoke {
                            name = methodName
                        }
                    }
                }
                var perMethod = 0
                for (caller in found) {
                    if (perMethod >= 4 || resolved.size >= maxTotal) break
                    if (caller.className.startsWith("com.android.camera.featureconfig.FeatureConfig_")) continue
                    if (isHotRuntimePath(caller.className, caller.name)) continue
                    val executable: Executable? = runCatching {
                        if (caller.isConstructor) {
                            caller.getConstructorInstance(classLoader)
                        } else {
                            caller.getMethodInstance(classLoader)
                        }
                    }.getOrNull()
                    if (executable != null && !Modifier.isAbstract(executable.modifiers) && seen.add(executable)) {
                        resolved.add(executable)
                        perMethod++
                    }
                }
            }
            resolved
        }

        var totalDeopt = 0
        for (executable in callers) {
            val label = "${executable.declaringClass.simpleName}.${executable.name}"
            if (deoptimizeSafe("ART-Deopt", label, executable)) {
                totalDeopt++
            }
        }
        val source = if (dexCache.isLoadedFromDisk) "cache" else "dexkit"
        logInfo("ART deopt ($source): $totalDeopt cold callers across ${targets.size} getters")
    }

    private fun isHotRuntimePath(className: String, methodName: String): Boolean {
        val cn = className.lowercase()
        val mn = methodName.lowercase()
        // Never drop per-frame render, preview, draw, touch, zoom-ruler, or real-time detection loops to interpreter
        if (mn.contains("draw") || mn.contains("render") || mn.contains("frame") ||
            mn.contains("previewparam") || mn.contains("detect") || mn.contains("touch") ||
            mn.contains("gesture") || mn.contains("scroll") || mn.contains("animate") ||
            mn.contains("oncapture") || mn.contains("process") || mn.contains("calculate") ||
            mn == "update" || mn == "run" || mn == "onmeasure" || mn == "onlayout"
        ) {
            return true
        }
        if (cn.contains("render") || cn.contains("shader") || cn.contains("gl") ||
            cn.contains("zoomcirclebutton") || cn.contains("zoomscrollruler") ||
            cn.contains("animator") || cn.contains("gesture") || cn.contains("previewdetect")
        ) {
            return true
        }
        return false
    }

    fun closeDexKit() {
        dexCache.flushIfDirty()
        synchronized(this) {
            runCatching { dexKitBridge?.close() }
            dexKitBridge = null
        }
    }

    fun buildTelemetryReport(
        cameraVersionName: String,
        cameraVersionCode: Long,
    ): HookTelemetryReport {
        val snapshot = entries.toList()
        return HookTelemetryReport(
            timestampMs = System.currentTimeMillis(),
            cameraVersionName = cameraVersionName,
            cameraVersionCode = cameraVersionCode,
            productModel = productModel,
            hookedCount = snapshot.count { it.state == HookEntryState.HOOKED },
            deoptimizedCount = snapshot.count { it.state == HookEntryState.DEOPTIMIZED },
            failedCount = snapshot.count { it.state == HookEntryState.FAILED },
            safeModeActive = safeModeActive,
            crashCount = crashCount,
            lastCrashReason = lastCrashReason,
            entries = snapshot,
            logs = logs.toList(),
        )
    }

    /**
     * Releases all initialization-only collections so the camera process retains zero memory overhead.
     */
    fun releaseAfterInit() {
        closeDexKit()
        dexCache.clearMemory()
        entries.clear()
        logs.clear()
        hookedMethods.clear()
        deoptimizedMethods.clear()
        pendingDeoptTargets.clear()
    }

    companion object {
        private const val MAX_LOG_LINES = 160
        private const val BUCKET_DEOPT_CALLERS = "art_deopt_callers"
    }
}
