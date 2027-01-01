package com.kodastream.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

enum class FeedSort(val key: String) { NEWEST("new"), TOP("top") }

/**
 * The community feeds, kept in memory for as long as the app process lives, so
 * opening the tab again costs no request. A list is asked for again only on a
 * refresh, a change of account, or after the user changed something in it.
 *
 * Requests run in this object's own scope: leaving the tab does not cancel them.
 */
object CommunityCache {
    /** The server's page size, see community_feed. */
    private const val PAGE_SIZE = 20

    class Feed(val sort: FeedSort) {
        var posts by mutableStateOf<List<CommunityPost>>(emptyList())
        var loading by mutableStateOf(true)
        var hasMore by mutableStateOf(false)
        var loaded = false
        var stale = false

        /** Where the next page starts, as the server reported it. */
        var cursor: CommunityCursor? = null

        /** Only the answer to the newest request is applied. */
        var request = 0

        fun reset() {
            request++
            posts = emptyList()
            cursor = null
            loading = false
            hasMore = false
            loaded = false
            stale = false
        }
    }

    private val scope = MainScope()
    private val feeds = FeedSort.entries.associateWith { Feed(it) }

    var me by mutableStateOf<CommunityMe?>(null)
        private set

    /** The signed-in user's own picture and frame, read once like the rest. */
    var look by mutableStateOf<CommunityLook?>(null)
        private set

    private var owner: String? = null

    /** Likes being sent: post id to the state the user last asked for. */
    private val wanted = mutableMapOf<Long, Boolean>()

    fun feed(sort: FeedSort): Feed = checkNotNull(feeds[sort])

    private fun account(context: Context): String? =
        if (SupabaseAuth.isSignedIn(context)) SupabaseAuth.userId(context) else null

    /** "Mine", "liked", the admin buttons and the counter belong to one account. */
    private fun syncAccount(context: Context) {
        val user = account(context)
        if (user == owner) return
        owner = user
        me = null
        look = null
        wanted.clear()
        feeds.values.forEach { it.reset() }
    }

    /** Called when a list is shown: loads only if the cached one cannot be used. */
    fun open(context: Context, sort: FeedSort, onError: (String) -> Unit) {
        syncAccount(context)
        val feed = feed(sort)
        if (feed.request > 0 && (feed.loading || (feed.loaded && !feed.stale))) return
        fetch(context, feed, more = false, withProfile = me == null, onError)
    }

    fun refresh(context: Context, sort: FeedSort, onError: (String) -> Unit) {
        syncAccount(context)
        fetch(context, feed(sort), more = false, withProfile = true, onError)
    }

    fun loadMore(context: Context, sort: FeedSort, onError: (String) -> Unit) {
        syncAccount(context)
        val feed = feed(sort)
        if (!feed.loading) fetch(context, feed, more = feed.cursor != null, withProfile = false, onError)
    }

    /** After a post, a deletion or a ban: every list is out of date. */
    fun changed(context: Context, sort: FeedSort, onError: (String) -> Unit) {
        feeds.values.forEach { it.stale = true }
        refresh(context, sort, onError)
    }

    /** Re-reads only the profile, which can go out of date (a new day resets the counter). */
    fun refreshMe(context: Context, then: (CommunityMe?) -> Unit) {
        scope.launch {
            Community.me(context)?.let { me = it }
            then(me)
        }
    }

    /** Reads the profile's look again and puts it on the user's cached posts. */
    fun loadLook(context: Context, onError: (String) -> Unit) {
        syncAccount(context)
        val user = owner ?: return
        scope.launch {
            val result = Community.look(context)
            if (owner != user) return@launch
            val fresh = result.value ?: return@launch onError(result.error.orEmpty())
            look = fresh
            fresh.username?.let { name -> me = me?.copy(username = name) }
            feeds.values.forEach { feed ->
                feed.posts = feed.posts.map {
                    if (!it.mine) it
                    else it.copy(
                        username = fresh.username ?: it.username,
                        avatar = fresh.avatar,
                        frame = fresh.frame,
                    )
                }
            }
        }
    }

    /**
     * Shows the new state at once and sends it. Taps made while a request is on
     * its way are sent after it, so the server ends up with the last one.
     */
    fun setLike(context: Context, post: CommunityPost, like: Boolean, onError: (String) -> Unit) {
        val id = post.id
        val sender = owner
        edit(id) { it.withLike(like) }
        val running = id in wanted
        wanted[id] = like
        if (running) return
        scope.launch {
            var confirmed = post.liked
            var count: Int? = null
            while (true) {
                val next = wanted[id] ?: break
                if (next == confirmed) break
                val result = Community.like(context, id, next)
                val likes = result.value
                if (likes == null) {
                    onError(result.error.orEmpty())
                    if (result.error == "not_found") remove(id)
                    break
                }
                confirmed = next
                count = likes
            }
            if (owner != sender) return@launch
            wanted.remove(id)
            edit(id) { current -> current.withLike(confirmed).let { it.copy(likes = count ?: it.likes) } }
            // The order of "most liked" changed; it is re-read when next shown.
            feed(FeedSort.TOP).stale = true
        }
    }

    private fun CommunityPost.withLike(like: Boolean): CommunityPost =
        if (liked == like) this
        else copy(liked = like, likes = (likes + if (like) 1 else -1).coerceAtLeast(0))

    private fun edit(id: Long, change: (CommunityPost) -> CommunityPost) {
        feeds.values.forEach { feed ->
            feed.posts = feed.posts.map { if (it.id == id) change(it) else it }
        }
    }

    fun setCommentCount(id: Long, count: Int) = edit(id) { it.copy(comments = count) }

    /** Takes a post that no longer exists out of the cached lists. */
    fun remove(id: Long) {
        feeds.values.forEach { feed -> feed.posts = feed.posts.filterNot { it.id == id } }
    }

    private fun fetch(
        context: Context,
        feed: Feed,
        more: Boolean,
        withProfile: Boolean,
        onError: (String) -> Unit,
    ) {
        val id = ++feed.request
        val cursor = if (more) feed.cursor else null
        feed.loading = true
        if (!more) feed.stale = false
        scope.launch {
            val result = Community.feed(context, feed.sort.key, cursor)
            val profile =
                if (withProfile && SupabaseAuth.isSignedIn(context)) Community.me(context) else null
            if (id != feed.request) return@launch
            val page = result.value
            if (page == null) {
                if (!more) feed.stale = true
                onError(result.error.orEmpty())
            } else {
                // Likes move posts between pages, and the list must not repeat an id.
                feed.posts = if (more) (feed.posts + page).distinctBy { it.id } else page
                feed.cursor = page.lastOrNull()?.let { CommunityCursor(it.id, it.likes) }
                    ?: cursor
                feed.hasMore = page.size == PAGE_SIZE
                feed.loaded = true
            }
            if (profile != null) me = profile
            feed.loading = false
        }
    }
}
