package com.z10cam.hooks.origin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.z10cam.core.model.OriginSystemConfig
import com.z10cam.core.model.Z10CamConstants
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import kotlinx.serialization.json.Json
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Atomic in-RAM config store for `:hooks-origin` backed by LSPosed API 102 RemotePreferences.
 * Hot-path reads (`current()`) are a single volatile load with ZERO IPC and ZERO allocation.
 */
class OriginLiveConfig(private val module: XposedModule) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val ref = AtomicReference(OriginSystemConfig())
    private val listeners = CopyOnWriteArrayList<(OriginSystemConfig) -> Unit>()

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
        if (key == null || key == Z10CamConstants.KEY_ORIGIN_CONFIG_JSON) {
            reloadFrom(sp)
        }
    }

    fun attach() {
        runCatching {
            val remote = module.getRemotePreferences(Z10CamConstants.REMOTE_PREFS_GROUP)
            reloadFrom(remote)
            remote.registerOnSharedPreferenceChangeListener(prefListener)
        }.onFailure { t ->
            module.log(Log.WARN, TAG, "RemotePrefs unavailable: ${t.message}")
        }
    }

    fun current(): OriginSystemConfig = ref.get()

    fun addChangeListener(listener: (OriginSystemConfig) -> Unit) {
        listeners.add(listener)
    }

    private fun reloadFrom(sp: SharedPreferences) {
        val raw = runCatching { sp.getString(Z10CamConstants.KEY_ORIGIN_CONFIG_JSON, null) }.getOrNull()
        val parsed = if (raw.isNullOrBlank()) {
            OriginSystemConfig()
        } else {
            runCatching { json.decodeFromString<OriginSystemConfig>(raw) }.getOrDefault(OriginSystemConfig())
        }
        ref.set(parsed)
        OriginConfigHolder.publish(parsed)
        listeners.forEach { runCatching { it(parsed) } }
    }

    companion object {
        const val TAG = "Z10Vip-Origin"
    }
}

/**
 * Process-global static accessor for exact 1:1 ported Java hooks (Perspective, MilkyWave, NeOrigin).
 */
object OriginConfigHolder {
    private val currentRef = AtomicReference(OriginSystemConfig())
    private val listeners = CopyOnWriteArrayList<Runnable>()

    @JvmStatic
    fun current(): OriginSystemConfig = currentRef.get()

    @JvmStatic
    fun publish(cfg: OriginSystemConfig) {
        currentRef.set(cfg)
        listeners.forEach { runCatching { it.run() } }
    }

    @JvmStatic
    fun addListener(r: Runnable) {
        listeners.add(r)
    }
}

/**
 * Shared SystemUI power/lockscreen state tracker:
 * ONE receiver for the entire `com.android.systemui` process so Origin Island animations,
 * MilkyWave audio visualizer, and Perspective 3D gyroscope ALL halt at 0ms on SCREEN_OFF!
 */
object SystemUiPowerState {
    @Volatile
    var isScreenOn: Boolean = true
        private set

    @Volatile
    var isKeyguardShowing: Boolean = false
        private set

    private val registered = AtomicBoolean(false)
    private val listeners = CopyOnWriteArrayList<(screenOn: Boolean, keyguard: Boolean) -> Unit>()

    fun ensureRegistered(context: Context) {
        if (!registered.compareAndSet(false, true)) return
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null) isScreenOn = pm.isInteractive
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    when (intent?.action) {
                        Intent.ACTION_SCREEN_OFF -> {
                            isScreenOn = false
                            isKeyguardShowing = true
                            notifyListeners()
                        }
                        Intent.ACTION_SCREEN_ON -> {
                            isScreenOn = true
                            notifyListeners()
                        }
                        Intent.ACTION_USER_PRESENT -> {
                            isScreenOn = true
                            isKeyguardShowing = false
                            notifyListeners()
                        }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(receiver, filter)
            }
        }
    }

    fun updateKeyguardVisible(showing: Boolean) {
        if (isKeyguardShowing != showing) {
            isKeyguardShowing = showing
            notifyListeners()
        }
    }

    fun addListener(listener: (screenOn: Boolean, keyguard: Boolean) -> Unit) {
        listeners.add(listener)
    }

    private fun notifyListeners() {
        val screen = isScreenOn
        val kg = isKeyguardShowing
        listeners.forEach { runCatching { it(screen, kg) } }
    }
}

