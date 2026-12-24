package com.dsh.giteelite.core.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.RepoDetailActivity
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.navigation.Screen
import com.dsh.giteelite.navigation.ScreenRoute
import com.itgsa.animation.sharedview.ViewAnimationConfig
import com.itgsa.animation.sharedview.ViewAnimationExtras
import com.itgsa.animation.sharedview.ViewAnimationListener
import com.itgsa.animation.sharedview.ViewAnimationManager
import com.itgsa.animation.sharedview.ViewAnimationType
import kotlinx.coroutines.launch

/** 金标联盟 SharedViewKit（一镜到底）能力检测与启动封装。 */
object OneShotKit {
    const val EXTRA_ROUTE = "one_shot_route"
    const val EXTRA_OWNER = "one_shot_owner"
    const val EXTRA_REPO = "one_shot_repo"
    const val EXTRA_BOUNDS = "one_shot_bounds"
    const val EXTRA_WINDOW_BOUNDS = "one_shot_window_bounds"
    const val EXTRA_RADIUS = "one_shot_radius"
    const val EXTRA_COLOR = "one_shot_color"

    private val noopListener = object : ViewAnimationListener {
        override fun onAnimationStart(animMode: Int) = Unit
        override fun onAnimationCancel(animMode: Int) = Unit
        override fun onAnimationEnd(animMode: Int) = Unit
    }

    fun isSupported(): Boolean = runCatching { ViewAnimationManager.isViewAnimationSupported() > 0 }.getOrDefault(false)

    fun extras(): Map<String, String> = runCatching { ViewAnimationManager.getViewAnimationExtras() }.getOrNull().orEmpty()

    fun prefersWindowBounds(): Boolean {
        val meta = extras()[ViewAnimationExtras.EXTRA_BOUNDS] ?: return false
        val parts = meta.split('|', ignoreCase = true)
        return parts.size >= 2 && parts[1].trim().equals("WINDOW", ignoreCase = true)
    }

    fun buildConfigBundle(bounds: Rect, radiusPx: Float, color: Int): Bundle {
        val config = ViewAnimationConfig()
            .setRadius(radiusPx)
            .setColor(color)
            .setBounds(bounds)
            .setBackAnimType(ViewAnimationType.VIEW_ANIM_DEFAULT)
        val bundle = config.toBundle()
        val ex = extras()
        if (ex.containsKey(ViewAnimationExtras.EXTRA_FALLBACK_ANIM_TYPE)) {
            bundle.putInt(ViewAnimationExtras.EXTRA_FALLBACK_ANIM_TYPE, ViewAnimationType.VIEW_ANIM_EXPLODE_OUT)
        }
        return bundle
    }

