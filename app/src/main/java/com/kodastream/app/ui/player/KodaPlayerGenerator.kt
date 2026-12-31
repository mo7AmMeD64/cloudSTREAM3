package com.kodastream.app.ui.player

import android.net.Uri
import com.kodastream.app.engine.Engine
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.ui.player.ExtractorUri
import com.lagradost.cloudstream3.ui.player.PlayerSubtitleHelper
import com.lagradost.cloudstream3.ui.player.SubtitleData
import com.lagradost.cloudstream3.ui.player.VideoGenerator
import com.lagradost.cloudstream3.ui.result.ResultEpisode
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType

/** Feeds the ported CloudStream player links from Koda's provider engine. */
class KodaPlayerGenerator(
    episodes: List<ResultEpisode>,
    /** Downloaded subtitle files, by the episode `data` they belong to. */
    private val offlineSubtitles: Map<String, List<SubtitleData>> = emptyMap(),
    override val response: LoadResponse? = null,
) : VideoGenerator<ResultEpisode>(episodes) {
    override val hasCache = false
    override val canSkipLoading = true
    override fun getId(index: Int): Int? = videos.getOrNull(index)?.id

    override suspend fun generateLinks(
        clearCache: Boolean,
        sourceTypes: Set<ExtractorLinkType>,
        callback: (Pair<ExtractorLink?, ExtractorUri?>) -> Unit,
        subtitleCallback: (SubtitleData) -> Unit,
        offset: Int,
        isCasting: Boolean,
    ): Boolean {
        val episode = videos.getOrNull(offset) ?: return false
        offlineSubtitles[episode.data]?.forEach(subtitleCallback)

        if (episode.data.startsWith("content://") || episode.data.startsWith("file://")) {
            callback(
                null to ExtractorUri(
                    uri = Uri.parse(episode.data),
                    name = episode.name ?: episode.headerName,
                    id = episode.id,
                    episode = episode.episode,
                    season = episode.season,
                )
            )
            return true
        }

        if (episode.data.isEmpty() || episode.data == "[]" || episode.data == "about:blank") return false

        val provider = Engine.provider(episode.apiName)
            ?: throw IllegalStateException("Provider \"${episode.apiName}\" is not loaded")

        return Engine.guarded(provider.loadLinksTimeoutMs ?: 120_000L) {
            provider.loadLinks(
                episode.data,
                isCasting,
                { file -> subtitleCallback(PlayerSubtitleHelper.getSubtitleData(file)) },
                { link -> callback(link to null) },
            )
        }.getOrThrow()
    }
}
