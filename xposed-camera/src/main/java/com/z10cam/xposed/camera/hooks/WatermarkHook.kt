package com.z10cam.xposed.camera.hooks

import com.z10cam.xposed.camera.HookContext
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/**
 * Tier 1 Safe Hook: Custom Watermark Studio & Flagship PD2453 Watermark Templates.
 *
 * Verified directly in stock PD2453 VivoCamera 13.0.51.315 DEX:
 * 1. Custom Device Name & Slogan override:
 *    - FeatureConfig.getVivoLogoName() -> custom camera/device model on all watermark frames
 *    - FeatureConfig.getLogoSlogan(boolean) -> custom slogan line
 *    - WatermarkUtils.getLogoLimitName() -> bypasses stock truncation when custom name is set
 *    - WatermarkUtils.generateLogoText(boolean) -> syncs WMLogo.product / title / value fields
 * 2. Flagship Watermark Template Pack (assets verified present in PD2453 APK):
 *    - Appends Humanities, Flagship Border/Master, Color Frame, Signature Video, and
 *      Polaroid Photographic Paper templates into supportWatermarkTmpl()
 *    - Unlocks isSupportThreeColorWatermark() & isSupportWatermarkZEISS()
 */
object WatermarkHook {

    private const val GROUP = "Watermark Studio"

    private val FLAGSHIP_EXTRA_TEMPLATES = listOf(
        "HUMANITIES_PHOTO",
        "BORDER_PHOTO",
        "MASTER_PHOTO",
        "BORDER_BLUE_IMG",
        "COLOR_FRAME_PHOTO",
        "SIGNATURE_VIDEO",
        "POLAROID_PHOTOGRAPHIC_PAPER_NORMAL",
        "POLAROID_PHOTOGRAPHIC_PAPER_TYPE_PUBLIC",
        "POLAROID_PHOTOGRAPHIC_PAPER_TYPE_VINYL",
        "POLAROID_PHOTOGRAPHIC_PAPER_TYPE_CUSTOMIZE",
        "POLAROID_PHOTOGRAPHIC_PAPER_TYPE_NATIONAL_STYLE",
        "POLAROID_PHOTOGRAPHIC_PAPER_TYPE_ANNIVERSARY",
    )

    @Volatile
    private var fieldProduct: Field? = null

    @Volatile
    private var fieldTitle: Field? = null

    @Volatile
    private var fieldValue: Field? = null

    fun apply(ctx: HookContext) {
        val cfg = ctx.config

        if (cfg.watermarkFlagshipTemplates) {
            applyFlagshipTemplates(ctx)
        }

        if (cfg.customWatermarkEnabled) {
            val deviceName = cfg.customWatermarkDevice.trim()
            val slogan = cfg.customWatermarkSlogan.trim()
            if (deviceName.isNotEmpty() || slogan.isNotEmpty()) {
                applyCustomBranding(ctx, deviceName, slogan)
            }
        }
    }

    private fun applyFlagshipTemplates(ctx: HookContext) {
        ctx.hookFeatureConstant(GROUP, "isSupportThreeColorWatermark", true, includeManager = false, deoptimizeCallers = false)
        ctx.hookFeatureConstant(GROUP, "isSupportWatermarkZEISS", true, includeManager = false, deoptimizeCallers = false)
        ctx.hookFeatureConstant(GROUP, "isWMV4NeedShowParameter", true, includeManager = false, deoptimizeCallers = false)

        // Append only WMTmplID enum names that truly exist in this firmware's WMTmplID class
        val tmplEnumClass = ctx.findClassOrNull("com.android.camera.constant.watermark.WMTmplID")
        val validExtras: List<String> = if (tmplEnumClass != null && tmplEnumClass.isEnum) {
            val existingNames = tmplEnumClass.enumConstants
                ?.mapNotNull { (it as? Enum<*>)?.name }
                ?.toHashSet()
                .orEmpty()
            FLAGSHIP_EXTRA_TEMPLATES.filter { existingNames.contains(it) }
        } else {
            FLAGSHIP_EXTRA_TEMPLATES
        }

        if (validExtras.isEmpty()) return

        ctx.hookFeatureIntercept(
            group = GROUP,
            methodName = "supportWatermarkTmpl",
            includeManager = false,
            deoptimizeCallers = false,
            detail = "+${validExtras.size} flagship templates",
        ) { chain ->
            val orig = chain.proceed() as? Array<*>
            val merged = LinkedHashSet<String>()
            orig?.forEach { item -> (item as? String)?.let { merged.add(it) } }
            merged.addAll(validExtras)
            merged.toTypedArray()
        }
    }

