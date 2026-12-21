package com.echoshelf.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DeviceInfo(
    val id: String,
    val name: String,
    val platform: String = "android",
    @SerialName("app_version") val appVersion: String = "0.1.0",
    val os: String = "Android",
    @SerialName("form_factor") val formFactor: String = "phone",
    val screen: String? = null,
    @SerialName("user_agent") val userAgent: String? = null,
)

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
    val device: DeviceInfo? = null,
)

@Serializable
data class RefreshRequest(@SerialName("refresh_token") val refreshToken: String)

@Serializable
data class UserDto(
    val id: Int,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    val role: String,
    val libraries: List<Int> = emptyList(),
)

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Int = 1800,
    val user: UserDto,
)

@Serializable
data class Health(
    val status: String = "ok",
    val version: String = "",
    val db: String = "unknown",
    val ffmpeg: Boolean = false,
    val libraries: Int = 0,
    val books: Int = 0,
    @SerialName("uptime_sec") val uptimeSec: Long = 0,
)

@Serializable
data class DayStat(
    val day: String,
    val seconds: Long = 0,
)

@Serializable
data class ListeningStats(
    @SerialName("today_sec") val todaySec: Long = 0,
    @SerialName("total_sec") val totalSec: Long = 0,
    @SerialName("streak_days") val streakDays: Int = 0,
    val days: List<DayStat> = emptyList(),
)

@Serializable
data class ProgressDto(
    @SerialName("position_sec") val positionSec: Double = 0.0,
    val percent: Double = 0.0,
    @SerialName("is_finished") val isFinished: Boolean = false,
)

@Serializable
data class ProgressOut(
    @SerialName("book_id") val bookId: Int = 0,
    @SerialName("position_sec") val positionSec: Double = 0.0,
    @SerialName("track_id") val trackId: Int? = null,
    @SerialName("track_position_sec") val trackPositionSec: Double = 0.0,
    @SerialName("playback_rate") val playbackRate: Double = 1.0,
    @SerialName("is_finished") val isFinished: Boolean = false,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("client_updated_at") val clientUpdatedAt: Long = 0,
    @SerialName("updated_at") val updatedAt: Long = 0,
    @SerialName("is_playing") val isPlaying: Boolean = false,
    @SerialName("heartbeat_at") val heartbeatAt: Long = 0,
)

@Serializable
data class RecentProgress(
    @SerialName("book_id") val bookId: Int,
    val title: String,
    val author: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("position_sec") val positionSec: Double = 0.0,
    @SerialName("total_duration_sec") val totalDurationSec: Double = 0.0,
    val percent: Double = 0.0,
    @SerialName("updated_at") val updatedAt: Long = 0,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("is_playing") val isPlaying: Boolean = false,
    @SerialName("heartbeat_at") val heartbeatAt: Long = 0,
)

@Serializable
data class RecentProgressList(val items: List<RecentProgress> = emptyList())

@Serializable
data class ProgressHistoryItem(
    val id: Int,
    @SerialName("position_sec") val positionSec: Double = 0.0,
    @SerialName("track_id") val trackId: Int? = null,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("created_at") val createdAt: Long = 0,
)

@Serializable
data class ProgressHistoryList(val items: List<ProgressHistoryItem> = emptyList())

@Serializable
data class Book(
    val id: Int,
    val title: String,
    val author: String? = null,
    val narrator: String? = null,
    @SerialName("series_name") val seriesName: String? = null,
    @SerialName("series_index") val seriesIndex: Double? = null,
    val language: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("total_duration_sec") val totalDurationSec: Double = 0.0,
    @SerialName("track_count") val trackCount: Int = 0,
    @SerialName("size_bytes") val sizeBytes: Long = 0,
    @SerialName("chapter_source") val chapterSource: String? = null,
    @SerialName("added_at") val addedAt: Long = 0,
    val progress: ProgressDto? = null,
)

@Serializable
data class BookList(
    val items: List<Book> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 50,
)

@Serializable
data class Track(
    val id: Int,
    @SerialName("track_no") val trackNo: Int = 1,
    @SerialName("disc_no") val discNo: Int = 1,
    val title: String = "",
    @SerialName("duration_sec") val durationSec: Double = 0.0,
    val format: String? = null,
    @SerialName("stream_url") val streamUrl: String = "",
)

@Serializable
data class Chapter(
    val id: Int,
    val idx: Int,
    val title: String = "",
    @SerialName("start_sec") val startSec: Double = 0.0,
    @SerialName("end_sec") val endSec: Double? = null,
    @SerialName("track_id") val trackId: Int = 0,
)

@Serializable
data class ChapterList(
    val items: List<Chapter> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 500,
)

