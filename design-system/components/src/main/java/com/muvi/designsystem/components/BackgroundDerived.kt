package com.muvi.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs [compute] on the background thread pool and exposes the result as Compose state.
 *
 * Use it for filter, sort, group and aggregate work. The old value stays visible until the
 * new result is ready, so the list does not flash and the UI thread does not stall.
 * A new key cancels the older compute, so fast typing in a search field is safe.
 */
@Composable
fun <T> rememberDerivedBackground(
    initial: T,
    vararg keys: Any?,
    compute: () -> T,
): State<T> = produceState(initial, *keys) {
    value = withContext(Dispatchers.Default) { compute() }
}
