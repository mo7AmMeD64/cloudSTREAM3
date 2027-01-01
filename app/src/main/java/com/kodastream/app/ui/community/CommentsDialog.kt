package com.kodastream.app.ui.community

import android.os.SystemClock
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kodastream.app.R
import com.kodastream.app.data.Community
import com.kodastream.app.data.CommunityCache
import com.kodastream.app.data.CommunityComment
import com.kodastream.app.data.CommunityPost
import com.kodastream.app.data.SupabaseAuth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime

private const val COMMENT_MAX_LENGTH = 300

/** The comments of one recommendation. Every limit and permission is the server's. */
@Composable
internal fun CommentsDialog(
    post: CommunityPost,
    onOpenAccount: () -> Unit,
    onDismiss: () -> Unit,
    /** Someone was banned or removed, so the feed is out of date. */
    onModerated: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    // Read once from the server, then shown from memory until refreshed.
    val thread = CommunityCache.thread(context, post.id)
    val page = thread.page
    val comments = page?.comments.orEmpty()
    val loading = thread.loading
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var naming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CommunityComment?>(null) }
    var banning by remember { mutableStateOf<CommunityComment?>(null) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    val onError: (String) -> Unit = { context.toast(errorText(it)) }
    fun reload(more: Boolean = false) = CommunityCache.loadComments(context, post.id, more, onError)

    fun send() {
        val body = text.trim()
        if (body.isEmpty() || sending) return
        sending = true
        sendError = null
        scope.launch {
            // Finished even if the screen is left, so the cache does not miss the comment.
            val error = withContext(NonCancellable) {
                Community.addComment(context, post.id, body).also {
                    // A refusal for the words themselves changes nothing on the server.
                    if (it != "bad_word" && it != "link_not_allowed" && it != "network") reload()
                }
            }
            sending = false
            if (error == null) text = "" else sendError = error
        }
    }

    /** Delete or ban, then read the list again. */
    fun act(moderated: Boolean, done: Int, request: suspend () -> String?) {
        scope.launch {
            withContext(NonCancellable) {
                val error = request()
                context.toast(error?.let(::errorText) ?: done)
                if (moderated) onModerated()
                reload()
            }
        }
    }

    LaunchedEffect(Unit) { CommunityCache.openComments(context, post.id, onError) }
    // Moves the waiting time along without asking the server.
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(15_000)
        }
    }
    // A new newest comment is shown at once.
    LaunchedEffect(comments.firstOrNull()?.id) { listState.scrollToItem(0) }
    val missing = page?.found == false
    LaunchedEffect(missing) {
        if (missing) {
            context.toast(R.string.community_gone)
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { if (!sending) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    // A tap outside must not throw away a written comment.
                    if (!sending && text.isBlank()) onDismiss()
                }
                .safeDrawingPadding()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .fillMaxHeight()
                    // Taps on the window itself must not reach the dismiss layer.
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.community_comments_count, page?.total ?: post.comments),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                post.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { reload() }, enabled = !loading) {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.retry))
                        }
                        IconButton(onClick = onDismiss, enabled = !sending) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.community_close))
                        }
                    }
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(comments, key = { it.id }) { comment ->
                            CommentRow(
                                comment = comment,
                                admin = page?.admin == true,
                                onDelete = { deleting = comment },
                                onBan = { banning = comment },
                            )
                        }
                        thread.error?.takeIf { page == null }?.let { code ->
                            item {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(stringResource(errorText(code)), textAlign = TextAlign.Center)
                                    TextButton(onClick = { reload() }) { Text(stringResource(R.string.retry)) }
                                }
                            }
                        }
                        if (!loading && page != null && comments.isEmpty()) {
                            item {
                                Text(
                                    stringResource(R.string.community_comments_empty),
                                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (!loading && page?.more == true) {
                            item {
                                TextButton(onClick = { reload(more = true) }) {
                                    Text(stringResource(R.string.community_more))
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    val current = page
                    // The cached answer ages: after its waiting time both comments are back.
                    val elapsed = ((now - thread.fetchedAt).coerceAtLeast(0) / 1000).toInt()
                    val wait = ((current?.resetSeconds ?: 0) - elapsed).coerceAtLeast(0)
                    val left = if ((current?.resetSeconds ?: 0) > 0 && wait == 0) 2 else current?.left ?: 0
                    when {
                        current == null -> Unit
                        !SupabaseAuth.isSignedIn(context) -> TextButton(onClick = {
                            onDismiss()
                            onOpenAccount()
                        }) { Text(stringResource(R.string.community_sign_in)) }
                        current.banned -> Notice(stringResource(R.string.community_banned))
                        (current.username ?: CommunityCache.me?.username) == null -> TextButton(onClick = { naming = true }) {
                            Text(stringResource(R.string.look_create_name))
                        }
                        !current.admin && left <= 0 -> Notice(
                            stringResource(R.string.community_comment_wait, (wait + 59) / 60),
                        )
                        else -> {
                            Row(
                                Modifier.padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                OutlinedTextField(
                                    value = text,
                                    onValueChange = { text = it.take(COMMENT_MAX_LENGTH) },
                                    placeholder = { Text(stringResource(R.string.community_comment_hint)) },
                                    maxLines = 3,
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = ::send, enabled = !sending && text.isNotBlank()) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = stringResource(R.string.community_comment_send),
                                    )
                                }
                            }
                            if (!current.admin) {
                                Text(
                                    stringResource(R.string.community_comment_left, left),
                                    modifier = Modifier.padding(top = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    sendError?.let {
                        Text(
                            stringResource(errorText(it)),
                            modifier = Modifier.padding(top = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }

    if (naming) {
        RulesDialog(
            onDismiss = { naming = false },
            onSave = { name ->
                scope.launch {
                    val error = withContext(NonCancellable) { Community.setUsername(context, name) }
                    if (error != null) {
                        context.toast(errorText(error))
                    } else {
                        naming = false
                        CommunityCache.refreshMe(context) {}
                        reload()
                    }
                }
            },
        )
    }

    deleting?.let { comment ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            text = {
                Text(
                    stringResource(
                        if (page?.admin == true) R.string.community_comment_delete_confirm
                        else R.string.community_comment_no_refund,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    act(moderated = false, done = R.string.community_done) {
                        Community.deleteComment(context, comment.id)
                    }
                }) { Text(stringResource(R.string.community_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.community_cancel)) }
            },
        )
    }

    banning?.let { comment ->
        BanDialog(
            username = comment.username,
            onDismiss = { banning = null },
            onBan = {
                banning = null
                act(moderated = true, done = R.string.community_done) { Community.banComment(context, comment.id) }
            },
            onRemove = {
                banning = null
                act(moderated = true, done = R.string.community_removed) {
                    Community.removeUser(context, commentId = comment.id).takeIf { it != "ok" }
                }
            },
        )
    }
}

@Composable
private fun Notice(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CommentRow(comment: CommunityComment, admin: Boolean, onDelete: () -> Unit, onBan: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FramedAvatar(Community.avatarUrl(comment.avatar), comment.username, comment.frame, 52.dp)
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    comment.username,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (comment.admin) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            stringResource(R.string.community_admin_badge),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
            Text(comment.body, style = MaterialTheme.typography.bodyMedium)
            Text(
                timeAgo(comment.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (comment.mine || admin) {
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.community_delete),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (admin && !comment.mine && !comment.admin) {
            IconButton(onClick = onBan, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.Block,
                    contentDescription = stringResource(R.string.community_ban),
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private fun timeAgo(iso: String): String = runCatching {
    val time = OffsetDateTime.parse(iso).toInstant().toEpochMilli()
    val now = maxOf(System.currentTimeMillis(), time)
    DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS).toString()
}.getOrDefault(iso.take(10))

/** The admin's choice: only ban, or also delete the account, which is asked twice. */
@Composable
internal fun BanDialog(username: String, onBan: () -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var removing by remember { mutableStateOf(false) }
    val danger = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (removing) stringResource(R.string.community_remove)
                else stringResource(R.string.community_ban_title, username),
            )
        },
        text = {
            Text(
                if (removing) stringResource(R.string.community_remove_confirm, username)
                else stringResource(R.string.community_ban_explain),
            )
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (removing) {
                    TextButton(onClick = onRemove, colors = danger) {
                        Text(stringResource(R.string.community_remove_yes))
                    }
                } else {
                    TextButton(onClick = onBan) { Text(stringResource(R.string.community_ban_only)) }
                    TextButton(onClick = { removing = true }, colors = danger) {
                        Text(stringResource(R.string.community_remove))
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.community_cancel)) }
            }
        },
    )
}
