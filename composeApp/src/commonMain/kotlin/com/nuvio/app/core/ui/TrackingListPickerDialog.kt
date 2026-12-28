package com.nuvio.app.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.nuvio.app.features.tracking.TrackingLibraryTab
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.tracking.trackingMembershipSources
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.action_save
import nuvio.composeapp.generated.resources.compose_tracking_list_picker_loading
import nuvio.composeapp.generated.resources.compose_tracking_list_picker_subtitle
import nuvio.composeapp.generated.resources.library_title
import org.jetbrains.compose.resources.stringResource

/** [extraAction] follows the lists of the library itself and works at once, without [onSave]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackingListPickerDialog(
    visible: Boolean,
    title: String,
    tabs: List<TrackingLibraryTab>,
    membership: Map<String, Boolean>,
    isPending: Boolean,
    errorMessage: String?,
    onToggle: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    preferredProviderId: TrackingProviderId? = null,
    extraAction: (@Composable () -> Unit)? = null,
) {
    if (!visible) return
    val tokens = MaterialTheme.nuvio
    val sources = trackingMembershipSources(tabs)
    val showSourceTitles = sources.size > 1
    val extraActionIndex = sources.indexOfFirst { (providerId, _) -> providerId == null }
        .let { index -> if (index < 0) sources.lastIndex else index }

    DialogSurface(
        scrollContent = false,
        onDismissRequest = onDismiss,
        title = title,
    ) {
        Text(
            text = stringResource(Res.string.compose_tracking_list_picker_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textMuted,
        )

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.danger,
            )
        }

        if (isPending && sources.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .height(NuvioTokens.Space.s80 + NuvioTokens.Space.s80 + NuvioTokens.Space.s80 + NuvioTokens.Space.s40),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(tokens.spacing.listGap),
                ) {
                    NuvioLoadingIndicator(
                        modifier = Modifier.size(tokens.icons.lg),
                    )
                    Text(
                        text = stringResource(Res.string.compose_tracking_list_picker_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colors.textMuted,
                    )
                }
            }
        } else {
            val preferredIndex = remember {
                val sourceIndex = sources.indexOfFirst { (providerId, _) -> providerId == preferredProviderId }
                if (!showSourceTitles || sourceIndex <= 0) {
                    0
                } else {
                    val extraItems = if (extraAction != null && extraActionIndex < sourceIndex) 1 else 0
                    sources.take(sourceIndex).sumOf { (_, sourceTabs) -> sourceTabs.size + 1 } + extraItems
                }
            }
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = preferredIndex)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .then(
                        if (extraAction != null) {
                            // The library, what follows it and the start of the next lists show without scrolling.
                            Modifier.heightIn(max = NuvioTokens.Space.s80 * 4 + NuvioTokens.Space.s40)
                        } else {
                            Modifier.height(NuvioTokens.Space.s80 * 3 + NuvioTokens.Space.s40)
                        },
                    ),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.controlGap),
            ) {
                sources.forEachIndexed { index, (providerId, sourceTabs) ->
                    if (showSourceTitles) {
                        item(key = "source:${providerId?.storageId}") {
                            Text(
                                text = providerId?.displayName ?: stringResource(Res.string.library_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.colors.textMuted,
                                modifier = Modifier.padding(top = NuvioTokens.Space.s8),
                            )
                        }
                    }
                    items(items = sourceTabs, key = { it.key }) { tab ->
                        DialogOption(
                            text = tab.title,
                            selected = membership[tab.key] == true,
                            enabled = !isPending,
                            role = if (tab.selectionGroup != null) Role.RadioButton else Role.Checkbox,
                            onClick = { onToggle(tab.key) },
                        )
                    }
                    if (extraAction != null && index == extraActionIndex) {
                        item(key = "extra") { extraAction() }
                    }
                }
            }
        }

        DialogButtons {
            DialogButton(
                text = stringResource(Res.string.action_cancel),
                onClick = onDismiss,
                enabled = !isPending,
            )
            DialogButton(
                text = stringResource(Res.string.action_save),
                onClick = onSave,
                style = DialogButtonStyle.Primary,
                loading = isPending,
            )
        }
    }
}
