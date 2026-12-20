package com.example.ui.icons.outlined

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.icons.addSolidPath
import com.example.ui.icons.buildAppIcon
import com.example.ui.icons.buildMultiPathAppIcon

private var _outlined_bookmarkBorder: ImageVector? = null
val Icons.Outlined.BookmarkBorder: ImageVector
    get() {
        _outlined_bookmarkBorder?.let { return it }
        return buildAppIcon("Outlined.BookmarkBorder") {
            moveTo(17.0f, 3.0f)
            lineTo(7.0f, 3.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(16.0f)
            lineToRelative(7.0f, -3.0f)
            lineToRelative(7.0f, 3.0f)
            lineTo(19.0f, 5.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(17.0f, 18.0f)
            lineToRelative(-5.0f, -2.18f)
            lineTo(7.0f, 18.0f)
            lineTo(7.0f, 5.0f)
            horizontalLineToRelative(10.0f)
            verticalLineToRelative(13.0f)
            close()
        }.also { _outlined_bookmarkBorder = it }
    }

private var _outlined_calendarToday: ImageVector? = null
val Icons.Outlined.CalendarToday: ImageVector
    get() {
        _outlined_calendarToday?.let { return it }
        return buildAppIcon("Outlined.CalendarToday") {
            moveTo(20.0f, 3.0f)
            horizontalLineToRelative(-1.0f)
            lineTo(19.0f, 1f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(2f)
            lineTo(7.0f, 3.0f)
            lineTo(7.0f, 1f)
            lineTo(5.0f, 1f)
            verticalLineToRelative(2f)
            lineTo(4.0f, 3.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(16.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            lineTo(22.0f, 5.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(20.0f, 21.0f)
            lineTo(4.0f, 21.0f)
            lineTo(4.0f, 10.0f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(11.0f)
            close()
            moveTo(20.0f, 8.0f)
            lineTo(4.0f, 8.0f)
            lineTo(4.0f, 5.0f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(3.0f)
            close()
        }.also { _outlined_calendarToday = it }
    }

private var _outlined_chatBubbleOutline: ImageVector? = null
val Icons.Outlined.ChatBubbleOutline: ImageVector
    get() {
        _outlined_chatBubbleOutline?.let { return it }
        return buildAppIcon("Outlined.ChatBubbleOutline") {
            moveTo(20.0f, 2f)
            lineTo(4.0f, 2f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(18.0f)
            lineToRelative(4.0f, -4.0f)
            horizontalLineToRelative(14.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            lineTo(22.0f, 4.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(20.0f, 16.0f)
            lineTo(6.0f, 16.0f)
            lineToRelative(-2.0f, 2f)
            lineTo(4.0f, 4.0f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(12.0f)
            close()
        }.also { _outlined_chatBubbleOutline = it }
    }

private var _outlined_closedCaption: ImageVector? = null
val Icons.Outlined.ClosedCaption: ImageVector
    get() {
        _outlined_closedCaption?.let { return it }
        return buildAppIcon("Outlined.ClosedCaption") {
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
            moveTo(19.0f, 18.0f)
            lineTo(5.0f, 18.0f)
            lineTo(5.0f, 6.0f)
            horizontalLineToRelative(14.0f)
            verticalLineToRelative(12.0f)
            close()
            moveTo(7.0f, 15.0f)
            horizontalLineToRelative(3.0f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
            verticalLineToRelative(-1.0f)
            lineTo(9.5f, 13.0f)
            verticalLineToRelative(0.5f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(-3.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(0.5f)
            lineTo(11.0f, 11.0f)
            verticalLineToRelative(-1.0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            lineTo(7.0f, 9.0f)
            curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
            verticalLineToRelative(4.0f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            close()
            moveTo(14.0f, 15.0f)
            horizontalLineToRelative(3.0f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
            verticalLineToRelative(-1.0f)
            horizontalLineToRelative(-1.5f)
            verticalLineToRelative(0.5f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(-3.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(0.5f)
            lineTo(18.0f, 11.0f)
            verticalLineToRelative(-1.0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            horizontalLineToRelative(-3.0f)
            curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
            verticalLineToRelative(4.0f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            close()
        }.also { _outlined_closedCaption = it }
    }

private var _outlined_contentCopy: ImageVector? = null
val Icons.Outlined.ContentCopy: ImageVector
    get() {
        _outlined_contentCopy?.let { return it }
        return buildAppIcon("Outlined.ContentCopy") {
            moveTo(16.0f, 1f)
            lineTo(4.0f, 1f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(14.0f)
            horizontalLineToRelative(2f)
            lineTo(4.0f, 3.0f)
            horizontalLineToRelative(12.0f)
            lineTo(16.0f, 1f)
            close()
            moveTo(19.0f, 5.0f)
            lineTo(8.0f, 5.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(14.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(11.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            lineTo(21.0f, 7.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(19.0f, 21.0f)
            lineTo(8.0f, 21.0f)
            lineTo(8.0f, 7.0f)
            horizontalLineToRelative(11.0f)
            verticalLineToRelative(14.0f)
            close()
        }.also { _outlined_contentCopy = it }
    }

private var _outlined_download: ImageVector? = null
val Icons.Outlined.Download: ImageVector
    get() {
        _outlined_download?.let { return it }
        return buildAppIcon("Outlined.Download") {
            moveTo(19.0f, 9.0f)
            horizontalLineToRelative(-4.0f)
            lineTo(15.0f, 3.0f)
            lineTo(9.0f, 3.0f)
            verticalLineToRelative(6.0f)
            lineTo(5.0f, 9.0f)
            lineToRelative(7.0f, 7.0f)
            lineToRelative(7.0f, -7.0f)
            close()
            moveTo(11.0f, 11.0f)
            lineTo(11.0f, 5.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(6.0f)
            horizontalLineToRelative(1.17f)
            lineTo(12.0f, 13.17f)
            lineTo(9.83f, 11.0f)
            lineTo(11.0f, 11.0f)
            close()
            moveTo(5.0f, 18.0f)
            horizontalLineToRelative(14.0f)
            verticalLineToRelative(2f)
            lineTo(5.0f, 20.0f)
            close()
        }.also { _outlined_download = it }
    }

private var _outlined_emojiEvents: ImageVector? = null
val Icons.Outlined.EmojiEvents: ImageVector
    get() {
        _outlined_emojiEvents?.let { return it }
        return buildAppIcon("Outlined.EmojiEvents") {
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
            moveTo(12.0f, 14.0f)
            curveToRelative(-1.65f, 0f, -3.0f, -1.35f, -3.0f, -3.0f)
            verticalLineTo(5.0f)
            horizontalLineToRelative(6.0f)
            verticalLineToRelative(6.0f)
            curveTo(15.0f, 12.65f, 13.65f, 14.0f, 12.0f, 14.0f)
            close()
            moveTo(19.0f, 8.0f)
            curveToRelative(0f, 1.3f, -0.84f, 2.4f, -2.0f, 2.82f)
            verticalLineTo(7.0f)
            horizontalLineToRelative(2f)
            verticalLineTo(8.0f)
            close()
        }.also { _outlined_emojiEvents = it }
    }

private var _outlined_errorOutline: ImageVector? = null
val Icons.Outlined.ErrorOutline: ImageVector
    get() {
        _outlined_errorOutline?.let { return it }
        return buildAppIcon("Outlined.ErrorOutline") {
            moveTo(11.0f, 15.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(-2.0f)
            close()
            moveTo(11.0f, 7.0f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(6.0f)
            horizontalLineToRelative(-2.0f)
            lineTo(11.0f, 7.0f)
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
        }.also { _outlined_errorOutline = it }
    }

private var _outlined_fileDownload: ImageVector? = null
val Icons.Outlined.FileDownload: ImageVector
    get() {
        _outlined_fileDownload?.let { return it }
        return buildAppIcon("Outlined.FileDownload") {
            moveTo(18.0f, 15.0f)
            verticalLineToRelative(3.0f)
            horizontalLineTo(6.0f)
            verticalLineToRelative(-3.0f)
            horizontalLineTo(4.0f)
            verticalLineToRelative(3.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(12.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            verticalLineToRelative(-3.0f)
            horizontalLineTo(18.0f)
            close()
            moveTo(17.0f, 11.0f)
            lineToRelative(-1.41f, -1.41f)
            lineTo(13.0f, 12.17f)
            verticalLineTo(4.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(8.17f)
            lineTo(8.41f, 9.59f)
            lineTo(7.0f, 11.0f)
            lineToRelative(5.0f, 5.0f)
            lineTo(17.0f, 11.0f)
            close()
        }.also { _outlined_fileDownload = it }
    }

private var _outlined_forum: ImageVector? = null
val Icons.Outlined.Forum: ImageVector
    get() {
        _outlined_forum?.let { return it }
        return buildAppIcon("Outlined.Forum") {
            moveTo(15.0f, 4.0f)
            verticalLineToRelative(7.0f)
            lineTo(5.17f, 11.0f)
            lineTo(4.0f, 12.17f)
            lineTo(4.0f, 4.0f)
            horizontalLineToRelative(11.0f)
            moveToRelative(1f, -2.0f)
            lineTo(3.0f, 2f)
            curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
            verticalLineToRelative(14.0f)
            lineToRelative(4.0f, -4.0f)
            horizontalLineToRelative(10.0f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
            lineTo(17.0f, 3.0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            close()
            moveTo(21.0f, 6.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(9.0f)
            lineTo(6.0f, 15.0f)
            verticalLineToRelative(2f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(11.0f)
            lineToRelative(4.0f, 4.0f)
            lineTo(22.0f, 7.0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            close()
        }.also { _outlined_forum = it }
    }

private var _outlined_language: ImageVector? = null
val Icons.Outlined.Language: ImageVector
    get() {
        _outlined_language?.let { return it }
        return buildAppIcon("Outlined.Language") {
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
            reflectiveCurveToRelative(0.06f, 1.34f, 0.14f, 2f)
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
            reflectiveCurveToRelative(0.07f, -1.35f, 0.16f, -2.0f)
            horizontalLineToRelative(4.68f)
            curveToRelative(0.09f, 0.65f, 0.16f, 1.32f, 0.16f, 2f)
            reflectiveCurveToRelative(-0.07f, 1.34f, -0.16f, 2f)
            close()
            moveTo(14.59f, 19.56f)
            curveToRelative(0.6f, -1.11f, 1.06f, -2.31f, 1.38f, -3.56f)
            horizontalLineToRelative(2.95f)
            curveToRelative(-0.96f, 1.65f, -2.49f, 2.93f, -4.33f, 3.56f)
            close()
            moveTo(16.36f, 14.0f)
            curveToRelative(0.08f, -0.66f, 0.14f, -1.32f, 0.14f, -2.0f)
            reflectiveCurveToRelative(-0.06f, -1.34f, -0.14f, -2.0f)
            horizontalLineToRelative(3.38f)
            curveToRelative(0.16f, 0.64f, 0.26f, 1.31f, 0.26f, 2f)
            reflectiveCurveToRelative(-0.1f, 1.36f, -0.26f, 2f)
            horizontalLineToRelative(-3.38f)
            close()
        }.also { _outlined_language = it }
    }

private var _outlined_link: ImageVector? = null
val Icons.Outlined.Link: ImageVector
    get() {
        _outlined_link?.let { return it }
        return buildAppIcon("Outlined.Link") {
            moveTo(17.0f, 7.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(4.0f)
            curveToRelative(1.65f, 0f, 3.0f, 1.35f, 3.0f, 3.0f)
            reflectiveCurveToRelative(-1.35f, 3.0f, -3.0f, 3.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(4.0f)
            curveToRelative(2.76f, 0f, 5.0f, -2.24f, 5.0f, -5.0f)
            reflectiveCurveToRelative(-2.24f, -5.0f, -5.0f, -5.0f)
            close()
            moveTo(11.0f, 15.0f)
            lineTo(7.0f, 15.0f)
            curveToRelative(-1.65f, 0f, -3.0f, -1.35f, -3.0f, -3.0f)
            reflectiveCurveToRelative(1.35f, -3.0f, 3.0f, -3.0f)
            horizontalLineToRelative(4.0f)
            lineTo(11.0f, 7.0f)
            lineTo(7.0f, 7.0f)
            curveToRelative(-2.76f, 0f, -5.0f, 2.24f, -5.0f, 5.0f)
            reflectiveCurveToRelative(2.24f, 5.0f, 5.0f, 5.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-2.0f)
            close()
            moveTo(8.0f, 11.0f)
            horizontalLineToRelative(8.0f)
            verticalLineToRelative(2f)
            lineTo(8.0f, 13.0f)
            close()
        }.also { _outlined_link = it }
    }

private var _outlined_localFireDepartment: ImageVector? = null
val Icons.Outlined.LocalFireDepartment: ImageVector
    get() {
        _outlined_localFireDepartment?.let { return it }
        return buildAppIcon("Outlined.LocalFireDepartment") {
            moveTo(16.0f, 6.0f)
            lineToRelative(-0.44f, 0.55f)
            curveToRelative(-0.42f, 0.52f, -0.98f, 0.75f, -1.54f, 0.75f)
            curveTo(13.0f, 7.3f, 12.0f, 6.52f, 12.0f, 5.3f)
            verticalLineTo(2f)
            curveToRelative(0f, 0f, -8.0f, 4.0f, -8.0f, 11.0f)
            curveToRelative(0f, 4.42f, 3.58f, 8.0f, 8.0f, 8.0f)
            reflectiveCurveToRelative(8.0f, -3.58f, 8.0f, -8.0f)
            curveTo(20.0f, 10.04f, 18.39f, 7.38f, 16.0f, 6.0f)
            close()
            moveTo(12.0f, 19.0f)
            curveToRelative(-1.1f, 0f, -2.0f, -0.87f, -2.0f, -1.94f)
            curveToRelative(0f, -0.51f, 0.2f, -0.99f, 0.58f, -1.36f)
            lineToRelative(1.42f, -1.4f)
            lineToRelative(1.43f, 1.4f)
            curveTo(13.8f, 16.07f, 14.0f, 16.55f, 14.0f, 17.06f)
            curveTo(14.0f, 18.13f, 13.1f, 19.0f, 12.0f, 19.0f)
            close()
            moveTo(15.96f, 17.5f)
            lineTo(15.96f, 17.5f)
            curveToRelative(0.04f, -0.36f, 0.22f, -1.89f, -1.13f, -3.22f)
            lineToRelative(0f, 0f)
            lineTo(12.0f, 11.5f)
            lineToRelative(-2.83f, 2.78f)
            lineToRelative(0f, 0f)
            curveToRelative(-1.36f, 1.34f, -1.17f, 2.88f, -1.13f, 3.22f)
            curveTo(6.79f, 16.4f, 6.0f, 14.79f, 6.0f, 13.0f)
            curveToRelative(0f, -3.16f, 2.13f, -5.65f, 4.03f, -7.25f)
            curveToRelative(0.23f, 1.99f, 1.93f, 3.55f, 3.99f, 3.55f)
            curveToRelative(0.78f, 0f, 1.54f, -0.23f, 2.18f, -0.66f)
            curveTo(17.34f, 9.78f, 18.0f, 11.35f, 18.0f, 13.0f)
            curveTo(18.0f, 14.79f, 17.21f, 16.4f, 15.96f, 17.5f)
            close()
        }.also { _outlined_localFireDepartment = it }
    }

private var _outlined_movie: ImageVector? = null
val Icons.Outlined.Movie: ImageVector
    get() {
        _outlined_movie?.let { return it }
        return buildAppIcon("Outlined.Movie") {
            moveTo(4.0f, 6.47f)
            lineTo(5.76f, 10.0f)
            horizontalLineTo(20.0f)
            verticalLineToRelative(8.0f)
            horizontalLineTo(4.0f)
            verticalLineTo(6.47f)
            moveTo(22.0f, 4.0f)
            horizontalLineToRelative(-4.0f)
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
            close()
        }.also { _outlined_movie = it }
    }

private var _outlined_musicNote: ImageVector? = null
val Icons.Outlined.MusicNote: ImageVector
    get() {
        _outlined_musicNote?.let { return it }
        return buildAppIcon("Outlined.MusicNote") {
            moveTo(12.0f, 3.0f)
            lineToRelative(0.01f, 10.55f)
            curveToRelative(-0.59f, -0.34f, -1.27f, -0.55f, -2.0f, -0.55f)
            curveTo(7.79f, 13.0f, 6.0f, 14.79f, 6.0f, 17.0f)
            reflectiveCurveToRelative(1.79f, 4.0f, 4.01f, 4.0f)
            reflectiveCurveTo(14.0f, 19.21f, 14.0f, 17.0f)
            lineTo(14.0f, 7.0f)
            horizontalLineToRelative(4.0f)
            lineTo(18.0f, 3.0f)
            horizontalLineToRelative(-6.0f)
            close()
            moveTo(10.01f, 19.0f)
            curveToRelative(-1.1f, 0f, -2.0f, -0.9f, -2.0f, -2.0f)
            reflectiveCurveToRelative(0.9f, -2.0f, 2f, -2.0f)
            reflectiveCurveToRelative(2f, 0.9f, 2f, 2f)
            reflectiveCurveToRelative(-0.9f, 2f, -2.0f, 2f)
            close()
        }.also { _outlined_musicNote = it }
    }

private var _outlined_newspaper: ImageVector? = null
val Icons.Outlined.Newspaper: ImageVector
    get() {
        _outlined_newspaper?.let { return it }
        return buildAppIcon("Outlined.Newspaper") {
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
        }.also { _outlined_newspaper = it }
    }

private var _outlined_notificationsNone: ImageVector? = null
val Icons.Outlined.NotificationsNone: ImageVector
    get() {
        _outlined_notificationsNone?.let { return it }
        return buildAppIcon("Outlined.NotificationsNone") {
            moveTo(12.0f, 22.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            horizontalLineToRelative(-4.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            close()
            moveTo(18.0f, 16.0f)
            verticalLineToRelative(-5.0f)
            curveToRelative(0f, -3.07f, -1.63f, -5.64f, -4.5f, -6.32f)
            lineTo(13.5f, 4.0f)
            curveToRelative(0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
            reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
            verticalLineToRelative(0.68f)
            curveTo(7.64f, 5.36f, 6.0f, 7.92f, 6.0f, 11.0f)
            verticalLineToRelative(5.0f)
            lineToRelative(-2.0f, 2f)
            verticalLineToRelative(1f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(-1.0f)
            lineToRelative(-2.0f, -2.0f)
            close()
            moveTo(16.0f, 17.0f)
            lineTo(8.0f, 17.0f)
            verticalLineToRelative(-6.0f)
            curveToRelative(0f, -2.48f, 1.51f, -4.5f, 4.0f, -4.5f)
            reflectiveCurveToRelative(4.0f, 2.02f, 4.0f, 4.5f)
            verticalLineToRelative(6.0f)
            close()
        }.also { _outlined_notificationsNone = it }
    }

private var _outlined_people: ImageVector? = null
val Icons.Outlined.People: ImageVector
    get() {
        _outlined_people?.let { return it }
        return buildAppIcon("Outlined.People") {
            moveTo(9.0f, 13.75f)
            curveToRelative(-2.34f, 0f, -7.0f, 1.17f, -7.0f, 3.5f)
            lineTo(2f, 19.0f)
            horizontalLineToRelative(14.0f)
            verticalLineToRelative(-1.75f)
            curveToRelative(0f, -2.33f, -4.66f, -3.5f, -7.0f, -3.5f)
            close()
            moveTo(4.34f, 17.0f)
            curveToRelative(0.84f, -0.58f, 2.87f, -1.25f, 4.66f, -1.25f)
            reflectiveCurveToRelative(3.82f, 0.67f, 4.66f, 1.25f)
            lineTo(4.34f, 17.0f)
            close()
            moveTo(9.0f, 12.0f)
            curveToRelative(1.93f, 0f, 3.5f, -1.57f, 3.5f, -3.5f)
            reflectiveCurveTo(10.93f, 5.0f, 9.0f, 5.0f)
            reflectiveCurveTo(5.5f, 6.57f, 5.5f, 8.5f)
            reflectiveCurveTo(7.07f, 12.0f, 9.0f, 12.0f)
            close()
            moveTo(9.0f, 7.0f)
            curveToRelative(0.83f, 0f, 1.5f, 0.67f, 1.5f, 1.5f)
            reflectiveCurveTo(9.83f, 10.0f, 9.0f, 10.0f)
            reflectiveCurveToRelative(-1.5f, -0.67f, -1.5f, -1.5f)
            reflectiveCurveTo(8.17f, 7.0f, 9.0f, 7.0f)
            close()
            moveTo(16.04f, 13.81f)
            curveToRelative(1.16f, 0.84f, 1.96f, 1.96f, 1.96f, 3.44f)
            lineTo(18.0f, 19.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-1.75f)
            curveToRelative(0f, -2.02f, -3.5f, -3.17f, -5.96f, -3.44f)
            close()
            moveTo(15.0f, 12.0f)
            curveToRelative(1.93f, 0f, 3.5f, -1.57f, 3.5f, -3.5f)
            reflectiveCurveTo(16.93f, 5.0f, 15.0f, 5.0f)
            curveToRelative(-0.54f, 0f, -1.04f, 0.13f, -1.5f, 0.35f)
            curveToRelative(0.63f, 0.89f, 1f, 1.98f, 1f, 3.15f)
            reflectiveCurveToRelative(-0.37f, 2.26f, -1.0f, 3.15f)
            curveToRelative(0.46f, 0.22f, 0.96f, 0.35f, 1.5f, 0.35f)
            close()
        }.also { _outlined_people = it }
    }

private var _outlined_personOutline: ImageVector? = null
val Icons.Outlined.PersonOutline: ImageVector
    get() {
        _outlined_personOutline?.let { return it }
        return buildAppIcon("Outlined.PersonOutline") {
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
        }.also { _outlined_personOutline = it }
    }

private var _outlined_podcasts: ImageVector? = null
val Icons.Outlined.Podcasts: ImageVector
    get() {
        _outlined_podcasts?.let { return it }
        return buildAppIcon("Outlined.Podcasts") {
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
        }.also { _outlined_podcasts = it }
    }

private var _outlined_public: ImageVector? = null
val Icons.Outlined.Public: ImageVector
    get() {
        _outlined_public?.let { return it }
        return buildAppIcon("Outlined.Public") {
            moveTo(12.0f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12.0f)
            reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
            reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
            reflectiveCurveTo(17.52f, 2f, 12.0f, 2f)
            close()
            moveTo(4.0f, 12.0f)
            curveToRelative(0f, -0.61f, 0.08f, -1.21f, 0.21f, -1.78f)
            lineTo(8.99f, 15.0f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            verticalLineToRelative(1.93f)
            curveTo(7.06f, 19.43f, 4.0f, 16.07f, 4.0f, 12.0f)
            close()
            moveTo(17.89f, 17.4f)
            curveToRelative(-0.26f, -0.81f, -1.0f, -1.4f, -1.9f, -1.4f)
            horizontalLineToRelative(-1.0f)
            verticalLineToRelative(-3.0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            horizontalLineToRelative(-6.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(2f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
            lineTo(10.99f, 7.0f)
            horizontalLineToRelative(2f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            verticalLineToRelative(-0.41f)
            curveTo(17.92f, 5.77f, 20.0f, 8.65f, 20.0f, 12.0f)
            curveToRelative(0f, 2.08f, -0.81f, 3.98f, -2.11f, 5.4f)
            close()
        }.also { _outlined_public = it }
    }

private var _outlined_schedule: ImageVector? = null
val Icons.Outlined.Schedule: ImageVector
    get() {
        _outlined_schedule?.let { return it }
        return buildAppIcon("Outlined.Schedule") {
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
            moveTo(12.5f, 7.0f)
            lineTo(11.0f, 7.0f)
            verticalLineToRelative(6.0f)
            lineToRelative(5.25f, 3.15f)
            lineToRelative(0.75f, -1.23f)
            lineToRelative(-4.5f, -2.67f)
            close()
        }.also { _outlined_schedule = it }
    }

private var _outlined_sensors: ImageVector? = null
val Icons.Outlined.Sensors: ImageVector
    get() {
        _outlined_sensors?.let { return it }
        return buildAppIcon("Outlined.Sensors") {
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
        }.also { _outlined_sensors = it }
    }

private var _outlined_subscriptions: ImageVector? = null
val Icons.Outlined.Subscriptions: ImageVector
    get() {
        _outlined_subscriptions?.let { return it }
        return buildAppIcon("Outlined.Subscriptions") {
            moveTo(4.0f, 6.0f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(2f)
            lineTo(4.0f, 8.0f)
            close()
            moveTo(6.0f, 2f)
            horizontalLineToRelative(12.0f)
            verticalLineToRelative(2f)
            lineTo(6.0f, 4.0f)
            close()
            moveTo(20.0f, 10.0f)
            lineTo(4.0f, 10.0f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(8.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            verticalLineToRelative(-8.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(20.0f, 20.0f)
            lineTo(4.0f, 20.0f)
            verticalLineToRelative(-8.0f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(8.0f)
            close()
            moveTo(10.0f, 12.73f)
            verticalLineToRelative(6.53f)
            lineTo(16.0f, 16.0f)
            close()
        }.also { _outlined_subscriptions = it }
    }

private var _outlined_switchAccount: ImageVector? = null
val Icons.Outlined.SwitchAccount: ImageVector
    get() {
        _outlined_switchAccount?.let { return it }
        return buildAppIcon("Outlined.SwitchAccount") {
            moveTo(4.0f, 6.0f)
            horizontalLineTo(2f)
            verticalLineToRelative(14.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineTo(4.0f)
            verticalLineTo(6.0f)
            close()
            moveTo(14.0f, 11.0f)
            curveToRelative(1.66f, 0f, 3.0f, -1.34f, 3.0f, -3.0f)
            curveToRelative(0f, -1.66f, -1.34f, -3.0f, -3.0f, -3.0f)
            reflectiveCurveToRelative(-3.0f, 1.34f, -3.0f, 3.0f)
            curveTo(11.0f, 9.66f, 12.34f, 11.0f, 14.0f, 11.0f)
            close()
            moveTo(14.0f, 7.0f)
            curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
            reflectiveCurveToRelative(-0.45f, 1f, -1.0f, 1f)
            reflectiveCurveToRelative(-1.0f, -0.45f, -1.0f, -1.0f)
            reflectiveCurveTo(13.45f, 7.0f, 14.0f, 7.0f)
            close()
            moveTo(20.0f, 2f)
            horizontalLineTo(8.0f)
            curveTo(6.9f, 2f, 6.0f, 2.9f, 6.0f, 4.0f)
            verticalLineToRelative(12.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(12.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            verticalLineTo(4.0f)
            curveTo(22.0f, 2.9f, 21.1f, 2f, 20.0f, 2f)
            close()
            moveTo(10.69f, 16.0f)
            curveToRelative(0.95f, -0.63f, 2.09f, -1.0f, 3.31f, -1.0f)
            reflectiveCurveToRelative(2.36f, 0.37f, 3.31f, 1f)
            horizontalLineTo(10.69f)
            close()
            moveTo(20.0f, 15.73f)
            curveTo(18.53f, 14.06f, 16.4f, 13.0f, 14.0f, 13.0f)
            reflectiveCurveToRelative(-4.53f, 1.06f, -6.0f, 2.73f)
            verticalLineTo(4.0f)
            horizontalLineToRelative(12.0f)
            verticalLineTo(15.73f)
            close()
        }.also { _outlined_switchAccount = it }
    }

private var _outlined_thumbDown: ImageVector? = null
val Icons.Outlined.ThumbDown: ImageVector
    get() {
        _outlined_thumbDown?.let { return it }
        return buildAppIcon("Outlined.ThumbDown") {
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
            moveTo(15.0f, 15.0f)
            lineToRelative(-4.34f, 4.34f)
            lineTo(12.0f, 14.0f)
            lineTo(3.0f, 14.0f)
            verticalLineToRelative(-2.0f)
            lineToRelative(3.0f, -7.0f)
            horizontalLineToRelative(9.0f)
            verticalLineToRelative(10.0f)
            close()
            moveTo(19.0f, 3.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(12.0f)
            horizontalLineToRelative(-4.0f)
            close()
        }.also { _outlined_thumbDown = it }
    }

private var _outlined_trendingUp: ImageVector? = null
val Icons.Outlined.TrendingUp: ImageVector
    get() {
        _outlined_trendingUp?.let { return it }
        return buildAppIcon("Outlined.TrendingUp") {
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
            horizontalLineToRelative(-6.0f)
            close()
        }.also { _outlined_trendingUp = it }
    }

private var _outlined_videoLibrary: ImageVector? = null
val Icons.Outlined.VideoLibrary: ImageVector
    get() {
        _outlined_videoLibrary?.let { return it }
        return buildAppIcon("Outlined.VideoLibrary") {
            moveTo(4.0f, 6.0f)
            lineTo(2f, 6.0f)
            verticalLineToRelative(14.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14.0f)
            verticalLineToRelative(-2.0f)
            lineTo(4.0f, 20.0f)
            lineTo(4.0f, 6.0f)
            close()
            moveTo(20.0f, 2f)
            lineTo(8.0f, 2f)
            curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(12.0f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(12.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            lineTo(22.0f, 4.0f)
            curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(20.0f, 16.0f)
            lineTo(8.0f, 16.0f)
            lineTo(8.0f, 4.0f)
            horizontalLineToRelative(12.0f)
            verticalLineToRelative(12.0f)
            close()
            moveTo(12.0f, 5.5f)
            verticalLineToRelative(9.0f)
            lineToRelative(6.0f, -4.5f)
            close()
        }.also { _outlined_videoLibrary = it }
    }

private var _outlined_visibility: ImageVector? = null
val Icons.Outlined.Visibility: ImageVector
    get() {
        _outlined_visibility?.let { return it }
        return buildAppIcon("Outlined.Visibility") {
            moveTo(12.0f, 6.0f)
            curveToRelative(3.79f, 0f, 7.17f, 2.13f, 8.82f, 5.5f)
            curveTo(19.17f, 14.87f, 15.79f, 17.0f, 12.0f, 17.0f)
            reflectiveCurveToRelative(-7.17f, -2.13f, -8.82f, -5.5f)
            curveTo(4.83f, 8.13f, 8.21f, 6.0f, 12.0f, 6.0f)
            moveToRelative(0f, -2.0f)
            curveTo(7.0f, 4.0f, 2.73f, 7.11f, 1f, 11.5f)
            curveTo(2.73f, 15.89f, 7.0f, 19.0f, 12.0f, 19.0f)
            reflectiveCurveToRelative(9.27f, -3.11f, 11.0f, -7.5f)
            curveTo(21.27f, 7.11f, 17.0f, 4.0f, 12.0f, 4.0f)
            close()
            moveTo(12.0f, 9.0f)
            curveToRelative(1.38f, 0f, 2.5f, 1.12f, 2.5f, 2.5f)
            reflectiveCurveTo(13.38f, 14.0f, 12.0f, 14.0f)
            reflectiveCurveToRelative(-2.5f, -1.12f, -2.5f, -2.5f)
            reflectiveCurveTo(10.62f, 9.0f, 12.0f, 9.0f)
            moveToRelative(0f, -2.0f)
            curveToRelative(-2.48f, 0f, -4.5f, 2.02f, -4.5f, 4.5f)
            reflectiveCurveTo(9.52f, 16.0f, 12.0f, 16.0f)
            reflectiveCurveToRelative(4.5f, -2.02f, 4.5f, -4.5f)
            reflectiveCurveTo(14.48f, 7.0f, 12.0f, 7.0f)
            close()
        }.also { _outlined_visibility = it }
    }
