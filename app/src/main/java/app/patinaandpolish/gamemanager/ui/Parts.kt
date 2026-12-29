package app.patinaandpolish.gamemanager.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.patinaandpolish.gamemanager.R

/** Opens the menu of games, if there is one around this screen. */
internal val LocalOpenMenu = staticCompositionLocalOf<(() -> Unit)?> { null }

/** For the top left of every screen. */
@Composable
internal fun MenuButton() {
    LocalOpenMenu.current?.let { IconButton(it) { Icon(painterResource(R.drawable.ic_menu), "Open menu") } }
}

/** Sets the parts of a screen apart. None looks like the green, yellow, amber or red that mean something elsewhere. */
internal enum class Accent(private val light: Color, private val dark: Color) {
    VIOLET(Color(0xFF6A3FA0), Color(0xFFCDB4F2)),
    BLUE(Color(0xFF1F5FA8), Color(0xFF9CC4F5)),
    CYAN(Color(0xFF006876), Color(0xFF86D5E3)),
    PINK(Color(0xFFA03468), Color(0xFFF3AFCB));

    val color @Composable get() = if (isSystemInDarkTheme()) dark else light
    val onColor @Composable get() = if (isSystemInDarkTheme()) Color.Black else Color.White

    /** A soft background for a card. */
    val tint @Composable get() = color.copy(alpha = 0.1f).compositeOver(MaterialTheme.colorScheme.surfaceContainerHighest)
}

/** Scrolling content with its main button pinned below. */
@Composable
internal fun Form(
    action: String,
    enabled: Boolean,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    warning: String? = null,
    /** A second button, for something as likely as [action]. */
    other: Pair<String, () -> Unit>? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        HorizontalDivider()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium)
            if (warning != null) Text(warning, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            Button(onAction, Modifier.fillMaxWidth(), enabled) { Text(action) }
            if (other != null) FilledTonalButton(other.second, Modifier.fillMaxWidth(), enabled) { Text(other.first) }
        }
    }
}

@Composable
internal fun Section(title: String, icon: Int? = null, accent: Accent? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth(),
        colors = if (accent == null) CardDefaults.cardColors() else CardDefaults.cardColors(accent.tint, colors.onSurface),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            Heading(title, icon, accent = accent)
            content()
        }
    }
}

@Composable
internal fun Heading(text: String, icon: Int? = null, style: TextStyle = MaterialTheme.typography.titleMedium, accent: Accent? = null) {
    val color = accent?.color ?: LocalContentColor.current
    Row(
        Modifier.padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, tint = color)
        Text(text, Modifier.semantics { heading() }, color = color, style = style)
    }
}

/** Selected chips are solid: the default tint vanishes in a monochrome system theme. */
@Composable
internal fun chipColors(accent: Accent? = null): SelectableChipColors {
    val text = accent?.onColor ?: MaterialTheme.colorScheme.inverseOnSurface
    return FilterChipDefaults.filterChipColors(
        selectedContainerColor = accent?.color ?: MaterialTheme.colorScheme.inverseSurface, selectedLabelColor = text, selectedLeadingIconColor = text,
    )
}

/** Known cards keep their color when picked, so the outline is what marks them. */
@Composable
internal fun chipBorder(selected: Boolean, enabled: Boolean = true) = FilterChipDefaults.filterChipBorder(
    enabled = enabled, selected = selected,
    selectedBorderColor = MaterialTheme.colorScheme.onSurface, selectedBorderWidth = 3.dp,
)

@Composable
internal fun <T> Chips(
    options: List<T>,
    selected: (T) -> Boolean,
    label: (T) -> String,
    icon: ((T) -> Int)? = null,
    accent: Accent? = null,
    enabled: (T) -> Boolean = { true },
    onClick: (T) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach {
            FilterChip(
                selected(it), { onClick(it) }, { Text(label(it)) }, enabled = enabled(it),
                leadingIcon = icon?.let { icon -> { Icon(painterResource(icon(it)), null, Modifier.size(FilterChipDefaults.IconSize)) } },
                colors = chipColors(accent),
                border = chipBorder(selected(it), enabled(it)),
            )
        }
    }
}

@Composable
internal fun Confirm(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(action) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
