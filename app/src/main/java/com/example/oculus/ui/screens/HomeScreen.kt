package com.example.oculus.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.oculus.data.SavedScore
import com.example.oculus.model.Score
import com.example.oculus.ui.components.NavActions
import kotlinx.coroutines.launch
import kotlin.math.abs

const val PAGE_HISTORY = 0
const val PAGE_SCAN = 1
const val PAGE_TYPE = 2

/**
 * History ← Scan → Type notes.
 * Scan: swipe right = History, swipe left = Type notes. Type notes: only the ← arrow goes back.
 * History: swipe left or right = Scan.
 */
@Composable
fun HomeScreen(
    initialPage: Int,
    onPageChange: (Int) -> Unit,
    remaining: Int,
    nav: NavActions,
    history: List<SavedScore>,
    onOpen: (SavedScore) -> Unit,
    onEdit: (SavedScore) -> Unit,
    onDelete: (SavedScore) -> Unit,
    onImage: (Bitmap) -> Unit,
    onError: (String) -> Unit,
    onTyped: (Score) -> Unit
) {
    val pager = rememberPagerState(initialPage = initialPage) { 3 }
    val scope = rememberCoroutineScope()
    fun goTo(p: Int) { scope.launch { pager.animateScrollToPage(p) } }
    val homeNav = nav.copy(onCamera = { goTo(PAGE_SCAN) }, onHistory = { goTo(PAGE_HISTORY) })
    val swipePx = with(LocalDensity.current) { 120.dp.toPx() }

    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { onPageChange(it) } }
    BackHandler(enabled = pager.currentPage != PAGE_SCAN) { goTo(PAGE_SCAN) }

    // While typing notes, swiping is off so a stray swipe can't throw away your work; use the ← arrow
    HorizontalPager(
        state = pager,
        userScrollEnabled = pager.settledPage != PAGE_TYPE,
        modifier = Modifier.fillMaxSize()
    ) { page ->
        when (page) {
            PAGE_HISTORY -> Box(Modifier.fillMaxSize().onSwipeRight(swipePx) { goTo(PAGE_SCAN) }) {
                HistoryScreen(history, homeNav, onOpen, onEdit, onDelete)
            }
            PAGE_SCAN -> CameraScreen(remaining, homeNav, onImage, onError)
            else -> TypeNotesScreen(
                onSave = onTyped,
                onExit = { goTo(PAGE_SCAN) },
                active = pager.currentPage == PAGE_TYPE
            )
        }
    }
}

/** Watches (without consuming) for a mostly horizontal drag to the right. */
private fun Modifier.onSwipeRight(thresholdPx: Float, action: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var dx = 0f
        var dy = 0f
        do {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            ev.changes.forEach {
                val d = it.positionChangeIgnoreConsumed()
                dx += d.x
                dy += d.y
            }
        } while (ev.changes.any { it.pressed })
        if (dx > thresholdPx && abs(dx) > abs(dy) * 2) action()
    }
}
