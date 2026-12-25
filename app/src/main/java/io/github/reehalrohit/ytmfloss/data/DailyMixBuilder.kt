package io.github.reehalrohit.ytmfloss.data

/**
 * On-device personalized Daily Mix generator inspired by Yigder/Prism.
 * Runs 100% locally using listening stats, likes, recents, and regional chart candidates.
 */
data class DailyMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val coverUrl: String?,
    val tracks: List<TrackItem>
)

object DailyMixBuilder {

    fun buildMixes(
        stats: Map<String, TrackStat>,
        likedTracks: List<TrackItem>,
        recentTracks: List<TrackItem>,
        chartTracks: List<TrackItem>
    ): List<DailyMix> {
        val knownTracks = (likedTracks + recentTracks + chartTracks)
            .filter { it.url.isNotBlank() }
            .distinctBy { it.url }
        if (knownTracks.size < 3) return emptyList()

        val mixes = mutableListOf<DailyMix>()

        // Rank favorite artists from on-device stats + liked tracks
        val artistScores = linkedMapOf<String, Int>()
        stats.values.forEach { st ->
            val key = cleanArtist(st.artist)
            if (key.isNotEmpty() && !key.equals("unknown artist", ignoreCase = true)) {
                artistScores[key] = (artistScores[key] ?: 0) + st.playCount * 2
            }
        }
        likedTracks.forEach { t ->
            val key = cleanArtist(t.artist)
            if (key.isNotEmpty() && !key.equals("unknown artist", ignoreCase = true)) {
                artistScores[key] = (artistScores[key] ?: 0) + 1
            }
        }

        val topArtists = artistScores.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(2)

        topArtists.forEachIndexed { idx, artistKey ->
            val matching = knownTracks.filter { cleanArtist(it.artist).equals(artistKey, ignoreCase = true) }
            val fillers = knownTracks.filterNot { cleanArtist(it.artist).equals(artistKey, ignoreCase = true) }
            val combined = SmartQueueBuilder.blendQueue((matching + fillers.take(8)).distinctBy { it.url }.take(15))
            if (combined.size >= 3) {
                val displayArtist = matching.firstOrNull()?.artist ?: artistKey.replaceFirstChar { it.uppercase() }
                mixes.add(
                    DailyMix(
                        id = "daily_mix_${idx + 1}",
                        title = "Daily Mix ${idx + 1}",
                        subtitle = displayArtist,
                        coverUrl = matching.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
                            ?: combined.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                        tracks = combined
                    )
                )
            }
        }

        // Mix 3: Discovery / Fresh Blend from unplayed chart tracks + favorites
        val recentUrls = recentTracks.map { it.url }.toSet()
        val discoveryPool = chartTracks.filter { it.url !in recentUrls } + likedTracks.take(5)
        val discoveryTracks = SmartQueueBuilder.blendQueue(discoveryPool.distinctBy { it.url }.take(18))
        if (discoveryTracks.size >= 3) {
            mixes.add(
                DailyMix(
                    id = "daily_discovery",
                    title = "Fresh Blend",
                    subtitle = "New picks & favorites",
                    coverUrl = discoveryTracks.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                    tracks = discoveryTracks
                )
            )
        }

        return mixes.take(3)
    }

    private fun cleanArtist(raw: String): String =
        raw.trim().removeSuffix(" - Topic").substringBefore(",").trim()
}
