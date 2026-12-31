package com.kodastream.app.ui.library

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.kodastream.app.R
import com.kodastream.app.data.AppPrefs
import com.kodastream.app.data.DetailsArgs
import com.kodastream.app.data.DownloadLocations
import com.kodastream.app.data.DownloadStore
import com.kodastream.app.data.DownloadStore.Download
import com.kodastream.app.data.HistoryStore.HistoryEntry
import com.kodastream.app.data.PlayerArgs
import com.kodastream.app.downloads.DownloadService
import com.kodastream.app.ui.components.EmptyBox
import com.kodastream.app.ui.components.RemoteImage

/**
 * The Library's Downloads tab: one folder per series and a row per movie, with
 * live progress straight from the store. Opening a folder lists its episodes.
 * Playing a finished item never touches the network - the player gets the
 * local file URI, and history records it like any other playback.
 */
@Composable
fun DownloadsSection(
    contentPadding: PaddingValues,
    onOpenItem: (DetailsArgs) -> Unit,
    onResume: (PlayerArgs) -> Unit,
) {
    val context = LocalContext.current
    var downloads by remember { mutableStateOf(DownloadStore.current(context)) }
    LaunchedEffect(Unit) {
        DownloadStore.entries.collect { updated -> updated?.let { downloads = it } }
    }

    val snackbar = remember { SnackbarHostState() }

    // A picked folder whose permission slipped away falls back to the default
    // (validTree clears the pref itself); the user should know that happened.
    LaunchedEffect(Unit) {
        if (AppPrefs.downloadTreeUri(context) != null && DownloadLocations.validTree(context) == null) {
            snackbar.showSnackbar(context.getString(R.string.dl_permission_lost))
        }
    }

    var pendingDelete by remember { mutableStateOf<Download?>(null) }
    var pendingDeleteTitle by remember { mutableStateOf<List<Download>?>(null) }
    var showClearAll by remember { mutableStateOf(false) }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var newestFirst by remember { mutableStateOf(AppPrefs.downloadsNewestFirst(context)) }

    // The title downloaded from last comes first.
    val titles = remember(downloads) {
        downloads
            .groupBy(::titleKey)
            .values
            .sortedByDescending { list -> list.maxOf { it.createdAt } }
    }
    val open = titles.firstOrNull { titleKey(it.first()) == openKey }
    // Deleting the last episode leaves no folder to stay in.
    LaunchedEffect(open == null) { if (open == null) openKey = null }
    BackHandler(open != null) { openKey = null }

    fun play(download: Download) {
        val uri = download.fileUri
        if (uri != null && DownloadLocations.exists(context, uri)) {
            val offlineSub = download.subtitleUri
                ?.takeIf { DownloadLocations.exists(context, it) }
            onResume(
                PlayerArgs(
                    apiName = download.apiName,
                    data = uri,
                    title = download.title,
                    subtitle = download.episodeTitle,
                    resumeKey = "local|${download.id}",
                    offlineSubtitleUri = offlineSub,
                    offlineSubtitleLang = download.subLang,
                    history = HistoryEntry(
                        key = "${download.apiName}|${download.url}",
                        apiName = download.apiName,
                        url = download.url,
                        title = download.title,
                        posterUrl = download.posterUrl,
                        posterHeaders = download.posterHeaders,
                        type = download.type,
                        season = download.season,
                        episode = download.episode,
                        episodeTitle = download.episodeTitle,
                        data = uri,
                        subtitle = null,
                        resumeKey = "local|${download.id}",
                    ),
                ),
            )
        } else {
            // The file vanished (folder removed, sd-card gone):
            // fall back to the details page, which explains.
            onOpenItem(
                DetailsArgs(
                    apiName = download.apiName,
                    url = download.url,
                    title = download.title,
                    posterUrl = download.posterUrl,
                    posterHeaders = download.posterHeaders,
                ),
            )
        }
    }

    fun act(download: Download, action: DownloadAction) {
        when (action) {
            DownloadAction.PAUSE -> DownloadService.pause(context, download.id)
            DownloadAction.RESUME -> DownloadService.resume(context, download.id)
            DownloadAction.RETRY -> DownloadService.retry(context, download.id)
            DownloadAction.CANCEL -> DownloadService.cancel(context, download.id)
        }
    }

    Box(Modifier.fillMaxSize()) {
        when {
            downloads.isEmpty() -> EmptyBox(
                title = stringResource(R.string.downloads_empty_title),
                hint = stringResource(R.string.downloads_empty_hint),
                modifier = Modifier.fillMaxSize(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(48.dp),
                )
            }

            open != null -> FolderContents(
                episodes = open,
                newestFirst = newestFirst,
                contentPadding = contentPadding,
                onBack = { openKey = null },
                onOrderChange = {
                    newestFirst = !newestFirst
                    AppPrefs.setDownloadsNewestFirst(context, newestFirst)
                },
                onPlay = ::play,
                onState = ::act,
                onDelete = { pendingDelete = it },
                onDeleteTitle = { pendingDeleteTitle = open },
            )

            else -> TitleList(
                titles = titles,
                queued = queuedDownloads(downloads),
                contentPadding = contentPadding,
                onOpen = { openKey = it },
                onPlay = ::play,
                onState = ::act,
                onDelete = { pendingDelete = it },
                onClearAll = { showClearAll = true },
            )
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + 8.dp),
        )
    }

    pendingDelete?.let { download ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.downloads_delete_confirm_title)) },
            text = { Text(listOfNotNull(download.title, download.episodeTitle).joinToString(" - ")) },
            confirmButton = {
                TextButton(onClick = {
                    DownloadLocations.delete(context, download.fileUri)
                    // Its subtitle goes with the episode; the poster is
                    // internal and follows too.
                    DownloadLocations.delete(context, download.subtitleUri)
                    DownloadLocations.delete(context, download.posterUri)
                    DownloadStore.remove(context, download.id)
                    // The title folder goes when its last file does.
                    DownloadLocations.deleteFolderIfEmpty(context, download.folderUri)
                    pendingDelete = null
                }) {
                    Text(stringResource(R.string.downloads_delete_file))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    pendingDeleteTitle?.let { titleRecords ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTitle = null },
            title = { Text(stringResource(R.string.downloads_delete_title_confirm)) },
            text = { Text(titleRecords.first().title) },
            confirmButton = {
                TextButton(onClick = {
                    titleRecords.forEach { download ->
                        DownloadLocations.delete(context, download.fileUri)
                        DownloadLocations.delete(context, download.posterUri)
                        DownloadStore.remove(context, download.id)
                    }
                    DownloadLocations.deleteTitleFolder(
                        context,
                        titleRecords.first().folderUri,
                        titleRecords.flatMap { listOfNotNull(it.fileUri, it.subtitleUri) }.toSet(),
                    )
                    pendingDeleteTitle = null
                }) {
                    Text(stringResource(R.string.downloads_delete_title))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTitle = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showClearAll) {
        AlertDialog(
            onDismissRequest = { showClearAll = false },
            title = { Text(stringResource(R.string.downloads_delete_all)) },
            text = { Text(stringResource(R.string.downloads_delete_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    val records = DownloadStore.current(context)
                    records.forEach { download ->
                        DownloadLocations.delete(context, download.fileUri)
                        DownloadLocations.delete(context, download.posterUri)
                    }
                    // Only folders the app's own records point at - never
                    // anything the app did not create.
                    records.mapNotNull { it.folderUri }.distinct().forEach { folder ->
                        DownloadLocations.deleteTitleFolder(
                            context, folder,
                            records.flatMap { listOfNotNull(it.fileUri, it.subtitleUri) }.toSet(),
                        )
                    }
                    DownloadStore.clear(context)
                    showClearAll = false
                }) {
                    Text(stringResource(R.string.downloads_delete_file))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAll = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

private fun titleKey(download: Download): String = "${download.apiName}|${download.url}"

/** A film stands on its own; anything with episode numbers gets a folder. */
private fun isMovie(title: List<Download>): Boolean =
    title.size == 1 && title[0].season == null && title[0].episode == null

/** Episode order inside a folder: by season, then number, either way round. */
internal fun orderEpisodes(episodes: List<Download>, newestFirst: Boolean): List<Download> {
    val ascending = episodes.sortedWith(
        compareBy<Download>({ it.season ?: -1 }, { it.episode ?: 0 }, { it.createdAt }),
    )
    return if (newestFirst) ascending.reversed() else ascending
}

private fun sizeOf(download: Download): Long =
    if (download.totalBytes > 0) download.totalBytes else download.receivedBytes

private enum class DownloadAction { PAUSE, RESUME, RETRY, CANCEL }

private fun listPadding(contentPadding: PaddingValues) = PaddingValues(
    start = 16.dp,
    end = 16.dp,
    top = 8.dp,
    bottom = contentPadding.calculateBottomPadding() + 16.dp,
)

@Composable
private fun TitleList(
    titles: List<List<Download>>,
    queued: List<Download>,
    contentPadding: PaddingValues,
    onOpen: (String) -> Unit,
    onPlay: (Download) -> Unit,
    onState: (Download, DownloadAction) -> Unit,
    onDelete: (Download) -> Unit,
    onClearAll: () -> Unit,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = listPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "summary") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = Formatter.formatFileSize(context, titles.sumOf { title -> title.sumOf { sizeOf(it) } }),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                if (queued.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            queued.forEach { DownloadService.resume(context, it.id) }
                            DownloadService.ensure(context)
                        },
                    ) {
                        Text(stringResource(R.string.downloads_resume_all))
                    }
                }
                IconButton(onClick = onClearAll) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.downloads_delete_all))
                }
            }
        }
        items(titles, key = { titleKey(it.first()) }) { title ->
            val first = title.first()
            if (isMovie(title)) {
                ItemCard(
                    download = first,
                    name = first.title,
                    onPlay = { onPlay(first) },
                    onState = { onState(first, it) },
                    onDelete = { onDelete(first) },
                ) {
                    Poster(first)
                }
            } else {
                FolderCard(title = title, onClick = { onOpen(titleKey(first)) })
            }
        }
    }
}

