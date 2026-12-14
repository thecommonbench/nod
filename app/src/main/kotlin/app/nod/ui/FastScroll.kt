package app.nod.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private val HandleHeight = 56.dp

// A handle at the side of a long list, for getting far in one drag. It shows while the list moves and says where it is.
// The label gets how many items are left from the top one on, because what comes before the rows differs between lists.
@Composable
fun FastScroll(
    list: LazyListState,
    label: (left: Int) -> String?,
    modifier: Modifier = Modifier,
    bottom: Dp = 8.dp,
    onGrab: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    var height by remember { mutableIntStateOf(0) }
    val taken = with(LocalDensity.current) { (HandleHeight + bottom).toPx() }
    val travel by rememberUpdatedState((height - taken).coerceAtLeast(1f))
    var held by remember(list) { mutableStateOf<Float?>(null) }
    var moving by remember(list) { mutableStateOf(false) }
    val long by remember(list) { derivedStateOf { list.layoutInfo.run { visibleItemsInfo.isNotEmpty() && totalItemsCount > visibleItemsInfo.size * 3 } } }
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress || held != null }.collectLatest {
            if (!it) delay(1_500)
            moving = it
        }
    }
    LaunchedEffect(list) {
        // Follows the length too, because older calls can arrive during a drag.
        snapshotFlow { held?.let { it to list.layoutInfo.totalItemsCount } }.collect { grip ->
            val (part, total) = grip ?: return@collect
            val visible = list.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) return@collect
            val at = part * (total - visible.size)
            if (part == 1f) list.requestScrollToItem(total - 1) else list.requestScrollToItem(at.toInt(), (at % 1 * visible.sumOf { it.size } / visible.size).roundToInt())
        }
    }
    Box(modifier.onSizeChanged { height = it.height }) {
        content()
        AnimatedVisibility(long && moving, Modifier.align(Alignment.TopEnd), fadeIn(), fadeOut()) {
            val touch = LocalHapticFeedback.current
            val grab by rememberUpdatedState(onGrab)
            val where by rememberUpdatedState(label)
            val place by remember(list) { derivedStateOf { if (held == null) null else where(list.layoutInfo.totalItemsCount - list.firstVisibleItemIndex) } }
            LaunchedEffect(place) { if (place != null) touch.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) }
            Row(
                // Screen readers move through lists in their own way.
                Modifier.offset { IntOffset(0, ((held ?: list.part()) * travel).roundToInt()) }.height(HandleHeight).clearAndSetSemantics {},
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                place?.let { Text(it, Modifier.background(Nod.colors.raised, CircleShape).padding(horizontal = 18.dp, vertical = 8.dp), Nod.colors.onRaised, style = Nod.type.title) }
                Box(
                    Modifier.size(48.dp, HandleHeight).systemGestureExclusion().pointerInput(list) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                held = list.part()
                                grab()
                            },
                            onDragEnd = { held = null },
                            onDragCancel = { held = null },
                        ) { change, by ->
                            change.consume()
                            held = held?.let { (it + by / travel).coerceIn(0f, 1f) }
                        }
                    },
                    Alignment.CenterEnd,
                ) {
                    Box(Modifier.padding(end = 3.dp).width(if (held == null) 6.dp else 10.dp).height(HandleHeight).background(if (held == null) Nod.colors.secondary else Nod.colors.accent, CircleShape))
                }
            }
        }
    }
}

// How far down the list is, from 0 to 1.
private fun LazyListState.part(): Float {
    val visible = layoutInfo.visibleItemsInfo
    val top = visible.firstOrNull() ?: return 0f
    if (!canScrollForward) return 1f
    val passed = firstVisibleItemIndex + firstVisibleItemScrollOffset / top.size.coerceAtLeast(1).toFloat()
    return (passed / (layoutInfo.totalItemsCount - visible.size).coerceAtLeast(1)).coerceIn(0f, 1f)
}
