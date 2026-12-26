package com.kodastream.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * The community feed, kept in memory for as long as the app process lives, so
 * opening the tab again costs no request. It asks the server again only for a
 * refresh, a change of account, or after the user changed something.
 *
 * Requests run in this object's own scope: leaving the tab does not cancel them.
 */
object CommunityCache {
    /** The server's page size, see community_feed. */
    private const val PAGE_SIZE = 20

    private val scope = MainScope()

    var posts by mutableStateOf<List<CommunityPost>>(emptyList())
        private set
    var me by mutableStateOf<CommunityMe?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var hasMore by mutableStateOf(false)
        private set

    private var owner: String? = null
    private var loaded = false

    /** Only the answer to the newest request is applied. */
    private var request = 0

    private fun account(context: Context): String? =
        if (SupabaseAuth.isSignedIn(context)) SupabaseAuth.userId(context) else null

    /** Called when the tab is shown: loads only if there is nothing cached for this account. */
    fun open(context: Context, onError: (String) -> Unit) {
        val user = account(context)
        if (request > 0 && user == owner && (loaded || loading)) return
        if (user != owner) {
            // "Mine", the admin buttons and the counter belong to the previous account.
            posts = emptyList()
            me = null
            hasMore = false
            loaded = false
        }
        fetch(context, before = null, onError)
    }

    fun refresh(context: Context, onError: (String) -> Unit) = fetch(context, before = null, onError)

    fun loadMore(context: Context, onError: (String) -> Unit) {
        if (!loading) fetch(context, before = posts.lastOrNull()?.id, onError)
    }

    /** Re-reads only the profile, which can go out of date (a new day resets the counter). */
    fun refreshMe(context: Context, then: (CommunityMe?) -> Unit) {
        scope.launch {
            Community.me(context)?.let { me = it }
            then(me)
        }
    }

    private fun fetch(context: Context, before: Long?, onError: (String) -> Unit) {
        val id = ++request
        owner = account(context)
        loading = true
        scope.launch {
            val result = Community.feed(context, before)
            val profile = if (before == null && SupabaseAuth.isSignedIn(context)) Community.me(context) else null
            if (id != request) return@launch
            val page = result.value
            if (page == null) {
                onError(result.error.orEmpty())
            } else {
                posts = if (before == null) page else posts + page
                hasMore = page.size == PAGE_SIZE
                loaded = true
            }
            if (profile != null) me = profile
            loading = false
        }
    }
}
