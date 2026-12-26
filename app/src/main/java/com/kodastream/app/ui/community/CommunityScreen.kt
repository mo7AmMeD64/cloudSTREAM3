package com.kodastream.app.ui.community

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.kodastream.app.R
import com.kodastream.app.data.AppPrefs
import com.kodastream.app.data.Community
import com.kodastream.app.data.CommunityCache
import com.kodastream.app.data.CommunityMedia
import com.kodastream.app.data.CommunityPost
import com.kodastream.app.data.SupabaseAuth
import com.kodastream.app.ui.components.SearchField
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Action { DELETE, REPORT, BAN }

private fun errorText(code: String): Int = when (code) {
    "network" -> R.string.community_error_network
    "not_signed_in" -> R.string.community_sign_in
    "banned" -> R.string.community_banned
    "daily_limit" -> R.string.community_limit
    "duplicate" -> R.string.community_duplicate
    "bad_word" -> R.string.community_bad_word
    "link_not_allowed" -> R.string.community_link
    "username_taken" -> R.string.community_name_taken
    "username_invalid" -> R.string.community_name_invalid
    else -> R.string.community_error
}

private fun Context.toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_LONG).show()

@Composable
fun CommunityScreen(
    contentPadding: PaddingValues,
    onSearchTitle: (String) -> Unit,
    onOpenAccount: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Cached in memory: coming back to this tab shows the feed without a request.
    val posts = CommunityCache.posts
    val me = CommunityCache.me
    val loading = CommunityCache.loading
    val hasMore = CommunityCache.hasMore
    var composing by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<Action, CommunityPost>?>(null) }

    val onError: (String) -> Unit = { context.toast(errorText(it)) }
    fun reload() = CommunityCache.refresh(context, onError)

    LaunchedEffect(Unit) { CommunityCache.open(context, onError) }

    fun add() {
        val current = me
        when {
            !SupabaseAuth.isSignedIn(context) -> {
                context.toast(R.string.community_sign_in)
                onOpenAccount()
            }
            current == null -> reload()
            current.username == null && !current.banned -> naming = true
            // The cached answer may be old, so ask again before refusing.
            current.banned || current.remaining <= 0 -> CommunityCache.refreshMe(context) { fresh ->
                when {
                    fresh?.banned == true -> context.toast(R.string.community_banned)
                    (fresh?.remaining ?: 0) <= 0 -> context.toast(R.string.community_limit)
                    else -> composing = true
                }
            }
            else -> composing = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.community_title), style = MaterialTheme.typography.headlineMedium)
                        me?.let {
                            Text(stringResource(R.string.community_remaining, it.remaining))
                        }
                    }
                    IconButton(onClick = { reload() }, enabled = !loading) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.retry))
                    }
                }
            }
            if (!loading && posts.isEmpty()) {
                item { Text(stringResource(R.string.community_empty)) }
            }
            items(posts, key = { it.id }) { post ->
                PostCard(
                    post = post,
                    admin = me?.admin == true,
                    onOpen = { onSearchTitle(post.title) },
                    onAction = { pending = it to post },
                )
            }
            if (loading) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            } else if (hasMore) {
                item {
                    TextButton(onClick = { CommunityCache.loadMore(context, onError) }) {
                        Text(stringResource(R.string.community_more))
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = ::add,
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.community_add)) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
        )
    }

    if (naming) {
        RulesDialog(
            onDismiss = { naming = false },
            onSave = { name ->
                scope.launch {
                    val error = Community.setUsername(context, name)
                    if (error != null) {
                        context.toast(errorText(error))
                    } else {
                        naming = false
                        CommunityCache.refreshMe(context) { composing = (it?.remaining ?: 0) > 0 }
                    }
                }
            },
        )
    }

    if (composing) {
        ComposeDialog(
            onDismiss = { composing = false },
            onPosted = {
                composing = false
                context.toast(R.string.community_posted)
                reload()
            },
        )
    }

    pending?.let { (action, post) ->
        val question = when (action) {
            Action.DELETE -> R.string.community_delete_confirm
            Action.REPORT -> R.string.community_report_confirm
            Action.BAN -> R.string.community_ban_confirm
        }
        AlertDialog(
            onDismissRequest = { pending = null },
            text = { Text(stringResource(question)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    scope.launch {
                        val error = when (action) {
                            Action.DELETE -> Community.delete(context, post.id)
                            Action.REPORT -> Community.report(context, post.id)
                            Action.BAN -> Community.ban(context, post.id)
                        }
                        context.toast(error?.let(::errorText) ?: R.string.community_done)
                        if (error == null && action != Action.REPORT) reload()
                    }
                }) { Text(stringResource(R.string.community_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text(stringResource(R.string.community_cancel)) }
            },
        )
    }
}

