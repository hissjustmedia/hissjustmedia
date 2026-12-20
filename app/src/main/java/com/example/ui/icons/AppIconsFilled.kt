package com.example.ui.icons.filled

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.icons.addSolidPath
import com.example.ui.icons.buildAppIcon
import com.example.ui.icons.buildMultiPathAppIcon

private var _filled_autoAwesome: ImageVector? = null
val Icons.Filled.AutoAwesome: ImageVector
    get() {
        _filled_autoAwesome?.let { return it }
        return buildAppIcon("Filled.AutoAwesome") {
            moveTo(19.0f, 9.0f)
            lineToRelative(1.25f, -2.75f)
            lineTo(23.0f, 5.0f)
            lineToRelative(-2.75f, -1.25f)
            lineTo(19.0f, 1f)
            lineToRelative(-1.25f, 2.75f)
            lineTo(15.0f, 5.0f)
            lineToRelative(2.75f, 1.25f)
            lineTo(19.0f, 9.0f)
            close()
            moveTo(11.5f, 9.5f)
            lineTo(9.0f, 4.0f)
            lineTo(6.5f, 9.5f)
            lineTo(1f, 12.0f)
            lineToRelative(5.5f, 2.5f)
            lineTo(9.0f, 20.0f)
            lineToRelative(2.5f, -5.5f)
            lineTo(17.0f, 12.0f)
            lineToRelative(-5.5f, -2.5f)
            close()
            moveTo(19.0f, 15.0f)
            lineToRelative(-1.25f, 2.75f)
            lineTo(15.0f, 19.0f)
            lineToRelative(2.75f, 1.25f)
            lineTo(19.0f, 23.0f)
            lineToRelative(1.25f, -2.75f)
            lineTo(23.0f, 19.0f)
            lineToRelative(-2.75f, -1.25f)
            lineTo(19.0f, 15.0f)
            close()
        }.also { _filled_autoAwesome = it }
    }

private var _filled_autorenew: ImageVector? = null
val Icons.Filled.Autorenew: ImageVector
    get() {
        _filled_autorenew?.let { return it }
        return buildAppIcon("Filled.Autorenew") {
            moveTo(12.0f, 6.0f)
            verticalLineToRelative(3.0f)
            lineToRelative(4.0f, -4.0f)
            lineToRelative(-4.0f, -4.0f)
            verticalLineToRelative(3.0f)
            curveToRelative(-4.42f, 0f, -8.0f, 3.58f, -8.0f, 8.0f)
            curveToRelative(0f, 1.57f, 0.46f, 3.03f, 1.24f, 4.26f)
            lineTo(6.7f, 14.8f)
            curveToRelative(-0.45f, -0.83f, -0.7f, -1.79f, -0.7f, -2.8f)
            curveToRelative(0f, -3.31f, 2.69f, -6.0f, 6.0f, -6.0f)
            close()
            moveTo(18.76f, 7.74f)
            lineTo(17.3f, 9.2f)
            curveToRelative(0.44f, 0.84f, 0.7f, 1.79f, 0.7f, 2.8f)
            curveToRelative(0f, 3.31f, -2.69f, 6.0f, -6.0f, 6.0f)
            verticalLineToRelative(-3.0f)
            lineToRelative(-4.0f, 4.0f)
            lineToRelative(4.0f, 4.0f)
            verticalLineToRelative(-3.0f)
            curveToRelative(4.42f, 0f, 8.0f, -3.58f, 8.0f, -8.0f)
            curveToRelative(0f, -1.57f, -0.46f, -3.03f, -1.24f, -4.26f)
            close()
        }.also { _filled_autorenew = it }
    }

