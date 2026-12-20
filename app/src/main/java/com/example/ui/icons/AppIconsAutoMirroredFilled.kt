package com.example.ui.icons.automirrored.filled

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.icons.addSolidPath
import com.example.ui.icons.buildAppIcon
import com.example.ui.icons.buildMultiPathAppIcon

private var _am_filled_comment: ImageVector? = null
val Icons.AutoMirrored.Filled.Comment: ImageVector
    get() {
        _am_filled_comment?.let { return it }
        return buildAppIcon("AutoMirrored.Filled.Comment", autoMirror = true) {
            moveTo(21.99f, 4.0f)
            curveToRelative(0f, -1.1f, -0.89f, -2.0f, -1.99f, -2.0f)
            lineTo(4.0f, 2f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(12.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14.0f)
            lineToRelative(4.0f, 4.0f)
            lineToRelative(-0.01f, -18.0f)
            close()
            moveTo(18.0f, 14.0f)
            lineTo(6.0f, 14.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(12.0f)
            verticalLineToRelative(2f)
            close()
            moveTo(18.0f, 11.0f)
            lineTo(6.0f, 11.0f)
            lineTo(6.0f, 9.0f)
            horizontalLineToRelative(12.0f)
            verticalLineToRelative(2f)
            close()
            moveTo(18.0f, 8.0f)
            lineTo(6.0f, 8.0f)
            lineTo(6.0f, 6.0f)
            horizontalLineToRelative(12.0f)
            verticalLineToRelative(2f)
            close()
        }.also { _am_filled_comment = it }
    }

private var _am_filled_logout: ImageVector? = null
val Icons.AutoMirrored.Filled.Logout: ImageVector
    get() {
        _am_filled_logout?.let { return it }
        return buildAppIcon("AutoMirrored.Filled.Logout", autoMirror = true) {
            moveTo(17.0f, 7.0f)
            lineToRelative(-1.41f, 1.41f)
            lineTo(18.17f, 11.0f)
            horizontalLineTo(8.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(10.17f)
            lineToRelative(-2.58f, 2.58f)
            lineTo(17.0f, 17.0f)
            lineToRelative(5.0f, -5.0f)
            close()
            moveTo(4.0f, 5.0f)
            horizontalLineToRelative(8.0f)
            verticalLineTo(3.0f)
            horizontalLineTo(4.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(14.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(8.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineTo(4.0f)
            verticalLineTo(5.0f)
            close()
        }.also { _am_filled_logout = it }
    }

private var _am_filled_playlistPlay: ImageVector? = null
val Icons.AutoMirrored.Filled.PlaylistPlay: ImageVector
    get() {
        _am_filled_playlistPlay?.let { return it }
        return buildMultiPathAppIcon("AutoMirrored.Filled.PlaylistPlay", autoMirror = true) {
            addSolidPath() {
                moveTo(3.0f, 10.0f)
                horizontalLineToRelative(11.0f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-11.0f)
                close()
            }
            addSolidPath() {
                moveTo(3.0f, 6.0f)
                horizontalLineToRelative(11.0f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-11.0f)
                close()
            }
            addSolidPath() {
                moveTo(3.0f, 14.0f)
                horizontalLineToRelative(7.0f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-7.0f)
                close()
            }
            addSolidPath() {
                moveTo(16.0f, 13.0f)
                lineToRelative(0f, 8.0f)
                lineToRelative(6.0f, -4.0f)
                close()
            }
        }.also { _am_filled_playlistPlay = it }
    }

private var _am_filled_queueMusic: ImageVector? = null
val Icons.AutoMirrored.Filled.QueueMusic: ImageVector
    get() {
        _am_filled_queueMusic?.let { return it }
        return buildAppIcon("AutoMirrored.Filled.QueueMusic", autoMirror = true) {
            moveTo(15.0f, 6.0f)
            horizontalLineTo(3.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(12.0f)
            verticalLineTo(6.0f)
            close()
            moveTo(15.0f, 10.0f)
            horizontalLineTo(3.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(12.0f)
            verticalLineTo(10.0f)
            close()
            moveTo(3.0f, 16.0f)
            horizontalLineToRelative(8.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineTo(3.0f)
            verticalLineTo(16.0f)
            close()
            moveTo(17.0f, 6.0f)
            verticalLineToRelative(8.18f)
            curveTo(16.69f, 14.07f, 16.35f, 14.0f, 16.0f, 14.0f)
            curveToRelative(-1.66f, 0f, -3.0f, 1.34f, -3.0f, 3.0f)
            reflectiveCurveToRelative(1.34f, 3.0f, 3.0f, 3.0f)
            reflectiveCurveToRelative(3.0f, -1.34f, 3.0f, -3.0f)
            verticalLineTo(8.0f)
            horizontalLineToRelative(3.0f)
            verticalLineTo(6.0f)
            horizontalLineTo(17.0f)
            close()
        }.also { _am_filled_queueMusic = it }
    }

private var _am_filled_reply: ImageVector? = null
val Icons.AutoMirrored.Filled.Reply: ImageVector
    get() {
        _am_filled_reply?.let { return it }
        return buildAppIcon("AutoMirrored.Filled.Reply", autoMirror = true) {
            moveTo(10.0f, 9.0f)
            verticalLineTo(5.0f)
            lineToRelative(-7.0f, 7.0f)
            lineToRelative(7.0f, 7.0f)
            verticalLineToRelative(-4.1f)
            curveToRelative(5.0f, 0f, 8.5f, 1.6f, 11.0f, 5.1f)
            curveToRelative(-1.0f, -5.0f, -4.0f, -10.0f, -11.0f, -11.0f)
            close()
        }.also { _am_filled_reply = it }
    }

private var _am_filled_volumeOff: ImageVector? = null
val Icons.AutoMirrored.Filled.VolumeOff: ImageVector
    get() {
        _am_filled_volumeOff?.let { return it }
        return buildAppIcon("AutoMirrored.Filled.VolumeOff", autoMirror = true) {
            moveTo(16.5f, 12.0f)
            curveToRelative(0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
            verticalLineToRelative(2.21f)
            lineToRelative(2.45f, 2.45f)
            curveToRelative(0.03f, -0.2f, 0.05f, -0.41f, 0.05f, -0.63f)
            close()
            moveTo(19.0f, 12.0f)
            curveToRelative(0f, 0.94f, -0.2f, 1.82f, -0.54f, 2.64f)
            lineToRelative(1.51f, 1.51f)
            curveTo(20.63f, 14.91f, 21.0f, 13.5f, 21.0f, 12.0f)
            curveToRelative(0f, -4.28f, -2.99f, -7.86f, -7.0f, -8.77f)
            verticalLineToRelative(2.06f)
            curveToRelative(2.89f, 0.86f, 5.0f, 3.54f, 5.0f, 6.71f)
            close()
            moveTo(4.27f, 3.0f)
            lineTo(3.0f, 4.27f)
            lineTo(7.73f, 9.0f)
            lineTo(3.0f, 9.0f)
            verticalLineToRelative(6.0f)
            horizontalLineToRelative(4.0f)
            lineToRelative(5.0f, 5.0f)
            verticalLineToRelative(-6.73f)
            lineToRelative(4.25f, 4.25f)
            curveToRelative(-0.67f, 0.52f, -1.42f, 0.93f, -2.25f, 1.18f)
            verticalLineToRelative(2.06f)
            curveToRelative(1.38f, -0.31f, 2.63f, -0.95f, 3.69f, -1.81f)
            lineTo(19.73f, 21.0f)
            lineTo(21.0f, 19.73f)
            lineToRelative(-9.0f, -9.0f)
            lineTo(4.27f, 3.0f)
            close()
            moveTo(12.0f, 4.0f)
            lineTo(9.91f, 6.09f)
            lineTo(12.0f, 8.18f)
            lineTo(12.0f, 4.0f)
            close()
        }.also { _am_filled_volumeOff = it }
    }

private var _am_filled_volumeUp: ImageVector? = null
val Icons.AutoMirrored.Filled.VolumeUp: ImageVector
    get() {
        _am_filled_volumeUp?.let { return it }
        return buildAppIcon("AutoMirrored.Filled.VolumeUp", autoMirror = true) {
            moveTo(3.0f, 9.0f)
            verticalLineToRelative(6.0f)
            horizontalLineToRelative(4.0f)
            lineToRelative(5.0f, 5.0f)
            lineTo(12.0f, 4.0f)
            lineTo(7.0f, 9.0f)
            lineTo(3.0f, 9.0f)
            close()
            moveTo(16.5f, 12.0f)
            curveToRelative(0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
            verticalLineToRelative(8.05f)
            curveToRelative(1.48f, -0.73f, 2.5f, -2.25f, 2.5f, -4.02f)
            close()
            moveTo(14.0f, 3.23f)
            verticalLineToRelative(2.06f)
            curveToRelative(2.89f, 0.86f, 5.0f, 3.54f, 5.0f, 6.71f)
            reflectiveCurveToRelative(-2.11f, 5.85f, -5.0f, 6.71f)
            verticalLineToRelative(2.06f)
            curveToRelative(4.01f, -0.91f, 7.0f, -4.49f, 7.0f, -8.77f)
            reflectiveCurveToRelative(-2.99f, -7.86f, -7.0f, -8.77f)
            close()
        }.also { _am_filled_volumeUp = it }
    }
