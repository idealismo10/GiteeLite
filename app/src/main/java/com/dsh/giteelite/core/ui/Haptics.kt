package com.dsh.giteelite.core.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** 由主题根据设置注入；关闭后所有应用内触感反馈静默。 */
val LocalHapticsEnabled = compositionLocalOf { true }

/**
 * 应用内触感反馈封装：使用 Compose LocalHapticFeedback（底层调用 View.performHapticFeedback），
 * 不需要 VIBRATE 权限，并遵循系统“触感/触摸振动”设置与勿扰模式。
 * Android 12+ 会映射到系统的 Confirm / Reject / ToggleOn / ToggleOff / SegmentTick / GestureEnd 等 HapticFeedbackConstants。
 */
@Stable
class AppHaptics(
    private val haptic: HapticFeedback,
    private val enabled: Boolean,
) {
    private fun fire(type: HapticFeedbackType) {
        if (enabled) haptic.performHapticFeedback(type)
    }

    /** 轻触：切换 Tab、筛选、选中列表项。 */
    fun tick() = fire(HapticFeedbackType.SegmentTick)

    /** 确认/成功：登录成功、标为已读成功、复制成功、下拉刷新完成等。 */
    fun confirm() = fire(HapticFeedbackType.Confirm)

    /** 拒绝/失败：登录失败、网络错误、标为已读回滚等。 */
    fun reject() = fire(HapticFeedbackType.Reject)

    /** 开关切换：收藏/取消收藏、动态取色、触感反馈等。 */
    fun toggle(on: Boolean) = fire(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

    /** 手势结束：下拉刷新触发。 */
    fun gestureEnd() = fire(HapticFeedbackType.GestureEnd)

    fun longPress() = fire(HapticFeedbackType.LongPress)
}

@Composable
fun rememberAppHaptics(): AppHaptics {
    val haptic = LocalHapticFeedback.current
    val enabled = LocalHapticsEnabled.current
    return remember(haptic, enabled) { AppHaptics(haptic, enabled) }
}

/** 统一的异步加载失败/成功反馈辅助。 */
@Composable
fun HapticPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val haptics = rememberAppHaptics()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            haptics.gestureEnd()
            onRefresh()
        },
        modifier = modifier,
        content = content,
    )
}
