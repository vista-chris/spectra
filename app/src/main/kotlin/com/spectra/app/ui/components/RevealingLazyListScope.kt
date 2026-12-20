package com.spectra.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Delegates a page's LazyColumn DSL and wraps each entry after the static page header/top bar in
 * the same [Reveal] entrance used by Settings (fade + small upward settle, 32 ms stagger capped at
 * five steps). Existing explicit Reveal users opt out in SpectraPage to avoid double animation.
 */
internal class RevealingLazyListScope(
    private val delegate: LazyListScope,
) : LazyListScope {
    private var nextIndex = 0

    override fun item(
        key: Any?,
        contentType: Any?,
        content: @Composable LazyItemScope.() -> Unit,
    ) {
        val ordinal = nextIndex++
        delegate.item(key = key, contentType = contentType) {
            if (ordinal == 0) {
                content()
            } else {
                Reveal(index = ordinal - 1, modifier = Modifier.fillMaxWidth()) { content() }
            }
        }
    }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
    ) {
        val start = nextIndex
        nextIndex += count
        delegate.items(count, key, contentType) { index ->
            val ordinal = start + index
            if (ordinal == 0) {
                itemContent(index)
            } else {
                Reveal(index = ordinal - 1, modifier = Modifier.fillMaxWidth()) { itemContent(index) }
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    override fun stickyHeader(
        key: Any?,
        contentType: Any?,
        content: @Composable LazyItemScope.() -> Unit,
    ) {
        val ordinal = nextIndex++
        delegate.stickyHeader(key = key, contentType = contentType) {
            if (ordinal == 0) {
                content()
            } else {
                Reveal(index = ordinal - 1, modifier = Modifier.fillMaxWidth()) { content() }
            }
        }
    }
}
