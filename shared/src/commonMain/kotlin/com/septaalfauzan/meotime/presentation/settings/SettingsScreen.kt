package com.septaalfauzan.meotime.presentation.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import com.septaalfauzan.meotime.presentation.i18n.AppLanguage
import com.septaalfauzan.meotime.presentation.i18n.LocalAppStrings
import com.septaalfauzan.meotime.presentation.theme.MeotimeTokens

/**
 * The global settings: the usage-overlay switch and the in-app language.
 *
 * The two controls write the preferences and then read them back through
 * [SettingsViewModel.state], so the row a user is looking at is the value the app is actually
 * using. The language rows are one `selectableGroup` and carry `Role.RadioButton` on the whole
 * row — not just the dot — so a screen reader announces a single choice and a switch-control user
 * gets a full 48dp target. The overlay row does the same with `toggleable`/`Role.Switch`.
 *
 * The footer sits at the bottom of a tall window and the two sections scroll between the fixed
 * header and footer, so a short window or a large font scale cannot clip either of them. Colours,
 * type, shapes and spacing come from the theme; the only literals are the back icon's glyph and
 * the title weight that matches the design.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val strings = LocalAppStrings.current
    val spacing = MeotimeTokens.spacing

    Column(modifier = modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(MeotimeTokens.controls.minTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.back,
                )
            }
            Spacer(Modifier.width(spacing.xxs))
            Text(
                strings.settingsTitle,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
            )
        }
        Spacer(Modifier.height(spacing.lg))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            SettingsSection(label = strings.usageOverlaySection) {
                OverlayRow(
                    title = strings.usageOverlayTitle,
                    description = strings.usageOverlayDescription,
                    enabled = state.overlayEnabled,
                    onToggle = viewModel::setOverlayEnabled,
                )
            }
            Spacer(Modifier.height(spacing.lg))
            SettingsSection(label = strings.languageSection) {
                Column(Modifier.selectableGroup()) {
                    LanguageRow(
                        label = strings.languageEnglish,
                        selected = state.language == AppLanguage.EN,
                        onClick = { viewModel.setLanguage(AppLanguage.EN) },
                    )
                    HorizontalDivider(
                        thickness = MeotimeTokens.controls.borderWidth,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    LanguageRow(
                        label = strings.languageIndonesian,
                        selected = state.language == AppLanguage.ID,
                        onClick = { viewModel.setLanguage(AppLanguage.ID) },
                    )
                }
            }
        }

        Spacer(Modifier.height(spacing.md))
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(strings.appName, style = MaterialTheme.typography.labelLarge)
            Text(
                strings.versionLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A section label above the filled card the design puts under it. */
@Composable
private fun SettingsSection(
    label: String,
    content: @Composable () -> Unit,
) {
    val spacing = MeotimeTokens.spacing
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(spacing.xs))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            content()
        }
    }
}

/**
 * The overlay switch. The row is the control, and the switch is its state display: tapping
 * anywhere on the row toggles, and the label plus description is the accessible name.
 */
@Composable
private fun OverlayRow(
    title: String,
    description: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val spacing = MeotimeTokens.spacing
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MeotimeTokens.controls.minRowHeight)
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(spacing.xxs))
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(spacing.md))
        Switch(checked = enabled, onCheckedChange = null)
    }
}

/**
 * One language choice. The row carries the selection and `Role.RadioButton`; the dot is a
 * redundant second channel, hidden from the screen reader so the row is not announced twice.
 */
@Composable
private fun LanguageRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val spacing = MeotimeTokens.spacing
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MeotimeTokens.controls.minRowHeight)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        RadioButton(
            selected = selected,
            onClick = null,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}