private var _filled_bookmark: ImageVector? = null
val Icons.Filled.Bookmark: ImageVector
    get() {
        _filled_bookmark?.let { return it }
        return buildAppIcon("Filled.Bookmark") {
            moveTo(17.0f, 3.0f)
            horizontalLineTo(7.0f)
            curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
            lineTo(5.0f, 21.0f)
            lineToRelative(7.0f, -3.0f)
            lineToRelative(7.0f, 3.0f)
            verticalLineTo(5.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
        }.also { _filled_bookmark = it }
    }

private var _filled_cast: ImageVector? = null
val Icons.Filled.Cast: ImageVector
    get() {
        _filled_cast?.let { return it }
        return buildAppIcon("Filled.Cast") {
            moveTo(21.0f, 3.0f)
            lineTo(3.0f, 3.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(3.0f)
            horizontalLineToRelative(2f)
            lineTo(3.0f, 5.0f)
            horizontalLineToRelative(18.0f)
            verticalLineToRelative(14.0f)
            horizontalLineToRelative(-7.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(7.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            lineTo(23.0f, 5.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(1f, 18.0f)
            verticalLineToRelative(3.0f)
            horizontalLineToRelative(3.0f)
            curveToRelative(0f, -1.66f, -1.34f, -3.0f, -3.0f, -3.0f)
            close()
            moveTo(1f, 14.0f)
            verticalLineToRelative(2f)
            curveToRelative(2.76f, 0f, 5.0f, 2.24f, 5.0f, 5.0f)
            horizontalLineToRelative(2f)
            curveToRelative(0f, -3.87f, -3.13f, -7.0f, -7.0f, -7.0f)
            close()
            moveTo(1f, 10.0f)
            verticalLineToRelative(2f)
            curveToRelative(4.97f, 0f, 9.0f, 4.03f, 9.0f, 9.0f)
            horizontalLineToRelative(2f)
            curveToRelative(0f, -6.08f, -4.93f, -11.0f, -11.0f, -11.0f)
            close()
        }.also { _filled_cast = it }
    }

private var _filled_checkBox: ImageVector? = null
val Icons.Filled.CheckBox: ImageVector
    get() {
        _filled_checkBox?.let { return it }
        return buildAppIcon("Filled.CheckBox") {
            moveTo(19.0f, 3.0f)
            lineTo(5.0f, 3.0f)
            curveToRelative(-1.11f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(14.0f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(14.0f)
            curveToRelative(1.11f, 0f, 2f, -0.9f, 2f, -2.0f)
            lineTo(21.0f, 5.0f)
            curveToRelative(0f, -1.1f, -0.89f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(10.0f, 17.0f)
            lineToRelative(-5.0f, -5.0f)
            lineToRelative(1.41f, -1.41f)
            lineTo(10.0f, 14.17f)
            lineToRelative(7.59f, -7.59f)
            lineTo(19.0f, 8.0f)
            lineToRelative(-9.0f, 9.0f)
            close()
        }.also { _filled_checkBox = it }
    }

private var _filled_checkBoxOutlineBlank: ImageVector? = null
val Icons.Filled.CheckBoxOutlineBlank: ImageVector
    get() {
        _filled_checkBoxOutlineBlank?.let { return it }
        return buildAppIcon("Filled.CheckBoxOutlineBlank") {
            moveTo(19.0f, 5.0f)
            verticalLineToRelative(14.0f)
            horizontalLineTo(5.0f)
            verticalLineTo(5.0f)
            horizontalLineToRelative(14.0f)
            moveToRelative(0f, -2.0f)
            horizontalLineTo(5.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(14.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            verticalLineTo(5.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
        }.also { _filled_checkBoxOutlineBlank = it }
    }

private var _filled_chevronRight: ImageVector? = null
val Icons.Filled.ChevronRight: ImageVector
    get() {
        _filled_chevronRight?.let { return it }
        return buildAppIcon("Filled.ChevronRight") {
            moveTo(10.0f, 6.0f)
            lineTo(8.59f, 7.41f)
            lineTo(13.17f, 12.0f)
            lineToRelative(-4.58f, 4.59f)
            lineTo(10.0f, 18.0f)
            lineToRelative(6.0f, -6.0f)
            close()
        }.also { _filled_chevronRight = it }
    }

private var _filled_cleaningServices: ImageVector? = null
val Icons.Filled.CleaningServices: ImageVector
    get() {
        _filled_cleaningServices?.let { return it }
        return buildAppIcon("Filled.CleaningServices") {
            moveTo(16.0f, 11.0f)
            horizontalLineToRelative(-1.0f)
            verticalLineTo(3.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            horizontalLineToRelative(-2.0f)
            curveTo(9.9f, 1f, 9.0f, 1.9f, 9.0f, 3.0f)
            verticalLineToRelative(8.0f)
            horizontalLineTo(8.0f)
            curveToRelative(-2.76f, 0f, -5.0f, 2.24f, -5.0f, 5.0f)
            verticalLineToRelative(7.0f)
            horizontalLineToRelative(18.0f)
            verticalLineToRelative(-7.0f)
            curveTo(21.0f, 13.24f, 18.76f, 11.0f, 16.0f, 11.0f)
            close()
            moveTo(19.0f, 21.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(-3.0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
            verticalLineToRelative(3.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(-3.0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
            verticalLineToRelative(3.0f)
            horizontalLineTo(9.0f)
            verticalLineToRelative(-3.0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
            verticalLineToRelative(3.0f)
            horizontalLineTo(5.0f)
            verticalLineToRelative(-5.0f)
            curveToRelative(0f, -1.65f, 1.35f, -3.0f, 3.0f, -3.0f)
            horizontalLineToRelative(8.0f)
            curveToRelative(1.65f, 0f, 3.0f, 1.35f, 3.0f, 3.0f)
            verticalLineTo(21.0f)
            close()
        }.also { _filled_cleaningServices = it }
    }

private var _filled_closedCaption: ImageVector? = null
val Icons.Filled.ClosedCaption: ImageVector
    get() {
        _filled_closedCaption?.let { return it }
        return buildAppIcon("Filled.ClosedCaption") {
            moveTo(19.0f, 4.0f)
            lineTo(5.0f, 4.0f)
            curveToRelative(-1.11f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(12.0f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(14.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            lineTo(21.0f, 6.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(11.0f, 11.0f)
            lineTo(9.5f, 11.0f)
            verticalLineToRelative(-0.5f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(3.0f)
            horizontalLineToRelative(2f)
            lineTo(9.5f, 13.0f)
            lineTo(11.0f, 13.0f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
            lineTo(7.0f, 15.0f)
            curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
            verticalLineToRelative(-4.0f)
            curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
            horizontalLineToRelative(3.0f)
            curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
            verticalLineToRelative(1f)
            close()
            moveTo(18.0f, 11.0f)
            horizontalLineToRelative(-1.5f)
            verticalLineToRelative(-0.5f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(3.0f)
            horizontalLineToRelative(2f)
            lineTo(16.5f, 13.0f)
            lineTo(18.0f, 13.0f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
            horizontalLineToRelative(-3.0f)
            curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
            verticalLineToRelative(-4.0f)
            curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
            horizontalLineToRelative(3.0f)
            curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
            verticalLineToRelative(1f)
            close()
        }.also { _filled_closedCaption = it }
    }

private var _filled_darkMode: ImageVector? = null
val Icons.Filled.DarkMode: ImageVector
    get() {
        _filled_darkMode?.let { return it }
        return buildAppIcon("Filled.DarkMode") {
            moveTo(12.0f, 3.0f)
            curveToRelative(-4.97f, 0f, -9.0f, 4.03f, -9.0f, 9.0f)
            reflectiveCurveToRelative(4.03f, 9.0f, 9.0f, 9.0f)
            reflectiveCurveToRelative(9.0f, -4.03f, 9.0f, -9.0f)
            curveToRelative(0f, -0.46f, -0.04f, -0.92f, -0.1f, -1.36f)
            curveToRelative(-0.98f, 1.37f, -2.58f, 2.26f, -4.4f, 2.26f)
            curveToRelative(-2.98f, 0f, -5.4f, -2.42f, -5.4f, -5.4f)
            curveToRelative(0f, -1.81f, 0.89f, -3.42f, 2.26f, -4.4f)
            curveTo(12.92f, 3.04f, 12.46f, 3.0f, 12.0f, 3.0f)
            lineTo(12.0f, 3.0f)
            close()
        }.also { _filled_darkMode = it }
    }

private var _filled_deleteOutline: ImageVector? = null
val Icons.Filled.DeleteOutline: ImageVector
    get() {
        _filled_deleteOutline?.let { return it }
        return buildAppIcon("Filled.DeleteOutline") {
            moveTo(6.0f, 19.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(8.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            lineTo(18.0f, 7.0f)
            lineTo(6.0f, 7.0f)
            verticalLineToRelative(12.0f)
            close()
            moveTo(8.0f, 9.0f)
            horizontalLineToRelative(8.0f)
            verticalLineToRelative(10.0f)
            lineTo(8.0f, 19.0f)
            lineTo(8.0f, 9.0f)
            close()
            moveTo(15.5f, 4.0f)
            lineToRelative(-1.0f, -1.0f)
            horizontalLineToRelative(-5.0f)
            lineToRelative(-1.0f, 1f)
            lineTo(5.0f, 4.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(14.0f)
            lineTo(19.0f, 4.0f)
            close()
        }.also { _filled_deleteOutline = it }
    }

private var _filled_deleteSweep: ImageVector? = null
val Icons.Filled.DeleteSweep: ImageVector
    get() {
        _filled_deleteSweep?.let { return it }
        return buildAppIcon("Filled.DeleteSweep") {
            moveTo(15.0f, 16.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-4.0f)
            close()
            moveTo(15.0f, 8.0f)
            horizontalLineToRelative(7.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-7.0f)
            close()
            moveTo(15.0f, 12.0f)
            horizontalLineToRelative(6.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-6.0f)
            close()
            moveTo(3.0f, 18.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(6.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            lineTo(13.0f, 8.0f)
            lineTo(3.0f, 8.0f)
            verticalLineToRelative(10.0f)
            close()
            moveTo(14.0f, 5.0f)
            horizontalLineToRelative(-3.0f)
            lineToRelative(-1.0f, -1.0f)
            lineTo(6.0f, 4.0f)
            lineTo(5.0f, 5.0f)
            lineTo(2f, 5.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(12.0f)
            close()
        }.also { _filled_deleteSweep = it }
    }

private var _filled_download: ImageVector? = null
val Icons.Filled.Download: ImageVector
    get() {
        _filled_download?.let { return it }
        return buildAppIcon("Filled.Download") {
            moveTo(5.0f, 20.0f)
            horizontalLineToRelative(14.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineTo(5.0f)
            verticalLineTo(20.0f)
            close()
            moveTo(19.0f, 9.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineTo(3.0f)
            horizontalLineTo(9.0f)
            verticalLineToRelative(6.0f)
            horizontalLineTo(5.0f)
            lineToRelative(7.0f, 7.0f)
            lineTo(19.0f, 9.0f)
            close()
        }.also { _filled_download = it }
    }

private var _filled_downloadDone: ImageVector? = null
val Icons.Filled.DownloadDone: ImageVector
    get() {
        _filled_downloadDone?.let { return it }
        return buildMultiPathAppIcon("Filled.DownloadDone") {
            addSolidPath() {
                moveTo(20.13f, 5.41f)
                lineToRelative(-1.41f, -1.41f)
                lineToRelative(-9.19f, 9.19f)
                lineToRelative(-4.25f, -4.24f)
                lineToRelative(-1.41f, 1.41f)
                lineToRelative(5.66f, 5.66f)
                close()
            }
            addSolidPath() {
                moveTo(5.0f, 18.0f)
                horizontalLineToRelative(14.0f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-14.0f)
                close()
            }
        }.also { _filled_downloadDone = it }
    }

private var _filled_downloading: ImageVector? = null
val Icons.Filled.Downloading: ImageVector
    get() {
        _filled_downloading?.let { return it }
        return buildAppIcon("Filled.Downloading") {
            moveTo(18.32f, 4.26f)
            curveTo(16.84f, 3.05f, 15.01f, 2.25f, 13.0f, 2.05f)
            verticalLineToRelative(2.02f)
            curveToRelative(1.46f, 0.18f, 2.79f, 0.76f, 3.9f, 1.62f)
            lineTo(18.32f, 4.26f)
            close()
            moveTo(19.93f, 11.0f)
            horizontalLineToRelative(2.02f)
            curveToRelative(-0.2f, -2.01f, -1.0f, -3.84f, -2.21f, -5.32f)
            lineTo(18.31f, 7.1f)
            curveTo(19.17f, 8.21f, 19.75f, 9.54f, 19.93f, 11.0f)
            close()
            moveTo(18.31f, 16.9f)
            lineToRelative(1.43f, 1.43f)
            curveToRelative(1.21f, -1.48f, 2.01f, -3.32f, 2.21f, -5.32f)
            horizontalLineToRelative(-2.02f)
            curveTo(19.75f, 14.46f, 19.17f, 15.79f, 18.31f, 16.9f)
            close()
            moveTo(13.0f, 19.93f)
            verticalLineToRelative(2.02f)
            curveToRelative(2.01f, -0.2f, 3.84f, -1.0f, 5.32f, -2.21f)
            lineToRelative(-1.43f, -1.43f)
            curveTo(15.79f, 19.17f, 14.46f, 19.75f, 13.0f, 19.93f)
            close()
            moveTo(13.0f, 12.0f)
            verticalLineTo(7.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(5.0f)
            horizontalLineTo(7.0f)
            lineToRelative(5.0f, 5.0f)
            lineToRelative(5.0f, -5.0f)
            horizontalLineTo(13.0f)
            close()
            moveTo(11.0f, 19.93f)
            verticalLineToRelative(2.02f)
            curveToRelative(-5.05f, -0.5f, -9.0f, -4.76f, -9.0f, -9.95f)
            reflectiveCurveToRelative(3.95f, -9.45f, 9.0f, -9.95f)
            verticalLineToRelative(2.02f)
            curveTo(7.05f, 4.56f, 4.0f, 7.92f, 4.0f, 12.0f)
            reflectiveCurveTo(7.05f, 19.44f, 11.0f, 19.93f)
            close()
        }.also { _filled_downloading = it }
    }

private var _filled_emojiEvents: ImageVector? = null
val Icons.Filled.EmojiEvents: ImageVector
    get() {
        _filled_emojiEvents?.let { return it }
        return buildAppIcon("Filled.EmojiEvents") {
            moveTo(19.0f, 5.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineTo(3.0f)
            horizontalLineTo(7.0f)
            verticalLineToRelative(2f)
            horizontalLineTo(5.0f)
            curveTo(3.9f, 5.0f, 3.0f, 5.9f, 3.0f, 7.0f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 2.55f, 1.92f, 4.63f, 4.39f, 4.94f)
            curveToRelative(0.63f, 1.5f, 1.98f, 2.63f, 3.61f, 2.96f)
            verticalLineTo(19.0f)
            horizontalLineTo(7.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(10.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(-3.1f)
            curveToRelative(1.63f, -0.33f, 2.98f, -1.46f, 3.61f, -2.96f)
            curveTo(19.08f, 12.63f, 21.0f, 10.55f, 21.0f, 8.0f)
            verticalLineTo(7.0f)
            curveTo(21.0f, 5.9f, 20.1f, 5.0f, 19.0f, 5.0f)
            close()
            moveTo(5.0f, 8.0f)
            verticalLineTo(7.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(3.82f)
            curveTo(5.84f, 10.4f, 5.0f, 9.3f, 5.0f, 8.0f)
            close()
            moveTo(19.0f, 8.0f)
            curveToRelative(0f, 1.3f, -0.84f, 2.4f, -2.0f, 2.82f)
            verticalLineTo(7.0f)
            horizontalLineToRelative(2f)
            verticalLineTo(8.0f)
            close()
        }.also { _filled_emojiEvents = it }
    }

private var _filled_errorOutline: ImageVector? = null
val Icons.Filled.ErrorOutline: ImageVector
    get() {
        _filled_errorOutline?.let { return it }
        return buildAppIcon("Filled.ErrorOutline") {
            moveTo(11.0f, 15.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-2.0f)
            close()
            moveTo(11.0f, 7.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(6.0f)
            horizontalLineToRelative(-2.0f)
            close()
            moveTo(11.99f, 2f)
            curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12.0f)
            reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
            curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
            reflectiveCurveTo(17.52f, 2f, 11.99f, 2f)
            close()
            moveTo(12.0f, 20.0f)
            curveToRelative(-4.42f, 0f, -8.0f, -3.58f, -8.0f, -8.0f)
            reflectiveCurveToRelative(3.58f, -8.0f, 8.0f, -8.0f)
            reflectiveCurveToRelative(8.0f, 3.58f, 8.0f, 8.0f)
            reflectiveCurveToRelative(-3.58f, 8.0f, -8.0f, 8.0f)
            close()
        }.also { _filled_errorOutline = it }
    }

private var _filled_explore: ImageVector? = null
val Icons.Filled.Explore: ImageVector
    get() {
        _filled_explore?.let { return it }
        return buildAppIcon("Filled.Explore") {
            moveTo(12.0f, 10.9f)
            curveToRelative(-0.61f, 0f, -1.1f, 0.49f, -1.1f, 1.1f)
            reflectiveCurveToRelative(0.49f, 1.1f, 1.1f, 1.1f)
            curveToRelative(0.61f, 0f, 1.1f, -0.49f, 1.1f, -1.1f)
            reflectiveCurveToRelative(-0.49f, -1.1f, -1.1f, -1.1f)
            close()
            moveTo(12.0f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12.0f)
            reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
            reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
            reflectiveCurveTo(17.52f, 2f, 12.0f, 2f)
            close()
            moveTo(14.19f, 14.19f)
            lineTo(6.0f, 18.0f)
            lineToRelative(3.81f, -8.19f)
            lineTo(18.0f, 6.0f)
            lineToRelative(-3.81f, 8.19f)
            close()
        }.also { _filled_explore = it }
    }

private var _filled_fiberManualRecord: ImageVector? = null
val Icons.Filled.FiberManualRecord: ImageVector
    get() {
        _filled_fiberManualRecord?.let { return it }
        return buildAppIcon("Filled.FiberManualRecord") {
            moveTo(12.0f, 12.0f)
            moveToRelative(-8.0f, 0f)
            arcToRelative(8.0f, 8.0f, 0f, true, true, 16.0f, 0f)
            arcToRelative(8.0f, 8.0f, 0f, true, true, -16.0f, 0f)
        }.also { _filled_fiberManualRecord = it }
    }

private var _filled_fullscreen: ImageVector? = null
val Icons.Filled.Fullscreen: ImageVector
    get() {
        _filled_fullscreen?.let { return it }
        return buildAppIcon("Filled.Fullscreen") {
            moveTo(7.0f, 14.0f)
            lineTo(5.0f, 14.0f)
            verticalLineToRelative(5.0f)
            horizontalLineToRelative(5.0f)
            verticalLineToRelative(-2.0f)
            lineTo(7.0f, 17.0f)
            verticalLineToRelative(-3.0f)
            close()
            moveTo(5.0f, 10.0f)
            horizontalLineToRelative(2f)
            lineTo(7.0f, 7.0f)
            horizontalLineToRelative(3.0f)
            lineTo(10.0f, 5.0f)
            lineTo(5.0f, 5.0f)
            verticalLineToRelative(5.0f)
            close()
            moveTo(17.0f, 17.0f)
            horizontalLineToRelative(-3.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(5.0f)
            verticalLineToRelative(-5.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(3.0f)
            close()
            moveTo(14.0f, 5.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(3.0f)
            verticalLineToRelative(3.0f)
            horizontalLineToRelative(2f)
            lineTo(19.0f, 5.0f)
            horizontalLineToRelative(-5.0f)
            close()
        }.also { _filled_fullscreen = it }
    }

private var _filled_fullscreenExit: ImageVector? = null
val Icons.Filled.FullscreenExit: ImageVector
    get() {
        _filled_fullscreenExit?.let { return it }
        return buildAppIcon("Filled.FullscreenExit") {
            moveTo(5.0f, 16.0f)
            horizontalLineToRelative(3.0f)
            verticalLineToRelative(3.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-5.0f)
            lineTo(5.0f, 14.0f)
            verticalLineToRelative(2f)
            close()
            moveTo(8.0f, 8.0f)
            lineTo(5.0f, 8.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(5.0f)
            lineTo(10.0f, 5.0f)
            lineTo(8.0f, 5.0f)
            verticalLineToRelative(3.0f)
            close()
            moveTo(14.0f, 19.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-3.0f)
            horizontalLineToRelative(3.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(-5.0f)
            verticalLineToRelative(5.0f)
            close()
            moveTo(16.0f, 8.0f)
            lineTo(16.0f, 5.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(5.0f)
            horizontalLineToRelative(5.0f)
            lineTo(19.0f, 8.0f)
            horizontalLineToRelative(-3.0f)
            close()
        }.also { _filled_fullscreenExit = it }
    }

private var _filled_graphicEq: ImageVector? = null
val Icons.Filled.GraphicEq: ImageVector
    get() {
        _filled_graphicEq?.let { return it }
        return buildAppIcon("Filled.GraphicEq") {
            moveTo(7.0f, 18.0f)
            horizontalLineToRelative(2f)
            lineTo(9.0f, 6.0f)
            lineTo(7.0f, 6.0f)
            verticalLineToRelative(12.0f)
            close()
            moveTo(11.0f, 22.0f)
            horizontalLineToRelative(2f)
            lineTo(13.0f, 2f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(20.0f)
            close()
            moveTo(3.0f, 14.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-4.0f)
            lineTo(3.0f, 10.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(15.0f, 18.0f)
            horizontalLineToRelative(2f)
            lineTo(17.0f, 6.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(12.0f)
            close()
            moveTo(19.0f, 10.0f)
            verticalLineToRelative(4.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-4.0f)
            horizontalLineToRelative(-2.0f)
            close()
        }.also { _filled_graphicEq = it }
    }

private var _filled_highQuality: ImageVector? = null
val Icons.Filled.HighQuality: ImageVector
    get() {
        _filled_highQuality?.let { return it }
        return buildAppIcon("Filled.HighQuality") {
            moveTo(19.0f, 4.0f)
            lineTo(5.0f, 4.0f)
            curveToRelative(-1.11f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(12.0f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(14.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            lineTo(21.0f, 6.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(11.0f, 15.0f)
            lineTo(9.5f, 15.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(2f)
            lineTo(6.0f, 15.0f)
            lineTo(6.0f, 9.0f)
            horizontalLineToRelative(1.5f)
            verticalLineToRelative(2.5f)
            horizontalLineToRelative(2f)
            lineTo(9.5f, 9.0f)
            lineTo(11.0f, 9.0f)
            verticalLineToRelative(6.0f)
            close()
            moveTo(18.0f, 14.0f)
            curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
            horizontalLineToRelative(-0.75f)
            verticalLineToRelative(1.5f)
            horizontalLineToRelative(-1.5f)
            lineTo(14.75f, 15.0f)
            lineTo(14.0f, 15.0f)
            curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
            verticalLineToRelative(-4.0f)
            curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
            horizontalLineToRelative(3.0f)
            curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(14.5f, 13.5f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-3.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(3.0f)
            close()
        }.also { _filled_highQuality = it }
    }

private var _filled_history: ImageVector? = null
val Icons.Filled.History: ImageVector
    get() {
        _filled_history?.let { return it }
        return buildAppIcon("Filled.History") {
            moveTo(13.0f, 3.0f)
            curveToRelative(-4.97f, 0f, -9.0f, 4.03f, -9.0f, 9.0f)
            lineTo(1f, 12.0f)
            lineToRelative(3.89f, 3.89f)
            lineToRelative(0.07f, 0.14f)
            lineTo(9.0f, 12.0f)
            lineTo(6.0f, 12.0f)
            curveToRelative(0f, -3.87f, 3.13f, -7.0f, 7.0f, -7.0f)
            reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
            reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
            curveToRelative(-1.93f, 0f, -3.68f, -0.79f, -4.94f, -2.06f)
            lineToRelative(-1.42f, 1.42f)
            curveTo(8.27f, 19.99f, 10.51f, 21.0f, 13.0f, 21.0f)
            curveToRelative(4.97f, 0f, 9.0f, -4.03f, 9.0f, -9.0f)
            reflectiveCurveToRelative(-4.03f, -9.0f, -9.0f, -9.0f)
            close()
            moveTo(12.0f, 8.0f)
            verticalLineToRelative(5.0f)
            lineToRelative(4.28f, 2.54f)
            lineToRelative(0.72f, -1.21f)
            lineToRelative(-3.5f, -2.08f)
            lineTo(13.5f, 8.0f)
            lineTo(12.0f, 8.0f)
            close()
        }.also { _filled_history = it }
    }

private var _filled_image: ImageVector? = null
val Icons.Filled.Image: ImageVector
    get() {
        _filled_image?.let { return it }
        return buildAppIcon("Filled.Image") {
            moveTo(21.0f, 19.0f)
            verticalLineTo(5.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            horizontalLineTo(5.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(14.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            close()
            moveTo(8.5f, 13.5f)
            lineToRelative(2.5f, 3.01f)
            lineTo(14.5f, 12.0f)
            lineToRelative(4.5f, 6.0f)
            horizontalLineTo(5.0f)
            lineToRelative(3.5f, -4.5f)
            close()
        }.also { _filled_image = it }
    }

private var _filled_language: ImageVector? = null
val Icons.Filled.Language: ImageVector
    get() {
        _filled_language?.let { return it }
        return buildAppIcon("Filled.Language") {
            moveTo(11.99f, 2f)
            curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12.0f)
            reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
            curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
            reflectiveCurveTo(17.52f, 2f, 11.99f, 2f)
            close()
            moveTo(18.92f, 8.0f)
            horizontalLineToRelative(-2.95f)
            curveToRelative(-0.32f, -1.25f, -0.78f, -2.45f, -1.38f, -3.56f)
            curveToRelative(1.84f, 0.63f, 3.37f, 1.91f, 4.33f, 3.56f)
            close()
            moveTo(12.0f, 4.04f)
            curveToRelative(0.83f, 1.2f, 1.48f, 2.53f, 1.91f, 3.96f)
            horizontalLineToRelative(-3.82f)
            curveToRelative(0.43f, -1.43f, 1.08f, -2.76f, 1.91f, -3.96f)
            close()
            moveTo(4.26f, 14.0f)
            curveTo(4.1f, 13.36f, 4.0f, 12.69f, 4.0f, 12.0f)
            reflectiveCurveToRelative(0.1f, -1.36f, 0.26f, -2.0f)
            horizontalLineToRelative(3.38f)
            curveToRelative(-0.08f, 0.66f, -0.14f, 1.32f, -0.14f, 2f)
            curveToRelative(0f, 0.68f, 0.06f, 1.34f, 0.14f, 2f)
            lineTo(4.26f, 14.0f)
            close()
            moveTo(5.08f, 16.0f)
            horizontalLineToRelative(2.95f)
            curveToRelative(0.32f, 1.25f, 0.78f, 2.45f, 1.38f, 3.56f)
            curveToRelative(-1.84f, -0.63f, -3.37f, -1.9f, -4.33f, -3.56f)
            close()
            moveTo(8.03f, 8.0f)
            lineTo(5.08f, 8.0f)
            curveToRelative(0.96f, -1.66f, 2.49f, -2.93f, 4.33f, -3.56f)
            curveTo(8.81f, 5.55f, 8.35f, 6.75f, 8.03f, 8.0f)
            close()
            moveTo(12.0f, 19.96f)
            curveToRelative(-0.83f, -1.2f, -1.48f, -2.53f, -1.91f, -3.96f)
            horizontalLineToRelative(3.82f)
            curveToRelative(-0.43f, 1.43f, -1.08f, 2.76f, -1.91f, 3.96f)
            close()
            moveTo(14.34f, 14.0f)
            lineTo(9.66f, 14.0f)
            curveToRelative(-0.09f, -0.66f, -0.16f, -1.32f, -0.16f, -2.0f)
            curveToRelative(0f, -0.68f, 0.07f, -1.35f, 0.16f, -2.0f)
            horizontalLineToRelative(4.68f)
            curveToRelative(0.09f, 0.65f, 0.16f, 1.32f, 0.16f, 2f)
            curveToRelative(0f, 0.68f, -0.07f, 1.34f, -0.16f, 2f)
            close()
            moveTo(14.59f, 19.56f)
            curveToRelative(0.6f, -1.11f, 1.06f, -2.31f, 1.38f, -3.56f)
            horizontalLineToRelative(2.95f)
            curveToRelative(-0.96f, 1.65f, -2.49f, 2.93f, -4.33f, 3.56f)
            close()
            moveTo(16.36f, 14.0f)
            curveToRelative(0.08f, -0.66f, 0.14f, -1.32f, 0.14f, -2.0f)
            curveToRelative(0f, -0.68f, -0.06f, -1.34f, -0.14f, -2.0f)
            horizontalLineToRelative(3.38f)
            curveToRelative(0.16f, 0.64f, 0.26f, 1.31f, 0.26f, 2f)
            reflectiveCurveToRelative(-0.1f, 1.36f, -0.26f, 2f)
            horizontalLineToRelative(-3.38f)
            close()
        }.also { _filled_language = it }
    }

private var _filled_link: ImageVector? = null
val Icons.Filled.Link: ImageVector
    get() {
        _filled_link?.let { return it }
        return buildAppIcon("Filled.Link") {
            moveTo(3.9f, 12.0f)
            curveToRelative(0f, -1.71f, 1.39f, -3.1f, 3.1f, -3.1f)
            horizontalLineToRelative(4.0f)
            lineTo(11.0f, 7.0f)
            lineTo(7.0f, 7.0f)
            curveToRelative(-2.76f, 0f, -5.0f, 2.24f, -5.0f, 5.0f)
            reflectiveCurveToRelative(2.24f, 5.0f, 5.0f, 5.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-1.9f)
            lineTo(7.0f, 15.1f)
            curveToRelative(-1.71f, 0f, -3.1f, -1.39f, -3.1f, -3.1f)
            close()
            moveTo(8.0f, 13.0f)
            horizontalLineToRelative(8.0f)
            verticalLineToRelative(-2.0f)
            lineTo(8.0f, 11.0f)
            verticalLineToRelative(2f)
            close()
            moveTo(17.0f, 7.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(1.9f)
            horizontalLineToRelative(4.0f)
            curveToRelative(1.71f, 0f, 3.1f, 1.39f, 3.1f, 3.1f)
            reflectiveCurveToRelative(-1.39f, 3.1f, -3.1f, 3.1f)
            horizontalLineToRelative(-4.0f)
            lineTo(13.0f, 17.0f)
            horizontalLineToRelative(4.0f)
            curveToRelative(2.76f, 0f, 5.0f, -2.24f, 5.0f, -5.0f)
            reflectiveCurveToRelative(-2.24f, -5.0f, -5.0f, -5.0f)
            close()
        }.also { _filled_link = it }
    }

private var _filled_localFireDepartment: ImageVector? = null
val Icons.Filled.LocalFireDepartment: ImageVector
    get() {
        _filled_localFireDepartment?.let { return it }
        return buildMultiPathAppIcon("Filled.LocalFireDepartment") {
            addSolidPath() {
                moveTo(12.0f, 12.9f)
                lineToRelative(-2.13f, 2.09f)
                curveTo(9.31f, 15.55f, 9.0f, 16.28f, 9.0f, 17.06f)
                curveTo(9.0f, 18.68f, 10.35f, 20.0f, 12.0f, 20.0f)
                reflectiveCurveToRelative(3.0f, -1.32f, 3.0f, -2.94f)
                curveToRelative(0f, -0.78f, -0.31f, -1.52f, -0.87f, -2.07f)
                lineTo(12.0f, 12.9f)
                close()
            }
            addSolidPath() {
                moveTo(16.0f, 6.0f)
                lineToRelative(-0.44f, 0.55f)
                curveTo(14.38f, 8.02f, 12.0f, 7.19f, 12.0f, 5.3f)
                verticalLineTo(2f)
                curveToRelative(0f, 0f, -8.0f, 4.0f, -8.0f, 11.0f)
                curveToRelative(0f, 2.92f, 1.56f, 5.47f, 3.89f, 6.86f)
                curveTo(7.33f, 19.07f, 7.0f, 18.1f, 7.0f, 17.06f)
                curveToRelative(0f, -1.32f, 0.52f, -2.56f, 1.47f, -3.5f)
                lineTo(12.0f, 10.1f)
                lineToRelative(3.53f, 3.47f)
                curveToRelative(0.95f, 0.93f, 1.47f, 2.17f, 1.47f, 3.5f)
                curveToRelative(0f, 1.02f, -0.31f, 1.96f, -0.85f, 2.75f)
                curveToRelative(1.89f, -1.15f, 3.29f, -3.06f, 3.71f, -5.3f)
                curveTo(20.52f, 10.97f, 18.79f, 7.62f, 16.0f, 6.0f)
                close()
            }
        }.also { _filled_localFireDepartment = it }
    }

private var _filled_moreHoriz: ImageVector? = null
val Icons.Filled.MoreHoriz: ImageVector
    get() {
        _filled_moreHoriz?.let { return it }
        return buildAppIcon("Filled.MoreHoriz") {
            moveTo(6.0f, 10.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
            reflectiveCurveToRelative(2f, -0.9f, 2f, -2.0f)
            reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(18.0f, 10.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
            reflectiveCurveToRelative(2f, -0.9f, 2f, -2.0f)
            reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(12.0f, 10.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
            reflectiveCurveToRelative(2f, -0.9f, 2f, -2.0f)
            reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
            close()
        }.also { _filled_moreHoriz = it }
    }

private var _filled_movie: ImageVector? = null
val Icons.Filled.Movie: ImageVector
    get() {
        _filled_movie?.let { return it }
        return buildAppIcon("Filled.Movie") {
            moveTo(18.0f, 4.0f)
            lineToRelative(2f, 4.0f)
            horizontalLineToRelative(-3.0f)
            lineToRelative(-2.0f, -4.0f)
            horizontalLineToRelative(-2.0f)
            lineToRelative(2f, 4.0f)
            horizontalLineToRelative(-3.0f)
            lineToRelative(-2.0f, -4.0f)
            horizontalLineTo(8.0f)
            lineToRelative(2f, 4.0f)
            horizontalLineTo(7.0f)
            lineTo(5.0f, 4.0f)
            horizontalLineTo(4.0f)
            curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
            lineTo(2f, 18.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            verticalLineTo(4.0f)
            horizontalLineToRelative(-4.0f)
            close()
        }.also { _filled_movie = it }
    }

private var _filled_musicNote: ImageVector? = null
val Icons.Filled.MusicNote: ImageVector
    get() {
        _filled_musicNote?.let { return it }
        return buildAppIcon("Filled.MusicNote") {
            moveTo(12.0f, 3.0f)
            verticalLineToRelative(10.55f)
            curveToRelative(-0.59f, -0.34f, -1.27f, -0.55f, -2.0f, -0.55f)
            curveToRelative(-2.21f, 0f, -4.0f, 1.79f, -4.0f, 4.0f)
            reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
            reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
            verticalLineTo(7.0f)
            horizontalLineToRelative(4.0f)
            verticalLineTo(3.0f)
            horizontalLineToRelative(-6.0f)
            close()
        }.also { _filled_musicNote = it }
    }

private var _filled_newspaper: ImageVector? = null
val Icons.Filled.Newspaper: ImageVector
    get() {
        _filled_newspaper?.let { return it }
        return buildAppIcon("Filled.Newspaper") {
            moveTo(22.0f, 3.0f)
            lineToRelative(-1.67f, 1.67f)
            lineTo(18.67f, 3.0f)
            lineTo(17.0f, 4.67f)
            lineTo(15.33f, 3.0f)
            lineToRelative(-1.66f, 1.67f)
            lineTo(12.0f, 3.0f)
            lineToRelative(-1.67f, 1.67f)
            lineTo(8.67f, 3.0f)
            lineTo(7.0f, 4.67f)
            lineTo(5.33f, 3.0f)
            lineTo(3.67f, 4.67f)
            lineTo(2f, 3.0f)
            verticalLineToRelative(16.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            lineToRelative(16.0f, 0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            verticalLineTo(3.0f)
            close()
            moveTo(11.0f, 19.0f)
            horizontalLineTo(4.0f)
            verticalLineToRelative(-6.0f)
            horizontalLineToRelative(7.0f)
            verticalLineTo(19.0f)
            close()
            moveTo(20.0f, 19.0f)
            horizontalLineToRelative(-7.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(7.0f)
            verticalLineTo(19.0f)
            close()
            moveTo(20.0f, 15.0f)
            horizontalLineToRelative(-7.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(7.0f)
            verticalLineTo(15.0f)
            close()
            moveTo(20.0f, 11.0f)
            horizontalLineTo(4.0f)
            verticalLineTo(8.0f)
            horizontalLineToRelative(16.0f)
            verticalLineTo(11.0f)
            close()
        }.also { _filled_newspaper = it }
    }

private var _filled_notificationsActive: ImageVector? = null
val Icons.Filled.NotificationsActive: ImageVector
    get() {
        _filled_notificationsActive?.let { return it }
        return buildAppIcon("Filled.NotificationsActive") {
            moveTo(7.58f, 4.08f)
            lineTo(6.15f, 2.65f)
            curveTo(3.75f, 4.48f, 2.17f, 7.3f, 2.03f, 10.5f)
            horizontalLineToRelative(2f)
            curveToRelative(0.15f, -2.65f, 1.51f, -4.97f, 3.55f, -6.42f)
            close()
            moveTo(19.97f, 10.5f)
            horizontalLineToRelative(2f)
            curveToRelative(-0.15f, -3.2f, -1.73f, -6.02f, -4.12f, -7.85f)
            lineToRelative(-1.42f, 1.43f)
            curveToRelative(2.02f, 1.45f, 3.39f, 3.77f, 3.54f, 6.42f)
            close()
            moveTo(18.0f, 11.0f)
            curveToRelative(0f, -3.07f, -1.64f, -5.64f, -4.5f, -6.32f)
            lineTo(13.5f, 4.0f)
            curveToRelative(0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
            reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
            verticalLineToRelative(0.68f)
            curveTo(7.63f, 5.36f, 6.0f, 7.92f, 6.0f, 11.0f)
            verticalLineToRelative(5.0f)
            lineToRelative(-2.0f, 2f)
            verticalLineToRelative(1f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(-1.0f)
            lineToRelative(-2.0f, -2.0f)
            verticalLineToRelative(-5.0f)
            close()
            moveTo(12.0f, 22.0f)
            curveToRelative(0.14f, 0f, 0.27f, -0.01f, 0.4f, -0.04f)
            curveToRelative(0.65f, -0.14f, 1.18f, -0.58f, 1.44f, -1.18f)
            curveToRelative(0.1f, -0.24f, 0.15f, -0.5f, 0.15f, -0.78f)
            horizontalLineToRelative(-4.0f)
            curveToRelative(0.01f, 1.1f, 0.9f, 2f, 2.01f, 2f)
            close()
        }.also { _filled_notificationsActive = it }
    }

private var _filled_notificationsOff: ImageVector? = null
val Icons.Filled.NotificationsOff: ImageVector
    get() {
        _filled_notificationsOff?.let { return it }
        return buildAppIcon("Filled.NotificationsOff") {
            moveTo(20.0f, 18.69f)
            lineTo(7.84f, 6.14f)
            lineTo(5.27f, 3.49f)
            lineTo(4.0f, 4.76f)
            lineToRelative(2.8f, 2.8f)
            verticalLineToRelative(0.01f)
            curveToRelative(-0.52f, 0.99f, -0.8f, 2.16f, -0.8f, 3.42f)
            verticalLineToRelative(5.0f)
            lineToRelative(-2.0f, 2f)
            verticalLineToRelative(1f)
            horizontalLineToRelative(13.73f)
            lineToRelative(2f, 2f)
            lineTo(21.0f, 19.72f)
            lineToRelative(-1.0f, -1.03f)
            close()
            moveTo(12.0f, 22.0f)
            curveToRelative(1.11f, 0f, 2f, -0.89f, 2f, -2.0f)
            horizontalLineToRelative(-4.0f)
            curveToRelative(0f, 1.11f, 0.89f, 2f, 2f, 2f)
            close()
            moveTo(18.0f, 14.68f)
            lineTo(18.0f, 11.0f)
            curveToRelative(0f, -3.08f, -1.64f, -5.64f, -4.5f, -6.32f)
            lineTo(13.5f, 4.0f)
            curveToRelative(0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
            reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
            verticalLineToRelative(0.68f)
            curveToRelative(-0.15f, 0.03f, -0.29f, 0.08f, -0.42f, 0.12f)
            curveToRelative(-0.1f, 0.03f, -0.2f, 0.07f, -0.3f, 0.11f)
            horizontalLineToRelative(-0.01f)
            curveToRelative(-0.01f, 0f, -0.01f, 0f, -0.02f, 0.01f)
            curveToRelative(-0.23f, 0.09f, -0.46f, 0.2f, -0.68f, 0.31f)
            curveToRelative(0f, 0f, -0.01f, 0f, -0.01f, 0.01f)
            lineTo(18.0f, 14.68f)
            close()
        }.also { _filled_notificationsOff = it }
    }

private var _filled_ondemandVideo: ImageVector? = null
val Icons.Filled.OndemandVideo: ImageVector
    get() {
        _filled_ondemandVideo?.let { return it }
        return buildAppIcon("Filled.OndemandVideo") {
            moveTo(21.0f, 3.0f)
            lineTo(3.0f, 3.0f)
            curveToRelative(-1.11f, 0f, -2.0f, 0.89f, -2.0f, 2f)
            verticalLineToRelative(12.0f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(5.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(8.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(5.0f)
            curveToRelative(1.1f, 0f, 1.99f, -0.9f, 1.99f, -2.0f)
            lineTo(23.0f, 5.0f)
            curveToRelative(0f, -1.11f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(21.0f, 17.0f)
            lineTo(3.0f, 17.0f)
            lineTo(3.0f, 5.0f)
            horizontalLineToRelative(18.0f)
            verticalLineToRelative(12.0f)
            close()
            moveTo(16.0f, 11.0f)
            lineToRelative(-7.0f, 4.0f)
            lineTo(9.0f, 7.0f)
            close()
        }.also { _filled_ondemandVideo = it }
    }

private var _filled_openInFull: ImageVector? = null
val Icons.Filled.OpenInFull: ImageVector
    get() {
        _filled_openInFull?.let { return it }
        return buildAppIcon("Filled.OpenInFull") {
            moveTo(21.0f, 11.0f)
            lineToRelative(0f, -8.0f)
            lineToRelative(-8.0f, 0f)
            lineToRelative(3.29f, 3.29f)
            lineToRelative(-10.0f, 10.0f)
            lineToRelative(-3.29f, -3.29f)
            lineToRelative(0f, 8.0f)
            lineToRelative(8.0f, 0f)
            lineToRelative(-3.29f, -3.29f)
            lineToRelative(10.0f, -10.0f)
            close()
        }.also { _filled_openInFull = it }
    }

private var _filled_pause: ImageVector? = null
val Icons.Filled.Pause: ImageVector
    get() {
        _filled_pause?.let { return it }
        return buildAppIcon("Filled.Pause") {
            moveTo(6.0f, 19.0f)
            horizontalLineToRelative(4.0f)
            lineTo(10.0f, 5.0f)
            lineTo(6.0f, 5.0f)
            verticalLineToRelative(14.0f)
            close()
            moveTo(14.0f, 5.0f)
            verticalLineToRelative(14.0f)
            horizontalLineToRelative(4.0f)
            lineTo(18.0f, 5.0f)
            horizontalLineToRelative(-4.0f)
            close()
        }.also { _filled_pause = it }
    }

private var _filled_personOutline: ImageVector? = null
val Icons.Filled.PersonOutline: ImageVector
    get() {
        _filled_personOutline?.let { return it }
        return buildAppIcon("Filled.PersonOutline") {
            moveTo(12.0f, 5.9f)
            curveToRelative(1.16f, 0f, 2.1f, 0.94f, 2.1f, 2.1f)
            reflectiveCurveToRelative(-0.94f, 2.1f, -2.1f, 2.1f)
            reflectiveCurveTo(9.9f, 9.16f, 9.9f, 8.0f)
            reflectiveCurveToRelative(0.94f, -2.1f, 2.1f, -2.1f)
            moveToRelative(0f, 9.0f)
            curveToRelative(2.97f, 0f, 6.1f, 1.46f, 6.1f, 2.1f)
            verticalLineToRelative(1.1f)
            lineTo(5.9f, 18.1f)
            lineTo(5.9f, 17.0f)
            curveToRelative(0f, -0.64f, 3.13f, -2.1f, 6.1f, -2.1f)
            moveTo(12.0f, 4.0f)
            curveTo(9.79f, 4.0f, 8.0f, 5.79f, 8.0f, 8.0f)
            reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
            reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
            reflectiveCurveToRelative(-1.79f, -4.0f, -4.0f, -4.0f)
            close()
            moveTo(12.0f, 13.0f)
            curveToRelative(-2.67f, 0f, -8.0f, 1.34f, -8.0f, 4.0f)
            verticalLineToRelative(3.0f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(-3.0f)
            curveToRelative(0f, -2.66f, -5.33f, -4.0f, -8.0f, -4.0f)
            close()
        }.also { _filled_personOutline = it }
    }

private var _filled_playCircleOutline: ImageVector? = null
val Icons.Filled.PlayCircleOutline: ImageVector
    get() {
        _filled_playCircleOutline?.let { return it }
        return buildAppIcon("Filled.PlayCircleOutline") {
            moveTo(10.0f, 16.5f)
            lineToRelative(6.0f, -4.5f)
            lineToRelative(-6.0f, -4.5f)
            verticalLineToRelative(9.0f)
            close()
            moveTo(12.0f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12.0f)
            reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
            reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
            reflectiveCurveTo(17.52f, 2f, 12.0f, 2f)
            close()
            moveTo(12.0f, 20.0f)
            curveToRelative(-4.41f, 0f, -8.0f, -3.59f, -8.0f, -8.0f)
            reflectiveCurveToRelative(3.59f, -8.0f, 8.0f, -8.0f)
            reflectiveCurveToRelative(8.0f, 3.59f, 8.0f, 8.0f)
            reflectiveCurveToRelative(-3.59f, 8.0f, -8.0f, 8.0f)
            close()
        }.also { _filled_playCircleOutline = it }
    }

private var _filled_podcasts: ImageVector? = null
val Icons.Filled.Podcasts: ImageVector
    get() {
        _filled_podcasts?.let { return it }
        return buildAppIcon("Filled.Podcasts") {
            moveTo(14.0f, 12.0f)
            curveToRelative(0f, 0.74f, -0.4f, 1.38f, -1.0f, 1.72f)
            verticalLineTo(22.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(-8.28f)
            curveToRelative(-0.6f, -0.35f, -1.0f, -0.98f, -1.0f, -1.72f)
            curveToRelative(0f, -1.1f, 0.9f, -2.0f, 2f, -2.0f)
            reflectiveCurveTo(14.0f, 10.9f, 14.0f, 12.0f)
            close()
            moveTo(12.0f, 6.0f)
            curveToRelative(-3.31f, 0f, -6.0f, 2.69f, -6.0f, 6.0f)
            curveToRelative(0f, 1.74f, 0.75f, 3.31f, 1.94f, 4.4f)
            lineToRelative(1.42f, -1.42f)
            curveTo(8.53f, 14.25f, 8.0f, 13.19f, 8.0f, 12.0f)
            curveToRelative(0f, -2.21f, 1.79f, -4.0f, 4.0f, -4.0f)
            reflectiveCurveToRelative(4.0f, 1.79f, 4.0f, 4.0f)
            curveToRelative(0f, 1.19f, -0.53f, 2.25f, -1.36f, 2.98f)
            lineToRelative(1.42f, 1.42f)
            curveTo(17.25f, 15.31f, 18.0f, 13.74f, 18.0f, 12.0f)
            curveTo(18.0f, 8.69f, 15.31f, 6.0f, 12.0f, 6.0f)
            close()
            moveTo(12.0f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12.0f)
            curveToRelative(0f, 2.85f, 1.2f, 5.41f, 3.11f, 7.24f)
            lineToRelative(1.42f, -1.42f)
            curveTo(4.98f, 16.36f, 4.0f, 14.29f, 4.0f, 12.0f)
            curveToRelative(0f, -4.41f, 3.59f, -8.0f, 8.0f, -8.0f)
            reflectiveCurveToRelative(8.0f, 3.59f, 8.0f, 8.0f)
            curveToRelative(0f, 2.29f, -0.98f, 4.36f, -2.53f, 5.82f)
            lineToRelative(1.42f, 1.42f)
            curveTo(20.8f, 17.41f, 22.0f, 14.85f, 22.0f, 12.0f)
            curveTo(22.0f, 6.48f, 17.52f, 2f, 12.0f, 2f)
            close()
        }.also { _filled_podcasts = it }
    }

private var _filled_public: ImageVector? = null
val Icons.Filled.Public: ImageVector
    get() {
        _filled_public?.let { return it }
        return buildAppIcon("Filled.Public") {
            moveTo(12.0f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12.0f)
            reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
            reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
            reflectiveCurveTo(17.52f, 2f, 12.0f, 2f)
            close()
            moveTo(11.0f, 19.93f)
            curveToRelative(-3.95f, -0.49f, -7.0f, -3.85f, -7.0f, -7.93f)
            curveToRelative(0f, -0.62f, 0.08f, -1.21f, 0.21f, -1.79f)
            lineTo(9.0f, 15.0f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            verticalLineToRelative(1.93f)
            close()
            moveTo(17.9f, 17.39f)
            curveToRelative(-0.26f, -0.81f, -1.0f, -1.39f, -1.9f, -1.39f)
            horizontalLineToRelative(-1.0f)
            verticalLineToRelative(-3.0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            lineTo(8.0f, 12.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(2f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
            lineTo(11.0f, 7.0f)
            horizontalLineToRelative(2f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            verticalLineToRelative(-0.41f)
            curveToRelative(2.93f, 1.19f, 5.0f, 4.06f, 5.0f, 7.41f)
            curveToRelative(0f, 2.08f, -0.8f, 3.97f, -2.1f, 5.39f)
            close()
        }.also { _filled_public = it }
    }

private var _filled_pushPin: ImageVector? = null
val Icons.Filled.PushPin: ImageVector
    get() {
        _filled_pushPin?.let { return it }
        return buildAppIcon("Filled.PushPin", evenOdd = true) {
            moveTo(16.0f, 9.0f)
            verticalLineTo(4.0f)
            lineToRelative(1f, 0f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
            verticalLineToRelative(0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            horizontalLineTo(7.0f)
            curveTo(6.45f, 2f, 6.0f, 2.45f, 6.0f, 3.0f)
            verticalLineToRelative(0f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            lineToRelative(1f, 0f)
            verticalLineToRelative(5.0f)
            curveToRelative(0f, 1.66f, -1.34f, 3.0f, -3.0f, 3.0f)
            horizontalLineToRelative(0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(5.97f)
            verticalLineToRelative(7.0f)
            lineToRelative(1f, 1f)
            lineToRelative(1f, -1.0f)
            verticalLineToRelative(-7.0f)
            horizontalLineTo(19.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(0f)
            curveTo(17.34f, 12.0f, 16.0f, 10.66f, 16.0f, 9.0f)
            close()
        }.also { _filled_pushPin = it }
    }

private var _filled_sensors: ImageVector? = null
val Icons.Filled.Sensors: ImageVector
    get() {
        _filled_sensors?.let { return it }
        return buildAppIcon("Filled.Sensors") {
            moveTo(7.76f, 16.24f)
            curveTo(6.67f, 15.16f, 6.0f, 13.66f, 6.0f, 12.0f)
            reflectiveCurveToRelative(0.67f, -3.16f, 1.76f, -4.24f)
            lineToRelative(1.42f, 1.42f)
            curveTo(8.45f, 9.9f, 8.0f, 10.9f, 8.0f, 12.0f)
            curveToRelative(0f, 1.1f, 0.45f, 2.1f, 1.17f, 2.83f)
            lineTo(7.76f, 16.24f)
            close()
            moveTo(16.24f, 16.24f)
            curveTo(17.33f, 15.16f, 18.0f, 13.66f, 18.0f, 12.0f)
            reflectiveCurveToRelative(-0.67f, -3.16f, -1.76f, -4.24f)
            lineToRelative(-1.42f, 1.42f)
            curveTo(15.55f, 9.9f, 16.0f, 10.9f, 16.0f, 12.0f)
            curveToRelative(0f, 1.1f, -0.45f, 2.1f, -1.17f, 2.83f)
            lineTo(16.24f, 16.24f)
            close()
            moveTo(12.0f, 10.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
            reflectiveCurveToRelative(2f, -0.9f, 2f, -2.0f)
            reflectiveCurveTo(13.1f, 10.0f, 12.0f, 10.0f)
            close()
            moveTo(20.0f, 12.0f)
            curveToRelative(0f, 2.21f, -0.9f, 4.21f, -2.35f, 5.65f)
            lineToRelative(1.42f, 1.42f)
            curveTo(20.88f, 17.26f, 22.0f, 14.76f, 22.0f, 12.0f)
            reflectiveCurveToRelative(-1.12f, -5.26f, -2.93f, -7.07f)
            lineToRelative(-1.42f, 1.42f)
            curveTo(19.1f, 7.79f, 20.0f, 9.79f, 20.0f, 12.0f)
            close()
            moveTo(6.35f, 6.35f)
            lineTo(4.93f, 4.93f)
            curveTo(3.12f, 6.74f, 2f, 9.24f, 2f, 12.0f)
            reflectiveCurveToRelative(1.12f, 5.26f, 2.93f, 7.07f)
            lineToRelative(1.42f, -1.42f)
            curveTo(4.9f, 16.21f, 4.0f, 14.21f, 4.0f, 12.0f)
            reflectiveCurveTo(4.9f, 7.79f, 6.35f, 6.35f)
            close()
        }.also { _filled_sensors = it }
    }

private var _filled_skipNext: ImageVector? = null
val Icons.Filled.SkipNext: ImageVector
    get() {
        _filled_skipNext?.let { return it }
        return buildAppIcon("Filled.SkipNext") {
            moveTo(6.0f, 18.0f)
            lineToRelative(8.5f, -6.0f)
            lineTo(6.0f, 6.0f)
            verticalLineToRelative(12.0f)
            close()
            moveTo(16.0f, 6.0f)
            verticalLineToRelative(12.0f)
            horizontalLineToRelative(2f)
            verticalLineTo(6.0f)
            horizontalLineToRelative(-2.0f)
            close()
        }.also { _filled_skipNext = it }
    }

private var _filled_skipPrevious: ImageVector? = null
val Icons.Filled.SkipPrevious: ImageVector
    get() {
        _filled_skipPrevious?.let { return it }
        return buildAppIcon("Filled.SkipPrevious") {
            moveTo(6.0f, 6.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(12.0f)
            lineTo(6.0f, 18.0f)
            close()
            moveTo(9.5f, 12.0f)
            lineToRelative(8.5f, 6.0f)
            lineTo(18.0f, 6.0f)
            close()
        }.also { _filled_skipPrevious = it }
    }

private var _filled_speed: ImageVector? = null
val Icons.Filled.Speed: ImageVector
    get() {
        _filled_speed?.let { return it }
        return buildAppIcon("Filled.Speed") {
            moveTo(20.38f, 8.57f)
            lineToRelative(-1.23f, 1.85f)
            arcToRelative(8.0f, 8.0f, 0f, false, true, -0.22f, 7.58f)
            lineTo(5.07f, 18.0f)
            arcTo(8.0f, 8.0f, 0f, false, true, 15.58f, 6.85f)
            lineToRelative(1.85f, -1.23f)
            arcTo(10.0f, 10.0f, 0f, false, false, 3.35f, 19.0f)
            arcToRelative(2f, 2f, 0f, false, false, 1.72f, 1f)
            horizontalLineToRelative(13.85f)
            arcToRelative(2f, 2f, 0f, false, false, 1.74f, -1.0f)
            arcToRelative(10.0f, 10.0f, 0f, false, false, -0.27f, -10.44f)
            close()
            moveTo(10.59f, 15.41f)
            arcToRelative(2f, 2f, 0f, false, false, 2.83f, 0f)
            lineToRelative(5.66f, -8.49f)
            lineToRelative(-8.49f, 5.66f)
            arcToRelative(2f, 2f, 0f, false, false, 0f, 2.83f)
            close()
        }.also { _filled_speed = it }
    }

private var _filled_sportsEsports: ImageVector? = null
val Icons.Filled.SportsEsports: ImageVector
    get() {
        _filled_sportsEsports?.let { return it }
        return buildAppIcon("Filled.SportsEsports") {
            moveTo(21.58f, 16.09f)
            lineToRelative(-1.09f, -7.66f)
            curveTo(20.21f, 6.46f, 18.52f, 5.0f, 16.53f, 5.0f)
            horizontalLineTo(7.47f)
            curveTo(5.48f, 5.0f, 3.79f, 6.46f, 3.51f, 8.43f)
            lineToRelative(-1.09f, 7.66f)
            curveTo(2.2f, 17.63f, 3.39f, 19.0f, 4.94f, 19.0f)
            horizontalLineToRelative(0f)
            curveToRelative(0.68f, 0f, 1.32f, -0.27f, 1.8f, -0.75f)
            lineTo(9.0f, 16.0f)
            horizontalLineToRelative(6.0f)
            lineToRelative(2.25f, 2.25f)
            curveToRelative(0.48f, 0.48f, 1.13f, 0.75f, 1.8f, 0.75f)
            horizontalLineToRelative(0f)
            curveTo(20.61f, 19.0f, 21.8f, 17.63f, 21.58f, 16.09f)
            close()
            moveTo(11.0f, 11.0f)
            horizontalLineTo(9.0f)
            verticalLineToRelative(2f)
            horizontalLineTo(8.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineTo(6.0f)
            verticalLineToRelative(-1.0f)
            horizontalLineToRelative(2f)
            verticalLineTo(8.0f)
            horizontalLineToRelative(1f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2f)
            verticalLineTo(11.0f)
            close()
            moveTo(15.0f, 10.0f)
            curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
            curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
            reflectiveCurveToRelative(1f, 0.45f, 1f, 1f)
            curveTo(16.0f, 9.55f, 15.55f, 10.0f, 15.0f, 10.0f)
            close()
            moveTo(17.0f, 13.0f)
            curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
            curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
            reflectiveCurveToRelative(1f, 0.45f, 1f, 1f)
            curveTo(18.0f, 12.55f, 17.55f, 13.0f, 17.0f, 13.0f)
            close()
        }.also { _filled_sportsEsports = it }
    }

private var _filled_subscriptions: ImageVector? = null
val Icons.Filled.Subscriptions: ImageVector
    get() {
        _filled_subscriptions?.let { return it }
        return buildAppIcon("Filled.Subscriptions") {
            moveTo(20.0f, 8.0f)
            lineTo(4.0f, 8.0f)
            lineTo(4.0f, 6.0f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(2f)
            close()
            moveTo(18.0f, 2f)
            lineTo(6.0f, 2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(12.0f)
            lineTo(18.0f, 2f)
            close()
            moveTo(22.0f, 12.0f)
            verticalLineToRelative(8.0f)
            curveToRelative(0f, 1.1f, -0.9f, 2f, -2.0f, 2f)
            lineTo(4.0f, 22.0f)
            curveToRelative(-1.1f, 0f, -2.0f, -0.9f, -2.0f, -2.0f)
            verticalLineToRelative(-8.0f)
            curveToRelative(0f, -1.1f, 0.9f, -2.0f, 2f, -2.0f)
            horizontalLineToRelative(16.0f)
            curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
            close()
            moveTo(16.0f, 16.0f)
            lineToRelative(-6.0f, -3.27f)
            verticalLineToRelative(6.53f)
            lineTo(16.0f, 16.0f)
            close()
        }.also { _filled_subscriptions = it }
    }

private var _filled_systemUpdate: ImageVector? = null
val Icons.Filled.SystemUpdate: ImageVector
    get() {
        _filled_systemUpdate?.let { return it }
        return buildAppIcon("Filled.SystemUpdate") {
            moveTo(17.0f, 1.01f)
            lineTo(7.0f, 1f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(18.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(10.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            lineTo(19.0f, 3.0f)
            curveToRelative(0f, -1.1f, -0.9f, -1.99f, -2.0f, -1.99f)
            close()
            moveTo(17.0f, 19.0f)
            lineTo(7.0f, 19.0f)
            lineTo(7.0f, 5.0f)
            horizontalLineToRelative(10.0f)
            verticalLineToRelative(14.0f)
            close()
            moveTo(16.0f, 13.0f)
            horizontalLineToRelative(-3.0f)
            lineTo(13.0f, 8.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(5.0f)
            lineTo(8.0f, 13.0f)
            lineToRelative(4.0f, 4.0f)
            lineToRelative(4.0f, -4.0f)
            close()
        }.also { _filled_systemUpdate = it }
    }

private var _filled_thumbDown: ImageVector? = null
val Icons.Filled.ThumbDown: ImageVector
    get() {
        _filled_thumbDown?.let { return it }
        return buildAppIcon("Filled.ThumbDown") {
            moveTo(15.0f, 3.0f)
            lineTo(6.0f, 3.0f)
            curveToRelative(-0.83f, 0f, -1.54f, 0.5f, -1.84f, 1.22f)
            lineToRelative(-3.02f, 7.05f)
            curveToRelative(-0.09f, 0.23f, -0.14f, 0.47f, -0.14f, 0.73f)
            verticalLineToRelative(2f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(6.31f)
            lineToRelative(-0.95f, 4.57f)
            lineToRelative(-0.03f, 0.32f)
            curveToRelative(0f, 0.41f, 0.17f, 0.79f, 0.44f, 1.06f)
            lineTo(9.83f, 23.0f)
            lineToRelative(6.59f, -6.59f)
            curveToRelative(0.36f, -0.36f, 0.58f, -0.86f, 0.58f, -1.41f)
            lineTo(17.0f, 5.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(19.0f, 3.0f)
            verticalLineToRelative(12.0f)
            horizontalLineToRelative(4.0f)
            lineTo(23.0f, 3.0f)
            horizontalLineToRelative(-4.0f)
            close()
        }.also { _filled_thumbDown = it }
    }

private var _filled_trendingUp: ImageVector? = null
val Icons.Filled.TrendingUp: ImageVector
    get() {
        _filled_trendingUp?.let { return it }
        return buildAppIcon("Filled.TrendingUp") {
            moveTo(16.0f, 6.0f)
            lineToRelative(2.29f, 2.29f)
            lineToRelative(-4.88f, 4.88f)
            lineToRelative(-4.0f, -4.0f)
            lineTo(2f, 16.59f)
            lineTo(3.41f, 18.0f)
            lineToRelative(6.0f, -6.0f)
            lineToRelative(4.0f, 4.0f)
            lineToRelative(6.3f, -6.29f)
            lineTo(22.0f, 12.0f)
            verticalLineTo(6.0f)
            close()
        }.also { _filled_trendingUp = it }
    }

private var _filled_verifiedUser: ImageVector? = null
val Icons.Filled.VerifiedUser: ImageVector
    get() {
        _filled_verifiedUser?.let { return it }
        return buildAppIcon("Filled.VerifiedUser") {
            moveTo(12.0f, 1f)
            lineTo(3.0f, 5.0f)
            verticalLineToRelative(6.0f)
            curveToRelative(0f, 5.55f, 3.84f, 10.74f, 9.0f, 12.0f)
            curveToRelative(5.16f, -1.26f, 9.0f, -6.45f, 9.0f, -12.0f)
            lineTo(21.0f, 5.0f)
            lineToRelative(-9.0f, -4.0f)
            close()
            moveTo(10.0f, 17.0f)
            lineToRelative(-4.0f, -4.0f)
            lineToRelative(1.41f, -1.41f)
            lineTo(10.0f, 14.17f)
            lineToRelative(6.59f, -6.59f)
            lineTo(18.0f, 9.0f)
            lineToRelative(-8.0f, 8.0f)
            close()
        }.also { _filled_verifiedUser = it }
    }

private var _filled_videocam: ImageVector? = null
val Icons.Filled.Videocam: ImageVector
    get() {
        _filled_videocam?.let { return it }
        return buildAppIcon("Filled.Videocam") {
            moveTo(17.0f, 10.5f)
            verticalLineTo(7.0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            horizontalLineTo(4.0f)
            curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
            verticalLineToRelative(10.0f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(12.0f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
            verticalLineToRelative(-3.5f)
            lineToRelative(4.0f, 4.0f)
            verticalLineToRelative(-11.0f)
            lineToRelative(-4.0f, 4.0f)
            close()
        }.also { _filled_videocam = it }
    }

private var _filled_watchLater: ImageVector? = null
val Icons.Filled.WatchLater: ImageVector
    get() {
        _filled_watchLater?.let { return it }
        return buildAppIcon("Filled.WatchLater") {
            moveTo(12.0f, 2f)
            curveTo(6.5f, 2f, 2f, 6.5f, 2f, 12.0f)
            reflectiveCurveToRelative(4.5f, 10.0f, 10.0f, 10.0f)
            reflectiveCurveToRelative(10.0f, -4.5f, 10.0f, -10.0f)
            reflectiveCurveTo(17.5f, 2f, 12.0f, 2f)
            close()
            moveTo(16.2f, 16.2f)
            lineTo(11.0f, 13.0f)
            verticalLineTo(7.0f)
            horizontalLineToRelative(1.5f)
            verticalLineToRelative(5.2f)
            lineToRelative(4.5f, 2.7f)
            lineTo(16.2f, 16.2f)
            close()
        }.also { _filled_watchLater = it }
    }

private var _filled_wifiOff: ImageVector? = null
val Icons.Filled.WifiOff: ImageVector
    get() {
        _filled_wifiOff?.let { return it }
        return buildAppIcon("Filled.WifiOff") {
            moveTo(22.99f, 9.0f)
            curveTo(19.15f, 5.16f, 13.8f, 3.76f, 8.84f, 4.78f)
            lineToRelative(2.52f, 2.52f)
            curveToRelative(3.47f, -0.17f, 6.99f, 1.05f, 9.63f, 3.7f)
            lineToRelative(2f, -2.0f)
            close()
            moveTo(18.99f, 13.0f)
            curveToRelative(-1.29f, -1.29f, -2.84f, -2.13f, -4.49f, -2.56f)
            lineToRelative(3.53f, 3.53f)
            lineToRelative(0.96f, -0.97f)
            close()
            moveTo(2f, 3.05f)
            lineTo(5.07f, 6.1f)
            curveTo(3.6f, 6.82f, 2.22f, 7.78f, 1f, 9.0f)
            lineToRelative(1.99f, 2f)
            curveToRelative(1.24f, -1.24f, 2.67f, -2.16f, 4.2f, -2.77f)
            lineToRelative(2.24f, 2.24f)
            curveTo(7.81f, 10.89f, 6.27f, 11.73f, 5.0f, 13.0f)
            verticalLineToRelative(0.01f)
            lineTo(6.99f, 15.0f)
            curveToRelative(1.36f, -1.36f, 3.14f, -2.04f, 4.92f, -2.06f)
            lineTo(18.98f, 20.0f)
            lineToRelative(1.27f, -1.26f)
            lineTo(3.29f, 1.79f)
            lineTo(2f, 3.05f)
            close()
            moveTo(9.0f, 17.0f)
            lineToRelative(3.0f, 3.0f)
            lineToRelative(3.0f, -3.0f)
            curveToRelative(-1.65f, -1.66f, -4.34f, -1.66f, -6.0f, 0f)
            close()
        }.also { _filled_wifiOff = it }
    }

private var _filled_zoomIn: ImageVector? = null
val Icons.Filled.ZoomIn: ImageVector
    get() {
        _filled_zoomIn?.let { return it }
        return buildMultiPathAppIcon("Filled.ZoomIn") {
            addSolidPath() {
                moveTo(15.5f, 14.0f)
                horizontalLineToRelative(-0.79f)
                lineToRelative(-0.28f, -0.27f)
                curveTo(15.41f, 12.59f, 16.0f, 11.11f, 16.0f, 9.5f)
                curveTo(16.0f, 5.91f, 13.09f, 3.0f, 9.5f, 3.0f)
                reflectiveCurveTo(3.0f, 5.91f, 3.0f, 9.5f)
                reflectiveCurveTo(5.91f, 16.0f, 9.5f, 16.0f)
                curveToRelative(1.61f, 0f, 3.09f, -0.59f, 4.23f, -1.57f)
                lineToRelative(0.27f, 0.28f)
                verticalLineToRelative(0.79f)
                lineToRelative(5.0f, 4.99f)
                lineTo(20.49f, 19.0f)
                lineToRelative(-4.99f, -5.0f)
                close()
                moveTo(9.5f, 14.0f)
                curveTo(7.01f, 14.0f, 5.0f, 11.99f, 5.0f, 9.5f)
                reflectiveCurveTo(7.01f, 5.0f, 9.5f, 5.0f)
                reflectiveCurveTo(14.0f, 7.01f, 14.0f, 9.5f)
                reflectiveCurveTo(11.99f, 14.0f, 9.5f, 14.0f)
                close()
            }
            addSolidPath() {
                moveTo(12.0f, 10.0f)
                horizontalLineToRelative(-2.0f)
                verticalLineToRelative(2f)
                horizontalLineTo(9.0f)
                verticalLineToRelative(-2.0f)
                horizontalLineTo(7.0f)
                verticalLineTo(9.0f)
                horizontalLineToRelative(2f)
                verticalLineTo(7.0f)
                horizontalLineToRelative(1f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(1f)
                close()
            }
        }.also { _filled_zoomIn = it }
    }