@Composable
private fun Poster(download: Download) {
    RemoteImage(
        url = download.posterUri ?: download.posterUrl,
        headers = download.posterHeaders,
        modifier = Modifier
            .width(60.dp)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(12.dp)),
    )
}

@Composable
private fun countAndSize(title: List<Download>): String {
    val context = LocalContext.current
    val size = Formatter.formatFileSize(context, title.sumOf { sizeOf(it) })
    return stringResource(R.string.downloads_episodes_count, title.size) + "  •  " + size
}

/** A series: its poster, how much is in it, and whether anything is still coming. */
@Composable
private fun FolderCard(title: List<Download>, onClick: () -> Unit) {
    val first = title.first()
    val active = title.filter {
        it.state == DownloadStore.STATE_DOWNLOADING || it.state == DownloadStore.STATE_QUEUED
    }
    val failed = title.count { it.state == DownloadStore.STATE_FAILED }
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Poster(first)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = first.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = countAndSize(title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (active.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.downloads_folder_active, active.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (failed > 0) {
                    Text(
                        text = stringResource(R.string.downloads_folder_failed, failed),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Inside a folder: its episodes in order, grouped by season when there are several. */
@Composable
private fun FolderContents(
    episodes: List<Download>,
    newestFirst: Boolean,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOrderChange: () -> Unit,
    onPlay: (Download) -> Unit,
    onState: (Download, DownloadAction) -> Unit,
    onDelete: (Download) -> Unit,
    onDeleteTitle: () -> Unit,
) {
    val ordered = remember(episodes, newestFirst) { orderEpisodes(episodes, newestFirst) }
    val severalSeasons = remember(episodes) { episodes.map { it.season }.distinct().size > 1 }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = episodes.first().title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = countAndSize(episodes),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDeleteTitle) {
                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.downloads_delete_title))
            }
        }
        AssistChip(
            onClick = onOrderChange,
            label = {
                Text(
                    stringResource(
                        if (newestFirst) R.string.downloads_order_newest else R.string.downloads_order_oldest,
                    ),
                )
            },
            leadingIcon = {
                Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = listPadding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ordered.forEachIndexed { index, download ->
                val season = download.season
                if (severalSeasons && season != null && ordered.getOrNull(index - 1)?.season != season) {
                    item(key = "season_$season") {
                        Text(
                            text = stringResource(R.string.season_n, season),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                }
                item(key = download.id) {
                    ItemCard(
                        download = download,
                        name = download.episodeTitle?.takeIf { it.isNotBlank() }
                            ?: download.episode?.let { stringResource(R.string.episode) + " " + it }
                            ?: download.title,
                        onPlay = { onPlay(download) },
                        onState = { onState(download, it) },
                        onDelete = { onDelete(download) },
                    ) {
                        NumberTile(download.episode)
                    }
                }
            }
        }
    }
}

/** The episode number, in place of the same poster repeated on every row. */
@Composable
private fun NumberTile(number: Int?) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = number?.toString() ?: "-",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )
        }
    }
}

