package com.z10cam.ui.coui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Clean, flagship-grade 24dp semantic vector icons for Z10 Vip (COUI 2.1).
 * Used for Bottom Navigation tabs, Home Suite Cards, and the Context-Aware Dynamic FAB.
 */
object CouiZ10Icons {

    val Home: ImageVector by lazy {
        ImageVector.Builder("Z10Home", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 10.5f)
                lineTo(12f, 3.8f)
                lineTo(20.5f, 10.5f)
                moveTo(5.8f, 9.2f)
                verticalLineTo(19.2f)
                arcToRelative(1.5f, 1.5f, 0f, false, false, 1.5f, 1.5f)
                horizontalLineTo(16.7f)
                arcToRelative(1.5f, 1.5f, 0f, false, false, 1.5f, -1.5f)
                verticalLineTo(9.2f)
                moveTo(9.8f, 20.7f)
                verticalLineTo(14.8f)
                arcToRelative(1.2f, 1.2f, 0f, false, true, 1.2f, -1.2f)
                horizontalLineTo(13f)
                arcToRelative(1.2f, 1.2f, 0f, false, true, 1.2f, 1.2f)
                verticalLineTo(20.7f)
            }
        }.build()
    }

    val Camera: ImageVector by lazy {
        ImageVector.Builder("Z10Camera", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.5f, 7.5f)
                horizontalLineTo(7.4f)
                lineTo(9.0f, 5.2f)
                horizontalLineTo(15.0f)
                lineTo(16.6f, 7.5f)
                horizontalLineTo(19.5f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, 2.0f, 2.0f)
                verticalLineTo(17.5f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, -2.0f, 2.0f)
                horizontalLineTo(4.5f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, -2.0f, -2.0f)
                verticalLineTo(9.5f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, 2.0f, -2.0f)
                close()
                moveTo(12f, 10.0f)
                arcToRelative(3.4f, 3.4f, 0f, true, false, 0f, 6.8f)
                arcToRelative(3.4f, 3.4f, 0f, true, false, 0f, -6.8f)
            }
        }.build()
    }

    val Album: ImageVector by lazy {
        ImageVector.Builder("Z10Album", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.2f, 4.2f)
                horizontalLineTo(18.8f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, 2.0f, 2.0f)
                verticalLineTo(17.8f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, -2.0f, 2.0f)
                horizontalLineTo(5.2f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, -2.0f, -2.0f)
                verticalLineTo(6.2f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, 2.0f, -2.0f)
                close()
                moveTo(3.5f, 16.4f)
                lineTo(8.5f, 11.8f)
                lineTo(12.2f, 15.2f)
                lineTo(15.6f, 12.2f)
                lineTo(20.5f, 16.8f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(8.8f, 7.6f)
                arcToRelative(1.35f, 1.35f, 0f, true, false, 0f, 2.7f)
                arcToRelative(1.35f, 1.35f, 0f, true, false, 0f, -2.7f)
            }
        }.build()
    }

    val Lab: ImageVector by lazy {
        ImageVector.Builder("Z10Lab", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9.2f, 4.0f)
                horizontalLineTo(14.8f)
                moveTo(10.2f, 4.0f)
                verticalLineTo(9.2f)
                lineTo(5.4f, 17.6f)
                arcToRelative(1.8f, 1.8f, 0f, false, false, 1.55f, 2.7f)
                horizontalLineTo(17.05f)
                arcToRelative(1.8f, 1.8f, 0f, false, false, 1.55f, -2.7f)
                lineTo(13.8f, 9.2f)
                verticalLineTo(4.0f)
                moveTo(7.4f, 14.8f)
                horizontalLineTo(16.6f)
            }
        }.build()
    }

    val Gamepad: ImageVector by lazy {
        ImageVector.Builder("Z10Gamepad", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.6f, 7.0f)
                horizontalLineTo(17.4f)
                curveTo(19.6f, 7.0f, 21.2f, 8.9f, 21.4f, 11.4f)
                lineTo(21.8f, 15.4f)
                curveTo(22.0f, 17.5f, 20.1f, 19.0f, 18.2f, 18.2f)
                lineTo(15.6f, 16.4f)
                horizontalLineTo(8.4f)
                lineTo(5.8f, 18.2f)
                curveTo(3.9f, 19.0f, 2.0f, 17.5f, 2.2f, 15.4f)
                lineTo(2.6f, 11.4f)
                curveTo(2.8f, 8.9f, 4.4f, 7.0f, 6.6f, 7.0f)
                close()
                moveTo(6.2f, 11.8f)
                horizontalLineTo(9.8f)
                moveTo(8.0f, 10.0f)
                verticalLineTo(13.6f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.3f, 10.1f)
                arcToRelative(1.0f, 1.0f, 0f, true, false, 0f, 2.0f)
                arcToRelative(1.0f, 1.0f, 0f, true, false, 0f, -2.0f)
                moveTo(17.6f, 12.1f)
                arcToRelative(1.0f, 1.0f, 0f, true, false, 0f, 2.0f)
                arcToRelative(1.0f, 1.0f, 0f, true, false, 0f, -2.0f)
            }
        }.build()
    }

    val OriginIsland: ImageVector by lazy {
        ImageVector.Builder("Z10OriginIsland", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Sleek Origin Island capsule pill
                moveTo(6.5f, 6.2f)
                horizontalLineTo(17.5f)
                arcToRelative(3.6f, 3.6f, 0f, false, true, 0f, 7.2f)
                horizontalLineTo(6.5f)
                arcToRelative(3.6f, 3.6f, 0f, false, true, 0f, -7.2f)
                close()
                // Subtle glowing wave arc underneath
                moveTo(6.2f, 17.6f)
                curveTo(8.8f, 19.6f, 15.2f, 19.6f, 17.8f, 17.6f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.4f, 8.7f)
                arcToRelative(1.1f, 1.1f, 0f, true, false, 0f, 2.2f)
                arcToRelative(1.1f, 1.1f, 0f, true, false, 0f, -2.2f)
            }
        }.build()
    }

    val Lockscreen: ImageVector by lazy {
        ImageVector.Builder("Z10Lockscreen", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.5f, 10.6f)
                horizontalLineTo(17.5f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, 1.8f, 1.8f)
                verticalLineTo(18.6f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, -1.8f, 1.8f)
                horizontalLineTo(6.5f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, -1.8f, -1.8f)
                verticalLineTo(12.4f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, 1.8f, -1.8f)
                close()
                moveTo(8.5f, 10.6f)
                verticalLineTo(7.6f)
                arcToRelative(3.5f, 3.5f, 0f, false, true, 7.0f, 0f)
                verticalLineTo(10.6f)
                moveTo(12f, 14.5f)
                verticalLineTo(16.8f)
            }
        }.build()
    }

    val SystemTune: ImageVector by lazy {
        ImageVector.Builder("Z10SystemTune", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.0f, 7.0f); horizontalLineTo(20.0f)
                moveTo(4.0f, 12.0f); horizontalLineTo(20.0f)
                moveTo(4.0f, 17.0f); horizontalLineTo(20.0f)
                moveTo(9.0f, 4.8f); verticalLineTo(9.2f)
                moveTo(15.0f, 9.8f); verticalLineTo(14.2f)
                moveTo(10.5f, 14.8f); verticalLineTo(19.2f)
            }
        }.build()
    }

    val Settings: ImageVector by lazy {
        ImageVector.Builder("Z10Settings", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 8.6f)
                arcToRelative(3.4f, 3.4f, 0f, true, false, 0f, 6.8f)
                arcToRelative(3.4f, 3.4f, 0f, true, false, 0f, -6.8f)
                moveTo(12f, 3.2f); verticalLineTo(5.3f)
                moveTo(12f, 18.7f); verticalLineTo(20.8f)
                moveTo(3.2f, 12f); horizontalLineTo(5.3f)
                moveTo(18.7f, 12f); horizontalLineTo(20.8f)
                moveTo(5.8f, 5.8f); lineTo(7.3f, 7.3f)
                moveTo(16.7f, 16.7f); lineTo(18.2f, 18.2f)
                moveTo(18.2f, 5.8f); lineTo(16.7f, 7.3f)
                moveTo(7.3f, 16.7f); lineTo(5.8f, 18.2f)
            }
        }.build()
    }

    val Search: ImageVector by lazy {
        ImageVector.Builder("Z10Search", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(11.0f, 4.5f)
                arcToRelative(6.5f, 6.5f, 0f, true, false, 0f, 13.0f)
                arcToRelative(6.5f, 6.5f, 0f, true, false, 0f, -13.0f)
                moveTo(16.0f, 16.0f)
                lineTo(20.2f, 20.2f)
            }
        }.build()
    }

    val Close: ImageVector by lazy {
        ImageVector.Builder("Z10Close", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f)
            }
        }.build()
    }
}
