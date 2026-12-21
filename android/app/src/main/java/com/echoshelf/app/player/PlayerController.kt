package com.echoshelf.app.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.echoshelf.app.AppGraph
import com.echoshelf.app.ApiException
import com.echoshelf.app.data.BookDetail
import com.echoshelf.app.data.Chapter
import com.echoshelf.app.data.LocalChapter
import com.echoshelf.app.data.Prefs
import com.echoshelf.app.data.Track
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class PlayerState(
    val connected: Boolean = false,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val bookId: Int? = null,
    val bookDetail: BookDetail? = null,
    val chapters: List<Chapter> = emptyList(),
    val bookTitle: String = "",
    val author: String = "",
    val coverUrl: String? = null,
    /** 当前单集（多轨=当前音轨，单轨有章节=当前章节）的标题。 */
    val segmentTitle: String = "",
    val segmentStartSec: Double = 0.0,
    val segmentDurationSec: Double = 0.0,
    val trackId: Int? = null,
    val trackTitle: String = "",
    /** 全书绝对进度（秒）。 */
    val positionSec: Double = 0.0,
    val durationSec: Double = 0.0,
    val rate: Float = 1f,
    val volume: Float = 1f,
    val error: String? = null,
    val finished: Boolean = false,
    val canPrev: Boolean = false,
    val canNext: Boolean = false,
    val sleepRemainingSec: Long? = null,
    val sleepAtSegmentEnd: Boolean = false,
    /** 离线/本地章节模式：播放列表只包含已下载到本机的章节。 */
    val localOnly: Boolean = false,
    /** 离线时未下载、因此当前不可播放的章节 idx。 */
    val unavailableChapterIdxs: Set<Int> = emptySet(),
)

private const val REPORT_INTERVAL_MS = 60_000L
private const val REMOTE_SYNC_INTERVAL_MS = 30_000L

private data class PlaylistItem(
    val trackId: Int,
    val title: String,
    /** 该媒体项在全书时间轴上的绝对起点（秒）。 */
    val offsetSec: Double,
    val durationSec: Double,
    /** 章节播放模式下对应的章节 idx；多轨整文件模式为 null。 */
    val chapterIdx: Int? = null,
    val uri: String = "",
    val local: Boolean = false,
)

/**
 * 播放控制器：两种播放列表——
 * 1) 多音轨模式：整本书按 disc/track 排进播放列表（在线整文件流）；
 * 2) 章节模式：书有已下载章节时按章切片播放，已下载章节走本地 file://，在线时未下载章节可回落到
 *    服务端章节音频流；完全离线时仅保留本地章节，未下载章节在章节面板中置灰不可播。
 * 所有对外位置始终是「全书绝对秒」= 媒体项在时间轴上的起点 + 媒体项内位置。
 */