    private fun applyCustomBranding(ctx: HookContext, customDevice: String, customSlogan: String) {
        if (customDevice.isNotEmpty()) {
            ctx.hookFeatureConstant(
                group = GROUP,
                methodName = "getVivoLogoName",
                constantValue = customDevice,
                includeManager = false,
                deoptimizeCallers = false,
            )
        }

        if (customSlogan.isNotEmpty()) {
            ctx.hookFeatureConstant(
                group = GROUP,
                methodName = "getLogoSlogan",
                constantValue = customSlogan,
                includeManager = false,
                deoptimizeCallers = false,
            )
        }

        // Hook WatermarkUtils.getLogoLimitName() and generateLogoText(boolean)
        val wmUtilsClass = ctx.findClassOrNull("com.android.camera.utils.watermark.WatermarkUtils") ?: return
        val wmLogoClass = ctx.findClassOrNull("com.android.camera.utils.watermark.WMLogo")
        if (wmLogoClass != null) {
            fieldProduct = runCatching { wmLogoClass.getDeclaredField("product").apply { isAccessible = true } }.getOrNull()
            fieldTitle = runCatching { wmLogoClass.getDeclaredField("title").apply { isAccessible = true } }.getOrNull()
            fieldValue = runCatching { wmLogoClass.getDeclaredField("value").apply { isAccessible = true } }.getOrNull()
        }

        if (customDevice.isNotEmpty()) {
            runCatching {
                val limitMethod = wmUtilsClass.getDeclaredMethod("getLogoLimitName")
                if (!Modifier.isAbstract(limitMethod.modifiers)) {
                    ctx.hookSafe(
                        group = GROUP,
                        targetLabel = "WatermarkUtils.getLogoLimitName",
                        executable = limitMethod,
                        detail = customDevice,
                    ) { customDevice }
                }
            }
        }

        runCatching {
            val genMethod = wmUtilsClass.getDeclaredMethod("generateLogoText", Boolean::class.javaPrimitiveType)
            if (!Modifier.isAbstract(genMethod.modifiers)) {
                ctx.hookSafe(
                    group = GROUP,
                    targetLabel = "WatermarkUtils.generateLogoText",
                    executable = genMethod,
                    detail = listOfNotNull(
                        customDevice.takeIf { it.isNotEmpty() },
                        customSlogan.takeIf { it.isNotEmpty() },
                    ).joinToString(" · "),
                ) { chain ->
                    val logo = chain.proceed() ?: return@hookSafe null
                    runCatching {
                        if (customDevice.isNotEmpty()) {
                            fieldProduct?.set(logo, customDevice)
                        }
                        if (customSlogan.isNotEmpty()) {
                            fieldTitle?.set(logo, customSlogan)
                        }
                        val prod = (fieldProduct?.get(logo) as? String).orEmpty()
                        val title = (fieldTitle?.get(logo) as? String).orEmpty()
                        val full = when {
                            title.isNotEmpty() && prod.isNotEmpty() -> "$title $prod"
                            prod.isNotEmpty() -> prod
                            else -> title
                        }
                        if (full.isNotEmpty()) {
                            fieldValue?.set(logo, full)
                        }
                    }
                    logo
                }
            }
        }
    }
}
