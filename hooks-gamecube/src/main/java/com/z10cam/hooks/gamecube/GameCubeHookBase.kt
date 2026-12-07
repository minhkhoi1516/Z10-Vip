package com.z10cam.hooks.gamecube

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.util.Log
import com.z10cam.core.model.GameCubeConfig
import com.z10cam.core.model.Z10CamConstants
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

object GameCubeBaselineGuard {
    const val TAG = "Z10Vip-Q1"

    const val EXPECTED_VIVO_MODEL = "PD2453"
    const val EXPECTED_DISPLAY_IC_MARKER = "Q1.0"
    const val UNIVERSAL_Q1_GAME_INDEX = 10000

    const val PKG_GAMECUBE = "com.vivo.gamecube"
    const val GAMECUBE_VERSION_CODE = 1401302L
    const val GAMECUBE_SHA256 = "91972c973c67b7065486dbd70c4a75145febcb52c960aff71d2449cd4c3a1bbf"

    const val PKG_GAMEWATCH = "com.vivo.gamewatch"
    const val GAMEWATCH_VERSION_CODE = 250006L
    const val GAMEWATCH_SHA256 = "902de9576abacff3c26536185d76a0b369adca8f50d5b758327b8667952910bc"

    const val PKG_PEM = "com.vivo.pem"
    const val PROC_PEM_OS6 = "com.pemPieProcess"
    const val BACKDROP_AUTHORITY = "com.arya.z10suite.backdrop"

    private val shaCache = ConcurrentHashMap<String, String>()

    fun getSystemProperty(key: String, defaultValue: String = ""): String = runCatching {
        val clazz = Class.forName("android.os.SystemProperties")
        val method = clazz.getMethod("get", String::class.java, String::class.java)
        (method.invoke(null, key, defaultValue) as? String) ?: defaultValue
    }.getOrDefault(defaultValue)

    fun isPd2453Q1(): Boolean {
        val model = getSystemProperty("ro.vivo.product.model")
        val ic = getSystemProperty("persist.vivo.displayic.ver")
        return model.equals(EXPECTED_VIVO_MODEL, ignoreCase = true) &&
            ic.contains(EXPECTED_DISPLAY_IC_MARKER, ignoreCase = true)
    }

    fun computeApkSha256(apkPath: String?): String {
        if (apkPath.isNullOrBlank()) return ""
        shaCache[apkPath]?.let { return it }
        return runCatching {
            val file = File(apkPath)
            if (!file.isFile || !file.canRead()) return ""
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            shaCache[apkPath] = hex
            hex
        }.getOrDefault("")
    }

    fun verifyUserSpaceTarget(
        context: Context,
        targetPkg: String,
        strictSha256: Boolean,
    ): Boolean {
        if (!strictSha256) return true
        val expectedSha = when (targetPkg) {
            PKG_GAMECUBE -> GAMECUBE_SHA256
            PKG_GAMEWATCH -> GAMEWATCH_SHA256
            else -> return true
        }
        val actualSha = runCatching {
            val info = context.packageManager.getPackageInfo(targetPkg, PackageManager.PackageInfoFlags.of(0))
            computeApkSha256(info.applicationInfo?.sourceDir)
        }.getOrDefault("")
        return actualSha.equals(expectedSha, ignoreCase = true)
    }
}

/**
 * Atomic in-RAM config store backed by LSPosed API 102 RemotePreferences.
 * Reading `current()` is a single volatile load (0 ns overhead in hot paths).
 */
class GameCubeLiveConfig(private val module: XposedModule) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val ref = AtomicReference(GameCubeConfig())
    private val listeners = CopyOnWriteArrayList<(GameCubeConfig) -> Unit>()

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
        if (key == null || key == Z10CamConstants.KEY_GAMECUBE_CONFIG_JSON) {
            reloadFrom(sp)
        }
    }

    fun attach() {
        runCatching {
            val remote = module.getRemotePreferences(Z10CamConstants.REMOTE_PREFS_GROUP)
            reloadFrom(remote)
            remote.registerOnSharedPreferenceChangeListener(prefListener)
        }.onFailure { t ->
            module.log(Log.WARN, GameCubeBaselineGuard.TAG, "RemotePrefs unavailable: ${t.message}")
        }
    }

    fun current(): GameCubeConfig = ref.get()

    fun addChangeListener(listener: (GameCubeConfig) -> Unit) {
        listeners.add(listener)
    }

    private fun reloadFrom(sp: SharedPreferences) {
        val raw = runCatching { sp.getString(Z10CamConstants.KEY_GAMECUBE_CONFIG_JSON, null) }.getOrNull()
        val parsed = if (raw.isNullOrBlank()) {
            GameCubeConfig()
        } else {
            runCatching { json.decodeFromString<GameCubeConfig>(raw) }.getOrDefault(GameCubeConfig())
        }
        ref.set(parsed)
        listeners.forEach { runCatching { it(parsed) } }
    }
}

abstract class GameCubeHookGroup(
    val name: String,
    protected val module: XposedModule,
    protected val classLoader: ClassLoader,
    protected val configStore: GameCubeLiveConfig,
) {
    private val handles = ArrayList<XposedInterface.HookHandle>()

    fun install(): Boolean = try {
        if (!preflight()) {
            logWarn("preflight_failed -> skipped cleanly")
            false
        } else {
            onInstall()
            logInfo("installed (${handles.size} hooks)")
            true
        }
    } catch (t: Throwable) {
        rollback()
        logWarn("install_error -> rolled back", t)
        false
    }

    protected abstract fun preflight(): Boolean
    protected abstract fun onInstall()

    protected fun hook(executable: Executable, hooker: XposedInterface.Hooker) {
        val handle = module.hook(executable)
            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
            .intercept(hooker)
        handles.add(handle)
    }

    fun rollback() {
        for (i in handles.indices.reversed()) {
            runCatching { handles.removeAt(i).unhook() }
        }
    }

    protected fun loadClassOrNull(className: String): Class<*>? = runCatching {
        Class.forName(className, false, classLoader)
    }.getOrNull()

    protected fun findMethodOrNull(
        clazz: Class<*>,
        name: String,
        vararg paramTypes: Class<*>,
    ): Method? = runCatching {
        clazz.getDeclaredMethod(name, *paramTypes).apply { isAccessible = true }
    }.getOrNull()

    protected fun findFieldOrNull(clazz: Class<*>, name: String): Field? = runCatching {
        clazz.getDeclaredField(name).apply { isAccessible = true }
    }.getOrNull()

    protected fun findConstructorOrNull(
        clazz: Class<*>,
        vararg paramTypes: Class<*>,
    ): Constructor<*>? = runCatching {
        clazz.getDeclaredConstructor(*paramTypes).apply { isAccessible = true }
    }.getOrNull()

    protected fun logInfo(msg: String) {
        val full = "[$name] $msg"
        runCatching { module.log(Log.INFO, GameCubeBaselineGuard.TAG, full) }
        runCatching { Log.i(GameCubeBaselineGuard.TAG, full) }
    }

    protected fun logWarn(msg: String, t: Throwable? = null) {
        val full = "[$name] $msg"
        runCatching {
            if (t != null) module.log(Log.WARN, GameCubeBaselineGuard.TAG, full, t)
            else module.log(Log.WARN, GameCubeBaselineGuard.TAG, full)
        }
        runCatching {
            if (t != null) Log.w(GameCubeBaselineGuard.TAG, full, t)
            else Log.w(GameCubeBaselineGuard.TAG, full)
        }
    }
}
