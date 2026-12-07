package com.z10cam.core.search

import android.content.Context
import androidx.annotation.StringRes
import com.z10cam.core.R
import java.text.Normalizer

/**
 * Target destination when the user taps a search result.
 * - `tabIndex`: 0=Home, 1=Camera, 2=GameCube, 3=Origin, 4=Settings, -1=Diagnostics Overlay
 * - `subSegment`: active sub-tab within Camera (0..2), GameCube (0..3), or Origin (0..3)
 */
data class Z10SearchDestination(
    val tabIndex: Int,
    val subSegment: Int = 0,
    val openDiagnostics: Boolean = false,
)

data class Z10SearchEntry(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    @StringRes val categoryRes: Int,
    val destination: Z10SearchDestination,
    /** Cross-lingual keywords (Vietnamese with/without diacritics, English, Chinese, Japanese & tech aliases). */
    val keywords: String,
)

data class Z10SearchMatch(
    val entry: Z10SearchEntry,
    val resolvedTitle: String,
    val resolvedSubtitle: String,
    val resolvedCategory: String,
    val score: Int,
)

/**
 * Offline, zero-latency cross-lingual search index for Z10 Vip.
 * Regardless of the active app display language (VI / EN / ZH / JA), users can query in ANY of the
 * 4 supported languages (including accent-free Vietnamese and common shorthand like `144fps`, `q1`,
 * `bass`, `cts`, `dpi`, `khoi dong mem`, `cua so noi`, `小窗`, `スピーカー`).
 */
object Z10SearchIndex {

    val quickSuggestionQueries: List<String> = listOf(
        "Speaker / Loa",
        "10 Window / 小窗",
        "144FPS Q1",
        "Origin Island",
        "3D Clock",
        "DPI / Blur",
        "ZEISS / LUT",
        "Soft Reboot",
    )

    val quickSuggestionTokens: List<Pair<String, String>> = listOf(
        "Speaker" to "speaker",
        "Freeform 10" to "freeform",
        "144FPS" to "144fps",
        "Island" to "island",
        "3D Clock" to "perspective",
        "DPI" to "dpi",
        "ZEISS" to "zeiss",
        "Soft Reboot" to "soft reboot",
    )