@Serializable
data class BookDetail(
    val id: Int,
    val title: String,
    val subtitle: String? = null,
    val author: String? = null,
    val narrator: String? = null,
    val publisher: String? = null,
    @SerialName("publish_year") val publishYear: Int? = null,
    @SerialName("series_name") val seriesName: String? = null,
    @SerialName("series_index") val seriesIndex: Double? = null,
    val language: String? = null,
    val description: String? = null,
    @SerialName("rel_dir") val relDir: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("total_duration_sec") val totalDurationSec: Double = 0.0,
    @SerialName("intro_sec") val introSec: Double = 0.0,
    @SerialName("outro_sec") val outroSec: Double = 0.0,
    @SerialName("track_count") val trackCount: Int = 0,
    @SerialName("size_bytes") val sizeBytes: Long = 0,
    @SerialName("chapter_source") val chapterSource: String? = null,
    @SerialName("is_missing") val isMissing: Boolean = false,
    val tracks: List<Track> = emptyList(),
    /** 超过 500 章时后端返回 null，需要再用 /chapters 分页补齐。 */
    val chapters: List<Chapter>? = null,
    val progress: ProgressDto? = null,
)

@Serializable
data class Bookmark(
    val id: Int,
    @SerialName("book_id") val bookId: Int = 0,
    @SerialName("position_sec") val positionSec: Double = 0.0,
    @SerialName("track_id") val trackId: Int? = null,
    val note: String? = null,
    @SerialName("created_at") val createdAt: Long = 0,
)

@Serializable
data class BookmarkCreate(
    @SerialName("position_sec") val positionSec: Double,
    @SerialName("track_id") val trackId: Int? = null,
    val note: String? = null,
)

@Serializable
data class BookmarkUpdate(val note: String? = null)

@Serializable
data class PlayToken(
    val token: String,
    @SerialName("expires_in") val expiresIn: Int = 21600,
    @SerialName("expires_at") val expiresAt: Long = 0,
)

@Serializable
data class DownloadManifestOut(
    @SerialName("book_id") val bookId: Int = 0,
    val title: String = "",
    @SerialName("total_duration_sec") val totalDurationSec: Double = 0.0,
    val chapters: List<Chapter> = emptyList(),
    val cached: List<ChapterAudioOut> = emptyList(),
    @SerialName("total_cached_bytes") val totalCachedBytes: Long = 0,
)

@Serializable
data class DownloadTicketOut(
    val token: String = "",
    @SerialName("expires_in") val expiresIn: Long = 0,
    @SerialName("expires_at") val expiresAt: Long = 0,
)

@Serializable
data class ChapterAudioOut(
    @SerialName("book_id") val bookId: Int = 0,
    val index: Int = 0,
    val title: String? = null,
    @SerialName("cache_key") val cacheKey: String = "",
    val bytes: Long = 0,
    @SerialName("content_type") val contentType: String = "",
    @SerialName("start_sec") val startSec: Double? = null,
    @SerialName("duration_sec") val durationSec: Double? = null,
    val created: Boolean = false,
)

/** 本机缓存的分书进度：断网时离线播放/详情页也能恢复各自上次位置。 */
@Serializable
data class LocalProgress(
    @SerialName("position_sec") val positionSec: Double = 0.0,
    val percent: Double = 0.0,
    @SerialName("updated_at") val updatedAt: Long = 0,
)

@Serializable
data class ProgressPut(
    @SerialName("position_sec") val positionSec: Double,
    @SerialName("playback_rate") val playbackRate: Double = 1.0,
    @SerialName("device_id") val deviceId: String,
    @SerialName("client_updated_at") val clientUpdatedAt: Long,
    @SerialName("explicit_seek") val explicitSeek: Boolean = false,
    val finished: Boolean = false,
    val playing: Boolean = false,
    @SerialName("track_id") val trackId: Int? = null,
)

@Serializable
data class ProgressResult(
    @SerialName("book_id") val bookId: Int,
    @SerialName("position_sec") val positionSec: Double,
    @SerialName("track_id") val trackId: Int? = null,
    val accepted: Boolean = true,
    @SerialName("is_finished") val isFinished: Boolean = false,
    @SerialName("updated_at") val updatedAt: Long = 0,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("is_playing") val isPlaying: Boolean = false,
    @SerialName("heartbeat_at") val heartbeatAt: Long = 0,
)

@Serializable
data class SeriesOut(
    val name: String,
    @SerialName("book_count") val bookCount: Int = 0,
    @SerialName("total_duration_sec") val totalDurationSec: Double = 0.0,
    @SerialName("cover_book_id") val coverBookId: Int? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("latest_added_at") val latestAddedAt: Long = 0,
)

@Serializable
data class SeriesList(val items: List<SeriesOut> = emptyList())

@Serializable
data class CollectionOut(
    val id: Int,
    val name: String,
    @SerialName("book_count") val bookCount: Int = 0,
    @SerialName("created_at") val createdAt: Long = 0,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("contains_book") val containsBook: Boolean = false,
)

@Serializable
data class CollectionList(val items: List<CollectionOut> = emptyList())

@Serializable
data class CollectionDetail(
    val id: Int,
    val name: String,
    @SerialName("book_count") val bookCount: Int = 0,
    @SerialName("created_at") val createdAt: Long = 0,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("contains_book") val containsBook: Boolean = false,
    val books: List<Book> = emptyList(),
)

@Serializable
data class CollectionName(val name: String)

@Serializable
data class CollectionBookCreate(@SerialName("book_id") val bookId: Int)

@Serializable
data class ApiErrorBody(val error: ApiErrorDetail? = null, val detail: String? = null)

@Serializable
data class ApiErrorDetail(val code: String = "", val message: String = "")
