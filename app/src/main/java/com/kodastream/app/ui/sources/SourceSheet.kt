package com.kodastream.app.ui.sources

import android.app.Application
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kodastream.app.R
import com.kodastream.app.data.AppPrefs
import com.kodastream.app.engine.Engine
import com.kodastream.app.ui.components.loadedPluginSettings
import com.kodastream.app.ui.components.openExtensionSettings
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.plugins.PluginManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Activity-scoped source state, shared by Home, Search and the navigation
 * shell's source button, and the one owner of the Home selection.
 *
 * [home] is the effective provider Home loads; [selectHome] is the only write.
 * The resolver never persists a fallback, so the saved choice survives a
 * provider that loads late or disappears.
 */
class SourceViewModel(application: Application) : AndroidViewModel(application) {
    private val _providers = MutableStateFlow(Engine.providers())
    val providers: StateFlow<List<MainAPI>> = _providers.asStateFlow()

    /** The user's persisted choice. Never overwritten by a fallback. */
    private var saved = AppPrefs.selectedProvider(application)

    /** Set only by a tap in this session, so a restart always trusts [saved]. */
    private var picked: String? = null

    private val _home = MutableStateFlow<String?>(null)
    val home: StateFlow<String?> = _home.asStateFlow()

    /** null means every provider, the same meaning the Search chips had. */
    private val _search = MutableStateFlow<String?>(null)
    val search: StateFlow<String?> = _search.asStateFlow()

    init {
        resolveHome()
        viewModelScope.launch {
            PluginManager.revision.collect {
                val all = Engine.providers()
                _providers.value = all
                val search = _search.value
                if (search != null && all.none { it.name == search }) _search.value = null
                resolveHome()
            }
        }
    }

    private fun resolveHome() {
        val available = _providers.value.filter { it.hasMainPage }.map { it.name }
        val next = resolveHomeSource(
            saved = saved,
            current = _home.value,
            userPicked = picked != null && picked == _home.value,
            available = available,
            startupDone = PluginManager.startupDone.value,
        )
        if (next != _home.value) _home.value = next
    }

    /** A tap in the Home sheet; the only place that changes the saved source. */
    fun selectHome(name: String) {
        val api = Engine.provider(name) ?: return
        if (!api.hasMainPage) return
        picked = name
        saved = name
        AppPrefs.setSelectedProvider(getApplication(), name)
        if (_home.value != name) _home.value = name
    }

    fun selectSearch(name: String?) {
        _search.value = name
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceSheet(
    providers: List<MainAPI>,
    selected: String?,
    showAllSources: Boolean,
    onSelect: (String?) -> Unit,
    onOpenExtensions: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val revision by PluginManager.revision.collectAsState()
    var pinned by remember { mutableStateOf(AppPrefs.pinnedProviders(context)) }
    val ordered = remember(providers, pinned) {
        val byName = providers.associateBy { it.name }
        pinned.mapNotNull { byName[it] } + providers.filterNot { it.name in pinned }
    }
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    fun togglePin(name: String) {
        pinned = if (name in pinned) pinned - name else pinned + name
        AppPrefs.setPinnedProviders(context, pinned)
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        // Stay at the same place, so a row moved to the top is seen arriving there.
        listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text(
                text = stringResource(R.string.sources),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            if (providers.isEmpty()) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.home_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onOpenExtensions) {
                        Text(stringResource(R.string.open_extensions))
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.sources_pin_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                )
                LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                    if (showAllSources) {
                        item(key = "all") {
                            SourceRow(
                                name = stringResource(R.string.search_scope_all),
                                selected = selected == null,
                                allSources = true,
                                onClick = { onSelect(null) },
                            )
                        }
                    }
                    items(ordered, key = { it.name }) { api ->
                        // Search can use every provider; Home needs a main page.
                        val canFillHome = showAllSources || api.hasMainPage
                        val settings = remember(revision, api.sourcePlugin) {
                            loadedPluginSettings(api.sourcePlugin)
                        }
                        SourceRow(
                            name = api.name,
                            selected = selected == api.name,
                            supporting = if (canFillHome) null else stringResource(R.string.source_no_home),
                            enabled = canFillHome,
                            onSettings = settings?.let { open -> { context.openExtensionSettings(open) } },
                            onClick = { onSelect(api.name) },
                            pinned = api.name in pinned,
                            onTogglePin = { togglePin(api.name) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SourceRow(
    name: String,
    selected: Boolean,
    supporting: String? = null,
    enabled: Boolean = true,
    allSources: Boolean = false,
    onSettings: (() -> Unit)? = null,
    onClick: () -> Unit,
    pinned: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        contentColor = when {
            selected -> MaterialTheme.colorScheme.onSecondaryContainer
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .heightIn(min = 56.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                // A row that cannot fill Home can still be pinned.
                .combinedClickable(
                    onClick = { if (enabled) onClick() },
                    onLongClick = onTogglePin,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SourceAvatar(
                name = if (allSources) "" else name,
                icon = if (allSources) {
                    {
                        Icon(
                            Icons.Rounded.Apps,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else {
                    null
                },
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (supporting != null) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (pinned) {
                Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = stringResource(R.string.sources_pinned),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 6.dp).size(18.dp),
                )
            }
            if (onSettings != null) {
                IconButton(onClick = onSettings) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.extension_settings),
                    )
                }
            }
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = null)
            }
        }
    }
}