    val entries: List<Z10SearchEntry> = listOf(
        // ── ORIGIN: NEW ROM UNLOCKS (Multi-Window, Q1 Video, Audio & Privacy) ──
        Z10SearchEntry(
            id = "rom_freeform",
            titleRes = R.string.rom_freeform_unlock,
            subtitleRes = R.string.rom_freeform_unlock_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "cửa sổ nổi cua so noi da nhiem đa nhiệm 10 window floating freeform multiwindow multi window multitask 小窗 多小窗 悬浮窗 10个 フローティング 小窓 マルチタスク",
        ),
        Z10SearchEntry(
            id = "rom_universal_multiwindow",
            titleRes = R.string.rom_universal_multiwindow,
            subtitleRes = R.string.rom_universal_multiwindow_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "ep cua so noi chia doi man hinh moi app blacklist split screen force resizable freeform toast game 强制小窗 强制分屏 黑名单 強制小窓 分割画面",
        ),
        Z10SearchEntry(
            id = "rom_q1_video_all",
            titleRes = R.string.rom_q1_video_all_apps,
            subtitleRes = R.string.rom_q1_video_all_apps_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "q1 video memc aisr sdr2hdr noi suy video sieu phan giai youtube netflix vlc mx tiktok bilibili iqoo0301 displayic 视频插帧 视频超分 独立显示芯片 動画補間 超解像",
        ),
        Z10SearchEntry(
            id = "rom_safe_media_vol",
            titleRes = R.string.rom_safe_media_vol,
            subtitleRes = R.string.rom_safe_media_vol_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "canh bao am luong tai nghe ha am luong safe media volume csd bluetooth usb-c ear protect 安全音量 耳机降音 音量警告 イヤホン 音量制限",
        ),
        Z10SearchEntry(
            id = "rom_bypass_restricted",
            titleRes = R.string.rom_bypass_restricted_settings,
            subtitleRes = R.string.rom_bypass_restricted_settings_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "cai dat bi han che restricted settings ecm enhanced confirmation tro nang accessibility sideload apk android 16 受限设置 增强确认 无障碍 制限付き設定 ユーザー補助",
        ),
        Z10SearchEntry(
            id = "rom_flag_secure_wl",
            titleRes = R.string.rom_flag_secure_whitelist,
            subtitleRes = R.string.rom_flag_secure_whitelist_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "flag secure flag_secure chup man hinh quay man hinh whitelist danh sach app screenshot screen record allowlist 截屏 录屏 白名单 スクリーンショット 画面録画 許可リスト",
        ),
        Z10SearchEntry(
            id = "rom_speaker_buff",
            titleRes = R.string.rom_speaker_buff,
            subtitleRes = R.string.rom_speaker_buff_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "buff loa loa ngoai loa kep am vom am tram bass surround speaker boost dsp super audio master mode crosstalk eq limiter smartpa aw87565 扬声器 双扬 低音 环绕 音效 大音量 スピーカー 重低音 サラウンド 音質 ブースト",
        ),
        Z10SearchEntry(
            id = "rom_launcher_blur",
            titleRes = R.string.rom_launcher_blur,
            subtitleRes = R.string.rom_launcher_blur_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "launcher kinh mo thu muc mo app app launch blur folder blur 桌面 模糊 文件夹 ランチャー ぼかし",
        ),
        Z10SearchEntry(
            id = "rom_launcher_anims",
            titleRes = R.string.rom_launcher_anims,
            subtitleRes = R.string.rom_launcher_anims_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "hoat anh chuyen canh ura widget flagship motion animation transition 动画 动效 过渡 アニメーション",
        ),
        Z10SearchEntry(
            id = "rom_launcher_widgets",
            titleRes = R.string.rom_launcher_widgets,
            subtitleRes = R.string.rom_launcher_widgets_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "widget 1x1 co gian gioi han atomic component 原子组件 尺寸 上限 ウィジェット",
        ),
        Z10SearchEntry(
            id = "rom_ve_4k60",
            titleRes = R.string.rom_ve_4k60_hdr,
            subtitleRes = R.string.rom_ve_4k60_hdr_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "video editor chinh sua video 4k60 hdr xdr lut export xuat video 视频编辑 导出 ビデオエディタ 書き出し",
        ),
        Z10SearchEntry(
            id = "rom_audio_spatial",
            titleRes = R.string.rom_audio_spatial_eq,
            subtitleRes = R.string.rom_audio_spatial_eq_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "audiofx vafx eq am thanh khong gian spatializer tai nghe bluetooth headset 均衡器 空间音频 イコライザー 空間オーディオ",
        ),
        Z10SearchEntry(
            id = "rom_audio_bt",
            titleRes = R.string.rom_audio_bt_noresample,
            subtitleRes = R.string.rom_audio_bt_noresample_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "bluetooth hi-res lossless noresample src tai nghe khong nen 蓝牙 无损 リサンプリング",
        ),
        Z10SearchEntry(
            id = "rom_audio_multifocus",
            titleRes = R.string.rom_audio_multi_focus,
            subtitleRes = R.string.rom_audio_multi_focus_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "da luong am thanh cua so noi multi audio focus floating song song 多路音频 小窗声音 同時音声",
        ),
        Z10SearchEntry(
            id = "rom_recorder",
            titleRes = R.string.rom_recorder_voip_ai,
            subtitleRes = R.string.rom_recorder_voip_ai_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "ghi am voip cuoc goi lea lossless ai tom tat recorder call transcription 录音机 通话录音 摘要 レコーダー 録音",
        ),
        Z10SearchEntry(
            id = "rom_anim_engine",
            titleRes = R.string.rom_anim_preset_title,
            subtitleRes = R.string.rom_anim_preset_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "hoat anh dong mo app animation ios 26 27 coloros 17 hyperos 4 sfanim spring lo xo 动画 弹簧 应用开合 アニメーション スプリング",
        ),
        Z10SearchEntry(
            id = "rom_anti_thermal",
            titleRes = R.string.rom_anti_thermal_title,
            subtitleRes = R.string.rom_anti_thermal_desc,
            categoryRes = R.string.search_cat_ori_rom,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 3),
            keywords = "chong cat animation nong may nhiet do thermal blur 120hz khong lag 高温 温控 降级 模糊 発熱 サーマル",
        ),

