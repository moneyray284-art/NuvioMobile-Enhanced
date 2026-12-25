package com.nuvio.app.features.calendar

import com.nuvio.app.core.memory.PlaybackActivity
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.notifications.normalizeSeriesType
import kotlinx.coroutines.CancellationException

private const val SCHEDULE_MAX_AGE_MS = 10L * 60_000L

internal suspend fun fetchEpisodeSchedule(target: CalendarTarget): EpisodeScheduleResult {
    PlaybackActivity.awaitIdle()
    val meta = try {
        MetaDetailsRepository.fetch(
            type = normalizeSeriesType(target.contentType),
            id = target.contentId,
            cacheResult = false,
            // The next look may be days away, so it has to be what is known now.
            strictMaxAgeMs = SCHEDULE_MAX_AGE_MS,
        )
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        null
    }
    return meta?.let { EpisodeScheduleResult.Found(it.toEpisodeSchedule()) } ?: EpisodeScheduleResult.Failed
}

internal fun MetaDetails.toEpisodeSchedule(): EpisodeSchedule = EpisodeSchedule(
    name = name.cleaned(),
    poster = poster.cleaned(),
    background = background.cleaned(),
    logo = logo.cleaned(),
    episodes = videos.mapNotNull { it.toCalendarEpisode() },
)

private fun MetaVideo.toCalendarEpisode(): CalendarEpisode? {
    val videoId = id.cleaned() ?: return null
    val seasonNumber = season?.takeIf { it > 0 } ?: return null
    val episodeNumber = episode?.takeIf { it > 0 } ?: return null
    val releasedValue = released.cleaned() ?: return null
    return CalendarEpisode(
        videoId = videoId,
        season = seasonNumber,
        episode = episodeNumber,
        title = title.cleaned(),
        released = releasedValue,
        thumbnail = thumbnail.cleaned(),
    )
}

private fun String?.cleaned(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
