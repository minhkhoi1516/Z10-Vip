package com.z10cam.hooks.gamecube.gamecube

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.SurfaceTexture
import android.graphics.SweepGradient
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import com.z10cam.core.model.GameCubeConfig
import com.z10cam.core.model.GameSidebarAppearanceConfig
import com.z10cam.core.model.GameSidebarMode
import com.z10cam.core.util.MediaBackdropStore
import com.z10cam.hooks.gamecube.GameCubeHookGroup
import com.z10cam.hooks.gamecube.GameCubeLiveConfig
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Z10 Vip GameCube Sidebar Appearance v2 for OriginOS 6 (PD2453 · 14.0.13.02_de).
 *
 * CRITICAL FIRST-TAB FIX (diagnosed from live Screenrecording + GameCube decompilation):
 * - Previously only `expandpage.window.a.G()` (which is `onPageFinishing`!) was hooked, so the
 *   very first tab inflated by `expandpage.window.d.e()` / `b.e()` kept its opaque dark panel
 *   background until the user switched to a 2nd tab!
 * - Now hooks:
 *   1. `expandpage.window.d.e(LAUNCHMODE, View, float)` (page view attach into `edv_edge_window_panel`)
 *   2. `expandpage.window.a.O()` & `a.R(View)` (page inflation & content view attachment)
 *   3. `NewEdgeGameModeView.u(int)` (`onExpanded`) & `j(EdgeMode, boolean)` (orientation re-inflate)
 *   4. Synchronous `OnHierarchyChangeListener` on `edv_edge_window_panel` -> strips opaque page
 *      backgrounds BEFORE frame 1 is even drawn!
 *   5. `videoClip.addOnLayoutChangeListener` + immediate `applyVideoLayout()` on `bind()` so
 *      MP4 videos never stay trapped at 1x1 before the first tab switch!
 *
 * PLUS GameCube 0.1.42 + Z10 Vip Visual Upgrades:
 * - Linear & Mesh Gradients on Glass mode + Brightness/Contrast/Saturation ColorMatrix on Media
 * - Animated Glowing Borders (Solid, RGB Loop, Cyber Plasma, Sakura Breeze, Breathing Gold)
 *   that auto-pause at 0% GPU/CPU the instant the sidebar collapses!
 */