@Composable
private fun Poster(path: String?, width: Int) {
    AsyncImage(
        model = Community.posterUrl(path),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .width(width.dp)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

@Composable
private fun typeLabel(type: String): String =
    stringResource(if (type == "movie") R.string.community_movie else R.string.community_series)

@Composable
private fun PostCard(post: CommunityPost, admin: Boolean, onOpen: () -> Unit, onAction: (Action) -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Poster(post.posterPath, 92)
            Column(Modifier.weight(1f)) {
                Text(post.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${typeLabel(post.type)} ${post.year}", style = MaterialTheme.typography.labelMedium)
                if (post.note.isNotEmpty()) Text(post.note, Modifier.padding(top = 6.dp))
                Text(
                    "${post.username} • ${post.createdAt}",
                    Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row {
                    if (post.mine || admin) {
                        TextButton(onClick = { onAction(Action.DELETE) }) { Text(stringResource(R.string.community_delete)) }
                    }
                    if (!post.mine) {
                        TextButton(onClick = { onAction(Action.REPORT) }) { Text(stringResource(R.string.community_report)) }
                        if (admin) {
                            TextButton(onClick = { onAction(Action.BAN) }) { Text(stringResource(R.string.community_ban)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RulesDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(AppPrefs.profileName(context).take(20)) }
    var accepted by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.community_rules_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.community_rules))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    label = { Text(stringResource(R.string.community_name)) },
                    singleLine = true,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = accepted, onCheckedChange = { accepted = it })
                    Text(stringResource(R.string.community_accept))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = accepted && name.trim().length >= 3) {
                Text(stringResource(R.string.community_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.community_cancel)) } },
    )
}

/** Shortest text worth sending to the server, and the pause after the last key press. */
private const val SEARCH_MIN_LENGTH = 2
private const val SEARCH_DEBOUNCE_MS = 450L

/** The "recommend a title" window: centred, searches while typing, then asks for a note. */
@Composable
private fun ComposeDialog(onDismiss: () -> Unit, onPosted: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CommunityMedia>>(emptyList()) }
    var searchedFor by remember { mutableStateOf("") }
    var searchError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<CommunityMedia?>(null) }
    var note by remember { mutableStateOf("") }
    var publishing by remember { mutableStateOf(false) }
    var publishError by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val text = query.trim()

    // A new key press cancels the pending wait, so only the finished text is searched.
    LaunchedEffect(text, attempt) {
        if (text.length < SEARCH_MIN_LENGTH) {
            results = emptyList()
            searchedFor = ""
            searchError = null
            return@LaunchedEffect
        }
        if (text == searchedFor && searchError == null) return@LaunchedEffect
        searchedFor = ""
        searchError = null
        delay(SEARCH_DEBOUNCE_MS)
        // The request may be refreshing the sign-in token: cancelling it half way
        // would lose the new token, so let it finish and drop a stale answer.
        val result = withContext(NonCancellable) { Community.search(context, text) }
        ensureActive()
        results = result.value.orEmpty()
        searchError = result.error
        searchedFor = text
        listState.requestScrollToItem(0)
    }

    Dialog(
        // The back button returns to the results before it closes the window.
        onDismissRequest = {
            when {
                publishing -> Unit
                selected != null -> selected = null
                else -> onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    // A tap outside must not throw away a written note.
                    if (!publishing && (selected == null || note.isBlank())) onDismiss()
                }
                .safeDrawingPadding()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val media = selected
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .heightIn(max = 580.dp)
                    // A steady height while searching; the note step is only as tall as it needs.
                    .then(if (media == null) Modifier.fillMaxHeight() else Modifier)
                    // Taps on the window itself must not reach the dismiss layer.
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Column(Modifier.padding(16.dp)) {
                    DialogHeader(
                        subtitle = stringResource(
                            if (media == null) R.string.community_pick_hint else R.string.community_note_hint,
                        ),
                        enabled = !publishing,
                        onClose = onDismiss,
                    )
                    if (media == null) {
                        SearchStep(
                            query = query,
                            onQueryChange = { query = it },
                            results = results,
                            loading = text.length >= SEARCH_MIN_LENGTH && searchedFor != text,
                            error = searchError,
                            listState = listState,
                            onRetry = { attempt++ },
                            onPick = {
                                publishError = null
                                selected = it
                            },
                        )
                    } else {
                        NoteStep(
                            media = media,
                            note = note,
                            onNoteChange = { note = it.take(300) },
                            publishing = publishing,
                            error = publishError,
                            onBack = { selected = null },
                            onPublish = {
                                publishing = true
                                publishError = null
                                scope.launch {
                                    val error = Community.post(context, media, note)
                                    publishing = false
                                    if (error == null) onPosted() else publishError = error
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogHeader(subtitle: String, enabled: Boolean, onClose: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(bottom = 16.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.RateReview,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.community_add),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onClose, enabled = enabled) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.community_close))
        }
    }
}

@Composable
private fun ColumnScope.SearchStep(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<CommunityMedia>,
    loading: Boolean,
    error: String?,
    listState: LazyListState,
    onRetry: () -> Unit,
    onPick: (CommunityMedia) -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // The dialog window needs a moment before it can open the keyboard.
        if (query.isEmpty()) {
            delay(200)
            focus.requestFocus()
        }
    }
    SearchField(
        query = query,
        onQueryChange = onQueryChange,
        placeholder = stringResource(R.string.community_search),
        modifier = Modifier.focusRequester(focus),
    )
    // The bar keeps its space, so the list does not jump when a search starts.
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(4.dp)) {
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    Box(Modifier.fillMaxWidth().weight(1f)) {
        when {
            !loading && error != null -> Message(Icons.Rounded.ErrorOutline, stringResource(errorText(error))) {
                TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
            results.isNotEmpty() -> LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(results, key = { "${it.type}${it.tmdbId}" }) { item -> ResultRow(item) { onPick(item) } }
            }
            query.trim().length < SEARCH_MIN_LENGTH ->
                Message(Icons.Rounded.Search, stringResource(R.string.community_type_hint))
            !loading -> Message(Icons.Rounded.SearchOff, stringResource(R.string.community_no_results))
        }
    }
}

@Composable
private fun Message(icon: ImageVector, text: String, action: @Composable () -> Unit = {}) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action()
    }
}

@Composable
private fun TypeChip(media: CommunityMedia) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            typeLabel(media.type),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
        Text(
            media.year,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ResultRow(media: CommunityMedia, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Poster(media.posterPath, 56)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    media.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                TypeChip(media)
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NoteStep(
    media: CommunityMedia,
    note: String,
    onNoteChange: (String) -> Unit,
    publishing: Boolean,
    error: String?,
    onBack: () -> Unit,
    onPublish: () -> Unit,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Poster(media.posterPath, 96)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(media.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TypeChip(media)
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = onNoteChange,
            enabled = !publishing,
            label = { Text(stringResource(R.string.community_note)) },
            supportingText = { Text("${note.length}/300") },
            shape = RoundedCornerShape(16.dp),
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Text(stringResource(errorText(error)), color = MaterialTheme.colorScheme.error)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack, enabled = !publishing) { Text(stringResource(R.string.back)) }
            Button(onClick = onPublish, enabled = !publishing, modifier = Modifier.weight(1f)) {
                if (publishing) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.community_publish))
            }
        }
    }
}