    /** 通用入口：把任意 Screen 路由为独立详情 Activity，并携带 SharedViewKit 转场参数。 */
    fun launchScreen(
        context: Context,
        screen: Screen,
        bitmap: Bitmap,
        screenBounds: Rect,
        windowBounds: Rect,
        radiusPx: Float,
        backgroundColor: Int,
    ): Boolean {
        if (!isSupported()) return false
        return try {
            val bounds = if (prefersWindowBounds()) windowBounds else screenBounds
            val bundle = buildConfigBundle(bounds, radiusPx, backgroundColor)
            val options = ViewAnimationManager.makeViewAnimationOptions(bitmap, bounds, radiusPx, bundle, noopListener)
                ?: return false
            val intent = Intent(context, RepoDetailActivity::class.java).apply {
                putExtra(EXTRA_ROUTE, ScreenRoute.encode(screen))
                putExtra(EXTRA_BOUNDS, screenBounds)
                putExtra(EXTRA_WINDOW_BOUNDS, windowBounds)
                putExtra(EXTRA_RADIUS, radiusPx)
                putExtra(EXTRA_COLOR, backgroundColor)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent, options.toBundle())
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** 供独立详情 Activity 返回前刷新落点。 */
    fun overrideOnReturn(activity: Activity, intent: Intent) {
        if (!isSupported()) return
        val screenBounds: Rect? = intent.getParcelableExtra(EXTRA_BOUNDS)
        val windowBounds: Rect? = intent.getParcelableExtra(EXTRA_WINDOW_BOUNDS)
        val radius = intent.getFloatExtra(EXTRA_RADIUS, 0f)
        val color = intent.getIntExtra(EXTRA_COLOR, 0)
        val bounds = if (prefersWindowBounds()) windowBounds else screenBounds
        if (bounds == null) return
        runCatching {
            ViewAnimationManager.overrideViewAnimationTransition(activity, buildConfigBundle(bounds, radius, color))
        }
    }
}

/** 一镜到底卡片控制器：modifier 负责截图与坐标采集，launch() 负责转场或回退。 */
class OneShotCardController internal constructor(
    val modifier: Modifier,
    private val launchBlock: () -> Unit,
) {
    fun launch() = launchBlock()
}

/** 一镜到底多目标启动器：整张卡片作为源快照，点击行时传入各自目标 Screen。 */
class OneShotLauncher internal constructor(
    val modifier: Modifier,
    private val launchBlock: (Screen) -> Unit,
) {
    fun launch(screen: Screen) = launchBlock(screen)
}

private class OneShotBounds {
    var screen: Rect = Rect()
    var window: Rect = Rect()
}

/**
 * 通用一镜到底源快照：modifier 负责截图与坐标采集，launch(screen) 负责转场或回退。
 * fillColor 不为空时会在录制层内先铺一层不透明底色（裸行务必传入，避免快照只有透明文字导致返回重影）；
 * radiusDp > 0 且传了 fillColor 时底板与内容会一起按圆角裁剪。
 */
@Composable
fun rememberOneShotLauncher(
    vm: AppViewModel,
    radiusDp: Dp = 12.dp,
    fillColor: Color? = null,
): OneShotLauncher {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    val density = LocalDensity.current
    val layer = rememberGraphicsLayer()
    // 用普通 Holder 存坐标，避免滚动时 onGloballyPositioned 触发重组
    val bounds = remember { OneShotBounds() }
    val background = MaterialTheme.colorScheme.background
    val radiusPx = with(density) { radiusDp.toPx() }

    val modifier = Modifier
        .onGloballyPositioned { coords ->
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            val pos = coords.positionInRoot()
            val w = coords.size.width
            val h = coords.size.height
            val left = loc[0] + pos.x.toInt()
            val top = loc[1] + pos.y.toInt()
            bounds.screen = Rect(left, top, left + w, top + h)
            val wb = coords.boundsInWindow()
            bounds.window = Rect(wb.left.toInt(), wb.top.toInt(), wb.right.toInt(), wb.bottom.toInt())
        }
        .drawWithContent {
            layer.record {
                if (fillColor != null) {
                    if (radiusPx > 0f) {
                        val path = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    ComposeRect(0f, 0f, size.width, size.height),
                                    CornerRadius(radiusPx, radiusPx),
                                )
                            )
                        }
                        clipPath(path) {
                            drawRect(fillColor)
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        drawRect(fillColor)
                        this@drawWithContent.drawContent()
                    }
                } else {
                    this@drawWithContent.drawContent()
                }
            }
            drawLayer(layer)
        }

    val launch: (Screen) -> Unit = { target ->
        haptics.tick()
        val canOneShot = vm.settings.value.oneShotEnabled &&
            !vm.settings.value.biometricLockEnabled &&
            OneShotKit.isSupported()
        if (!canOneShot) {
            vm.navigate(target)
        } else {
            scope.launch {
                val bitmap = runCatching { layer.toImageBitmap().asAndroidBitmap() }.getOrNull()
                val screenBounds = bounds.screen
                val launched = bitmap != null && screenBounds.width() > 0 &&
                    OneShotKit.launchScreen(
                        context = context,
                        screen = target,
                        bitmap = bitmap,
                        screenBounds = screenBounds,
                        windowBounds = bounds.window,
                        radiusPx = radiusPx,
                        backgroundColor = background.toArgb(),
                    )
                if (!launched) vm.navigate(target)
            }
        }
    }
    return OneShotLauncher(modifier = modifier, launchBlock = launch)
}

/**
 * 通用一镜到底卡片包装：把任意 Screen 作为目标。
 * 用法：val one = rememberOneShotCard(vm, Screen.UserProfile(login)); Card(onClick={one.launch()}, modifier=one.modifier)。
 * 裸行（自身透明、底色由父卡片提供）必须传 fillColor，否则返回时只有文字飞回并与原文字重叠。
 */
@Composable
fun rememberOneShotCard(
    vm: AppViewModel,
    screen: Screen,
    radiusDp: Dp = 12.dp,
    fillColor: Color? = null,
): OneShotCardController {
    val launcher = rememberOneShotLauncher(vm, radiusDp, fillColor)
    return OneShotCardController(modifier = launcher.modifier, launchBlock = { launcher.launch(screen) })
}

/** 仓库卡片一镜到底包装（保留既有调用点）。 */
@Composable
fun OneShotRepoCard(
    vm: AppViewModel,
    repo: Repo,
    modifier: Modifier = Modifier,
    onOwnerClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val controller = rememberOneShotCard(vm, Screen.RepoDetail(repo.owner, repo.name), 12.dp)
    RepoCard(
        repo = repo,
        onClick = { controller.launch() },
        modifier = modifier.fillMaxWidth().then(controller.modifier),
        onOwnerClick = onOwnerClick,
        trailing = trailing,
    )
}