/**
 * ANTI-LAG ARCHITECTURE FOR ORIGINOS 6 SYSTEMUI:
 * Instead of 6 separate modules each permanently hooking `ClassLoader.loadClass` forever,
 * Z10 Vip installs ONE unified watcher that captures `com.vivo.systemuiplugin`'s ClassLoader
 * ONCE, dispatches all registered plugin hook groups, and IMMEDIATELY `unhook()`s
 * `ClassLoader.loadClass` so runtime overhead drops to LITERALLY ZERO!
 */
object SystemUiPluginWatcher {
    private val capturedLoader = AtomicReference<ClassLoader?>(null)
    private val callbacks = CopyOnWriteArrayList<(ClassLoader) -> Unit>()
    private val watcherInstalled = AtomicBoolean(false)
    @Volatile
    private var loadClassHandle: XposedInterface.HookHandle? = null

    fun onPluginClassLoaderReady(
        module: XposedModule,
        hostClassLoader: ClassLoader,
        callback: (ClassLoader) -> Unit,
    ) {
        callbacks.add(callback)
        val existing = capturedLoader.get()
        if (existing != null) {
            runCatching { callback(existing) }
            return
        }

        // Fast check: maybe hostClassLoader already sees com.vivo.systemuiplugin classes directly
        if (canLoadPluginMarker(hostClassLoader)) {
            dispatchCaptured(hostClassLoader)
            return
        }

        if (!watcherInstalled.compareAndSet(false, true)) return

        runCatching {
            val loadClassMethod = ClassLoader::class.java.getDeclaredMethod(
                "loadClass",
                String::class.java,
                Boolean::class.javaPrimitiveType,
            )
            loadClassHandle = module.hook(loadClassMethod)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val name = chain.getArg(0) as? String
                    val result = chain.proceed()
                    if (capturedLoader.get() == null && name != null &&
                        (name.startsWith("com.vivo.systemuiplugin.") || name.startsWith("com.vivo.island."))
                    ) {
                        val cls = result as? Class<*>
                        val cl = cls?.classLoader
                        if (cl != null && cl !== ClassLoader.getSystemClassLoader()) {
                            dispatchCaptured(cl)
                        }
                    }
                    result
                }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "PluginWatcher hook failed: ${t.message}")
        }
    }

    private fun canLoadPluginMarker(cl: ClassLoader): Boolean {
        val markers = arrayOf(
            "com.vivo.island.animation.ContainerAnimatorCommon",
            "com.vivo.systemuiplugin.systemui.statusbar.globalactions.VivoShutdownActionDialog",
            "com.vivo.systemuiplugin.keyguard.time.container.TimeContainer",
            "com.vivo.systemuiplugin.keyguard.legacy.keyguard.views.keyguardstyleos5.KeyguardOsView",
        )
        return markers.any { name ->
            runCatching { Class.forName(name, false, cl); true }.getOrDefault(false)
        }
    }

    private fun dispatchCaptured(cl: ClassLoader) {
        if (!capturedLoader.compareAndSet(null, cl)) return
        // Immediately unhook ClassLoader.loadClass -> ZERO ongoing CPU overhead in SystemUI!
        val h = loadClassHandle
        loadClassHandle = null
        runCatching { h?.unhook() }
        callbacks.forEach { cb ->
            runCatching { cb(cl) }
        }
    }
}

/**
 * Same zero-overhead pattern as [SystemUiPluginWatcher], but for the Control Center music card
 * plugin (`com.vivo.musicmixcard`). It is a separate APK loaded by SystemUI's plugin manager, so it
 * has its own ClassLoader. We capture it once and immediately unhook `ClassLoader.loadClass`.
 */
