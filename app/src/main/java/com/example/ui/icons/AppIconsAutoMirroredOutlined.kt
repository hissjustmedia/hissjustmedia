package com.example.ui.icons.automirrored.outlined

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.icons.addSolidPath
import com.example.ui.icons.buildAppIcon
import com.example.ui.icons.buildMultiPathAppIcon

private var _am_outlined_comment: ImageVector? = null
val Icons.AutoMirrored.Outlined.Comment: ImageVector
    get() {
        _am_outlined_comment?.let { return it }
        return buildAppIcon("AutoMirrored.Outlined.Comment", autoMirror = true) {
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
            moveTo(20.0f, 4.0f)
            verticalLineToRelative(13.17f)
            lineTo(18.83f, 16.0f)
            lineTo(4.0f, 16.0f)
            lineTo(4.0f, 4.0f)
            horizontalLineToRelative(16.0f)
            close()
            moveTo(6.0f, 12.0f)
            horizontalLineToRelative(12.0f)
            verticalLineToRelative(2f)
            lineTo(6.0f, 14.0f)
            close()
            moveTo(6.0f, 9.0f)
            horizontalLineToRelative(12.0f)
            verticalLineToRelative(2f)
            lineTo(6.0f, 11.0f)
            close()
            moveTo(6.0f, 6.0f)
            horizontalLineToRelative(12.0f)
            verticalLineToRelative(2f)
            lineTo(6.0f, 8.0f)
            close()
        }.also { _am_outlined_comment = it }
    }

private var _am_outlined_login: ImageVector? = null
val Icons.AutoMirrored.Outlined.Login: ImageVector
    get() {
        _am_outlined_login?.let { return it }
        return buildAppIcon("AutoMirrored.Outlined.Login", autoMirror = true) {
            moveTo(11.0f, 7.0f)
            lineTo(9.6f, 8.4f)
            lineToRelative(2.6f, 2.6f)
            horizontalLineTo(2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(10.2f)
            lineToRelative(-2.6f, 2.6f)
            lineTo(11.0f, 17.0f)
            lineToRelative(5.0f, -5.0f)
            lineTo(11.0f, 7.0f)
            close()
            moveTo(20.0f, 19.0f)
            horizontalLineToRelative(-8.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(8.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            verticalLineTo(5.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            horizontalLineToRelative(-8.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(8.0f)
            verticalLineTo(19.0f)
            close()
        }.also { _am_outlined_login = it }
    }