class GameSidebarAppearanceGroup(
    module: XposedModule,
    classLoader: ClassLoader,
    configStore: GameCubeLiveConfig,
) : GameCubeHookGroup("GameSidebarAppearance", module, classLoader, configStore) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val decodePool: ExecutorService = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "z10vip-gc-backdrop").apply { isDaemon = true }
    }

    private val trackedRoots = Collections.newSetFromMap(WeakHashMap<View, Boolean>())
    private val installedSurfaces = WeakHashMap<ViewGroup, SurfaceHolder>()
    private val hierarchyWatchedPanels = Collections.newSetFromMap(WeakHashMap<ViewGroup, Boolean>())
    private val savedSubBgs = WeakHashMap<View, SavedBg>()

    @Volatile
    private var clearIdCache: IntArray? = null
    @Volatile
    private var dockIdCache: IntArray? = null
    @Volatile
    private var panelIdCache: IntArray? = null
    @Volatile
    private var expandPanelId: Int = 0
    @Volatile
    private var sidebarExpanded = false

    private var mOnAttached: Method? = null
    private var mOnDetached: Method? = null
    private var mSetContainerBg: Method? = null
    private var mOnExpandedU: Method? = null
    private var mHandleModeJ: Method? = null
    private var mSetState: Method? = null
    private var mGetState: Method? = null
    private var mDockE0: Method? = null
    private var mDockW: Method? = null
    private var mExpandPageA: Method? = null
    private var mBaseEdgeI: Method? = null
    private var mBaseDockCallbackB: Method? = null
    private var fBaseDockCallbackView: Field? = null
    private var mPageInflateO: Method? = null
    private var mPageAttachContentR: Method? = null
    private var mPageFinishG: Method? = null
    private var mPageGetViewA: Method? = null
    private var mContainerAddPageE: Method? = null
    private var mStarterStartE: Method? = null

    private data class SavedBg(
        val background: Drawable?,
        val foreground: Drawable?,
    )

    private class SurfaceHolder(
        val overlayView: View,
        val borderView: AnimatedBorderOverlayView?,
        val originalBg: Drawable?,
        val mediaView: BackdropMediaView?,
        val glassDrawable: FrostedGlassDrawable?,
    )

    override fun preflight(): Boolean {
        val newEdgeCls = loadClassOrNull(CLS_NEW_EDGE)
        mOnAttached = newEdgeCls?.let { findMethodOrNull(it, "onAttachedToWindow") }
        mOnDetached = newEdgeCls?.let { findMethodOrNull(it, "onDetachedFromWindow") }
        mSetContainerBg = newEdgeCls?.let { findMethodOrNull(it, "setContainerBgColor", Int::class.javaPrimitiveType!!) }
        mOnExpandedU = newEdgeCls?.let { findMethodOrNull(it, "u", Int::class.javaPrimitiveType!!) }
        val edgeModeCls = loadClassOrNull(CLS_EDGE_MODE)
        mHandleModeJ = if (newEdgeCls != null && edgeModeCls != null) {
            findMethodOrNull(newEdgeCls, "j", edgeModeCls, Boolean::class.javaPrimitiveType!!)
        } else null

        val edgeSlideCls = loadClassOrNull(CLS_EDGE_SLIDE)
        val edgeStateCls = loadClassOrNull(CLS_EDGE_STATE)
        mSetState = if (edgeSlideCls != null && edgeStateCls != null) {
            findMethodOrNull(edgeSlideCls, "setState", edgeStateCls)
        } else null
        mGetState = edgeSlideCls?.let { findMethodOrNull(it, "getState") }

        mDockE0 = loadClassOrNull(CLS_EDGE_DOCK)?.let { findMethodOrNull(it, "E0", View::class.java) }
        mDockW = loadClassOrNull(CLS_BASE_DOCK)?.let {
            findMethodOrNull(it, "w", List::class.java, String::class.java)
        }
        val expandCls = loadClassOrNull(CLS_EXPAND_PAGE)
        mExpandPageA = expandCls?.let { findMethodOrNull(it, "a") }
        mBaseEdgeI = if (expandCls != null) {
            loadClassOrNull(CLS_BASE_EDGE_MODE)?.let {
                findMethodOrNull(it, "I", View::class.java, expandCls, Int::class.javaPrimitiveType!!)
            }
        } else null
        val dockCallbackCls = loadClassOrNull(CLS_BASE_DOCK_CB)
        if (dockCallbackCls != null) {
            mBaseDockCallbackB = findMethodOrNull(dockCallbackCls, "b", Drawable::class.java)
            fBaseDockCallbackView = findFieldOrNull(dockCallbackCls, "a")
        }

        // First-tab + all-tab inflation hooks (fixes 1st-open video hidden behind opaque page!)
        val pageCls = loadClassOrNull(CLS_EXPAND_PAGE_HOLDER)
        if (pageCls != null) {
            mPageInflateO = findMethodOrNull(pageCls, "O")
            mPageAttachContentR = findMethodOrNull(pageCls, "R", View::class.java)
            mPageFinishG = findMethodOrNull(pageCls, "G", Any::class.java)
            mPageGetViewA = findMethodOrNull(pageCls, "a")
        }
        loadClassOrNull(CLS_EXPAND_PANEL_CONTAINER)?.let { dCls ->
            mContainerAddPageE = dCls.declaredMethods.firstOrNull {
                it.name == "e" && it.parameterTypes.size == 3 && it.parameterTypes[1] == View::class.java
            }?.apply { isAccessible = true }
        }
        loadClassOrNull(CLS_EXPAND_PAGE_STARTER)?.let { bCls ->
            mStarterStartE = bCls.declaredMethods.firstOrNull {
                it.name == "e" && it.parameterTypes.size == 2 && it.parameterTypes[0] == View::class.java
            }?.apply { isAccessible = true }
        }

        return mOnAttached != null && mOnDetached != null && mSetState != null
    }

    override fun onInstall() {
        // 1. Ensure FLAG_HARDWARE_ACCELERATED from frame 0
        runCatching {
            val wmg = Class.forName("android.view.WindowManagerGlobal", false, null)
            for (m in wmg.declaredMethods) {
                if ((m.name == "addView" || m.name == "updateViewLayout") && m.parameterTypes.size >= 2) {
                    hook(m) { chain ->
                        val lp = chain.getArg(1) as? WindowManager.LayoutParams
                        if (lp != null) {
                            val title = lp.title?.toString()
                            val v = chain.getArg(0)
                            if (title == "EdgeGameModeView" || v?.javaClass?.name == CLS_NEW_EDGE) {
                                lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                            }
                        }
                        chain.proceed()
                    }
                }
            }
        }

        // 2. NewEdgeGameModeView lifecycle
        hook(mOnAttached!!) { chain ->
            val res = chain.proceed()
            val root = chain.getThisObject() as? View
            if (root != null) {
                synchronized(trackedRoots) { trackedRoots.add(root) }
                val cfg = configStore.current()
                if (isAppearanceActive(cfg)) {
                    sidebarExpanded = readExpandedState(root)
                    applyToRoot(root, cfg)
                    root.postDelayed({
                        val latest = configStore.current()
                        if (root.isAttachedToWindow && isAppearanceActive(latest)) {
                            keepOverlaySync(root, latest)
                        }
                    }, 50L)
                }
            }
            res
        }

        hook(mOnDetached!!) { chain ->
            val root = chain.getThisObject() as? View
            if (root != null) {
                synchronized(trackedRoots) { trackedRoots.remove(root) }
                cleanupRoot(root)
            }
            chain.proceed()
        }

        // 2b. Orientation / EdgeMode rebuild (`removeAllViews(); U();`) -> immediately re-attach backdrop!
        mHandleModeJ?.let { method ->
            hook(method) { chain ->
                val res = chain.proceed()
                val root = chain.getThisObject() as? View
                val cfg = configStore.current()
                if (root != null && isAppearanceActive(cfg)) {
                    synchronized(trackedRoots) { trackedRoots.add(root) }
                    root.post {
                        val latest = configStore.current()
                        if (root.isAttachedToWindow && isAppearanceActive(latest)) {
                            applyToRoot(root, latest)
                        }
                    }
                }
                res
            }
        }

        // 2c. `onExpanded(int)` -> fires right AFTER `fVar.H(i10)` opens the 1st tab!
        mOnExpandedU?.let { method ->
            hook(method) { chain ->
                val res = chain.proceed()
                val root = chain.getThisObject() as? View
                val cfg = configStore.current()
                if (root != null && isAppearanceActive(cfg)) {
                    sidebarExpanded = true
                    synchronized(trackedRoots) { trackedRoots.add(root) }
                    keepOverlaySync(root, cfg)
                    updatePlaybackForAll(true)
                    // Catch late async page inflation (1st-open tools grid) on next frame + 90ms
                    root.post {
                        val latest = configStore.current()
                        if (root.isAttachedToWindow && isAppearanceActive(latest)) {
                            keepOverlaySync(root, latest)
                            updatePlaybackForAll(true)
                        }
                    }
                    root.postDelayed({
                        val latest = configStore.current()
                        if (root.isAttachedToWindow && isAppearanceActive(latest)) {
                            keepOverlaySync(root, latest)
                        }
                    }, 90L)
                }
                res
            }
        }

        mSetContainerBg?.let { method ->
            hook(method) { chain ->
                val res = chain.proceed()
                val root = chain.getThisObject() as? View
                val cfg = configStore.current()
                if (root != null && isAppearanceActive(cfg)) {
                    keepOverlaySync(root, cfg)
                }
                res
            }
        }

        // 3. EdgeSlideLayout state changes -> start playback on SLIDING/EXPANDED, stop on COLLAPSED
        hook(mSetState!!) { chain ->
            val res = chain.proceed()
            val cfg = configStore.current()
            val view = chain.getThisObject() as? View
            val stateName = (chain.getArg(0) as? Enum<*>)?.name
            if (view != null && stateName != null) {
                val expanded = stateName != "STATE_COLLAPSED"
                sidebarExpanded = expanded
                if (isAppearanceActive(cfg)) {
                    val root = findNewEdgeRoot(view)
                    if (root != null) {
                        synchronized(trackedRoots) { trackedRoots.add(root) }
                        if (expanded) {
                            keepOverlaySync(root, cfg)
                        }
                    }
                    updatePlaybackForAll(expanded)
                }
            }
            res
        }

        // 4. Repaint / theme refresh guards
        listOfNotNull(mDockE0, mDockW, mExpandPageA, mBaseEdgeI).forEach { method ->
            hook(method) { chain ->
                val res = chain.proceed()
                val cfg = configStore.current()
                val v = chain.getThisObject() as? View
                if (v != null && isAppearanceActive(cfg)) {
                    findNewEdgeRoot(v)?.let { keepOverlaySync(it, cfg) }
                }
                res
            }
        }

        if (mBaseDockCallbackB != null && fBaseDockCallbackView != null) {
            hook(mBaseDockCallbackB!!) { chain ->
                val res = chain.proceed()
                val cfg = configStore.current()
                if (isAppearanceActive(cfg)) {
                    val v = runCatching { fBaseDockCallbackView!!.get(chain.getThisObject()) as? View }.getOrNull()
                    if (v != null) findNewEdgeRoot(v)?.let { keepOverlaySync(it, cfg) }
                }
                res
            }
        }

        // 5. FIRST-TAB & SUBPAGE SYNCHRONOUS CLEAR HOOKS (fixes video hidden until tab #2!)
        mStarterStartE?.let { method ->
            hook(method) { chain ->
                val contentView = chain.getArg(0) as? View
                val cfg = configStore.current()
                if (contentView != null && isAppearanceActive(cfg)) {
                    clearPageRootBackground(contentView)
                }
                val res = chain.proceed()
                if (contentView != null && isAppearanceActive(cfg)) {
                    clearPageRootBackground(contentView)
                    syncTrackedRoots(cfg)
                }
                res
            }
        }

        mContainerAddPageE?.let { method ->
            hook(method) { chain ->
                val pagePanel = chain.getArg(1) as? View
                val cfg = configStore.current()
                if (pagePanel != null && isAppearanceActive(cfg)) {
                    clearPageRootBackground(pagePanel)
                }
                val res = chain.proceed()
                if (pagePanel != null && isAppearanceActive(cfg)) {
                    clearPageRootBackground(pagePanel)
                    val root = findNewEdgeRoot(pagePanel) ?: findNewEdgeFromRoot(pagePanel.rootView)
                    if (root != null) {
                        keepOverlaySync(root, cfg)
                    } else {
                        syncTrackedRoots(cfg)
                    }
                    pagePanel.post {
                        val latest = configStore.current()
                        if (isAppearanceActive(latest)) {
                            clearPageRootBackground(pagePanel)
                            val r2 = findNewEdgeRoot(pagePanel) ?: findNewEdgeFromRoot(pagePanel.rootView)
                            if (r2 != null) keepOverlaySync(r2, latest)
                        }
                    }
                }
                res
            }
        }

        listOfNotNull(mPageInflateO, mPageFinishG).forEach { method ->
            if (mPageGetViewA != null) {
                hook(method) { chain ->
                    val res = chain.proceed()
                    val cfg = configStore.current()
                    if (isAppearanceActive(cfg)) {
                        val pageView = runCatching { mPageGetViewA!!.invoke(chain.getThisObject()) as? View }.getOrNull()
                        if (pageView != null) {
                            clearPageRootBackground(pageView)
                            pageView.post {
                                val latest = configStore.current()
                                if (isAppearanceActive(latest)) {
                                    clearPageRootBackground(pageView)
                                    val root = findNewEdgeRoot(pageView) ?: findNewEdgeFromRoot(pageView.rootView)
                                    if (root != null) keepOverlaySync(root, latest)
                                }
                            }
                        }
                    }
                    res
                }
            }
        }

        mPageAttachContentR?.let { method ->
            hook(method) { chain ->
                val content = chain.getArg(0) as? View
                val cfg = configStore.current()
                if (content != null && isAppearanceActive(cfg)) {
                    clearPageRootBackground(content)
                }
                val res = chain.proceed()
                if (content != null && isAppearanceActive(cfg)) {
                    clearPageRootBackground(content)
                }
                res
            }
        }

        // 6. Live config reaction (instant update when user edits Appearance settings or Kill-Switch)
        configStore.addChangeListener { newCfg ->
            mainHandler.post {
                val roots = synchronized(trackedRoots) { trackedRoots.toList() }
                if (!isAppearanceActive(newCfg)) {
                    roots.forEach { cleanupRoot(it) }
                    cleanupOrphans()
                } else {
                    roots.filter { it.isAttachedToWindow }.forEach { applyToRoot(it, newCfg) }
                }
            }
        }
    }

    private fun syncTrackedRoots(cfg: GameCubeConfig) {
        val roots = synchronized(trackedRoots) { trackedRoots.toList() }
        roots.filter { it.isAttachedToWindow }.forEach { keepOverlaySync(it, cfg) }
    }

    private fun isAppearanceActive(cfg: GameCubeConfig): Boolean {
        if (!cfg.masterEnabled) return false
        return cfg.appearance.isActive
    }

    private fun readExpandedState(view: View): Boolean {
        return try {
            val getter = mGetState ?: return true
            val state = getter.invoke(view) as? Enum<*>
            state != null && state.name != "STATE_COLLAPSED"
        } catch (_: Throwable) {
            true
        }
    }

    private fun findNewEdgeRoot(start: View): View? {
        var cur: View? = start
        repeat(40) {
            val view = cur ?: return null
            if (view.javaClass.name == CLS_NEW_EDGE) return view
            cur = view.parent as? View
        }
        return null
    }

    private fun findNewEdgeFromRoot(view: View?): View? {
        if (view == null) return null
        if (view.javaClass.name == CLS_NEW_EDGE) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findNewEdgeFromRoot(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun resolveIdsCached(root: View, names: Array<String>, existing: IntArray?): IntArray {
        if (existing != null) return existing
        val res = root.resources
        return IntArray(names.size) { idx -> res.getIdentifier(names[idx], "id", "com.vivo.gamecube") }
    }

    private fun ensureIdCaches(root: View) {
        if (dockIdCache == null) dockIdCache = resolveIdsCached(root, DOCK_IDS, null)
        if (panelIdCache == null) panelIdCache = resolveIdsCached(root, PANEL_IDS, null)
        if (expandPanelId == 0) {
            expandPanelId = root.resources.getIdentifier("edv_edge_window_panel", "id", "com.vivo.gamecube")
        }
        if (clearIdCache == null) {
            val ids = resolveIdsCached(root, SUB_BG_IDS, null)
            if (ids.any { it != 0 }) clearIdCache = ids
        }
    }

    private fun findContainerByIds(root: View, ids: IntArray?): ViewGroup? {
        if (ids == null) return null
        for (id in ids) {
            if (id != 0) {
                val found = root.findViewById<View>(id)
                if (found is ViewGroup) return found
            }
        }
        return null
    }

    private fun watchExpandPanelHierarchy(root: View) {
        if (expandPanelId == 0) return
        val panel = root.findViewById<View>(expandPanelId) as? ViewGroup ?: return
        if (hierarchyWatchedPanels.contains(panel)) return
        hierarchyWatchedPanels.add(panel)
        panel.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View?, child: View?) {
                val cfg = configStore.current()
                if (child != null && isAppearanceActive(cfg)) {
                    clearPageRootBackground(child)
                    clearIdCache?.let { clearOpaqueTree(child, it) }
                    findNewEdgeRoot(panel)?.let { keepOverlaySync(it, cfg) }
                }
            }

            override fun onChildViewRemoved(parent: View?, child: View?) = Unit
        })
    }

    /**
     * Strips opaque outer panel backgrounds from dynamically inflated GameCube page roots
     * (like the first-opened Tools Grid) while strictly preserving inner card/button tiles!
     */
    private fun clearPageRootBackground(view: View) {
        if (view.tag == OVERLAY_TAG || view.tag == BORDER_TAG) return
        clearSingleViewIfOpaque(view)
        if (view is ViewGroup) {
            // Clear direct container wrappers (depth 1) if they are full-panel background hosts
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i) ?: continue
                if (child.tag == OVERLAY_TAG || child.tag == BORDER_TAG) continue
                val vid = child.id
                val inKnownIds = clearIdCache?.any { it > 0 && it == vid } == true
                if (inKnownIds || child is FrameLayout) {
                    clearSingleViewIfOpaque(child)
                }
            }
        }
    }

    private fun clearSingleViewIfOpaque(view: View) {
        val bg = view.background
        val fg = view.foreground
        val needClearBg = !isTransparentOrDarkScrim(bg)
        val needClearFg = fg != null
        if (needClearBg || needClearFg) {
            if (!savedSubBgs.containsKey(view)) {
                savedSubBgs[view] = SavedBg(bg, fg)
            }
            runCatching {
                if (needClearBg) view.setBackgroundColor(Color.TRANSPARENT)
                if (needClearFg) view.foreground = null
            }
        }
    }

    private fun applyToRoot(root: View, cfg: GameCubeConfig) {
        ensureIdCaches(root)
        watchExpandPanelHierarchy(root)
        val appearance = cfg.appearance
        findContainerByIds(root, dockIdCache)?.let { applyToSurface(it, isDock = true, appearance = appearance) }
        findContainerByIds(root, panelIdCache)?.let { applyToSurface(it, isDock = false, appearance = appearance) }
    }

    private fun keepOverlaySync(root: View, cfg: GameCubeConfig) {
        ensureIdCaches(root)
        watchExpandPanelHierarchy(root)
        val appearance = cfg.appearance
        findContainerByIds(root, dockIdCache)?.let { syncOrApplySurface(it, isDock = true, appearance = appearance) }
        findContainerByIds(root, panelIdCache)?.let { syncOrApplySurface(it, isDock = false, appearance = appearance) }
    }

    private fun syncOrApplySurface(container: ViewGroup, isDock: Boolean, appearance: GameSidebarAppearanceConfig) {
        val holder = installedSurfaces[container]
        if (!surfaceEnabled(isDock, appearance)) {
            if (holder != null) removeSurface(container, holder)
            return
        }
        val modeMatches = holder != null &&
            holder.overlayView.parent === container &&
            ((appearance.mode == GameSidebarMode.MEDIA && holder.mediaView != null) ||
                (appearance.mode == GameSidebarMode.GLASS && holder.glassDrawable != null))

        if (!modeMatches) {
            applyToSurface(container, isDock, appearance)
            return
        }

        container.setBackgroundColor(Color.TRANSPARENT)
        clearOpaqueLayers(container)
        // Also clear any direct page child inside edv_edge_window_panel
        if (!isDock && expandPanelId != 0) {
            val ep = container.findViewById<View>(expandPanelId) as? ViewGroup
            if (ep != null) {
                clearSingleViewIfOpaque(ep)
                for (i in 0 until ep.childCount) {
                    clearPageRootBackground(ep.getChildAt(i))
                }
            }
        }
        val idx = container.indexOfChild(holder.overlayView)
        if (idx > 0) {
            container.removeView(holder.overlayView)
            container.addView(holder.overlayView, 0)
        }
        holder.borderView?.let { bv ->
            if (bv.parent === container && container.indexOfChild(bv) != container.childCount - 1) {
                bv.bringToFront()
            }
            bv.bind(appearance, sidebarExpanded)
        }
        if (appearance.mode == GameSidebarMode.MEDIA) {
            val fileName = if (isDock) appearance.dockMediaFile else appearance.panelMediaFile
            val cropRect = if (isDock) appearance.dockCropRect else appearance.panelCropRect
            holder.mediaView?.bind(fileName, cropRect, appearance, sidebarExpanded)
        } else {
            holder.glassDrawable?.update(appearance, sidebarExpanded)
        }
    }

    private fun surfaceEnabled(isDock: Boolean, appearance: GameSidebarAppearanceConfig): Boolean {
        return when (appearance.mode) {
            GameSidebarMode.DEFAULT -> false
            GameSidebarMode.MEDIA -> {
                val file = if (isDock) appearance.dockMediaFile else appearance.panelMediaFile
                MediaBackdropStore.isSafeMediaFileName(file)
            }
            GameSidebarMode.GLASS -> if (isDock) appearance.glassOnDock else appearance.glassOnPanel
        }
    }

    private fun applyToSurface(container: ViewGroup, isDock: Boolean, appearance: GameSidebarAppearanceConfig) {
        val existing = installedSurfaces[container]
        if (!surfaceEnabled(isDock, appearance)) {
            if (existing != null) removeSurface(container, existing)
            return
        }

        when (appearance.mode) {
            GameSidebarMode.MEDIA -> {
                val fileName = if (isDock) appearance.dockMediaFile else appearance.panelMediaFile
                val cropRect = if (isDock) appearance.dockCropRect else appearance.panelCropRect
                var holder = existing
                if (holder != null && (holder.mediaView == null || holder.overlayView.parent !== container)) {
                    removeSurface(container, holder)
                    holder = null
                }
                if (holder == null) {
                    val mediaView = BackdropMediaView(container.context, decodePool, mainHandler).apply {
                        tag = OVERLAY_TAG
                    }
                    val borderView = AnimatedBorderOverlayView(container.context).apply {
                        tag = BORDER_TAG
                    }
                    val origBg = container.background
                    container.addView(
                        mediaView,
                        0,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                    container.addView(
                        borderView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                    holder = SurfaceHolder(
                        overlayView = mediaView,
                        borderView = borderView,
                        originalBg = origBg,
                        mediaView = mediaView,
                        glassDrawable = null,
                    )
                    installedSurfaces[container] = holder
                }
                container.setBackgroundColor(Color.TRANSPARENT)
                clearOpaqueLayers(container)
                if (!isDock && expandPanelId != 0) {
                    val ep = container.findViewById<View>(expandPanelId) as? ViewGroup
                    if (ep != null) {
                        clearSingleViewIfOpaque(ep)
                        for (i in 0 until ep.childCount) clearPageRootBackground(ep.getChildAt(i))
                    }
                }
                holder.mediaView!!.bind(fileName, cropRect, appearance, sidebarExpanded)
                holder.borderView?.bind(appearance, sidebarExpanded)
            }

            GameSidebarMode.GLASS -> {
                var holder = existing
                if (holder != null && (holder.glassDrawable == null || holder.overlayView.parent !== container)) {
                    removeSurface(container, holder)
                    holder = null
                }
                if (holder == null) {
                    val glassView = View(container.context).apply {
                        tag = OVERLAY_TAG
                        isClickable = false
                        isFocusable = false
                    }
                    val drawable = FrostedGlassDrawable(glassView, appearance)
                    glassView.addOnAttachStateChangeListener(drawable)
                    glassView.background = drawable
                    val borderView = AnimatedBorderOverlayView(container.context).apply {
                        tag = BORDER_TAG
                    }
                    val origBg = container.background
                    container.addView(
                        glassView,
                        0,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                    container.addView(
                        borderView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                    holder = SurfaceHolder(
                        overlayView = glassView,
                        borderView = borderView,
                        originalBg = origBg,
                        mediaView = null,
                        glassDrawable = drawable,
                    )
                    installedSurfaces[container] = holder
                }
                container.setBackgroundColor(Color.TRANSPARENT)
                clearOpaqueLayers(container)
                if (!isDock && expandPanelId != 0) {
                    val ep = container.findViewById<View>(expandPanelId) as? ViewGroup
                    if (ep != null) {
                        clearSingleViewIfOpaque(ep)
                        for (i in 0 until ep.childCount) clearPageRootBackground(ep.getChildAt(i))
                    }
                }
                holder.glassDrawable!!.update(appearance, sidebarExpanded)
                holder.borderView?.bind(appearance, sidebarExpanded)
            }

            GameSidebarMode.DEFAULT -> {
                if (existing != null) removeSurface(container, existing)
            }
        }
    }

    private fun updatePlaybackForAll(expanded: Boolean) {
        installedSurfaces.values.toList().forEach { holder ->
            holder.mediaView?.setActive(expanded)
            holder.glassDrawable?.setActive(expanded)
            holder.borderView?.setActive(expanded)
        }
    }

    private fun cleanupRoot(root: View) {
        findContainerByIds(root, dockIdCache)?.let { c -> installedSurfaces[c]?.let { removeSurface(c, it) } }
        findContainerByIds(root, panelIdCache)?.let { c -> installedSurfaces[c]?.let { removeSurface(c, it) } }
    }

    private fun cleanupOrphans() {
        installedSurfaces.entries.toList().forEach { (container, holder) ->
            removeSurface(container, holder)
        }
    }

    private fun removeSurface(container: ViewGroup, holder: SurfaceHolder) {
        installedSurfaces.remove(container)
        runCatching {
            holder.mediaView?.destroy()
            holder.borderView?.setActive(false)
            holder.glassDrawable?.let {
                holder.overlayView.removeOnAttachStateChangeListener(it)
                it.releaseBlur()
            }
            container.removeView(holder.overlayView)
            holder.borderView?.let { container.removeView(it) }
        }
        restoreSubBackgrounds(container)
        runCatching { container.background = holder.originalBg }
    }

    private fun clearOpaqueLayers(root: View) {
        val ids = clearIdCache ?: return
        clearOpaqueTree(root, ids)
    }

    private fun isTransparentOrDarkScrim(bg: Drawable?): Boolean {
        if (bg == null) return true
        if (bg !is ColorDrawable) return false
        val c = bg.color
        if (Color.alpha(c) == 0) return true
        return (Color.red(c) + Color.green(c) + Color.blue(c)) < 60
    }

    private fun clearOpaqueTree(view: View, targetIds: IntArray) {
        if (view.tag == OVERLAY_TAG || view.tag == BORDER_TAG) return
        val vid = view.id
        if (vid != View.NO_ID) {
            var matched = false
            for (id in targetIds) {
                if (id > 0 && id == vid) {
                    matched = true
                    break
                }
            }
            if (matched) {
                clearSingleViewIfOpaque(view)
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i)
                if (child != null && child.tag != OVERLAY_TAG && child.tag != BORDER_TAG) {
                    clearOpaqueTree(child, targetIds)
                }
            }
        }
    }

    private fun restoreSubBackgrounds(view: View) {
        savedSubBgs.remove(view)?.let { saved ->
            runCatching {
                view.background = saved.background
                view.foreground = saved.foreground
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                restoreSubBackgrounds(view.getChildAt(i))
            }
        }
    }

    /**
     * Zero-allocation animated glowing border overlay for GameCube Dock & Panel.
     * Supports: 0=None, 1=Solid, 2=RGB Loop, 3=Cyber Plasma, 4=Sakura Breeze, 5=Breathing Gold.
     * Automatically halts animation when sidebar collapses (0% idle CPU/GPU!).
     */
    private class AnimatedBorderOverlayView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val rectF = RectF()
        private val shaderMatrix = Matrix()

        private var styleMode = 0
        private var strokePx = 4f
        private var speed = 1.0f
        private var solidColor = 0xFF38BDF8.toInt()
        private var active = false
        private var sweepShader: SweepGradient? = null
        private var shaderStyle = -1
        private var shaderW = 0
        private var shaderH = 0
        private var startMs = SystemClock.uptimeMillis()

        init {
            isClickable = false
            isFocusable = false
            setWillNotDraw(false)
        }

        fun bind(cfg: GameSidebarAppearanceConfig, expanded: Boolean) {
            styleMode = cfg.borderStyle.coerceIn(0, 5)
            strokePx = (cfg.borderWidthPx.coerceIn(2, 12) * density * 0.65f)
            speed = cfg.borderSpeed.coerceIn(0.3f, 2.5f)
            solidColor = cfg.borderSolidColorArgb.toInt()
            active = expanded && styleMode > 0
            visibility = if (styleMode > 0) VISIBLE else GONE
            if (shaderStyle != styleMode) {
                sweepShader = null
                shaderStyle = styleMode
            }
            if (active) invalidate()
        }

        fun setActive(expanded: Boolean) {
            val next = expanded && styleMode > 0
            if (active != next) {
                active = next
                if (active) {
                    startMs = SystemClock.uptimeMillis()
                    invalidate()
                }
            }
        }

        private fun ensureShader(w: Int, h: Int) {
            if (styleMode <= 1 || w <= 0 || h <= 0) return
            if (sweepShader != null && shaderW == w && shaderH == h && shaderStyle == styleMode) return
            shaderW = w
            shaderH = h
            shaderStyle = styleMode
            val colors = when (styleMode) {
                2 -> intArrayOf(
                    0xFFFF3B30.toInt(), 0xFFFF9500.toInt(), 0xFFFFCC00.toInt(),
                    0xFF34C759.toInt(), 0xFF00C7BE.toInt(), 0xFF007AFF.toInt(),
                    0xFFAF52DE.toInt(), 0xFFFF2D55.toInt(), 0xFFFF3B30.toInt(),
                )
                3 -> intArrayOf(
                    0xFF00F5FF.toInt(), 0xFF3B82F6.toInt(), 0xFFA855F7.toInt(),
                    0xFFFF2E93.toInt(), 0xFF00F5FF.toInt(),
                )
                4 -> intArrayOf(
                    0xFFFF9EBB.toInt(), 0xFFFFE4EC.toInt(), 0xFFFF6B9D.toInt(),
                    0xFFC084FC.toInt(), 0xFFFF9EBB.toInt(),
                )
                else -> intArrayOf(
                    0xFFFFD700.toInt(), 0xFFFFF4C2.toInt(), 0xFFD97706.toInt(),
                    0xFFFFB703.toInt(), 0xFFFFD700.toInt(),
                )
            }
            sweepShader = SweepGradient(w * 0.5f, h * 0.5f, colors, null)
        }

        override fun onDraw(canvas: Canvas) {
            if (styleMode <= 0 || !active) return
            val w = width
            val h = height
            if (w <= 0 || h <= 0) return

            val inset = strokePx * 0.5f + 0.5f
            rectF.set(inset, inset, w - inset, h - inset)
            val corner = min(24f * density, min(w, h) * 0.5f)
            strokePaint.strokeWidth = strokePx

            if (styleMode == 1) {
                strokePaint.shader = null
                strokePaint.color = solidColor
                strokePaint.alpha = 230
                canvas.drawRoundRect(rectF, corner, corner, strokePaint)
                return
            }

            ensureShader(w, h)
            val shader = sweepShader ?: return
            val elapsedSec = (SystemClock.uptimeMillis() - startMs) * 0.001f * speed
            val angle = (elapsedSec * 90f) % 360f
            shaderMatrix.setRotate(angle, w * 0.5f, h * 0.5f)
            shader.setLocalMatrix(shaderMatrix)
            strokePaint.shader = shader
            strokePaint.alpha = if (styleMode == 5) {
                (170 + (75f * sin(elapsedSec * 2.4f)).roundToInt()).coerceIn(110, 255)
            } else {
                235
            }
            canvas.drawRoundRect(rectF, corner, corner, strokePaint)
            if (isAttachedToWindow && active) {
                postOnAnimation { if (active && isAttachedToWindow) invalidate() }
            }
        }
    }

    private class CroppedBitmapDrawable(
        private val bitmap: Bitmap,
        private val cropRect: FloatArray?,
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val matrix = Matrix()
        private val rectF = RectF()

        init {
            if (!bitmap.isRecycled) {
                val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                shader.setLocalMatrix(matrix)
                paint.shader = shader
            }
        }

        private fun updateMatrix() {
            if (bitmap.isRecycled) return
            val bw = bitmap.width.toFloat()
            val bh = bitmap.height.toFloat()
            val vw = rectF.width()
            val vh = rectF.height()
            if (bw <= 0f || bh <= 0f || vw <= 0f || vh <= 0f) return

            matrix.reset()
            if (cropRect != null && cropRect.size == 4) {
                val rx = cropRect[0] * bw
                val ry = cropRect[1] * bh
                val rw = cropRect[2] * bw
                val rh = cropRect[3] * bh
                if (rw > 0f && rh > 0f) {
                    val scale = max(vw / rw, vh / rh)
                    matrix.setTranslate(-rx, -ry)
                    matrix.postScale(scale, scale)
                    matrix.postTranslate((vw - rw * scale) * 0.5f, (vh - rh * scale) * 0.5f)
                }
            } else {
                val scale = max(vw / bw, vh / bh)
                matrix.setScale(scale, scale)
                matrix.postTranslate((vw - bw * scale) * 0.5f, (vh - bh * scale) * 0.5f)
            }
            paint.shader?.setLocalMatrix(matrix)
        }

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            rectF.set(bounds)
            updateMatrix()
        }

        override fun draw(canvas: Canvas) {
            if (bitmap.isRecycled) return
            canvas.drawRect(rectF, paint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Android API")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class BackdropMediaView(
        context: Context,
        private val ioPool: ExecutorService,
        private val uiHandler: Handler,
    ) : FrameLayout(context), TextureView.SurfaceTextureListener {

        private val density = resources.displayMetrics.density
        private val imageView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_XY
        }
        private val videoClip = FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = true
            visibility = GONE
        }
        private val textureView = TextureView(context).apply {
            isOpaque = false
        }
        private val dimOverlay = View(context).apply {
            isClickable = false
            isFocusable = false
        }

        private val loadGen = AtomicInteger(0)
        private var lastSignature = ""
        private var currentFile = ""
        private var isVideo = false
        private var cropRect: FloatArray? = null
        private var active = true
        private var destroyed = false

        private var animatedDrawable: AnimatedImageDrawable? = null
        private var mediaPlayer: MediaPlayer? = null
        private var prepared = false
        private var videoSurface: Surface? = null
        private var videoW = 0
        private var videoH = 0

        init {
            isClickable = false
            isFocusable = false
            clipChildren = true
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val r = min(24f * density, min(view.width, view.height) * 0.5f)
                    outline.setRoundRect(0, 0, view.width, view.height, r)
                }
            }
            addView(imageView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            addView(videoClip, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            // Start with MATCH_PARENT (never 1x1!) so SurfaceTexture initializes immediately on first expand!
            videoClip.addView(
                textureView,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.START or Gravity.TOP),
            )
            videoClip.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
                if (isVideo && (r - l != or - ol || b - t != ob - ot)) {
                    applyVideoLayout()
                }
            }
            addView(dimOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            textureView.surfaceTextureListener = this
        }

        fun bind(fileName: String, cropRectStr: String, cfg: GameSidebarAppearanceConfig, expanded: Boolean) {
            if (destroyed) return
            active = expanded
            val video = MediaBackdropStore.isVideoFileName(fileName)
            val sig = "$fileName|$video|$cropRectStr|${cfg.mediaBlurRadius}|${cfg.mediaDimAlpha}|${cfg.mediaSaturation}|${cfg.mediaBrightness}|${cfg.mediaContrast}|${cfg.videoLoop}|${cfg.videoMuted}"
            if (sig == lastSignature) {
                if (video) applyVideoLayout()
                syncPlayback()
                return
            }

            val sourceChanged = fileName != currentFile || video != isVideo
            val cropChanged = cropRectStr != GameSidebarAppearanceConfig.formatCropRect(cropRect)
            lastSignature = sig
            currentFile = fileName
            isVideo = video
            cropRect = GameSidebarAppearanceConfig.parseCropRect(cropRectStr)

            val dimAlphaByte = ((cfg.mediaDimAlpha.coerceIn(0, 80) / 100f) * 255f).roundToInt()
            dimOverlay.setBackgroundColor(Color.argb(dimAlphaByte, 0, 0, 0))

            val blurPx = (cfg.mediaBlurRadius.coerceIn(0, 60) * density * 0.45f)
            var effect: RenderEffect? = if (blurPx >= 1f) {
                RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
            } else null

            if (cfg.mediaSaturation != 100 || cfg.mediaBrightness != 0 || cfg.mediaContrast != 100) {
                val cm = ColorMatrix().apply {
                    setSaturation(cfg.mediaSaturation.coerceIn(0, 200) / 100f)
                }
                val c = cfg.mediaContrast.coerceIn(60, 160) / 100f
                val b = (cfg.mediaBrightness.coerceIn(-35, 35) / 100f) * 255f
                val t = (-0.5f * c + 0.5f) * 255f + b
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, t,
                            0f, c, 0f, 0f, t,
                            0f, 0f, c, 0f, t,
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    ),
                )
                val colorEffect = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
                effect = if (effect == null) colorEffect else RenderEffect.createChainEffect(effect, colorEffect)
            }

            if (video) {
                stopAnimatedDrawable()
                imageView.visibility = GONE
                imageView.setRenderEffect(null)
                videoClip.visibility = VISIBLE
                videoClip.setRenderEffect(effect)

                if (sourceChanged || mediaPlayer == null) {
                    loadVideo(fileName, cfg)
                } else {
                    runCatching {
                        mediaPlayer?.isLooping = cfg.videoLoop
                        val vol = if (cfg.videoMuted) 0f else 1f
                        mediaPlayer?.setVolume(vol, vol)
                    }
                    applyVideoLayout()
                    syncPlayback()
                }
            } else {
                releaseVideo()
                videoClip.visibility = GONE
                videoClip.setRenderEffect(null)
                imageView.visibility = VISIBLE
                imageView.setRenderEffect(effect)

                if (sourceChanged || cropChanged || imageView.drawable == null) {
                    loadImageOrGif(fileName, cropRect)
                } else {
                    syncPlayback()
                }
            }
        }

        fun setActive(expanded: Boolean) {
            active = expanded
            if (expanded && isVideo) applyVideoLayout()
            syncPlayback()
        }

        fun destroy() {
            destroyed = true
            loadGen.incrementAndGet()
            lastSignature = ""
            stopAnimatedDrawable()
            releaseVideo()
            imageView.setRenderEffect(null)
            videoClip.setRenderEffect(null)
            imageView.setImageDrawable(null)
        }

        private fun loadImageOrGif(fileName: String, rect: FloatArray?) {
            val gen = loadGen.incrementAndGet()
            val appCtx = context.applicationContext ?: context
            val uri = MediaBackdropStore.backdropUriFor(fileName)
            val lower = fileName.lowercase()
            val maybeAnimated = lower.endsWith(".gif") || lower.endsWith(".webp")

            ioPool.execute {
                val drawable: Drawable? = runCatching {
                    if (maybeAnimated) {
                        val src = ImageDecoder.createSource(appCtx.contentResolver, uri)
                        val decoded = ImageDecoder.decodeDrawable(src) { decoder, info, _ ->
                            val maxSide = 1600
                            val w = info.size.width
                            val h = info.size.height
                            if (w > maxSide || h > maxSide) {
                                val scale = maxSide.toFloat() / max(w, h).toFloat()
                                decoder.setTargetSize(
                                    max(1, (w * scale).roundToInt()),
                                    max(1, (h * scale).roundToInt()),
                                )
                            }
                        }
                        if (decoded is AnimatedImageDrawable) decoded
                        else decodeCroppedBitmapDrawable(appCtx, uri, rect) ?: decoded
                    } else {
                        decodeCroppedBitmapDrawable(appCtx, uri, rect)
                    }
                }.getOrNull()

                uiHandler.post {
                    if (destroyed || gen != loadGen.get()) {
                        if (drawable is AnimatedImageDrawable) runCatching { drawable.stop() }
                        return@post
                    }
                    stopAnimatedDrawable()
                    if (drawable is AnimatedImageDrawable) {
                        imageView.scaleType = ImageView.ScaleType.CENTER_CROP
                        imageView.setImageDrawable(drawable)
                        animatedDrawable = drawable
                    } else {
                        imageView.scaleType = ImageView.ScaleType.FIT_XY
                        imageView.setImageDrawable(drawable)
                    }
                    syncPlayback()
                }
            }
        }

        private fun decodeCroppedBitmapDrawable(ctx: Context, uri: android.net.Uri, rect: FloatArray?): Drawable? {
            val cr = ctx.contentResolver
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            var sample = 1
            while (opts.outWidth / sample > 2048 || opts.outHeight / sample > 2048) sample *= 2
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) } ?: return null
            return CroppedBitmapDrawable(bmp, rect)
        }

        private fun loadVideo(fileName: String, cfg: GameSidebarAppearanceConfig) {
            val gen = loadGen.incrementAndGet()
            releaseVideo()
            val uri = MediaBackdropStore.backdropUriFor(fileName)
            try {
                val mp = MediaPlayer()
                mediaPlayer = mp
                prepared = false
                mp.isLooping = cfg.videoLoop
                val vol = if (cfg.videoMuted) 0f else 1f
                mp.setVolume(vol, vol)
                mp.setOnVideoSizeChangedListener { _, w, h ->
                    if (gen == loadGen.get() && w > 0 && h > 0) {
                        videoW = w
                        videoH = h
                        applyBufferSize()
                        applyVideoLayout()
                    }
                }
                mp.setOnPreparedListener {
                    if (destroyed || gen != loadGen.get()) return@setOnPreparedListener
                    prepared = true
                    if (it.videoWidth > 0 && it.videoHeight > 0) {
                        videoW = it.videoWidth
                        videoH = it.videoHeight
                    }
                    attachSurfaceIfReady()
                    applyBufferSize()
                    applyVideoLayout()
                    syncPlayback()
                }
                mp.setOnErrorListener { _, _, _ ->
                    releaseVideo()
                    true
                }
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw IllegalStateException("Cannot open $uri")
                pfd.use { mp.setDataSource(it.fileDescriptor) }
                attachSurfaceIfReady()
                mp.prepareAsync()
            } catch (_: Throwable) {
                releaseVideo()
            }
        }

        private fun attachSurfaceIfReady() {
            if (destroyed) return
            if (videoSurface == null && textureView.isAvailable) {
                textureView.surfaceTexture?.let { videoSurface = Surface(it) }
            }
            val mp = mediaPlayer ?: return
            val s = videoSurface ?: return
            runCatching { mp.setSurface(s) }
        }

        private fun applyBufferSize() {
            if (videoW <= 0 || videoH <= 0 || !textureView.isAvailable) return
            runCatching { textureView.surfaceTexture?.setDefaultBufferSize(videoW, videoH) }
        }

        private fun applyVideoLayout() {
            if (videoW <= 0 || videoH <= 0) return
            val w = videoClip.width
            val h = videoClip.height
            if (w <= 0 || h <= 0) return

            val rect = cropRect
            val scale: Float
            val leftMargin: Int
            val topMargin: Int
            if (rect != null && rect.size == 4) {
                val rw = rect[2] * videoW
                val rh = rect[3] * videoH
                if (rw <= 0f || rh <= 0f) return
                scale = max(w / rw, h / rh)
                leftMargin = ((-rect[0]) * videoW * scale).roundToInt()
                topMargin = ((-rect[1]) * videoH * scale).roundToInt()
            } else {
                scale = max(w.toFloat() / videoW.toFloat(), h.toFloat() / videoH.toFloat())
                leftMargin = ((w - videoW * scale) * 0.5f).roundToInt()
                topMargin = ((h - videoH * scale) * 0.5f).roundToInt()
            }
            val targetW = max(1, (videoW * scale).roundToInt())
            val targetH = max(1, (videoH * scale).roundToInt())
            val lp = (textureView.layoutParams as? LayoutParams) ?: LayoutParams(targetW, targetH)
            if (lp.width == targetW && lp.height == targetH && lp.leftMargin == leftMargin && lp.topMargin == topMargin) {
                return
            }
            lp.width = targetW
            lp.height = targetH
            lp.leftMargin = leftMargin
            lp.topMargin = topMargin
            lp.gravity = Gravity.START or Gravity.TOP
            textureView.layoutParams = lp
        }

        private fun syncPlayback() {
            val shouldRun = !destroyed && active
            animatedDrawable?.let { anim ->
                runCatching {
                    if (shouldRun && !anim.isRunning) anim.start()
                    else if (!shouldRun && anim.isRunning) anim.stop()
                }
            }
            val mp = mediaPlayer ?: return
            if (!prepared) return
            runCatching {
                if (shouldRun) {
                    attachSurfaceIfReady()
                    if (videoSurface != null && !mp.isPlaying) mp.start()
                } else {
                    if (mp.isPlaying) mp.pause()
                }
            }
        }

        private fun stopAnimatedDrawable() {
            animatedDrawable?.let { runCatching { it.stop() } }
            animatedDrawable = null
        }

        private fun releaseVideo() {
            val mp = mediaPlayer
            mediaPlayer = null
            prepared = false
            if (mp != null) {
                runCatching { mp.setSurface(null) }
                runCatching { mp.stop() }
                runCatching { mp.reset() }
                runCatching { mp.release() }
            }
            videoSurface?.let { runCatching { it.release() } }
            videoSurface = null
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            applyVideoLayout()
        }

        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
            videoSurface?.let { runCatching { it.release() } }
            videoSurface = Surface(surface)
            attachSurfaceIfReady()
            applyBufferSize()
            applyVideoLayout()
            syncPlayback()
        }

        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
            applyBufferSize()
            applyVideoLayout()
        }

        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
            runCatching { mediaPlayer?.setSurface(null) }
            videoSurface?.let { runCatching { it.release() } }
            videoSurface = null
            return true
        }

        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
    }

    /**
     * Hardware live Frosted Glass + Linear Gradient + Mesh Gradient backdrop
     * using OriginOS ViewRootImpl.createBackgroundBlurDrawable() with G2 style!
     */
    private class FrostedGlassDrawable(
        private val hostView: View,
        private var cfg: GameSidebarAppearanceConfig,
    ) : Drawable(), Drawable.Callback, View.OnAttachStateChangeListener {

        private val density = hostView.resources.displayMetrics.density
        private var blurDrawable: Drawable? = null
        private var lastViewRoot: Any? = null
        private var active = true
        private var lastGlassSig = ""

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val meshPaintA = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val meshPaintB = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.9f * density
            color = Color.argb(46, 255, 255, 255)
        }
        private val rectF = RectF()
        private var lastShaderW = 0
        private var lastShaderH = 0

        init {
            updatePaint()
        }

        fun update(next: GameSidebarAppearanceConfig, expanded: Boolean) {
            val sig = "${next.glassBlurRadius}|${next.glassTintAlpha}|${next.glassFillMode}|${next.gradientAngleDeg}|${next.glassColorStartArgb}|${next.glassColorEndArgb}|$expanded"
            if (sig == lastGlassSig) return
            lastGlassSig = sig
            cfg = next
            active = expanded
            lastShaderW = 0
            lastShaderH = 0
            updatePaint()
            configureBlur()
            invalidateSelf()
        }

        fun setActive(expanded: Boolean) {
            if (active != expanded) {
                active = expanded
                lastGlassSig = ""
                syncBlurVisibility()
                invalidateSelf()
            }
        }

        private fun withAlpha(argb: Long, alphaByte: Int): Int {
            val c = argb.toInt()
            return Color.argb(alphaByte, Color.red(c), Color.green(c), Color.blue(c))
        }

        private fun updatePaint() {
            val alpha = ((cfg.glassTintAlpha.coerceIn(10, 85) / 100f) * 255f).roundToInt()
            if (cfg.glassFillMode == 0) {
                fillPaint.shader = null
                fillPaint.color = withAlpha(cfg.glassColorStartArgb, alpha)
            }
        }

        private fun rebuildGradientShadersIfNeeded(w: Int, h: Int) {
            if (cfg.glassFillMode == 0 || w <= 0 || h <= 0) return
            if (lastShaderW == w && lastShaderH == h) return
            lastShaderW = w
            lastShaderH = h
            val alpha = ((cfg.glassTintAlpha.coerceIn(10, 85) / 100f) * 255f).roundToInt()
            val cStart = withAlpha(cfg.glassColorStartArgb, alpha)
            val cEnd = withAlpha(cfg.glassColorEndArgb, alpha)
            val rad = Math.toRadians(cfg.gradientAngleDeg.toDouble())
            val dx = (cos(rad) * w * 0.5).toFloat()
            val dy = (sin(rad) * h * 0.5).toFloat()
            val cx = w * 0.5f
            val cy = h * 0.5f
            fillPaint.shader = LinearGradient(
                cx - dx, cy - dy, cx + dx, cy + dy,
                cStart, cEnd, Shader.TileMode.CLAMP,
            )
            if (cfg.glassFillMode == 2) {
                // Soft Mesh Gradient: 2 complementary radial highlights layered over linear base
                val bloomA = withAlpha(cfg.glassColorEndArgb, (alpha * 0.72f).roundToInt())
                val bloomB = withAlpha(cfg.glassColorStartArgb, (alpha * 0.65f).roundToInt())
                meshPaintA.shader = RadialGradient(
                    w * 0.18f, h * 0.22f, max(w, h) * 0.72f,
                    bloomA, Color.TRANSPARENT, Shader.TileMode.CLAMP,
                )
                meshPaintB.shader = RadialGradient(
                    w * 0.85f, h * 0.78f, max(w, h) * 0.78f,
                    bloomB, Color.TRANSPARENT, Shader.TileMode.CLAMP,
                )
            }
        }

        fun releaseBlur() {
            blurDrawable?.let {
                runCatching {
                    it.setVisible(false, false)
                    it.callback = null
                }
            }
            blurDrawable = null
            lastViewRoot = null
        }

        private fun configureBlur() {
            val bd = blurDrawable ?: return
            val b = bounds
            if (!b.isEmpty) {
                bd.bounds = b
                val radius = min(24f * density, min(b.width(), b.height()) * 0.5f)
                reflectCall(bd, "setCornerRadius", arrayOf(Float::class.javaPrimitiveType!!), radius)
            }
            val blurPx = cfg.glassBlurRadius.coerceIn(0, 120)
            reflectCall(bd, "setBlurRadius", arrayOf(Int::class.javaPrimitiveType!!), blurPx)
            syncBlurVisibility()
        }

        private fun syncBlurVisibility() {
            val bd = blurDrawable ?: return
            val visible = active && isVisible && cfg.glassBlurRadius > 0
            runCatching {
                bd.setVisible(visible, false)
                bd.alpha = if (visible) 255 else 0
            }
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty || !active) return

            val blurPx = cfg.glassBlurRadius.coerceIn(0, 120)
            if (blurPx > 0 && canvas.isHardwareAccelerated && hostView.isAttachedToWindow) {
                val viewRoot = reflectCall(hostView, "getViewRootImpl", emptyArray())
                if (viewRoot != null && viewRoot !== lastViewRoot) {
                    releaseBlur()
                    lastViewRoot = viewRoot
                    val created = reflectCall(viewRoot, "createBackgroundBlurDrawable", emptyArray()) as? Drawable
                    if (created != null) {
                        reflectCall(created, "enableWindowBlurG2Style", arrayOf(Int::class.javaPrimitiveType!!), 1)
                        blurDrawable = created
                        configureBlur()
                        created.callback = this
                    }
                }
                blurDrawable?.let {
                    it.bounds = b
                    it.draw(canvas)
                }
            }

            rebuildGradientShadersIfNeeded(b.width(), b.height())
            rectF.set(b)
            val r = min(24f * density, min(b.width(), b.height()) * 0.5f)
            canvas.drawRoundRect(rectF, r, r, fillPaint)
            if (cfg.glassFillMode == 2) {
                canvas.drawRoundRect(rectF, r, r, meshPaintA)
                canvas.drawRoundRect(rectF, r, r, meshPaintB)
            }
            if (cfg.borderStyle == 0) {
                rectF.inset(strokePaint.strokeWidth * 0.5f, strokePaint.strokeWidth * 0.5f)
                canvas.drawRoundRect(rectF, r, r, strokePaint)
            }
        }

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            lastShaderW = 0
            lastShaderH = 0
            configureBlur()
        }

        override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
            val changed = super.setVisible(visible, restart)
            syncBlurVisibility()
            return changed
        }

        override fun onViewAttachedToWindow(v: View) {
            lastViewRoot = null
            invalidateSelf()
        }

        override fun onViewDetachedFromWindow(v: View) {
            releaseBlur()
        }

        override fun invalidateDrawable(who: Drawable) = invalidateSelf()
        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) = scheduleSelf(what, `when`)
        override fun unscheduleDrawable(who: Drawable, what: Runnable) = unscheduleSelf(what)
        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Android API")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

        private val methodCache = java.util.concurrent.ConcurrentHashMap<String, Method>()

        private fun reflectCall(target: Any, name: String, paramTypes: Array<Class<*>>, vararg args: Any?): Any? {
            return runCatching {
                val cls = target.javaClass
                val key = "${cls.name}#$name#${paramTypes.size}"
                val method = methodCache[key] ?: run {
                    var c: Class<*>? = cls
                    var found: Method? = null
                    while (c != null && found == null) {
                        found = try {
                            c.getDeclaredMethod(name, *paramTypes)
                        } catch (_: NoSuchMethodException) {
                            c = c.superclass
                            null
                        }
                    }
                    found?.apply { isAccessible = true }?.also { methodCache[key] = it }
                }
                method?.invoke(target, *args)
            }.getOrNull()
        }
    }

    companion object {
        private const val OVERLAY_TAG = "z10vip_gc_sidebar_backdrop"
        private const val BORDER_TAG = "z10vip_gc_sidebar_border"
        private const val CLS_NEW_EDGE = "com.vivo.gameassistant.homegui.sideslide.controlcenter.switches.view.NewEdgeGameModeView"
        private const val CLS_EDGE_SLIDE = "com.vivo.gameassistant.homegui.sideslide.controlcenter.switches.view.EdgeSlideLayout"
        private const val CLS_EDGE_STATE = "com.vivo.gameassistant.homegui.sideslide.controlcenter.switches.view.EdgeSlideLayout\$EdgeState"
        private const val CLS_EDGE_MODE = "com.vivo.gameassistant.homegui.sideslide.controlcenter.switches.view.EdgeSlideLayout\$EdgeMode"
        private const val CLS_EDGE_DOCK = "com.vivo.gameassistant.homegui.sideslide.dock.view.EdgeDockView"
        private const val CLS_BASE_DOCK = "com.vivo.gameassistant.gametheme.BaseEdgeDockView"
        private const val CLS_BASE_DOCK_CB = "com.vivo.gameassistant.gametheme.BaseEdgeDockView\$a"
        private const val CLS_EXPAND_PAGE = "com.vivo.gameassistant.homegui.sideslide.expandpage.window.EdgeExpandPageView"
        private const val CLS_EXPAND_PAGE_HOLDER = "com.vivo.gameassistant.homegui.sideslide.expandpage.window.a"
        private const val CLS_EXPAND_PAGE_STARTER = "com.vivo.gameassistant.homegui.sideslide.expandpage.window.b"
        private const val CLS_EXPAND_PANEL_CONTAINER = "com.vivo.gameassistant.homegui.sideslide.expandpage.window.d"
        private const val CLS_BASE_EDGE_MODE = "com.vivo.gameassistant.gametheme.BaseEdgeGameModeView"

        private val DOCK_IDS = arrayOf("edv_edge_dock", "cl_edge_dock")
        private val PANEL_IDS = arrayOf("fl_decor", "edv_edge_window_panel", "window_panel_root_layout")
        private val SUB_BG_IDS = arrayOf(
            "layout_dock_view_container",
            "edv_edge_dock",
            "cl_edge_dock",
            "fl_decor",
            "edv_edge_window_panel",
            "window_panel_root_layout",
            "background_non_blur_expand_page",
            "game_cube_window_container",
            "title_bar_parent",
            "cl_edge_view_root",
        )
    }
}
