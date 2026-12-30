package com.kodastream.app.data

import android.content.Context
import com.kodastream.app.BuildConfig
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
    /** The author's picture (see [Community.avatarUrl]) and frame. */
    val avatar: String? = null,
    val frame: String? = null,
)

/** The signed-in user's picture and frame, and which frames the server lets them use. */
data class CommunityLook(
    val unlocked: Boolean,
    val free: Set<String>,
    val frame: String?,
    val avatar: String?,
) {
    fun canUse(frameId: String): Boolean = unlocked || frameId in free
}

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
                    avatar = item.text("avatar").ifEmpty { null },
                    frame = item.text("frame").ifEmpty { null },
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

    fun avatarUrl(path: String?): String? = path?.let {
        BuildConfig.SUPABASE_URL.trimEnd('/') + "/storage/v1/object/public/avatars/" + it
    }

    suspend fun look(context: Context): CommunityResult<CommunityLook> {
        val result = rpc(context, "community_look")
        val json = result.value?.json ?: return CommunityResult(error = result.error)
        val free = json.optJSONArray("free") ?: return CommunityResult(error = "server_error")
        return CommunityResult(
            CommunityLook(
                unlocked = json.optBoolean("unlocked"),
                free = List(free.length()) { free.getString(it) }.toSet(),
                frame = json.text("frame").ifEmpty { null },
                avatar = json.text("avatar").ifEmpty { null },
            ),
        )
    }

    /** These calls answer with a status: "ok", a reason, or an error code. */
    private suspend fun status(context: Context, name: String, body: JSONObject): String {
        val result = rpc(context, name, body)
        val json = result.value?.json ?: return result.error.orEmpty()
        return json.text("status")
    }

    /** The code is checked on the server only; the app does not know it. */
    suspend fun redeem(context: Context, code: String): String =
        status(context, "community_redeem", JSONObject().put("p_code", code))

    suspend fun setFrame(context: Context, frameId: String?): String =
        status(context, "community_set_frame", JSONObject().put("p_frame", frameId ?: JSONObject.NULL))

    /** [jpeg] is already cropped and small. */
    suspend fun setAvatar(context: Context, jpeg: ByteArray): String {
        val token = SupabaseAuth.accessToken(context) ?: return "not_signed_in"
        val user = SupabaseAuth.userId(context) ?: return "not_signed_in"
        val reply = SupabaseHttp.upload("/storage/v1/object/avatars/$user.jpg", jpeg, "image/jpeg", token)
        if (!reply.ok) return if (reply.code == 0) "network" else "server_error"
        return status(context, "community_set_avatar", JSONObject().put("p_has", true))
    }

    suspend fun removeAvatar(context: Context): String {
        val answer = status(context, "community_set_avatar", JSONObject().put("p_has", false))
        if (answer != "ok") return answer
        val token = SupabaseAuth.accessToken(context) ?: return "not_signed_in"
        val user = SupabaseAuth.userId(context) ?: return "not_signed_in"
        SupabaseHttp.send("DELETE", "/storage/v1/object/avatars/$user.jpg", bearer = token)
        return answer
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
