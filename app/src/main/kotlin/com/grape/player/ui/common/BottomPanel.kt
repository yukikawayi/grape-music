package com.grape.player.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

/**
 * 自绘的底部弹层 —— 全项目统一用它，不再用 material3 的 `ModalBottomSheet`。
 *
 * 为什么不用 M3 的弹层：
 *  1) 它自带「下滑关闭 / 上拖展开」的 anchoredDraggable，1.3.2 又没有 `sheetGesturesEnabled`
 *     可以关掉；想用 `confirmValueChange` 拦住"滑到 Hidden"，会连带把遮罩点击的
 *     "先 hide() 再回调 onDismissRequest" 一起堵死 —— 表现就是点弹层外面关不掉。
 *  2) 内容一长就被截断（歌词设置 / 更多信息都会中招）：它的高度取决于 anchor + 内容，
 *     长内容停在下滑态时底部直接切掉。
 *
 * 这里自己画：
 *  - 独立窗口（Dialog，`usePlatformDefaultWidth = false`）→ 能盖住整屏和系统导航条，
 *    也不跟宿主页面的下拉手势、返回处理互相干扰；
 *  - 关掉 Dialog 自带的"点外面关闭"，遮罩由我们画：点遮罩 = 关闭，是唯一的外部入口；
 *  - 面板高度上限 [maxHeightFraction]（默认 90% 屏高），超出由 [contentScrollable] 决定
 *    是整体滚动还是内容自己滚 —— 再长也不会被切掉；
 *  - 遮罩和面板都吃掉竖向拖拽：拖不动面板，也不会把手指传给宿主页面的手势。
 *
 * 只有 [visible] 为 true 时才进入窗口；退出动画期间窗口会多留 200ms 再移除
 * （所以调用方不必保留它 —— 但那样就没有退出动画，位置在调用处已注明）。
 */
@Composable
fun BottomPanel(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** 内容整体滚动（false 时由内容自己决定要不要滚） */
    contentScrollable: Boolean = true,
    /** 面板最高占屏幕高度的比例 */
    maxHeightFraction: Float = 0.9f,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 退出动画期间窗口还得在，动画放完再真正移除
    var windowShown by remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible) {
            windowShown = true
        } else if (windowShown) {
            delay(220)
            windowShown = false
        }
    }
    if (!windowShown) return

    BackHandler(enabled = true) { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            // 自己控制宽度/位置（贴底全宽），不用平台的默认窄窗
            usePlatformDefaultWidth = false,
            // "点外面关闭"也自己实现，否则会和遮罩点击重复触发
            dismissOnClickOutside = false,
            // 让窗口延伸到系统栏下方，底部安全距离由面板自己加
            decorFitsSystemWindows = false,
        ),
    ) {
        val maxPanelHeight = (LocalConfiguration.current.screenHeightDp * maxHeightFraction).dp
        // 竖向拖拽消费者：拖到遮罩或面板上都不产生滚动/位移
        val eatVerticalDrag = Modifier.pointerInput(Unit) {
            detectVerticalDragGestures { change, _ -> change.consume() }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // 遮罩：点它就是关闭
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(160)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
                        .then(eatVerticalDrag)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        ),
                )
            }
            // 底部面板
            AnimatedVisibility(
                visible = visible,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(tween(220)) { it } + fadeIn(tween(220)),
                exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(200)),
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = modifier
                            .fillMaxWidth()
                            .heightIn(max = maxPanelHeight)
                            .navigationBarsPadding()
                            .then(eatVerticalDrag)
                            .then(
                                if (contentScrollable) Modifier.verticalScroll(rememberScrollState())
                                else Modifier,
                            ),
                        content = content,
                    )
                }
            }
        }
    }
}
