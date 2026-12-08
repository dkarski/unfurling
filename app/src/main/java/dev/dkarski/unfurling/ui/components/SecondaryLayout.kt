package dev.dkarski.unfurling.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.divider.HorizontalDividerMMD
import com.mudita.mmd.components.text.TextMMD
import com.mudita.mmd.components.top_app_bar.TopAppBarMMD
import dev.dkarski.unfurling.R

/** MMD Top app bar: icons of 28 dp in touch areas of 48 dp. */
val HeaderIcon = 28.dp

/**
 * Screen with a back arrow and a title, no bottom navigation.
 * [close] shows X instead of the arrow: leaving drops what was not saved, or ends a mode.
 * [titleContent] replaces the title text (e.g. a search field); [actions] are icon buttons at the end of the bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecondaryLayout(
    title: String,
    onBack: () -> Unit,
    close: Boolean = false,
    titleContent: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBarMMD(
            // Temporary: MMD 1.0.2 passes its 3 dp divider to width(), so it draws 1 px; native Mudita
            // apps show 3 dp. Every top bar does the same; remove it when MMD draws the line correctly.
            showDivider = false,
            // One line: a long translated title is cut instead of growing the top bar.
            title = titleContent ?: { TextMMD(title, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        painterResource(if (close) R.drawable.ic_close else R.drawable.ic_arrow_back),
                        contentDescription = stringResource(if (close) R.string.cancel else R.string.back),
                        modifier = Modifier.size(HeaderIcon),
                    )
                }
            },
            actions = actions,
        )
        HorizontalDividerMMD()
        Box(Modifier.fillMaxWidth().weight(1f)) { content(PaddingValues()) }
    }
}
