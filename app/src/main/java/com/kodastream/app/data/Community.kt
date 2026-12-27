package com.kodastream.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CommunityMe(val username: String?, val banned: Boolean, val admin: Boolean, val remaining: Int)

data class CommunityMedia(
    val tmdbId: Int,
    val type: String,
    val title: String,
    val year: String,
    val posterPath: String?,
)

data class CommunityPost(
    val id: Long,
    val title: String,
    val year: String,
    val type: String,
    val posterPath: String?,
    val note: String,
    val username: String,
    val mine: Boolean,
    val createdAt: String,
    val likes: Int = 0,
    val liked: Boolean = false,
)

/** The last post of a page; "most liked" pages also need its like count. */
data class CommunityCursor(val id: Long, val likes: Int)

/** [error] is the server's error code, "network" or "not_signed_in". */
class CommunityResult<T>(val value: T? = null, val error: String? = null)

/** Recommendations feed. Every rule is enforced on the server, not here. */
object Community {
    fun posterUrl(path: String?): String? = path?.let { "https://image.tmdb.org/t/p/w342$it" }

    private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key)

    private suspend fun call(
        context: Context,
        path: String,
        body: JSONObject,
        needsAccount: Boolean = true,
    ): CommunityResult<SupabaseHttp.Reply> {
        val token = SupabaseAuth.accessToken(context)
        if (token == null && needsAccount) return CommunityResult(error = "not_signed_in")
        val reply = SupabaseHttp.send("POST", path, body = body, bearer = token)
        return when {
            reply.ok -> CommunityResult(reply)
            reply.code == 0 -> CommunityResult(error = "network")
            else -> CommunityResult(error = reply.json.text("message"))
        }
    }

    private suspend fun rpc(context: Context, name: String, body: JSONObject = JSONObject()) =
        call(context, "/rest/v1/rpc/$name", body)

    suspend fun me(context: Context): CommunityMe? {
        val json = rpc(context, "community_me").value?.json ?: return null
        return CommunityMe(
            username = json.text("username").ifEmpty { null },
            banned = json.optBoolean("banned"),
            admin = json.optBoolean("admin"),
            remaining = json.optInt("remaining"),
        )
    }

    suspend fun feed(
        context: Context,
        sort: String,
        cursor: CommunityCursor? = null,
    ): CommunityResult<List<CommunityPost>> {
        val body = JSONObject().put("p_sort", sort)
        if (cursor != null) body.put("p_before", cursor.id).put("p_before_likes", cursor.likes)
        val result = call(context, "/rest/v1/rpc/community_feed", body, needsAccount = false)
        val reply = result.value ?: return CommunityResult(error = result.error)
        val array = runCatching { JSONArray(reply.raw) }.getOrNull()
            ?: return CommunityResult(error = "server_error")
        return CommunityResult(
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                CommunityPost(
                    id = item.getLong("id"),
                    title = item.text("title"),
                    year = item.text("year"),
                    type = item.text("media_type"),
                    posterPath = item.text("poster_path").ifEmpty { null },
                    note = item.text("note"),
                    username = item.text("username"),
                    mine = item.optBoolean("mine"),
                    createdAt = item.text("created_at").take(10),
                    likes = item.optInt("likes"),
                    liked = item.optBoolean("liked"),
                )
            },
        )
    }

    suspend fun search(context: Context, query: String): CommunityResult<List<CommunityMedia>> {
        val body = JSONObject().put("action", "search").put("query", query)
        val result = call(context, "/functions/v1/community", body)
        val array = result.value?.json?.optJSONArray("results")
            ?: return CommunityResult(error = result.error ?: "server_error")
        return CommunityResult(
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                CommunityMedia(
                    tmdbId = item.getInt("tmdb_id"),
                    type = item.text("media_type"),
                    title = item.text("title"),
                    year = item.text("year"),
                    posterPath = item.text("poster_path").ifEmpty { null },
                )
            },
        )
    }

    suspend fun post(context: Context, media: CommunityMedia, note: String): String? {
        val body = JSONObject()
            .put("action", "post")
            .put("tmdb_id", media.tmdbId)
            .put("media_type", media.type)
            .put("note", note)
        return call(context, "/functions/v1/community", body).error
    }

    /** Sends the wanted state; the answer is the post's like count. */
    suspend fun like(context: Context, id: Long, like: Boolean): CommunityResult<Int> {
        val result = rpc(context, "community_like", JSONObject().put("p_id", id).put("p_like", like))
        val json = result.value?.json ?: return CommunityResult(error = result.error)
        if (!json.has("likes")) return CommunityResult(error = "server_error")
        return CommunityResult(json.getInt("likes"))
    }

    suspend fun setUsername(context: Context, name: String): String? =
        rpc(context, "community_set_username", JSONObject().put("p_username", name)).error

    suspend fun delete(context: Context, id: Long): String? =
        rpc(context, "community_delete", JSONObject().put("p_id", id)).error

    suspend fun report(context: Context, id: Long): String? =
        rpc(context, "community_report", JSONObject().put("p_id", id)).error

    suspend fun ban(context: Context, id: Long): String? =
        rpc(context, "community_ban", JSONObject().put("p_post_id", id)).error
}