/** One downloaded file: tap to play, with the actions its state allows. */
@Composable
private fun ItemCard(
    download: Download,
    name: String,
    onPlay: () -> Unit,
    onState: (DownloadAction) -> Unit,
    onDelete: () -> Unit,
    leading: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val active = download.state == DownloadStore.STATE_DOWNLOADING ||
        download.state == DownloadStore.STATE_QUEUED

    Surface(
        onClick = onPlay,
        enabled = download.state == DownloadStore.STATE_DONE,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                leading()
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val size = Formatter.formatFileSize(context, sizeOf(download))
                    if (download.state == DownloadStore.STATE_FAILED) {
                        val errorText = resolveDownloadErrorLabel(
                            download.error,
                            stringResource(R.string.download_failed),
                        )
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                    append(size)
                                    append("  •  ")
                                }
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.error)) {
                                    append(errorText)
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            // A finished file needs no "Downloaded" beside every size.
                            text = if (download.state == DownloadStore.STATE_DONE) {
                                size
                            } else {
                                size + "  •  " + stateLabel(download)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row {
                    ItemActions(download, onPlay, onState, onDelete)
                }
            }

            if (active) {
                val fraction = download.progressFraction
                val bar = Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(3.dp)
                if (fraction >= 0f) {
                    LinearProgressIndicator(progress = { fraction }, modifier = bar)
                } else {
                    LinearProgressIndicator(modifier = bar)
                }
            }
        }
    }
}

