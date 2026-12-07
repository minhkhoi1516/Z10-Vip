package com.z10cam.core.util

import android.content.Context
import android.os.Build
import com.z10cam.core.model.DiscoveredFeature
import com.z10cam.core.model.Z10CamConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Modifier

/**
 * Scans the installed VivoCamera APK using DexKit to list FeatureConfig, $$MEAT delegate,
 * and FeatureManager methods across boolean / int / float / String / Enum return types.
 */
object VivoCameraFeatureScanner {

    @Volatile
    private var cachedFeatures: List<DiscoveredFeature>? = null

    suspend fun scanFeatures(
        context: Context,
        forceRefresh: Boolean = false,
    ): Result<List<DiscoveredFeature>> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cachedFeatures?.let { return@withContext Result.success(it) }
        }
        runCatching {
            System.loadLibrary("dexkit")
            val appInfo = context.packageManager.getApplicationInfo(Z10CamConstants.CAMERA_PACKAGE, 0)
            val apkPath = appInfo.sourceDir
            val product = Build.PRODUCT
            val targetClasses = listOf(
                "FeatureConfig" to "com.android.camera.featureconfig.FeatureConfig_meat_$product",
                "FeatureConfigMeat" to "com.android.camera.featureconfig.FeatureConfig_meat_${product}\$\$MEAT",
                "FeatureConfig" to "com.android.camera.featureconfig.FeatureConfig_common",
                "FeatureManager" to "com.android.camera.featureconfig.FeatureManager",
            )

            val discovered = LinkedHashMap<String, DiscoveredFeature>()
            DexKitBridge.create(apkPath).use { bridge ->
                for ((targetTag, fqcn) in targetClasses) {
                    val classData = bridge.getClassData(fqcn) ?: continue
                    for (method in classData.methods) {
                        if (!method.isMethod || Modifier.isStatic(method.modifiers)) continue
                        val name = method.name
                        if (name == "<init>" || name == "<clinit>" || name.startsWith("access$") || name.startsWith("lambda$")) {
                            continue
                        }
                        val retName = method.returnTypeName
                        val mappedType = when {
                            retName == "boolean" -> "boolean"
                            retName == "int" -> "int"
                            retName == "float" -> "float"
                            retName == "java.lang.String" -> "string"
                            retName.contains("EnhanceVersion") || retName.contains("WMVersion") -> "enum"
                            else -> continue
                        }
                        val key = "$targetTag:$name"
                        if (!discovered.containsKey(key)) {
                            discovered[key] = DiscoveredFeature(
                                target = targetTag,
                                className = fqcn.substringAfterLast('.'),
                                methodName = name,
                                returnType = mappedType,
                                paramTypes = method.paramTypeNames.map { it.substringAfterLast('.') },
                            )
                        }
                    }
                }
            }
            val sorted = discovered.values.sortedWith(
                compareBy<DiscoveredFeature> { it.target }.thenBy { it.methodName },
            )
            cachedFeatures = sorted
            sorted
        }
    }
}