object MusicMixCardWatcher {
    private val capturedLoader = AtomicReference<ClassLoader?>(null)
    private val callbacks = CopyOnWriteArrayList<(ClassLoader) -> Unit>()
    private val watcherInstalled = AtomicBoolean(false)

    @Volatile
    private var loadClassHandle: XposedInterface.HookHandle? = null

    fun onPluginClassLoaderReady(
        module: XposedModule,
        hostClassLoader: ClassLoader,
        callback: (ClassLoader) -> Unit,
    ) {
        callbacks.add(callback)
        val existing = capturedLoader.get()
        if (existing != null) {
            runCatching { callback(existing) }
            return
        }

        if (canLoadMarker(hostClassLoader)) {
            dispatchCaptured(hostClassLoader)
            return
        }

        if (!watcherInstalled.compareAndSet(false, true)) return

        runCatching {
            val loadClassMethod = ClassLoader::class.java.getDeclaredMethod(
                "loadClass",
                String::class.java,
                Boolean::class.javaPrimitiveType,
            )
            loadClassHandle = module.hook(loadClassMethod)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val name = chain.getArg(0) as? String
                    val result = chain.proceed()
                    if (capturedLoader.get() == null && name != null &&
                        name.startsWith("com.vivo.musicmixcard.")
                    ) {
                        val cls = result as? Class<*>
                        val cl = cls?.classLoader
                        if (cl != null && cl !== ClassLoader.getSystemClassLoader()) {
                            dispatchCaptured(cl)
                        }
                    }
                    result
                }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "MusicMixCardWatcher hook failed: ${t.message}")
        }
    }

    private fun canLoadMarker(cl: ClassLoader): Boolean {
        return runCatching { Class.forName("com.vivo.musicmixcard.CCMUiPlugin", false, cl); true }
            .getOrDefault(false)
    }

    private fun dispatchCaptured(cl: ClassLoader) {
        if (!capturedLoader.compareAndSet(null, cl)) return
        val h = loadClassHandle
        loadClassHandle = null
        runCatching { h?.unhook() }
        callbacks.forEach { cb ->
            runCatching { cb(cl) }
        }
    }
}

abstract class OriginHookGroup(
    val name: String,
    protected val module: XposedModule,
    protected val classLoader: ClassLoader,
    protected val configStore: OriginLiveConfig,
) {
    private val handles = ArrayList<XposedInterface.HookHandle>()

    fun install(): Boolean = try {
        if (!preflight()) {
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

    protected fun loadClassOrNull(className: String, cl: ClassLoader = classLoader): Class<*>? = runCatching {
        Class.forName(className, false, cl)
    }.getOrNull()

    protected fun findMethodOrNull(
        clazz: Class<*>,
        name: String,
        vararg paramTypes: Class<*>,
    ): Method? = runCatching {
        clazz.getDeclaredMethod(name, *paramTypes).apply { isAccessible = true }
    }.getOrNull()

    protected fun findMethodsByName(clazz: Class<*>, name: String): List<Method> =
        clazz.declaredMethods.filter { it.name == name }.onEach { it.isAccessible = true }

    protected fun findFieldRecursive(clazz: Class<*>, name: String): Field? {
        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            val f = runCatching { cur.getDeclaredField(name).apply { isAccessible = true } }.getOrNull()
            if (f != null) return f
            cur = cur.superclass
        }
        return null
    }

    protected fun findConstructorOrNull(clazz: Class<*>, vararg paramTypes: Class<*>): Constructor<*>? = runCatching {
        clazz.getDeclaredConstructor(*paramTypes).apply { isAccessible = true }
    }.getOrNull()

    protected fun logInfo(msg: String) {
        val full = "[$name] $msg"
        runCatching { module.log(Log.INFO, OriginLiveConfig.TAG, full) }
    }

    protected fun logWarn(msg: String, t: Throwable? = null) {
        val full = "[$name] $msg"
        runCatching {
            if (t != null) module.log(Log.WARN, OriginLiveConfig.TAG, full, t)
            else module.log(Log.WARN, OriginLiveConfig.TAG, full)
        }
    }
}