@Composable
private fun ItemActions(
    download: Download,
    onPlay: () -> Unit,
    onState: (DownloadAction) -> Unit,
    onDelete: () -> Unit,
) {
    when (download.state) {
        DownloadStore.STATE_DONE -> {
            IconButton(onClick = onPlay) {
                Icon(Icons.Rounded.PlayCircle, stringResource(R.string.play), tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, stringResource(R.string.downloads_delete_file))
            }
        }

        DownloadStore.STATE_DOWNLOADING -> {
            IconButton(onClick = { onState(DownloadAction.PAUSE) }) {
                Icon(Icons.Rounded.PauseCircle, stringResource(R.string.cd_download_pause))
            }
            IconButton(onClick = { onState(DownloadAction.CANCEL) }) {
                Icon(Icons.Rounded.Cancel, stringResource(R.string.cd_download_cancel))
            }
        }

        DownloadStore.STATE_PAUSED -> {
            IconButton(onClick = { onState(DownloadAction.RESUME) }) {
                Icon(Icons.Rounded.PlayCircle, stringResource(R.string.cd_download_resume), tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = { onState(DownloadAction.CANCEL) }) {
                Icon(Icons.Rounded.Cancel, stringResource(R.string.cd_download_cancel))
            }
        }

        DownloadStore.STATE_QUEUED -> {
            IconButton(onClick = { onState(DownloadAction.CANCEL) }) {
                Icon(Icons.Rounded.Cancel, stringResource(R.string.cd_download_cancel))
            }
        }

        DownloadStore.STATE_FAILED -> {
            IconButton(onClick = { onState(DownloadAction.RETRY) }) {
                Icon(Icons.Rounded.Refresh, stringResource(R.string.cd_download_retry), tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, stringResource(R.string.downloads_delete_file))
            }
        }
    }
}

@Composable
private fun stateLabel(download: Download): String = when (download.state) {
    DownloadStore.STATE_DONE -> stringResource(R.string.download_done)
    DownloadStore.STATE_DOWNLOADING -> {
        val fraction = download.progressFraction
        if (fraction >= 0f) stringResource(R.string.download_downloading, (fraction * 100).toInt())
        else stringResource(R.string.download_downloading, 0)
    }
    DownloadStore.STATE_PAUSED -> stringResource(R.string.download_paused)
    DownloadStore.STATE_QUEUED -> stringResource(R.string.download_queued)
    DownloadStore.STATE_FAILED -> resolveDownloadErrorLabel(download.error, stringResource(R.string.download_failed))
    else -> stringResource(R.string.download_failed)
}

/**
 * Pure helper resolving the error display string for a failed download.
 * Returns the non-blank error string if present; otherwise returns fallback.
 */
internal fun resolveDownloadErrorLabel(error: String?, fallback: String): String =
    error?.takeIf { it.isNotBlank() } ?: fallback

/** Filters all downloads that are waiting in queued state. */
internal fun queuedDownloads(downloads: List<Download>): List<Download> =
    downloads.filter { it.state == DownloadStore.STATE_QUEUED }