        // ── ORIGIN: ISLAND / LOCKSCREEN / SYSTEM ──
        Z10SearchEntry(
            id = "ori_island_rim",
            titleRes = R.string.ori_border_style,
            subtitleRes = R.string.ori_outer_glow_desc,
            categoryRes = R.string.search_cat_ori_island,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 0),
            keywords = "origin island dao nguyen tu vien sang ring edge glow spot bloom comet neon rainbow 原子岛 光效 边框 彩虹 アイランド 光",
        ),
        Z10SearchEntry(
            id = "ori_island_bg",
            titleRes = R.string.ori_expanded_bg,
            subtitleRes = R.string.ori_expanded_bg_desc,
            categoryRes = R.string.search_cat_ori_island,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 0),
            keywords = "anh nen dao mo rong expanded island wallpaper background anime 展开壁纸 背景 展開壁紙",
        ),
        Z10SearchEntry(
            id = "ori_island_dl",
            titleRes = R.string.ori_download_island,
            subtitleRes = R.string.ori_download_island_desc,
            categoryRes = R.string.search_cat_ori_island,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 0),
            keywords = "tai xuong download progress speed pill phan tram toc do 下载进度 网速 ダウンロード",
        ),
        Z10SearchEntry(
            id = "ori_island_music",
            titleRes = R.string.ori_music_all,
            subtitleRes = R.string.ori_music_all_desc,
            categoryRes = R.string.search_cat_ori_island,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 0),
            keywords = "nhac music island spotify youtube apple music duplicate noti flip 3d cover aod bia album 音乐岛 重复通知 封面 音楽",
        ),
        Z10SearchEntry(
            id = "ori_island_lyrics_haptic",
            titleRes = R.string.ori_live_lyrics_title,
            subtitleRes = R.string.ori_custom_haptic_desc,
            categoryRes = R.string.search_cat_ori_island,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 0),
            keywords = "loi bai hat lyric lyrics rung haptic taptic x-axis lo xo spring island 歌词 振感 弹簧 歌詞 ハプティクス バネ",
        ),
        Z10SearchEntry(
            id = "ori_milkywave",
            titleRes = R.string.ori_milky_enable,
            subtitleRes = R.string.ori_milky_enable_desc,
            categoryRes = R.string.search_cat_ori_lock,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 1),
            keywords = "milkywave song nhac pho am thanh man khoa lockscreen audio visualizer spectrum wave bars 锁屏律动 频谱 波形 ロック画面 ビジュアライザー",
        ),
        Z10SearchEntry(
            id = "ori_perspective",
            titleRes = R.string.ori_persp_enable,
            subtitleRes = R.string.ori_persp_enable_desc,
            categoryRes = R.string.search_cat_ori_lock,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 1),
            keywords = "perspective dong ho 3d nghieng con quay hoi chuyen lockscreen 3d clock tilt gyro parallax blur 3D时钟 陀螺仪 景深 3D時計 ジャイロ",
        ),
        Z10SearchEntry(
            id = "ori_power_menu",
            titleRes = R.string.ori_power_menu,
            subtitleRes = R.string.ori_power_menu_desc,
            categoryRes = R.string.search_cat_ori_sys,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 2),
            keywords = "khoi dong mem khoi dong lai mem soft reboot zygote power menu nguon temproot 软重启 电源菜单 ソフト再起動 電源メニュー",
        ),
        Z10SearchEntry(
            id = "ori_about_spoof",
            titleRes = R.string.ori_about_spoof,
            subtitleRes = R.string.ori_about_spoof_desc,
            categoryRes = R.string.search_cat_ori_sys,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 2),
            keywords = "fake thong so gia lap cau hinh gioi thieu dien thoai about phone banner model cpu ram storage pin battery q1 chip 关于手机 伪装 配置 型号 デバイス情報 偽装 プロセッサ",
        ),
        Z10SearchEntry(
            id = "ori_cts",
            titleRes = R.string.ori_cts_enable,
            subtitleRes = R.string.ori_cts_enable_desc,
            categoryRes = R.string.search_cat_ori_sys,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 2),
            keywords = "cts circle to search khoanh de tim kiem google dich truc tiep live translate gesture bar home 圈选搜索 实时翻译 かこって検索 翻訳",
        ),
        Z10SearchEntry(
            id = "ori_instant_drawer",
            titleRes = R.string.ori_instant_drawer,
            subtitleRes = R.string.ori_instant_drawer_desc,
            categoryRes = R.string.search_cat_ori_sys,
            destination = Z10SearchDestination(tabIndex = 3, subSegment = 2),
            keywords = "ngan keo ung dung vuot mo nhanh instant app drawer recents oritweaks launcher 抽屉 立即打开 ドロワー",
        ),

        // ── GAMECUBE Q1 ──
        Z10SearchEntry(
            id = "gc_global_unlocks",
            titleRes = R.string.gc_global_unlocks_title,
            subtitleRes = R.string.gc_master_desc,
            categoryRes = R.string.search_cat_gc_global,
            destination = Z10SearchDestination(tabIndex = 2, subSegment = 0),
            keywords = "gamecube q1 144fps voice changer doi giong noi night vision nhin dem esports kpl adreno gpu vrs touch cam ung 游戏魔盒 变声 夜视 电竞 触控 ゲームキューブ ボイスチェンジャー",
        ),
        Z10SearchEntry(
            id = "gc_refresh_fla",
            titleRes = R.string.gc_refresh_title,
            subtitleRes = R.string.gc_fla_disable_desc,
            categoryRes = R.string.search_cat_gc_global,
            destination = Z10SearchDestination(tabIndex = 2, subSegment = 0),
            keywords = "tan so quet refresh rate hz 60 90 120 144 rms lock fla disable cpu cap dc safe 刷新率 锁帧 リフレッシュレート",
        ),
        Z10SearchEntry(
            id = "gc_per_app",
            titleRes = R.string.gc_seg_apps,
            subtitleRes = R.string.gc_rule_frame_inter,
            categoryRes = R.string.search_cat_gc_apps,
            destination = Z10SearchDestination(tabIndex = 2, subSegment = 1),
            keywords = "ung dung game per app 144fps memc noi suy khung hinh super resolution 1.5k sr monster+ super gyro con quay 插帧 超分 并发 ゲーム設定 フレーム補間 超解像",
        ),
        Z10SearchEntry(
            id = "gc_thermal",
            titleRes = R.string.gc_thermal_title,
            subtitleRes = R.string.gc_thermal_safety_note,
            categoryRes = R.string.search_cat_gc_thermal,
            destination = Z10SearchDestination(tabIndex = 2, subSegment = 2),
            keywords = "nhiet do bóp hiệu năng thermal 12 tier pem gamewatch uclamp brightness dim hbm sdr2hdr 温控 解温控 降频 亮度 温度制御 サーマル",
        ),
        Z10SearchEntry(
            id = "gc_sidebar",
            titleRes = R.string.gc_sidebar_preview_title,
            subtitleRes = R.string.gc_sidebar_mode,
            categoryRes = R.string.search_cat_gc_sidebar,
            destination = Z10SearchDestination(tabIndex = 2, subSegment = 3),
            keywords = "thanh ben gamecube sidebar anh nen video dock panel glass vien sang border blur 侧边栏 壁纸 毛玻璃 サイドバー",
        ),

        // ── CAMERA / ALBUM / LAB ──
        Z10SearchEntry(
            id = "cam_quality",
            titleRes = R.string.section_tier1_quality,
            subtitleRes = R.string.pref_h265_bitrate_desc,
            categoryRes = R.string.search_cat_camera,
            destination = Z10SearchDestination(tabIndex = 1, subSegment = 0),
            keywords = "camera may anh h265 hevc bitrate jpeg 99 ultra hdr full range audio 48khz thermal nhiet do pin yeu 相机 码率 画质 カメラ ビットレート",
        ),
        Z10SearchEntry(
            id = "cam_zeiss_pro",
            titleRes = R.string.section_tier1_features,
            subtitleRes = R.string.pref_zeiss_unlock_desc,
            categoryRes = R.string.search_cat_camera,
            destination = Z10SearchDestination(tabIndex = 1, subSegment = 0),
            keywords = "zeiss bokeh horizon 360 eis chong rung 50mp motion snap night dem torch den pin portrait chan dung art moon 蔡司 地平线 夜景 人像 ツァイス ポートレート",
        ),
        Z10SearchEntry(
            id = "cam_zoom_lut",
            titleRes = R.string.section_leica_color,
            subtitleRes = R.string.pref_leica_profile_desc,
            categoryRes = R.string.search_cat_camera,
            destination = Z10SearchDestination(tabIndex = 1, subSegment = 0),
            keywords = "leica lut cube 3d filter mau phim ricoh kodak zoom 4x 10x 23mm 35mm focal tieu cu 徕卡 滤镜 焦段 ライカ フィルター ズーム",
        ),
        Z10SearchEntry(
            id = "cam_watermark",
            titleRes = R.string.section_watermark_studio,
            subtitleRes = R.string.pref_wm_flagship_templates_desc,
            categoryRes = R.string.search_cat_camera,
            destination = Z10SearchDestination(tabIndex = 1, subSegment = 0),
            keywords = "watermark khung anh dau mo ten may slogan polaroid humanities 水印 边框 机型 ウォーターマーク",
        ),
        Z10SearchEntry(
            id = "cam_shutter",
            titleRes = R.string.section_shutter_ux,
            subtitleRes = R.string.pref_shutter_sound_mode_desc,
            categoryRes = R.string.search_cat_camera,
            destination = Z10SearchDestination(tabIndex = 1, subSegment = 0),
            keywords = "nut chup shutter sound am thanh chup im lang silent leica m11 hasselblad sound wave song am burst 100 快门 静音 声波 连拍 シャッター 消音",
        ),
        Z10SearchEntry(
            id = "cam_hal_pro",
            titleRes = R.string.section_tier2_hal,
            subtitleRes = R.string.pref_pro_video_log_desc,
            categoryRes = R.string.search_cat_camera,
            destination = Z10SearchDestination(tabIndex = 1, subSegment = 0),
            keywords = "hal pro video log raw proraw superraw dng 120fps audio focus 专业视频 原始格式 プロ動画",
        ),
        Z10SearchEntry(
            id = "album_all",
            titleRes = R.string.section_album_ai,
            subtitleRes = R.string.pref_album_ai_erase_desc,
            categoryRes = R.string.search_cat_album,
            destination = Z10SearchDestination(tabIndex = 1, subSegment = 1),
            keywords = "album gallery thu vien anh ai xoa vat the erase expand mo rong anh clarity livephoto audio eraser zeiss watermark lossless 100% 相册 消除 扩图 超清 アルバム 消しゴム",
        ),
        Z10SearchEntry(
            id = "cam_lab",
            titleRes = R.string.lab_title,
            subtitleRes = R.string.lab_subtitle,
            categoryRes = R.string.search_cat_lab,
            destination = Z10SearchDestination(tabIndex = 1, subSegment = 2),
            keywords = "lab phong lab dexkit scan quet tinh nang override ghi de method 实验室 扫描 覆写 ラボ スキャン",
        ),

        // ── SETTINGS & APPEARANCE ──
        Z10SearchEntry(
            id = "set_engine",
            titleRes = R.string.pref_ui_engine,
            subtitleRes = R.string.section_ui_engine,
            categoryRes = R.string.search_cat_settings,
            destination = Z10SearchDestination(tabIndex = 4, subSegment = 0),
            keywords = "giao dien ui engine coui miuix coloros hyperos theme chuyen giao dien 界面引擎 切换主题 UIエンジン",
        ),
        Z10SearchEntry(
            id = "set_language",
            titleRes = R.string.pref_language,
            subtitleRes = R.string.section_language,
            categoryRes = R.string.search_cat_settings,
            destination = Z10SearchDestination(tabIndex = 4, subSegment = 0),
            keywords = "ngon ngu language tieng viet english tieng nhat tieng trung 语言 中文 英語 日本語 言語",
        ),
        Z10SearchEntry(
            id = "set_appearance_bg",
            titleRes = R.string.studio_bg_mode,
            subtitleRes = R.string.studio_title,
            categoryRes = R.string.search_cat_settings,
            destination = Z10SearchDestination(tabIndex = 4, subSegment = 0),
            keywords = "hinh nen video dong mp4 anh nen the chu mau sac monet blur kinh mo icon thanh duoi kirino iko 背景 壁纸 视频 图标 颜色 テーマ 壁紙 アイコン",
        ),
        Z10SearchEntry(
            id = "set_dpi",
            titleRes = R.string.studio_page_scale,
            subtitleRes = R.string.pref_density_scale,
            categoryRes = R.string.search_cat_settings,
            destination = Z10SearchDestination(tabIndex = 4, subSegment = 0),
            keywords = "dpi ty le giao dien scale phong to thu nho density 缩放 密度 スケール",
        ),
        Z10SearchEntry(
            id = "set_backup",
            titleRes = R.string.section_backup,
            subtitleRes = R.string.pref_export_json_desc,
            categoryRes = R.string.search_cat_settings,
            destination = Z10SearchDestination(tabIndex = 4, subSegment = 0),
            keywords = "sao luu khoi phuc backup restore export import json z10theme 备份 恢复 导出 导入 バックアップ",
        ),
        Z10SearchEntry(
            id = "set_contact_github",
            titleRes = R.string.settings_contact_section,
            subtitleRes = R.string.settings_contact_gh_desc,
            categoryRes = R.string.search_cat_settings,
            destination = Z10SearchDestination(tabIndex = 4, subSegment = 0),
            keywords = "telegram minhkhoi github repo issue bug report bao loi lien he tac gia 反馈 仓库 源码 連絡 バグ報告",
        ),
        Z10SearchEntry(
            id = "diag_logs",
            titleRes = R.string.action_open_diagnostics,
            subtitleRes = R.string.diag_live_logs,
            categoryRes = R.string.search_cat_diag,
            destination = Z10SearchDestination(tabIndex = 0, openDiagnostics = true),
            keywords = "chan doan log nhat ky lsposed scope telemetry trang thai diagnostics status 诊断 日志 状态 診断 ログ",
        ),
    )

    fun normalize(input: String): String {
        if (input.isBlank()) return ""
        val decomposed = Normalizer.normalize(input.trim().lowercase(), Normalizer.Form.NFD)
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            when {
                ch == 'đ' || ch == 'ð' -> sb.append('d')
                Character.getType(ch) == Character.NON_SPACING_MARK.toInt() -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun search(context: Context, query: String): List<Z10SearchMatch> {
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) return emptyList()
        val tokens = normQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        val results = ArrayList<Z10SearchMatch>()
        for (entry in entries) {
            val title = context.getString(entry.titleRes)
            val subtitle = context.getString(entry.subtitleRes)
            val category = context.getString(entry.categoryRes)

            val normTitle = normalize(title)
            val normSub = normalize(subtitle)
            val normCat = normalize(category)
            val normKw = normalize(entry.keywords)
            val combined = "$normTitle $normSub $normCat $normKw"

            var matchedAll = true
            var score = 0
            for (tok in tokens) {
                when {
                    normTitle.startsWith(tok) -> score += 120
                    normTitle.contains(tok) -> score += 90
                    normKw.contains(tok) -> score += 65
                    normCat.contains(tok) -> score += 50
                    normSub.contains(tok) -> score += 35
                    combined.contains(tok) -> score += 20
                    else -> {
                        matchedAll = false
                        break
                    }
                }
            }
            if (matchedAll) {
                results.add(Z10SearchMatch(entry, title, subtitle, category, score))
            }
        }
        results.sortByDescending { it.score }
        return results
    }
}
