package tk.glucodata.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import tk.glucodata.ui.theme.Cockpit
import tk.glucodata.ui.theme.PlexDataCondensed

/**
 * Cockpit shared components (concept A).
 *
 * One place for cards, value rows, buttons, list rows, dialogs and the input
 * sheet so screens do not hand-build their own rows. Numbers use IBM Plex Sans
 * Condensed; labels stay in Plex Sans. Glucose state colours are passed in by
 * the caller (data colours), chrome uses Cockpit tokens.
 */

private val CardShape = RoundedCornerShape(22.dp)
private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val PillShape = CircleShape

/** Elevated Cockpit surface. Clickable only when [onClick] is given. */
@Composable
fun CockpitCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    padding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = CardShape
    val base = if (highlighted) Cockpit.SurfaceRaised else Cockpit.Surface
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(base)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/**
 * Label + value line with condensed numerals. Used for IOB / COB / eIOB and
 * for sensor or summary rows.
 */
@Composable
fun CockpitValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    subtitle: String? = null,
    valueColor: Color = Cockpit.TextPrimary,
    labelColor: Color = Cockpit.TextSecondary,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = Cockpit.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                fontFamily = PlexDataCondensed,
                fontWeight = FontWeight.Medium,
                fontSize = 24.sp,
                lineHeight = 26.sp,
                color = valueColor,
                maxLines = 1,
            )
            if (unit != null) {
                Spacer(Modifier.width(3.dp))
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
        }
    }
}

enum class CockpitButtonStyle { Primary, Secondary, Quiet }

/** Full-width rounded Cockpit button. */
@Composable
fun CockpitButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: CockpitButtonStyle = CockpitButtonStyle.Primary,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val background = when {
        !enabled -> Cockpit.SurfaceHigh
        style == CockpitButtonStyle.Primary -> Cockpit.Primary
        style == CockpitButtonStyle.Secondary -> Cockpit.SurfaceRaised
        else -> Color.Transparent
    }
    val contentColor = when {
        !enabled -> Cockpit.TextMuted
        style == CockpitButtonStyle.Primary -> Cockpit.OnPrimary
        else -> Cockpit.TextPrimary
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Round icon action for compact places (for example the Menu button on Main). */
@Composable
fun CockpitIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = false,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (filled) Cockpit.Primary else Cockpit.Surface)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> Cockpit.TextMuted
                filled -> Cockpit.OnPrimary
                else -> Cockpit.Primary
            },
            modifier = Modifier.size(22.dp),
        )
    }
}

/** One list entry: optional icon, title, subtitle, trailing value and chevron. */
@Composable
fun CockpitListItem(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    trailingText: String? = null,
    enabled: Boolean = true,
    showChevron: Boolean = true,
) {
    val contentColor = if (enabled) Cockpit.TextPrimary else Cockpit.TextMuted
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(Cockpit.Surface)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) Cockpit.Primary else Cockpit.TextMuted,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = Cockpit.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = Cockpit.TextSecondary,
                maxLines = 1,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        if (showChevron) {
            Text(
                text = "›",
                style = MaterialTheme.typography.titleLarge,
                color = if (enabled) Cockpit.Primary else Cockpit.TextMuted,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** Small tracked section label inside lists. */
@Composable
fun CockpitSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
        color = Cockpit.TextMuted,
        modifier = modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp),
    )
}

/** State pill (In range, High, Low, Pending ...). */
@Composable
fun CockpitStateBadge(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier
            .clip(PillShape)
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/**
 * Standard confirmation / message dialog in Cockpit style. Use [CockpitInputSheet]
 * when the user must enter a value.
 */
@Composable
fun CockpitDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    dismissText: String? = null,
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Cockpit.Scrim)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Cockpit.SurfaceRaised)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Cockpit.TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                content()
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (dismissText != null) {
                        CockpitButton(
                            text = dismissText,
                            onClick = onDismissRequest,
                            style = CockpitButtonStyle.Secondary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    CockpitButton(
                        text = confirmText,
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * Full-screen input sheet. Slides in from the bottom edge (Wear dialog sheet
 * pattern): drag handle, title, scrollable fields and the confirm action. Used
 * by entry screens (journal amount, calibration value, ...).
 */
@Composable
fun CockpitInputSheet(
    title: String,
    onDismissRequest: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    dismissText: String? = null,
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .clip(SheetShape)
                .background(Cockpit.Surface)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(PillShape)
                    .background(Cockpit.Outline),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Cockpit.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (dismissText != null) {
                    CockpitButton(
                        text = dismissText,
                        onClick = onDismissRequest,
                        style = CockpitButtonStyle.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                }
                CockpitButton(
                    text = confirmText,
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Shared list scaffold: ScreenScaffold + TimeText + ScalingLazyColumn with the
 * title row (back button from [LocalWearBackAction]) and focus requested so the
 * crown (rotary input) scrolls the list. Swipe-back stays on the NavHost.
 */
@Composable
fun CockpitScreenList(
    title: String,
    modifier: Modifier = Modifier,
    state: ScalingLazyListState = rememberScalingLazyListState(),
    backEnabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(top = 34.dp, bottom = 28.dp),
    content: ScalingLazyListScope.() -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    ScreenScaffold(timeText = { TimeText() }) {
        ScalingLazyColumn(
            state = state,
            modifier = modifier
                .fillMaxSize()
                .focusRequester(focusRequester),
            contentPadding = contentPadding,
        ) {
            item {
                WearSectionTitle(
                    text = title,
                    backEnabled = backEnabled,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            content()
        }
    }
}

/** Switch row with the Cockpit label colours; optional secondary line (for example a threshold). */
@Composable
fun CockpitSwitchRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
    enabled: Boolean = true,
) {
    SwitchButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) Cockpit.TextPrimary else Cockpit.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        secondaryLabel = secondaryLabel?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = Cockpit.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

/** Label/value line inside a card (sensor details, calibration metadata, ...). */
@Composable
fun CockpitDetailRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Cockpit.TextPrimary,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Cockpit.TextMuted,
            modifier = Modifier.weight(0.42f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = valueColor,
            modifier = Modifier.weight(0.58f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
