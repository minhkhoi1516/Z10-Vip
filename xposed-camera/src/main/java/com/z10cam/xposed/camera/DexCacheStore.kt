package com.z10cam.xposed.camera

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.lang.reflect.Executable

@Serializable
data class CachedMethodRef(
    val className: String,
    val methodName: String,
    val paramTypes: List<String> = emptyList(),
    val isConstructor: Boolean = false,
)

@Serializable
data class DexCachePayload(
    val schemaVersion: Int = 3,
    val apkKey: String = "",
    val configSignature: String = "",
    val buckets: Map<String, List<CachedMethodRef>> = emptyMap(),
)

/**
 * Lightweight per-APK + per-config JSON cache inside com.android.camera's private files dir.
 * Eliminates loading libdexkit.so (~8-15 MB native RAM & ~180ms cold-start delay) on every
 * subsequent camera launch once method signatures have been resolved.
 */
class DexCacheStore(
    dataDir: String,
    apkPath: String,
    private val configSignature: String,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val cacheFile = File(File(dataDir, "files"), "z10cam_dex_cache_v3.json")
    private val apkKey: String = buildApkKey(apkPath)
    private val buckets: MutableMap<String, List<CachedMethodRef>> = LinkedHashMap()

    @Volatile
    var isLoadedFromDisk: Boolean = false
        private set

    @Volatile
    private var dirty: Boolean = false

    init {
        loadFromDisk()
    }

    fun hasBucket(name: String): Boolean = synchronized(buckets) {
        buckets.containsKey(name)
    }

    fun getBucket(name: String): List<CachedMethodRef>? = synchronized(buckets) {
        buckets[name]
    }

    fun putBucket(name: String, refs: List<CachedMethodRef>) {
        synchronized(buckets) {
            buckets[name] = refs
            dirty = true
        }
    }

    fun flushIfDirty() {
        if (!dirty) return
        val snapshot = synchronized(buckets) {
            dirty = false
            DexCachePayload(
                apkKey = apkKey,
                configSignature = configSignature,
                buckets = LinkedHashMap(buckets),
            )
        }
        runCatching {
            cacheFile.parentFile?.mkdirs()
            val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            tmp.writeText(json.encodeToString(snapshot))
            if (!tmp.renameTo(cacheFile)) {
                cacheFile.writeText(json.encodeToString(snapshot))
                tmp.delete()
            }
        }
    }

    fun clearMemory() {
        synchronized(buckets) {
            buckets.clear()
        }
    }

    private fun loadFromDisk() {
        runCatching {
            if (!cacheFile.exists() || cacheFile.length() > 256 * 1024) return
            val payload = json.decodeFromString<DexCachePayload>(cacheFile.readText())
            if (payload.schemaVersion == 3 &&
                payload.apkKey == apkKey &&
                payload.configSignature == configSignature
            ) {
                synchronized(buckets) {
                    buckets.clear()
                    buckets.putAll(payload.buckets)
                }
                isLoadedFromDisk = true
            }
        }
    }

    companion object {
        private fun buildApkKey(apkPath: String): String {
            val f = File(apkPath)
            return "$apkPath:${f.length()}:${f.lastModified()}"
        }

        fun toRef(executable: Executable): CachedMethodRef = CachedMethodRef(
            className = executable.declaringClass.name,
            methodName = executable.name,
            paramTypes = executable.parameterTypes.map { it.name },
            isConstructor = executable is java.lang.reflect.Constructor<*>,
        )

        fun resolve(ref: CachedMethodRef, classLoader: ClassLoader): Executable? = runCatching {
            val clazz = Class.forName(ref.className, false, classLoader)
            val paramClasses = ref.paramTypes.map { loadParamClass(it, classLoader) }.toTypedArray()
            if (ref.isConstructor) {
                clazz.getDeclaredConstructor(*paramClasses)
            } else {
                clazz.getDeclaredMethod(ref.methodName, *paramClasses)
            }
        }.getOrNull()

        private fun loadParamClass(name: String, classLoader: ClassLoader): Class<*> = when (name) {
            "boolean" -> Boolean::class.javaPrimitiveType!!
            "byte" -> Byte::class.javaPrimitiveType!!
            "char" -> Char::class.javaPrimitiveType!!
            "short" -> Short::class.javaPrimitiveType!!
            "int" -> Int::class.javaPrimitiveType!!
            "long" -> Long::class.javaPrimitiveType!!
            "float" -> Float::class.javaPrimitiveType!!
            "double" -> Double::class.javaPrimitiveType!!
            "void" -> Void.TYPE
            else -> Class.forName(name, false, classLoader)
        }
    }
}