class PlayerController(
    private val context: Context,
    private val graph: AppGraph,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var detail: BookDetail? = null
    private var items: List<PlaylistItem> = emptyList()
    private var offsets: List<Double> = emptyList()
    private var chapters: List<Chapter> = emptyList()
    private var chapterMode = false
    private var localOnlyMode = false
    private var localAvailableIdxs: Set<Int> = emptySet()
    private var unavailableChapterIdxs: Set<Int> = emptySet()
    private var totalDuration: Double = 0.0
    private var lastReportAt = 0L
    private var lastRemoteSyncAt = 0L
    private var syncingRemote = false
    private var stopInProgress = false
    private var reconciling = false
    private var sleepDeadline = 0L
    private var sleepAtSegmentEnd = false
    /** 显式跳转后等待播放器真正落到目标位置，用它避免刷新把进度条拉回旧位置。 */
    private var pendingSeekTarget: Double? = null
    private var seekSettlingUntil = 0L

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** 只跟踪「是否有正在播放的书」，避免主框架跟着进度每秒重组。 */
    private val _activeBookId = MutableStateFlow<Int?>(null)
    val activeBookId: StateFlow<Int?> = _activeBookId.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            refresh()
            if (detail != null && !stopInProgress) {
                if (isPlaying) reportProgress(force = true, playing = true)
                else reportProgress(force = true, playing = false)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            refresh()
            if (playbackState == Player.STATE_ENDED && detail != null && !stopInProgress) {
                reportProgress(finished = wholeBookEnd(), force = true, playing = false)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                if (!Prefs.autoNext) {
                    // 自动连播已关闭：理论上 tick 会提前 pause，这里兜底。
                    controller?.pause()
                } else {
                    // 逐集跳过片头：进入下一集时从该集开头跳过 intro 秒。
                    val player = controller
                    val item = items.getOrNull(player?.currentMediaItemIndex ?: -1)
                    if (player != null && item != null) {
                        val intro = introSecOf()
                        if (Prefs.skipIntro && intro > 0 && intro < item.durationSec) {
                            player.seekTo((intro * 1000).toLong())
                        }
                    }
                }
            }
            refresh()
        }

        override fun onPlayerError(error: PlaybackException) {
            val message = error.localizedMessage?.takeIf { it.isNotBlank() } ?: "音频加载失败，请重试"
            val extra = if (chapterMode && localOnlyMode) "（离线时只能播放已下载章节）" else ""
            _state.value = _state.value.copy(
                playing = false,
                buffering = false,
                error = message + extra,
            )
        }
    }

    init {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching { future.get() }.onSuccess { built ->
                controller = built.also { it.addListener(listener) }
                refresh()
            }.onFailure {
                _state.value = _state.value.copy(error = "播放器初始化失败")
            }
        }, MoreExecutors.directExecutor())

        scope.launch {
            while (true) {
                delay(500)
                tick()
            }
        }
    }

    private suspend fun awaitController(): MediaController {
        if (controller != null) return controller!!
        val ready = withTimeoutOrNull(8_000) {
            while (controller == null) delay(50)
            true
        }
        return controller ?: throw ApiException(
            if (ready == null) "播放器尚未就绪，请稍后重试" else "播放器不可用",
        )
    }

    private fun tick() {
        val player = controller ?: return
        if (detail == null) return
        refresh()

        val now = System.currentTimeMillis()
        if (now - lastRemoteSyncAt >= REMOTE_SYNC_INTERVAL_MS) {
            lastRemoteSyncAt = now
            if (!player.isPlaying) {
                scope.launch { syncFromServer() }
            }
        }
        if (player.isPlaying) {
            if (sleepDeadline > 0 && now >= sleepDeadline) {
                clearSleep()
                player.pause()
                reportProgress(force = true, playing = false)
                return
            }
            val idx = player.currentMediaItemIndex
            val item = items.getOrNull(idx) ?: return
            val itemDur = item.durationSec
            val inItem = player.currentPosition.coerceAtLeast(0) / 1000.0
            val segEnd = _state.value.segmentStartSec + _state.value.segmentDurationSec

            if (sleepAtSegmentEnd && _state.value.positionSec >= segEnd - 0.25) {
                clearSleep()
                player.pause()
                reportProgress(force = true, playing = false)
                return
            }

            if (Prefs.skipOutro && Prefs.autoNext) {
                val outro = outroSecOf()
                if (outro > 0 && itemDur > outro + 1 && inItem >= itemDur - outro) {
                    if (idx < items.lastIndex) {
                        nextTrack()
                        return
                    }
                    if (player.isPlaying) {
                        player.pause()
                        reportProgress(force = true, playing = false)
                        return
                    }
                }
            }

            // 关闭自动连播：在最后一集之前停住，而不是自动切到下一集。
            if (!Prefs.autoNext && idx in 0 until items.lastIndex && itemDur > 0 &&
                inItem >= itemDur - 0.8
            ) {
                player.pause()
                reportProgress(force = true, playing = false)
                return
            }

            if (now - lastReportAt >= REPORT_INTERVAL_MS) {
                reportProgress(playing = true)
            }
        }
    }

    private fun refresh() {
        val player = controller ?: return
        val current = _state.value
        val book = detail
        val index = if (items.isEmpty()) -1 else player.currentMediaItemIndex.coerceIn(0, items.lastIndex)
        val item = items.getOrNull(index)
        val offset = offsets.getOrNull(index) ?: 0.0
        val itemPos = player.currentPosition.coerceAtLeast(0) / 1000.0
        val itemDurMs = if (player.duration > 0) player.duration else ((item?.durationSec ?: 0.0) * 1000).toLong()
        val itemDurFromApi = item?.durationSec ?: 0.0
        val itemDur = if (itemDurFromApi > 0.0) itemDurFromApi else itemDurMs / 1000.0
        val inItem = itemPos.coerceIn(0.0, maxOf(0.0, itemDur))
        val actualAbsolute = (offset + inItem).coerceIn(0.0, maxOf(0.0, totalDuration))
        val pending = pendingSeekTarget
        val absolute = if (pending != null) {
            val settled = kotlin.math.abs(actualAbsolute - pending) <= 4.0 ||
                System.currentTimeMillis() >= seekSettlingUntil
            if (settled) {
                pendingSeekTarget = null
                actualAbsolute
            } else {
                pending
            }
        } else {
            actualAbsolute
        }

        val segment = segmentAt(book, item, index, absolute)
        val chapterIdx = chapterIndexAt(chapters, absolute)
        val canPrev = if (chapterMode) {
            index > 0
        } else if (chapters.isNotEmpty()) {
            chapterIdx > 0
        } else {
            index > 0
        }
        val canNext = if (chapterMode) {
            index in 0 until items.lastIndex
        } else if (chapters.isNotEmpty()) {
            chapterIdx < chapters.lastIndex
        } else {
            index in 0 until items.lastIndex
        }
        val sleepRemaining = when {
            sleepAtSegmentEnd -> null
            sleepDeadline > 0 -> ((sleepDeadline - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
            else -> null
        }

        _state.value = current.copy(
            connected = true,
            playing = player.isPlaying,
            buffering = player.playbackState == Player.STATE_BUFFERING,
            bookId = book?.id,
            segmentTitle = segment?.title ?: "",
            segmentStartSec = segment?.startSec ?: offset,
            segmentDurationSec = segment?.durationSec ?: itemDur,
            trackId = item?.trackId,
            trackTitle = item?.title?.ifBlank { trackTitleFallback(book, item, absolute) } ?: "",
            positionSec = absolute,
            durationSec = totalDuration,
            rate = player.playbackParameters.speed,
            volume = player.volume,
            finished = player.playbackState == Player.STATE_ENDED && wholeBookEnd(),
            canPrev = canPrev,
            canNext = canNext,
            sleepRemainingSec = sleepRemaining,
            sleepAtSegmentEnd = sleepAtSegmentEnd,
            localOnly = chapterMode && localOnlyMode,
            unavailableChapterIdxs = unavailableChapterIdxs,
        )
    }

    private fun trackTitleFallback(book: BookDetail?, item: PlaylistItem?, absolute: Double): String {
        item?.title?.takeIf { it.isNotBlank() }?.let { return it }
        val ch = chapters.getOrNull(chapterIndexAt(chapters, absolute))
        return ch?.title?.takeIf { it.isNotBlank() } ?: book?.title ?: "音频"
    }

    private data class Segment(val startSec: Double, val durationSec: Double, val title: String)

    private fun segmentAt(book: BookDetail?, item: PlaylistItem?, index: Int, absolute: Double): Segment? {
        if (items.isEmpty()) return null
        if (chapterMode) {
            val current = item ?: return null
            return Segment(
                current.offsetSec,
                maxOf(0.0, current.durationSec),
                current.title.ifBlank { "第 ${(current.chapterIdx ?: index) + 1} 章" },
            )
        }
        val itemOffset = offsets.getOrNull(index) ?: 0.0
        val itemEnd = itemOffset + (item?.durationSec ?: 0.0)
        if (items.size == 1 && chapters.isNotEmpty()) {
            val ci = chapterIndexAt(chapters, absolute)
            val chapter = chapters.getOrNull(ci) ?: return null
            val start = chapter.startSec
            val nextStart = chapters.getOrNull(ci + 1)?.startSec
            val fallbackEnd = nextStart ?: itemEnd.takeIf { it > start } ?: totalDuration
            var end = chapter.endSec ?: fallbackEnd
            if (itemEnd > start) end = minOf(end, itemEnd)
            if (totalDuration > 0) end = minOf(end, totalDuration)
            if (end <= start) end = fallbackEnd
            if (end <= start) end = start
            return Segment(start, maxOf(0.0, end - start), chapter.title.ifBlank { "第 ${ci + 1} 章" })
        }
        if (item == null) return null
        val title = item.title.ifBlank { trackTitleFallback(book, item, absolute) }
        return Segment(itemOffset, maxOf(0.0, item.durationSec), title)
    }

    private fun introSecOf(): Double {
        val custom = Prefs.skipIntroSec
        return if (custom > 0) custom.toDouble() else (detail?.introSec ?: 0.0)
    }

    private fun outroSecOf(): Double {
        val custom = Prefs.skipOutroSec
        return if (custom > 0) custom.toDouble() else (detail?.outroSec ?: 0.0)
    }

    /**
     * 播放一本书。
     * [startSec] 为 null 时按「继续收听」处理：先读服务端最新进度，并在书籍进度早于片头时跳过片头；
     * 传了显式位置（章节/书签）则不干预。
     * [autoPlay] 为 false 时只装载并准备到 [startSec] 位置，保持暂停态（用于重进 app 后直接展示暂停的播放页）。
     */
    suspend fun play(
        book: BookDetail,
        startSec: Double? = null,
        fromBeginning: Boolean = false,
        autoPlay: Boolean = true,
        allowLocalFallback: Boolean = false,
    ) {
        val player = awaitController()
        val chaptersFromBook = book.chapters?.takeIf { it.isNotEmpty() }
            ?: graph.downloads.localBook(book.id)?.chapters?.takeIf { it.isNotEmpty() }
        val loadedChapters = chaptersFromBook
            ?: withTimeoutOrNull(3_000) { runCatching { graph.chaptersAll(book.id) }.getOrNull() }
                .orEmpty()

        val freshProgress = if (startSec == null && !fromBeginning) {
            withTimeoutOrNull(2_000) { runCatching { graph.progress(book.id) }.getOrNull() }
        } else {
            null
        }
        // 离线时服务端进度拿不到，改用本机记录的分书进度/最近进度。
        val localLast = graph.lastPlayed.value?.takeIf { it.bookId == book.id }
        val saved = (
            freshProgress?.positionSec
                ?: graph.localProgressFor(book.id)?.positionSec
                ?: localLast?.positionSec
                ?: book.progress?.positionSec
                ?: 0.0
            ).coerceAtLeast(0.0)

        val sortedTracks = book.tracks.sortedWith(compareBy({ it.discNo }, { it.trackNo }))
        val trackSum = sortedTracks.sumOf { it.durationSec.coerceAtLeast(0.0) }
        val baseTotal = if (book.totalDurationSec > 0) book.totalDurationSec else trackSum
        var target = when {
            fromBeginning -> 0.0
            startSec != null -> startSec
            else -> saved
        }
        val isRestore = startSec == null && !fromBeginning
        val intro = if (Prefs.skipIntroSec > 0) Prefs.skipIntroSec.toDouble() else book.introSec
        if (isRestore && Prefs.skipIntro && intro > 0 && saved < intro) target = intro
        target = target.coerceIn(0.0, maxOf(0.0, baseTotal))

        val localChapters = graph.downloads.downloadedChapters(book.id)
        val useChapterMode = loadedChapters.isNotEmpty() && localChapters.isNotEmpty()

        var newItems: List<PlaylistItem>
        var newOffsets: List<Double>
        var startIndex: Int
        var inItem: Double
        var newChapterMode = false
        var newLocalOnly = false
        var newUnavailable: Set<Int> = emptySet()
        var resolvedChapters = loadedChapters
        var resolvedTotal = baseTotal

        if (useChapterMode) {
            val sortedChapters = loadedChapters.sortedBy { it.idx }
            val localByIdx = localChapters.associateBy { it.idx }
            // 本地已有章节时判断当前是否在线：在线则未下载章节可回落到服务端章节音频，离线只保留本地章节。
            val online = if (freshProgress != null) {
                true
            } else {
                val probed = withTimeoutOrNull(2_000) {
                    runCatching { graph.progress(book.id) }.getOrNull()
                }
                probed != null
            }
            if (!online) graph.markOffline(true)
            resolvedTotal = if (baseTotal > 0) {
                baseTotal
            } else {
                sortedChapters.mapIndexed { i, ch ->
                    ch.startSec + chapterLengthSec(ch, sortedChapters, i, 0.0)
                }.maxOrNull() ?: 0.0
            }
            var adjustedTarget = target.coerceIn(0.0, maxOf(0.0, resolvedTotal))
            if (!online) {
                val targetChapter = chapterAt(sortedChapters, adjustedTarget)
                if (startSec != null && !allowLocalFallback &&
                    targetChapter != null && localByIdx[targetChapter.idx] == null
                ) {
                    throw ApiException(
                        "「${targetChapter.title.ifBlank { "第 ${targetChapter.idx + 1} 章" }}」尚未下载，离线时无法播放",
                    )
                }
                if (targetChapter == null || localByIdx[targetChapter.idx] == null) {
                    val chosen = nearestLocalChapter(
                        localChapters = localChapters,
                        target = adjustedTarget,
                        preferForward = startSec == null || fromBeginning || allowLocalFallback,
                    )
                    if (chosen != null) {
                        adjustedTarget = chosen.startSec.coerceIn(0.0, maxOf(0.0, resolvedTotal))
                    }
                }
            }
            val built = sortedChapters.mapIndexedNotNull { i, ch ->
                val local = localByIdx[ch.idx]
                val len = local?.durationSec?.takeIf { it > 0 }
                    ?: chapterLengthSec(ch, sortedChapters, i, resolvedTotal)
                when {
                    local != null -> PlaylistItem(
                        trackId = ch.trackId,
                        title = ch.title.ifBlank { "第 ${ch.idx + 1} 章" },
                        offsetSec = ch.startSec,
                        durationSec = len,
                        chapterIdx = ch.idx,
                        uri = Uri.fromFile(java.io.File(local.path)).toString(),
                        local = true,
                    )
                    online -> PlaylistItem(
                        trackId = ch.trackId,
                        title = ch.title.ifBlank { "第 ${ch.idx + 1} 章" },
                        offsetSec = ch.startSec,
                        durationSec = len,
                        chapterIdx = ch.idx,
                        uri = graph.auth.apiBaseUrl() + "books/${book.id}/chapters/${ch.idx}/audio",
                        local = false,
                    )
                    else -> null
                }
            }
            if (built.isEmpty()) throw ApiException("这本书还没有已下载的章节，离线时无法播放")
            val idx = findStartIndex(built, adjustedTarget)
            val localPos = computeInItem(built[idx], adjustedTarget)
            newItems = built
            newOffsets = built.map { it.offsetSec }
            startIndex = idx
            inItem = localPos
            newChapterMode = true
            newLocalOnly = !online
            newUnavailable = if (online) {
                emptySet()
            } else {
                sortedChapters.filter { it.idx !in localByIdx.keys }.map { it.idx }.toSet()
            }
            resolvedChapters = sortedChapters
        } else {
            if (sortedTracks.isEmpty()) throw ApiException("这本书没有可播放的音轨")
            var sum = 0.0
            val trackOffsets = sortedTracks.map { track ->
                val at = sum
                sum += track.durationSec.coerceAtLeast(0.0)
                at
            }
            val total = if (book.totalDurationSec > 0) book.totalDurationSec else sum
            resolvedTotal = total
            val clampedTarget = target.coerceIn(0.0, maxOf(0.0, total))
            val idx = sortedTracks.indices.firstOrNull {
                clampedTarget < trackOffsets[it] + sortedTracks[it].durationSec
            } ?: sortedTracks.lastIndex
            var trackPos = (clampedTarget - trackOffsets[idx]).coerceAtLeast(0.0)
            if (trackPos > sortedTracks[idx].durationSec && sortedTracks[idx].durationSec > 0) {
                trackPos = sortedTracks[idx].durationSec
            }
            newItems = sortedTracks.mapIndexed { i, track ->
                PlaylistItem(
                    trackId = track.id,
                    title = track.title,
                    offsetSec = trackOffsets[i],
                    durationSec = track.durationSec,
                    chapterIdx = null,
                    uri = graph.auth.absoluteUrl(track.streamUrl) ?: "",
                    local = false,
                )
            }
            newOffsets = trackOffsets
            startIndex = idx
            inItem = trackPos
            resolvedChapters = loadedChapters
        }

        val resolved = book.copy(chapters = resolvedChapters)
        detail = resolved
        items = newItems
        offsets = newOffsets
        chapters = resolvedChapters
        totalDuration = resolvedTotal
        chapterMode = newChapterMode
        localOnlyMode = newLocalOnly
        localAvailableIdxs = localChapters.map { it.idx }.toSet()
        unavailableChapterIdxs = newUnavailable
        sleepDeadline = 0
        sleepAtSegmentEnd = false
        val startPosition = (newOffsets.getOrNull(startIndex) ?: 0.0) + inItem
        // 暂停态恢复时，播放器真正落到目标位置前先用 pending 锁住进度，避免缓冲阶段被刷回 0。
        pendingSeekTarget = if (autoPlay) null else startPosition
        seekSettlingUntil = if (autoPlay) 0L else System.currentTimeMillis() + 2_000L

        val artwork = graph.auth.absoluteUrl(book.coverUrl)
        val mediaItems = newItems.map { item ->
            val metadata = MediaMetadata.Builder()
                .setTitle(item.title.ifBlank { book.title })
                .setArtist(book.author ?: "未知作者")
                .setAlbumTitle(book.title)
                .setArtworkUri(artwork?.let { Uri.parse(it) })
                .build()
            MediaItem.Builder()
                .setUri(item.uri)
                .setMediaId(if (newChapterMode) "ch-${item.chapterIdx}" else item.trackId.toString())
                .setMediaMetadata(metadata)
                .build()
        }

        _state.value = PlayerState(
            connected = true,
            bookId = book.id,
            bookDetail = resolved,
            chapters = resolvedChapters,
            bookTitle = book.title,
            author = book.author ?: "未知作者",
            coverUrl = artwork,
            segmentTitle = "",
            positionSec = startPosition,
            durationSec = resolvedTotal,
            rate = Prefs.defaultRate.coerceIn(0.5f, 3f),
            volume = player.volume,
            localOnly = newLocalOnly,
            unavailableChapterIdxs = newUnavailable,
        )
        _activeBookId.value = book.id

        player.setMediaItems(mediaItems, startIndex, (inItem * 1000).toLong())
        player.setPlaybackSpeed(Prefs.defaultRate.coerceIn(0.5f, 3f))
        player.prepare()
        lastReportAt = 0L
        if (autoPlay) {
            player.play()
            refresh()
            reportProgress(force = true, playing = true)
        } else {
            player.pause()
            refresh()
        }
    }

    fun toggle() {
        val player = controller ?: return
        if (player.isPlaying) {
            player.pause()
            return
        }
        val idx = player.currentMediaItemIndex
        if (idx in 0 until items.lastIndex) {
            val item = items[idx]
            val inItem = player.currentPosition.coerceAtLeast(0) / 1000.0
            if (item.durationSec > 0 && inItem >= item.durationSec - 1.0) {
                // 上一集已经停在结尾，再按播放就从下一集开头继续。
                val next = items[idx + 1]
                val intro = introSecOf()
                val start = if (Prefs.skipIntro && intro > 0 && intro < next.durationSec) intro else 0.0
                player.seekTo(idx + 1, (start * 1000).toLong())
            }
        }
        player.play()
    }

    fun pause() = controller?.pause()

    /** 跳转到全书绝对秒。 */
    fun seekTo(absoluteSec: Double) = seekInternal(absoluteSec, explicitSeek = true)

    private fun seekInternal(absoluteSec: Double, explicitSeek: Boolean) {
        val player = controller ?: return
        if (items.isEmpty()) return
        val target = absoluteSec.coerceIn(0.0, maxOf(0.0, totalDuration))
        val index = items.indices.firstOrNull { target < offsets[it] + items[it].durationSec }
            ?: items.lastIndex
        val local = (target - offsets[index]).coerceIn(0.0, maxOf(0.0, items[index].durationSec))
        pendingSeekTarget = target
        seekSettlingUntil = System.currentTimeMillis() + 1_200L
        player.seekTo(index, (local * 1000).toLong())
        // MediaController 的 seek 是异步下发到播放服务的，先乐观更新 UI，
        // 并同步上报目标位置，避免 seek 引发的缓冲/暂停回调把旧位置写回服务端。
        _state.value = _state.value.copy(positionSec = target)
        if (explicitSeek) {
            reportProgress(
                explicitSeek = true,
                force = true,
                positionOverride = target,
                playing = player.isPlaying,
            )
            scope.launch {
                delay(200)
                if (detail != null) refresh()
            }
        } else {
            refresh()
        }
    }

    fun skip(deltaSec: Double) {
        val max = (_state.value.durationSec - 0.5).coerceAtLeast(0.0)
        seekTo((_state.value.positionSec + deltaSec).coerceIn(0.0, max))
    }

    fun skipLocal(deltaSec: Double) {
        // 单集内 ±15 秒由 PlayerStage 直接按全书绝对位置调用 seekTo。
        skip(deltaSec)
    }

    fun nextChapter() {
        if (detail == null) return
        if (chapterMode) {
            val current = (controller?.currentMediaItemIndex ?: 0).coerceAtLeast(0)
            val next = items.getOrNull(current + 1) ?: return
            seekTo(next.offsetSec)
            return
        }
        if (chapters.isEmpty()) {
            nextTrack()
            return
        }
        val idx = chapterIndexAt(chapters, _state.value.positionSec)
        val next = chapters.getOrNull(idx + 1) ?: return
        seekTo(next.startSec)
    }

    fun prevChapter() {
        if (detail == null) return
        if (chapterMode) {
            val player = controller ?: return
            if (items.isEmpty()) return
            val idx = player.currentMediaItemIndex.coerceIn(0, items.lastIndex)
            val local = player.currentPosition.coerceAtLeast(0) / 1000.0
            if (local > 5.0 || idx == 0) {
                seekTo(items[idx].offsetSec)
            } else {
                seekTo(items[idx - 1].offsetSec)
            }
            return
        }
        if (chapters.isEmpty()) {
            prevTrack()
            return
        }
        val pos = _state.value.positionSec
        val idx = chapterIndexAt(chapters, pos)
        val current = chapters.getOrNull(idx)
        if (current != null && pos - current.startSec > 5.0) {
            seekTo(current.startSec)
            return
        }
        val prev = chapters.getOrNull(idx - 1) ?: return
        seekTo(prev.startSec)
    }

    fun nextTrack() {
        if (items.isEmpty()) return
        val idx = (controller?.currentMediaItemIndex ?: 0).coerceAtLeast(0)
        val next = items.getOrNull(idx + 1) ?: return
        val intro = introSecOf()
        val startInItem = if (Prefs.skipIntro && intro > 0 && intro < next.durationSec) intro else 0.0
        seekTo(next.offsetSec + startInItem)
    }

    fun prevTrack() {
        if (items.isEmpty()) return
        val idx = (controller?.currentMediaItemIndex ?: 0).coerceAtLeast(0)
        val local = _state.value.positionSec - (items.getOrNull(idx)?.offsetSec ?: 0.0)
        if (local > 5.0) {
            seekTo(items.getOrNull(idx)?.offsetSec ?: 0.0)
            return
        }
        val prev = (idx - 1).coerceAtLeast(0)
        seekTo(items.getOrNull(prev)?.offsetSec ?: 0.0)
    }

    fun setRate(rate: Float) {
        val r = rate.coerceIn(0.5f, 3f)
        controller?.setPlaybackSpeed(r)
        Prefs.defaultRate = r
        _state.value = _state.value.copy(rate = r)
        reportProgress(force = true, playing = controller?.isPlaying == true)
    }

    fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        controller?.volume = v
        _state.value = _state.value.copy(volume = v)
    }

    fun setSleep(minutes: Int?, atSegmentEnd: Boolean = false) {
        sleepDeadline = if (minutes != null && minutes > 0) {
            System.currentTimeMillis() + minutes * 60_000L
        } else {
            0L
        }
        sleepAtSegmentEnd = atSegmentEnd
        refresh()
    }

    private fun clearSleep() {
        sleepDeadline = 0L
        sleepAtSegmentEnd = false
        _state.value = _state.value.copy(sleepRemainingSec = null, sleepAtSegmentEnd = false)
    }

    fun reportProgress(
        finished: Boolean = false,
        explicitSeek: Boolean = false,
        force: Boolean = false,
        positionOverride: Double? = null,
        playing: Boolean? = null,
    ) {
        val book = detail ?: return
        val player = controller ?: return
        if (stopInProgress || reconciling || items.isEmpty()) return
        val now = System.currentTimeMillis()
        // 显式跳转落地前，忽略 seek 引发的缓冲/暂停回调，避免旧位置覆盖新位置。
        if (positionOverride == null && !explicitSeek && now < seekSettlingUntil) return
        if (!force && !finished && !explicitSeek && now - lastReportAt < 700) return
        val index: Int
        val position: Double
        val trackId: Int?
        if (positionOverride != null) {
            val target = positionOverride.coerceAtLeast(0.0)
            index = items.indices.firstOrNull { target < offsets[it] + items[it].durationSec }
                ?: items.lastIndex
            position = target
            trackId = items.getOrNull(index)?.trackId
        } else {
            index = player.currentMediaItemIndex.coerceIn(0, items.lastIndex)
            val offset = offsets.getOrNull(index) ?: 0.0
            val inItem = player.currentPosition.coerceAtLeast(0) / 1000.0
            position = (offset + inItem).coerceAtLeast(0.0)
            trackId = items.getOrNull(index)?.trackId
        }
        val rate = player.playbackParameters.speed.toDouble()
        val isPlaying = playing ?: player.isPlaying
        lastReportAt = now
        // 先落本机缓存：即使上报失败或进程马上被杀，重进后仍能接着这个位置。
        graph.rememberPlayback(book, position, totalDuration, finished = finished)
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                graph.putProgress(
                    bookId = book.id,
                    positionSec = position,
                    rate = rate,
                    finished = finished,
                    explicitSeek = explicitSeek,
                    trackId = trackId,
                    playing = isPlaying,
                )
            }.getOrNull() ?: return@launch
            // 用服务端返回的权威位置/更新时间回写本机缓存。
            graph.rememberPlayback(
                book,
                result.positionSec,
                totalDuration,
                finished = result.isFinished,
                updatedAt = result.updatedAt,
            )
            // 服务端拒绝本次写入（例如另一台设备正在播放）：以返回值回写本地播放位置。
            if (!result.accepted && detail?.id == book.id) {
                scope.launch {
                    if (detail?.id != book.id) return@launch
                    reconciling = true
                    runCatching { seekInternal(result.positionSec, explicitSeek = false) }
                    reconciling = false
                }
            }
        }
    }

    /** 暂停/前台空闲时拉取账号共享进度，跟随另一台设备（网页/App）的最新位置。 */
    private suspend fun syncFromServer() {
        if (syncingRemote || stopInProgress || reconciling) return
        val book = detail ?: return
        val player = controller ?: return
        if (player.isPlaying || items.isEmpty()) return
        syncingRemote = true
        try {
            val remote = withTimeoutOrNull(2_500) {
                runCatching { graph.progress(book.id) }.getOrNull()
            } ?: return
            if (detail?.id != book.id || stopInProgress || player.isPlaying) return
            if (remote.updatedAt <= 0 || remote.deviceId == graph.auth.deviceId) return
            val current = _state.value.positionSec
            if (kotlin.math.abs(remote.positionSec - current) <= 2.0) return
            reconciling = true
            try {
                seekInternal(remote.positionSec, explicitSeek = false)
            } finally {
                reconciling = false
            }
            graph.rememberPlayback(
                book,
                remote.positionSec,
                totalDuration,
                finished = remote.isFinished,
                updatedAt = remote.updatedAt,
            )
        } finally {
            syncingRemote = false
        }
    }

    /**
     * 立即把当前播放位置同步到服务端并停止播放。
     * 用于从最近任务划掉 app：系统只会回调 Service.onTaskRemoved，不能依赖页面 onDestroy。
     */
    suspend fun flushAndStop() {
        if (stopInProgress) return
        stopInProgress = true
        try {
            val book = detail
            val player = controller
            if (book != null && player != null && items.isNotEmpty() && !reconciling) {
                runCatching { player.pause() }
                val pending = pendingSeekTarget
                val index: Int
                val position: Double
                val trackId: Int?
                if (pending != null) {
                    position = pending.coerceAtLeast(0.0)
                    index = items.indices.firstOrNull {
                        position < offsets[it] + items[it].durationSec
                    } ?: items.lastIndex
                    trackId = items.getOrNull(index)?.trackId
                } else {
                    index = player.currentMediaItemIndex.coerceIn(0, items.lastIndex)
                    val offset = offsets.getOrNull(index) ?: 0.0
                    val inItem = player.currentPosition.coerceAtLeast(0) / 1000.0
                    position = (offset + inItem).coerceAtLeast(0.0)
                    trackId = items.getOrNull(index)?.trackId
                }
                val rate = player.playbackParameters.speed.toDouble()
                val finished = player.playbackState == Player.STATE_ENDED && wholeBookEnd()
                // 服务端写入可能超时/失败，先用本机缓存保住最终位置。
                graph.rememberPlayback(book, position, totalDuration, finished = finished)
                withTimeoutOrNull(4_000) {
                    runCatching {
                        graph.putProgress(
                            bookId = book.id,
                            positionSec = position,
                            rate = rate,
                            finished = finished,
                            explicitSeek = pending != null,
                            trackId = trackId,
                            playing = false,
                        )
                    }
                }
            }
        } finally {
            stop()
        }
    }

    fun flushAndStopAsync(onDone: () -> Unit) {
        scope.launch {
            runCatching { flushAndStop() }
            withContext(Dispatchers.Main.immediate) { onDone() }
        }
    }

    fun stop() {
        stopInProgress = true
        detail = null
        items = emptyList()
        offsets = emptyList()
        chapters = emptyList()
        chapterMode = false
        localOnlyMode = false
        localAvailableIdxs = emptySet()
        unavailableChapterIdxs = emptySet()
        totalDuration = 0.0
        sleepDeadline = 0
        sleepAtSegmentEnd = false
        pendingSeekTarget = null
        seekSettlingUntil = 0L
        _activeBookId.value = null
        runCatching {
            controller?.stop()
            controller?.clearMediaItems()
        }
        _state.value = PlayerState(connected = controller != null)
        stopInProgress = false
    }

    private fun chapterIndexAt(list: List<Chapter>, positionSec: Double): Int {
        var index = 0
        for (i in list.indices) {
            if (list[i].startSec <= positionSec + 0.01) index = i else break
        }
        return index
    }

    private fun chapterAt(list: List<Chapter>, positionSec: Double): Chapter? {
        if (list.isEmpty()) return null
        var found = list.first()
        for (chapter in list) {
            if (chapter.startSec <= positionSec + 0.01) found = chapter else break
        }
        return found
    }

    private fun chapterLengthSec(
        chapter: Chapter,
        all: List<Chapter>,
        index: Int,
        total: Double,
    ): Double {
        val start = chapter.startSec
        val end = chapter.endSec?.takeIf { it > start }
            ?: all.getOrNull(index + 1)?.startSec?.takeIf { it > start }
            ?: total.takeIf { it > start }
            ?: 0.0
        return maxOf(0.0, end - start)
    }

    private fun nearestLocalChapter(
        localChapters: List<LocalChapter>,
        target: Double,
        preferForward: Boolean,
    ): LocalChapter? {
        if (localChapters.isEmpty()) return null
        val sorted = localChapters.sortedBy { it.startSec }
        if (preferForward) {
            sorted.firstOrNull { it.startSec >= target - 0.01 }?.let { return it }
        }
        return sorted.minByOrNull { kotlin.math.abs(it.startSec - target) } ?: sorted.last()
    }

    private fun findStartIndex(list: List<PlaylistItem>, target: Double): Int {
        if (list.isEmpty()) return 0
        val inside = list.indexOfFirst { item ->
            target >= item.offsetSec - 0.01 &&
                (item.durationSec <= 0.0 || target < item.offsetSec + item.durationSec - 0.001)
        }
        if (inside >= 0) return inside
        val next = list.indexOfFirst { it.offsetSec > target }
        return if (next >= 0) next else list.lastIndex
    }

    private fun computeInItem(item: PlaylistItem, target: Double): Double {
        val raw = (target - item.offsetSec).coerceAtLeast(0.0)
        return if (item.durationSec > 0) raw.coerceAtMost(item.durationSec) else raw
    }

    private fun wholeBookEnd(): Boolean {
        if (!chapterMode || chapters.isEmpty()) return true
        val lastItem = items.lastOrNull() ?: return true
        val lastChapterIdx = chapters.maxOfOrNull { it.idx } ?: return true
        return lastItem.chapterIdx == lastChapterIdx
    }
}
