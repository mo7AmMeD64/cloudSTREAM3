package com.kodastream.app.ui.community

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kodastream.app.R
import com.kodastream.app.data.AppPrefs
import com.kodastream.app.data.Community
import com.kodastream.app.data.CommunityMe
import com.kodastream.app.data.CommunityMedia
import com.kodastream.app.data.CommunityPost
import com.kodastream.app.data.SupabaseAuth
import kotlinx.coroutines.launch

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
    var posts by remember { mutableStateOf<List<CommunityPost>>(emptyList()) }
    var me by remember { mutableStateOf<CommunityMe?>(null) }
    var loading by remember { mutableStateOf(true) }
    var hasMore by remember { mutableStateOf(false) }
    var composing by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<Action, CommunityPost>?>(null) }

    suspend fun load(more: Boolean = false) {
        loading = true
        val result = Community.feed(context, if (more) posts.lastOrNull()?.id else null)
        val page = result.value
        if (page == null) {
            context.toast(errorText(result.error.orEmpty()))
        } else {
            posts = if (more) posts + page else page
            hasMore = page.size == 20
        }
        me = if (SupabaseAuth.isSignedIn(context)) Community.me(context) else null
        loading = false
    }

    LaunchedEffect(Unit) { load() }

    fun add() {
        val current = me
        when {
            !SupabaseAuth.isSignedIn(context) -> {
                context.toast(R.string.community_sign_in)
                onOpenAccount()
            }
            current == null -> scope.launch { load() }
            current.banned -> context.toast(R.string.community_banned)
            current.username == null -> naming = true
            current.remaining <= 0 -> context.toast(R.string.community_limit)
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
                    IconButton(onClick = { scope.launch { load() } }, enabled = !loading) {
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
                    TextButton(onClick = { scope.launch { load(more = true) } }) {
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
                        me = Community.me(context)
                        composing = (me?.remaining ?: 0) > 0
                    }
                }
            },
        )
    }

    if (composing) {
        ComposeSheet(
            onDismiss = { composing = false },
            onPosted = {
                composing = false
                context.toast(R.string.community_posted)
                scope.launch { load() }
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
                        if (error == null && action != Action.REPORT) load()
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
            .clip(RoundedCornerShape(12.dp)),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComposeSheet(onDismiss: () -> Unit, onPosted: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CommunityMedia>>(emptyList()) }
    var selected by remember { mutableStateOf<CommunityMedia?>(null) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun search() {
        if (busy || query.isBlank()) return
        busy = true
        scope.launch {
            val result = Community.search(context, query.trim())
            result.error?.let { context.toast(errorText(it)) }
            results = result.value.orEmpty()
            busy = false
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp).imePadding()) {
            val media = selected
            if (media == null) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.community_search)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(results, key = { "${it.type}${it.tmdbId}" }) { item ->
                        Row(
                            Modifier.fillMaxWidth().clickable { selected = item }.padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Poster(item.posterPath, 48)
                            Column {
                                Text(item.title)
                                Text("${typeLabel(item.type)} ${item.year}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            } else {
                Text(media.title, style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    label = { Text(stringResource(R.string.community_note)) },
                    supportingText = { Text("${note.length}/300") },
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                val error = Community.post(context, media, note)
                                busy = false
                                if (error == null) onPosted() else context.toast(errorText(error))
                            }
                        },
                    ) { Text(stringResource(R.string.community_publish)) }
                    TextButton(onClick = { selected = null }) { Text(stringResource(R.string.community_cancel)) }
                }
            }
        }
    }
}
