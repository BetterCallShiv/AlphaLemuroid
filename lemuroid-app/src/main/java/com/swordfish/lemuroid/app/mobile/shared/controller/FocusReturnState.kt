package com.swordfish.lemuroid.app.mobile.shared.controller

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

val LocalFocusReturnState = staticCompositionLocalOf<FocusReturnState?> { null }

@Stable
class FocusReturnState internal constructor(
    private var lastKey: Int? = null,
    private var lastPosition: Offset = Offset.Zero,
) {
    internal class Item(val key: Int) {
        val focusRequester = FocusRequester()
        var position = Offset.Zero
        var coordinates: LayoutCoordinates? = null
    }

    private val items = mutableListOf<Item>()
    private var focusedItem: Item? = null
    internal var groupCoordinates: LayoutCoordinates? = null

    fun forget() {
        lastKey = null
    }

    internal fun add(item: Item) {
        items.add(item)
    }

    internal fun remove(item: Item) {
        items.remove(item)
        if (focusedItem === item) focusedItem = null
    }

    internal fun onItemPositioned(
        item: Item,
        coordinates: LayoutCoordinates,
    ) {
        val groupPosition = groupCoordinates?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
        item.coordinates = coordinates
        item.position = coordinates.positionInRoot() - groupPosition
        if (focusedItem === item) lastPosition = item.position
    }

    internal fun onItemFocusChanged(
        item: Item,
        hasFocus: Boolean,
    ) {
        if (hasFocus) {
            focusedItem = item
            lastKey = item.key
            lastPosition = item.position
        } else if (focusedItem === item) {
            focusedItem = null
        }
    }

    internal fun returnTarget(): FocusRequester =
        items
            .filter { it.key == lastKey && it.coordinates?.isAttached == true }
            .minByOrNull { (it.position - lastPosition).getDistanceSquared() }
            ?.focusRequester
            ?: FocusRequester.Default

    companion object {
        internal val Saver =
            listSaver<FocusReturnState, Any>(
                save = { state ->
                    state.lastKey?.let { listOf(it, state.lastPosition.x, state.lastPosition.y) }.orEmpty()
                },
                restore = { saved ->
                    FocusReturnState(saved[0] as Int, Offset(saved[1] as Float, saved[2] as Float))
                },
            )
    }
}

@Composable
fun rememberFocusReturnState(): FocusReturnState =
    rememberSaveable(saver = FocusReturnState.Saver) { FocusReturnState() }

@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.focusReturnGroup(): Modifier =
    composed {
        val state = LocalFocusReturnState.current ?: return@composed Modifier
        Modifier
            .onGloballyPositioned { state.groupCoordinates = it }
            .focusProperties { enter = { state.returnTarget() } }
            .focusGroup()
    }

fun Modifier.focusReturnItem(key: Int? = null): Modifier =
    composed {
        val state = LocalFocusReturnState.current ?: return@composed Modifier
        val itemKey = key ?: currentCompositeKeyHash
        val item = remember(state, itemKey) { FocusReturnState.Item(itemKey) }
        DisposableEffect(state, item) {
            state.add(item)
            onDispose { state.remove(item) }
        }
        Modifier
            .focusRequester(item.focusRequester)
            .onGloballyPositioned { state.onItemPositioned(item, it) }
            .onFocusChanged { state.onItemFocusChanged(item, it.hasFocus) }
    }
