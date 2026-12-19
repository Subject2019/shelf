package com.echoshelf.app.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object DownloadStatus {
    const val DOWNLOADING = "downloading"
    const val PAUSED = "paused"
    const val FAILED = "failed"
    const val DONE = "done"
}

@Serializable
data class DownloadChapterState(
    val idx: Int,
    val id: Int = 0,
    val title: String = "",
    val startSec: Double = 0.0,
    val endSec: Double? = null,
    val trackId: Int = 0,
    val durationSec: Double = 0.0,
    /** 服务端版本号（文件名）：源文件变化后会变，必须据此判断是否需要重下。 */
    val cacheKey: String = "",
    val fileName: String = "",
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val done: Boolean = false,
    val selected: Boolean = false,
    val failed: Boolean = false,
    val message: String? = null,
)

@Serializable
data class DownloadEntry(
    val bookId: Int,
    val owner: String,
    val title: String = "",
    val author: String? = null,
    val totalDurationSec: Double = 0.0,
    val coverRemoteUrl: String? = null,
    /** 完整 BookDetail JSON（含全部章节目录与音轨），离线详情页/播放页直接复用。 */
    val bookJson: String = "",
    val status: String = DownloadStatus.PAUSED,
    val message: String? = null,
    val chapters: List<DownloadChapterState> = emptyList(),
    val updatedAt: Long = 0L,
) {
    val doneChapters: Int get() = chapters.count { it.done }
    val totalChapters: Int get() = chapters.size
    val hasDownloads: Boolean get() = doneChapters > 0
    val selectedChapters: List<DownloadChapterState> get() = chapters.filter { it.selected }
    val pendingSelected: List<DownloadChapterState>
        get() = selectedChapters.filter { !it.done && !it.failed }
    val failedSelected: List<DownloadChapterState> get() = selectedChapters.filter { it.failed }
    val allDone: Boolean get() = chapters.isNotEmpty() && chapters.all { it.done }

    val downloadedBytes: Long
        get() = chapters.sumOf { ch ->
            if (ch.done) ch.totalBytes.coerceAtLeast(ch.downloadedBytes) else ch.downloadedBytes
        }

    val progress: Float
        get() {
            val requested = selectedChapters.ifEmpty { chapters }
            if (requested.isEmpty()) return 0f
            val sum = requested.sumOf { ch ->
                when {
                    ch.done -> 1.0
                    ch.totalBytes > 0 ->
                        (ch.downloadedBytes.toDouble() / ch.totalBytes).coerceIn(0.0, 1.0)
                    else -> 0.0
                }
            }
            return (sum / requested.size).toFloat().coerceIn(0f, 1f)
        }
}

/** 已下载到本机、可直接离线播放的章节文件。 */
data class LocalChapter(
    val idx: Int,
    val id: Int,
    val title: String,
    val startSec: Double,
    val endSec: Double?,
    val trackId: Int,
    val durationSec: Double,
    val path: String,
    val cacheKey: String,
    val bytes: Long,
)

private data class TicketCache(val token: String, val expiresAt: Long)

private class DownloadHttpException(
    val status: Int,
    val code: String,
    override val message: String,
    val fatal: Boolean = false,
    val retryable: Boolean = false,
) : Exception(message)

private class FatalDownloadException(message: String) : Exception(message)

/**
 * 本机离线下载：按「章节」调用服务端切片接口落盘到 filesDir/downloads/<账号>/<bookId>/。
 * 索引是根目录下的 index.json（不引入 Room）；支持章节选择、进度流、暂停/删除、断点续传，
 * 并按服务端返回的 cache_key 判断本地文件是否为最新版本。
 */
class DownloadManager(
    context: Context,
    private val auth: AuthStore,
    /** 带 Bearer 鉴权与 401 刷新：只用于下载清单、票据与封面。 */
    private val client: OkHttpClient,
    /** 不带 Authorization：章节缓存/音频请求只带 X-Download-Token，避免与 Bearer 401 刷新互相干扰。 */
    private val downloadClient: OkHttpClient,
    private val json: Json,
) {
    private val root = File(context.filesDir, "downloads").apply { mkdirs() }
    private val indexFile = File(root, "index.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val tickets = ConcurrentHashMap<String, TicketCache>()
    private val indexLock = Any()
    private val downloadMutex = Mutex()

    private val _entries = MutableStateFlow<Map<String, DownloadEntry>>(emptyMap())
    val entries: StateFlow<Map<String, DownloadEntry>> = _entries.asStateFlow()

    init {
        loadIndex()
    }

    fun ownerKey(): String = auth.serverUrl.trimEnd('/') + "|" + (auth.username ?: "")

    fun keyFor(bookId: Int, owner: String = ownerKey()): String = "$owner#$bookId"

    fun entryFor(bookId: Int): DownloadEntry? = _entries.value[keyFor(bookId)]

    fun chapterState(bookId: Int, idx: Int): DownloadChapterState? =
        entryFor(bookId)?.chapters?.firstOrNull { it.idx == idx }

    /** 当前账号至少有 1 章已下载的书（含部分下载），供离线书架/详情/播放使用。 */
    fun localBook(bookId: Int): BookDetail? {
        val entry = entryFor(bookId) ?: return null
        if (!entry.hasDownloads) return null
        val book = runCatching { json.decodeFromString<BookDetail>(entry.bookJson) }.getOrNull() ?: return null
        val fullChapters = chaptersFromEntry(entry).ifEmpty { book.chapters ?: emptyList() }
        val cover = coverFile(entry.owner, bookId).takeIf { it.exists() && it.length() > 0 }
        val coverUrl = cover?.let { Uri.fromFile(it).toString() } ?: book.coverUrl
        return book.copy(chapters = fullChapters, coverUrl = coverUrl)
    }

    /** 本机所有可直接播放的章节（按 idx 排序，且校验本地文件存在）。 */
    fun downloadedChapters(bookId: Int): List<LocalChapter> {
        val entry = entryFor(bookId) ?: return emptyList()
        val dir = bookDir(entry.owner, bookId)
        return entry.chapters
            .asSequence()
            .filter { it.done && it.fileName.isNotBlank() }
            .mapNotNull { state ->
                val file = File(dir, state.fileName)
                if (!file.exists() || file.length() <= 0) return@mapNotNull null
                LocalChapter(
                    idx = state.idx,
                    id = state.id.takeIf { it != 0 } ?: -(state.idx + 1),
                    title = state.title,
                    startSec = state.startSec,
                    endSec = state.endSec,
                    trackId = state.trackId,
                    durationSec = state.durationSec.takeIf { it > 0 } ?: 0.0,
                    path = file.absolutePath,
                    cacheKey = state.cacheKey,
                    bytes = file.length(),
                )
            }
            .sortedBy { it.idx }
            .toList()
    }

    fun localChapterPath(bookId: Int, idx: Int): String? =
        downloadedChapters(bookId).firstOrNull { it.idx == idx }?.path

    /** 当前账号的全部下载条目（按最近更新倒序）。 */
    fun visibleEntries(): List<DownloadEntry> {
        val owner = ownerKey()
        return _entries.value.values
            .filter { it.owner == owner }
            .sortedByDescending { it.updatedAt }
    }

    /** 下载整本书的全部章节。 */
    fun downloadAll(book: BookDetail, chapters: List<Chapter>) {
        val list = resolvedChapters(book, chapters)
        if (list.isEmpty()) return
        enqueueInternal(book, list, list.map { it.idx }.toSet())
    }

    /** 只下载指定的某一章（已下载的其他章节保留）。 */
    fun downloadChapter(book: BookDetail, chapters: List<Chapter>, idx: Int) {
        val list = resolvedChapters(book, chapters)
        if (list.none { it.idx == idx }) return
        enqueueInternal(book, list, setOf(idx))
    }

    /** 补全尚未下载完成的章节。 */
    fun downloadRemaining(book: BookDetail, chapters: List<Chapter>) {
        val list = resolvedChapters(book, chapters)
        if (list.isEmpty()) return
        val existing = entryFor(book.id)
        val target = list
            .filter { ch -> existing?.chapters?.firstOrNull { it.idx == ch.idx }?.done != true }
            .map { it.idx }
            .toSet()
        if (target.isEmpty()) return
        enqueueInternal(book, list, target)
    }

    fun resume(bookId: Int) {
        val entry = entryFor(bookId) ?: return
        if (entry.status == DownloadStatus.DOWNLOADING) return
        val book = runCatching { json.decodeFromString<BookDetail>(entry.bookJson) }.getOrNull() ?: return
        val chapters = chaptersFromEntry(entry)
        if (chapters.isEmpty()) return
        val target = entry.chapters
            .filter { it.selected && !it.done }
            .map { it.idx }
            .toSet()
            .ifEmpty { entry.chapters.filter { !it.done }.map { it.idx }.toSet() }
        if (target.isEmpty()) {
            updateEntry(keyFor(bookId)) {
                it.copy(status = DownloadStatus.DONE, message = null, updatedAt = nowSec())
            }
            persist()
            return
        }
        enqueueInternal(book, chapters, target)
    }

    /** 暂停当前下载，保留已下载文件与 .part 片段，下次续传。 */
    fun pause(bookId: Int) {
        val owner = ownerKey()
        val key = keyFor(bookId, owner)
        jobs.remove(key)?.cancel()
        updateEntry(key) { entry ->
            if (entry.status == DownloadStatus.DOWNLOADING) {
                entry.copy(status = DownloadStatus.PAUSED, message = "下载已暂停", updatedAt = nowSec())
            } else {
                entry
            }
        }
        persist()
    }

    /** 暂停所有进行中的下载（例如退出登录时），保留已下载分片便于下次续传。 */
    fun pauseActive() {
        val keys = jobs.keys.toList()
        for (key in keys) {
            val job = jobs.remove(key) ?: continue
            job.cancel()
            updateEntry(key) { entry ->
                if (entry.status == DownloadStatus.DOWNLOADING) {
                    entry.copy(status = DownloadStatus.PAUSED, message = "下载已暂停", updatedAt = nowSec())
                } else {
                    entry
                }
            }
        }
        tickets.clear()
        if (keys.isNotEmpty()) persist()
    }

    /** 取消下载或删除已下载内容（同时删除本地章节音频与索引）。 */
    fun remove(bookId: Int) {
        val owner = ownerKey()
        val key = keyFor(bookId, owner)
        jobs.remove(key)?.cancel()
        _entries.update { it - key }
        persist()
        runCatching { bookDir(owner, bookId).deleteRecursively() }
        runCatching { ownerDir(owner).delete() }
    }

    private fun resolvedChapters(book: BookDetail, chapters: List<Chapter>): List<Chapter> =
        (chapters.ifEmpty { book.chapters ?: emptyList() }).sortedBy { it.idx }

    private fun enqueueInternal(book: BookDetail, chapters: List<Chapter>, selectedIdx: Set<Int>?) {
        if (chapters.isEmpty()) return
        val owner = ownerKey()
        val key = keyFor(book.id, owner)
        val existing = _entries.value[key]
        val oldByIdx = existing?.chapters?.associateBy { it.idx } ?: emptyMap()
        val merged = chapters.map { ch ->
            val old = oldByIdx[ch.idx]
            val select = old?.selected == true || old?.done == true || (selectedIdx?.contains(ch.idx) == true)
            if (old != null) {
                old.copy(
                    id = ch.id,
                    title = ch.title.ifBlank { old.title },
                    startSec = ch.startSec,
                    endSec = ch.endSec ?: old.endSec,
                    trackId = if (ch.trackId != 0) ch.trackId else old.trackId,
                    selected = select,
                    // 用户重新点下载/继续时，清掉失败标记以便重试。
                    failed = if (select) false else old.failed,
                    message = if (select) null else old.message,
                )
            } else {
                DownloadChapterState(
                    idx = ch.idx,
                    id = ch.id,
                    title = ch.title,
                    startSec = ch.startSec,
                    endSec = ch.endSec,
                    trackId = ch.trackId,
                    selected = select,
                )
            }
        }
        val known = chapters.map { it.idx }.toSet()
        val extra = existing?.chapters.orEmpty().filter { it.idx !in known && it.done }
        val chapterStates = (merged + extra).sortedBy { it.idx }
        if (existing == null && chapterStates.none { it.selected }) return

        val resolvedBook = book.copy(chapters = chapters)
        val remoteCover = existing?.coverRemoteUrl
            ?: book.coverUrl?.takeIf { !it.startsWith("file://") && !it.startsWith("content://") }
        val running = existing?.status == DownloadStatus.DOWNLOADING && jobs[key]?.isActive == true
        val entry = (existing ?: DownloadEntry(bookId = book.id, owner = owner)).copy(
            title = book.title,
            author = book.author,
            totalDurationSec = if (book.totalDurationSec > 0) book.totalDurationSec else existing?.totalDurationSec ?: 0.0,
            coverRemoteUrl = remoteCover,
            bookJson = json.encodeToString(resolvedBook),
            status = DownloadStatus.DOWNLOADING,
            message = if (running) existing?.message else null,
            chapters = chapterStates,
            updatedAt = nowSec(),
        )
        _entries.update { it + (key to entry) }
        persist()
        // 已有下载任务在跑：它会在下一轮循环里自动拾取新勾选的章节。
        if (running) return
        jobs.remove(key)?.cancel()
        val job = scope.launch {
            runDownload(key, owner, resolvedBook)
        }
        jobs[key] = job
    }

    private suspend fun runDownload(key: String, owner: String, book: BookDetail) {
        val selfJob = currentCoroutineContext()[Job]
        try {
            downloadMutex.withLock {
                val initial = _entries.value[key] ?: return
                if (initial.coverRemoteUrl != null) {
                    runCatching { downloadCover(owner, book, initial.coverRemoteUrl) }
                }
                currentCoroutineContext().ensureActive()

                // 用 manifest 同步整本权威章节目录（含未选择章节），离线详情/播放页可以显示完整目录。
                val manifest = fetchManifest(book.id)
                val manifestChapters = manifest.chapters.sortedBy { it.idx }
                applyManifest(key, book, manifest, manifestChapters)
                currentCoroutineContext().ensureActive()

                // 已有本地章节：先向服务端核对 cache_key 版本，源文件被替换则清掉本地旧文件重下。
                val doneSelected = _entries.value[key]?.chapters.orEmpty().filter { it.done && it.selected }
                for (state in doneSelected) {
                    currentCoroutineContext().ensureActive()
                    try {
                        val info = fetchChapterInfoWithRetry(key, owner, book.id, state.idx)
                        val fileName = sanitizeName(info.cacheKey.ifBlank { defaultFileName(state.idx) })
                        val dir = bookDir(owner, book.id)
                        val finalFile = File(dir, state.fileName)
                        val same = state.cacheKey == info.cacheKey &&
                            state.fileName == fileName &&
                            finalFile.exists() &&
                            finalFile.length() > 0 &&
                            (info.bytes <= 0 || finalFile.length() == info.bytes)
                        if (!same) {
                            if (state.fileName.isNotBlank()) {
                                File(dir, state.fileName).delete()
                                File(dir, "${state.fileName}.part").delete()
                            }
                            updateChapter(key, state.idx) { ch ->
                                ch.copy(
                                    done = false,
                                    cacheKey = info.cacheKey,
                                    fileName = fileName,
                                    totalBytes = info.bytes,
                                    durationSec = info.durationSec?.takeIf { it > 0 } ?: ch.durationSec,
                                    downloadedBytes = 0,
                                    failed = false,
                                    message = null,
                                )
                            }
                            persist()
                        }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (error: IOException) {
                        throw FatalDownloadException(networkMessage(error))
                    } catch (error: DownloadHttpException) {
                        // 版本核对失败（如服务端暂时不可用/缓存关闭）不清掉已下载好的本地章节，留待稍后重试。
                        if (error.fatal) throw FatalDownloadException(error.message)
                    }
                }

                // 串行下载当前所有已选择、未完成且未失败的章节；运行期间新勾选的章节也会被拾取。
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val entry = _entries.value[key] ?: return
                    val next = entry.chapters.firstOrNull { it.selected && !it.done && !it.failed } ?: break
                    downloadChapter(key, owner, book, next.idx)
                }

                val entry = _entries.value[key] ?: return
                val selected = entry.chapters.filter { it.selected }
                val failed = selected.filter { it.failed }
                val pending = selected.filter { !it.done && !it.failed }
                when {
                    failed.isNotEmpty() -> {
                        val firstMsg = failed.first().message?.takeIf { it.isNotBlank() } ?: "下载失败"
                        val message = if (failed.size > 1) "有 ${failed.size} 章下载失败：$firstMsg" else firstMsg
                        updateEntry(key) {
                            it.copy(status = DownloadStatus.FAILED, message = message, updatedAt = nowSec())
                        }
                    }
                    pending.isNotEmpty() -> {
                        updateEntry(key) {
                            it.copy(status = DownloadStatus.PAUSED, message = "下载已暂停", updatedAt = nowSec())
                        }
                    }
                    selected.isNotEmpty() -> {
                        updateEntry(key) {
                            it.copy(status = DownloadStatus.DONE, message = null, updatedAt = nowSec())
                        }
                    }
                    else -> {
                        updateEntry(key) {
                            it.copy(status = DownloadStatus.PAUSED, message = "尚未选择章节", updatedAt = nowSec())
                        }
                    }
                }
                persist()
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (fatal: FatalDownloadException) {
            updateEntry(key) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    message = fatal.message?.takeIf { msg -> msg.isNotBlank() } ?: "下载失败",
                    updatedAt = nowSec(),
                )
            }
            persist()
        } catch (error: IOException) {
            updateEntry(key) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    message = networkMessage(error),
                    updatedAt = nowSec(),
                )
            }
            persist()
        } catch (error: Exception) {
            updateEntry(key) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    message = error.message?.takeIf { msg -> msg.isNotBlank() } ?: "下载失败",
                    updatedAt = nowSec(),
                )
            }
            persist()
        } finally {
            if (selfJob != null) {
                jobs.remove(key, selfJob)
            } else {
                jobs.remove(key)
            }
        }
    }

    private fun applyManifest(
        key: String,
        book: BookDetail,
        manifest: DownloadManifestOut,
        manifestChapters: List<Chapter>,
    ) {
        updateEntry(key) { entry ->
            val oldByIdx = entry.chapters.associateBy { it.idx }
            val merged = manifestChapters.map { ch ->
                val old = oldByIdx[ch.idx]
                if (old != null) {
                    old.copy(
                        id = ch.id,
                        title = ch.title.ifBlank { old.title },
                        startSec = ch.startSec,
                        endSec = ch.endSec ?: old.endSec,
                        trackId = if (ch.trackId != 0) ch.trackId else old.trackId,
                        selected = old.selected || old.done,
                    )
                } else {
                    DownloadChapterState(
                        idx = ch.idx,
                        id = ch.id,
                        title = ch.title,
                        startSec = ch.startSec,
                        endSec = ch.endSec,
                        trackId = ch.trackId,
                    )
                }
            }
            val known = manifestChapters.map { it.idx }.toSet()
            val extra = entry.chapters.filter { it.idx !in known && it.done }
            val updatedBook = runCatching {
                val decoded = json.decodeFromString<BookDetail>(entry.bookJson)
                decoded.copy(
                    title = manifest.title.ifBlank { decoded.title },
                    totalDurationSec = if (manifest.totalDurationSec > 0) {
                        manifest.totalDurationSec
                    } else {
                        decoded.totalDurationSec
                    },
                    chapters = manifestChapters,
                )
            }.getOrNull()
            entry.copy(
                title = manifest.title.ifBlank { entry.title },
                totalDurationSec = if (manifest.totalDurationSec > 0) {
                    manifest.totalDurationSec
                } else {
                    entry.totalDurationSec
                },
                chapters = (merged + extra).sortedBy { it.idx },
                bookJson = updatedBook?.let { json.encodeToString(it) } ?: entry.bookJson,
                updatedAt = nowSec(),
            )
        }
        persist()
    }

    private suspend fun downloadChapter(key: String, owner: String, book: BookDetail, idx: Int) {
        try {
            val before = _entries.value[key]?.chapters?.firstOrNull { it.idx == idx } ?: return
            currentCoroutineContext().ensureActive()
            val info = fetchChapterInfoWithRetry(key, owner, book.id, idx)
            val fileName = sanitizeName(info.cacheKey.ifBlank { defaultFileName(idx) })
            val dir = bookDir(owner, book.id).apply { mkdirs() }
            val finalFile = File(dir, fileName)
            val partFile = File(dir, "$fileName.part")

            val versionChanged = before.cacheKey.isNotBlank() && before.cacheKey != info.cacheKey
            if (versionChanged && before.fileName.isNotBlank()) {
                File(dir, before.fileName).delete()
                File(dir, "${before.fileName}.part").delete()
            }
            val alreadySame = before.done &&
                before.fileName == fileName &&
                before.cacheKey == info.cacheKey &&
                finalFile.exists() &&
                finalFile.length() > 0 &&
                (info.bytes <= 0 || finalFile.length() == info.bytes)
            val partLen = if (partFile.exists()) partFile.length() else 0L
            updateChapter(key, idx) { old ->
                old.copy(
                    title = old.title.ifBlank { info.title.orEmpty() },
                    cacheKey = info.cacheKey,
                    fileName = fileName,
                    totalBytes = info.bytes.takeIf { it > 0 } ?: old.totalBytes,
                    durationSec = info.durationSec?.takeIf { it > 0 } ?: old.durationSec,
                    downloadedBytes = if (alreadySame) finalFile.length() else partLen,
                    done = alreadySame,
                    selected = true,
                    failed = false,
                    message = null,
                )
            }
            if (alreadySame) {
                persist()
                return
            }
            if (finalFile.exists() && finalFile.length() > 0) {
                // 没有版本标记但本地已存在完整文件时直接采用，否则删掉不完整残留。
                if (info.bytes > 0 && finalFile.length() == info.bytes) {
                    updateChapter(key, idx) { old ->
                        old.copy(done = true, downloadedBytes = finalFile.length(), totalBytes = finalFile.length())
                    }
                    persist()
                    return
                }
                finalFile.delete()
            }

            streamChapterAudioWithRetry(key, owner, book.id, idx, info, finalFile, partFile)
            val actual = finalFile.length()
            updateChapter(key, idx) { old ->
                old.copy(
                    done = true,
                    selected = true,
                    failed = false,
                    message = null,
                    cacheKey = info.cacheKey,
                    fileName = fileName,
                    totalBytes = actual,
                    downloadedBytes = actual,
                    durationSec = info.durationSec?.takeIf { it > 0 } ?: old.durationSec,
                )
            }
            persist()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: DownloadHttpException) {
            markChapterFailed(key, idx, error.message)
            if (error.fatal) throw FatalDownloadException(error.message)
        } catch (error: IOException) {
            throw FatalDownloadException(networkMessage(error))
        }
    }

    private suspend fun streamChapterAudioWithRetry(
        key: String,
        owner: String,
        bookId: Int,
        idx: Int,
        info: ChapterAudioOut,
        finalFile: File,
        partFile: File,
    ) {
        var attempt = 0
        while (true) {
            try {
                streamChapterAudio(key, owner, bookId, idx, info, finalFile, partFile)
                return
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: DownloadHttpException) {
                if (error.retryable && attempt == 0) {
                    attempt += 1
                    delay(1_000)
                    continue
                }
                throw error
            } catch (error: IOException) {
                if (attempt < 2) {
                    delay(if (attempt == 0) 1_000 else 3_000)
                    attempt += 1
                    continue
                }
                throw error
            }
        }
    }

    private suspend fun streamChapterAudio(
        key: String,
        owner: String,
        bookId: Int,
        idx: Int,
        info: ChapterAudioOut,
        finalFile: File,
        partFile: File,
    ) {
        finalFile.parentFile?.mkdirs()
        val url = auth.apiBaseUrl() + "books/$bookId/chapters/$idx/audio?download=1"
        var offset = if (partFile.exists()) partFile.length() else 0L
        var restarted = false
        while (true) {
            val builder = Request.Builder().url(url).header("Accept", "application/octet-stream")
            if (offset > 0) builder.header("Range", "bytes=$offset-")
            var needRestart = false
            val response = executeWithTicket(key, owner, bookId) { ticket ->
                builder.header("X-Download-Token", ticket).build()
            }
            response.use { resp ->
                if (resp.code == 416 && offset > 0 && !restarted) {
                    partFile.delete()
                    offset = 0L
                    restarted = true
                    needRestart = true
                    return@use
                }
                if (!resp.isSuccessful) {
                    throw parseFailure(resp, runCatching { resp.body?.string() }.getOrNull())
                }
                val body = resp.body ?: throw IOException("下载响应为空")
                val contentRange = resp.header("Content-Range")
                val rangeStart = contentRange
                    ?.substringAfter("bytes ", "")
                    ?.substringBefore("-")
                    ?.trim()
                    ?.toLongOrNull()
                val rangeTotal = contentRange
                    ?.substringAfterLast("/", "")
                    ?.trim()
                    ?.toLongOrNull()
                val isPartial = resp.code == 206
                if (isPartial && rangeStart != null && rangeStart != offset) {
                    partFile.delete()
                    offset = 0L
                    restarted = true
                    needRestart = true
                    return@use
                }
                val total = when {
                    rangeTotal != null && rangeTotal > 0 -> rangeTotal
                    !isPartial -> resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0 }
                        ?: info.bytes.coerceAtLeast(0L)
                    else -> info.bytes.coerceAtLeast(0L)
                }
                val append = isPartial && offset > 0
                val startOffset = if (append) offset else 0L
                val out = FileOutputStream(partFile, append)
                try {
                    val input = body.byteStream()
                    val buffer = ByteArray(64 * 1024)
                    var written = startOffset
                    var lastNotify = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        written += read
                        val now = System.currentTimeMillis()
                        if (now - lastNotify >= 300) {
                            lastNotify = now
                            updateChapter(key, idx) { state ->
                                if (state.done) {
                                    state
                                } else {
                                    state.copy(
                                        downloadedBytes = written,
                                        totalBytes = if (total > 0) total else state.totalBytes,
                                    )
                                }
                            }
                        }
                    }
                    out.flush()
                    if (total > 0 && written != total) {
                        throw IOException("下载不完整（$written/$total）")
                    }
                } finally {
                    runCatching { out.close() }
                }
            }
            if (needRestart) continue
            break
        }
        val actual = partFile.length()
        if (actual <= 0) throw IOException("下载内容为空")
        finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }
    }

    private suspend fun fetchManifest(bookId: Int): DownloadManifestOut {
        val url = auth.apiBaseUrl() + "books/$bookId/download-manifest"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        val response = client.newCall(request).await()
        response.use { resp ->
            if (!resp.isSuccessful) {
                throw parseFailure(resp, runCatching { resp.body?.string() }.getOrNull())
            }
            val text = resp.body?.string() ?: throw IOException("下载清单为空")
            return runCatching { json.decodeFromString<DownloadManifestOut>(text) }
                .getOrElse { throw IOException("下载清单解析失败") }
        }
    }

    private suspend fun ticketFor(key: String, bookId: Int, force: Boolean): String {
        val now = System.currentTimeMillis() / 1000
        val cached = tickets[key]
        if (!force && cached != null && cached.expiresAt > now + 60) return cached.token
        val url = auth.apiBaseUrl() + "books/$bookId/download-ticket"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .post(ByteArray(0).toRequestBody(null))
            .build()
        val response = client.newCall(request).await()
        response.use { resp ->
            if (!resp.isSuccessful) {
                val failure = parseFailure(resp, runCatching { resp.body?.string() }.getOrNull())
                throw FatalDownloadException(failure.message)
            }
            val text = resp.body?.string() ?: throw IOException("下载票据为空")
            val ticket = runCatching { json.decodeFromString<DownloadTicketOut>(text) }
                .getOrElse { throw IOException("下载票据解析失败") }
            if (ticket.token.isBlank()) throw IOException("下载票据为空")
            tickets[key] = TicketCache(ticket.token, ticket.expiresAt)
            return ticket.token
        }
    }

    /**
     * 用单本书下载票据发请求；票据过期/无效 401 时只刷新票据并重放一次。
     * 注意 downloadClient 不带 Authorization，避免携带无效票据时先触发 Bearer 刷新循环。
     */
    private suspend fun executeWithTicket(
        key: String,
        owner: String,
        bookId: Int,
        build: (ticket: String) -> Request,
    ): Response {
        var refreshed = false
        while (true) {
            val ticket = ticketFor(key, bookId, force = refreshed)
            val response = downloadClient.newCall(build(ticket)).await()
            if (response.code == 401 && !refreshed) {
                response.close()
                tickets.remove(key)
                refreshed = true
                continue
            }
            return response
        }
    }

    private suspend fun fetchChapterInfoWithRetry(
        key: String,
        owner: String,
        bookId: Int,
        idx: Int,
    ): ChapterAudioOut {
        var attempt = 0
        while (true) {
            try {
                return fetchChapterInfo(key, owner, bookId, idx)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: DownloadHttpException) {
                if (error.retryable && attempt == 0) {
                    attempt += 1
                    delay(1_000)
                    continue
                }
                throw error
            } catch (error: IOException) {
                if (attempt < 2) {
                    delay(if (attempt == 0) 1_000 else 3_000)
                    attempt += 1
                    continue
                }
                throw error
            }
        }
    }

    private suspend fun fetchChapterInfo(
        key: String,
        owner: String,
        bookId: Int,
        idx: Int,
    ): ChapterAudioOut {
        val url = auth.apiBaseUrl() + "books/$bookId/chapters/$idx/cache"
        val response = executeWithTicket(key, owner, bookId) { ticket ->
            Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("X-Download-Token", ticket)
                .post(ByteArray(0).toRequestBody("application/json".toMediaType()))
                .build()
        }
        response.use { resp ->
            if (!resp.isSuccessful) {
                throw parseFailure(resp, runCatching { resp.body?.string() }.getOrNull())
            }
            val text = resp.body?.string() ?: throw IOException("切片响应为空")
            return runCatching { json.decodeFromString<ChapterAudioOut>(text) }
                .getOrElse { throw IOException("切片响应解析失败") }
        }
    }

    private suspend fun downloadCover(owner: String, book: BookDetail, remoteCover: String) {
        val target = coverFile(owner, book.id)
        if (target.exists() && target.length() > 0) return
        val url = auth.absoluteUrl(remoteCover) ?: return
        val request = Request.Builder().url(url).build()
        val response = client.newCall(request).await()
        response.use { resp ->
            if (!resp.isSuccessful) return
            val body = resp.body ?: return
            val bytes = withContext(Dispatchers.IO) { body.bytes() }
            if (bytes.isEmpty()) return
            withContext(Dispatchers.IO) {
                target.parentFile?.mkdirs()
                val tmp = File(target.path + ".tmp")
                tmp.writeBytes(bytes)
                target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }
        }
        Unit
    }

    private fun updateChapter(
        key: String,
        idx: Int,
        transform: (DownloadChapterState) -> DownloadChapterState,
    ) {
        updateEntry(key) { entry ->
            entry.copy(
                chapters = entry.chapters.map { if (it.idx == idx) transform(it) else it },
                updatedAt = nowSec(),
            )
        }
    }

    private fun markChapterFailed(key: String, idx: Int, message: String) {
        updateChapter(key, idx) { ch ->
            ch.copy(failed = true, message = message, selected = true)
        }
        persist()
    }

    private fun updateEntry(key: String, transform: (DownloadEntry) -> DownloadEntry) {
        _entries.update { map ->
            val current = map[key] ?: return@update map
            map + (key to transform(current))
        }
    }

    private fun loadIndex() {
        var changed = false
        val loaded = mutableMapOf<String, DownloadEntry>()
        val raw = runCatching { if (indexFile.exists()) indexFile.readText() else null }.getOrNull()
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching { json.decodeFromString<List<DownloadEntry>>(raw) }.getOrNull().orEmpty()
            for (original in parsed) {
                var entry = original
                if (entry.chapters.isEmpty()) {
                    // 旧版「整轨下载」条目没有章节目录，直接丢弃并清理旧文件。
                    runCatching { bookDir(entry.owner, entry.bookId).deleteRecursively() }
                    changed = true
                    continue
                }
                if (entry.status == DownloadStatus.DOWNLOADING || entry.status == "pending") {
                    entry = entry.copy(status = DownloadStatus.PAUSED, message = "上次下载已中断")
                    changed = true
                }
                val dir = bookDir(entry.owner, entry.bookId)
                val fixed = entry.chapters.map { st ->
                    val finalFile = st.fileName.takeIf { it.isNotBlank() }?.let { File(dir, it) }
                    val partLen = st.fileName.takeIf { it.isNotBlank() }
                        ?.let { File(dir, "$it.part") }
                        ?.takeIf { it.exists() }
                        ?.length() ?: 0L
                    when {
                        st.done && finalFile != null && finalFile.exists() && finalFile.length() > 0 -> {
                            val len = finalFile.length()
                            if (st.downloadedBytes != len || st.totalBytes != len) {
                                changed = true
                                st.copy(downloadedBytes = len, totalBytes = len)
                            } else {
                                st
                            }
                        }
                        st.done -> {
                            changed = true
                            st.copy(
                                done = false,
                                selected = true,
                                failed = false,
                                message = "本地文件缺失，可重新下载",
                                downloadedBytes = partLen,
                            )
                        }
                        st.selected && st.failed -> st
                        st.selected -> {
                            if (partLen != st.downloadedBytes) {
                                changed = true
                                st.copy(downloadedBytes = partLen)
                            } else {
                                st
                            }
                        }
                        else -> st
                    }
                }
                if (fixed != entry.chapters) {
                    entry = entry.copy(chapters = fixed)
                    changed = true
                }
                val pending = entry.chapters.count { it.selected && !it.done && !it.failed }
                val failed = entry.chapters.any { it.selected && it.failed }
                val anyDone = entry.chapters.any { it.done }
                val status = when {
                    pending > 0 -> DownloadStatus.PAUSED
                    failed -> DownloadStatus.FAILED
                    anyDone -> DownloadStatus.DONE
                    else -> entry.status
                }
                if (status != entry.status) {
                    entry = entry.copy(status = status)
                    changed = true
                }
                if (pending > 0 && entry.message.isNullOrBlank()) {
                    entry = entry.copy(message = "上次下载已中断，可继续")
                    changed = true
                }
                loaded[keyFor(entry.bookId, entry.owner)] = entry
            }
        }
        _entries.value = loaded
        if (changed) persist()
    }

    private fun persist() {
        val snapshot = _entries.value.values.toList()
        synchronized(indexLock) {
            runCatching {
                root.mkdirs()
                val text = json.encodeToString(snapshot)
                val tmp = File(root, "index.json.tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(indexFile)) {
                    indexFile.writeText(text)
                    tmp.delete()
                }
            }
        }
    }

    private fun chaptersFromEntry(entry: DownloadEntry): List<Chapter> =
        entry.chapters.sortedBy { it.idx }.map { st ->
            Chapter(
                id = st.id.takeIf { it != 0 } ?: -(st.idx + 1),
                idx = st.idx,
                title = st.title,
                startSec = st.startSec,
                endSec = st.endSec,
                trackId = st.trackId,
            )
        }

    private fun ownerDir(owner: String): File =
        File(root, "u" + Integer.toHexString(owner.hashCode()))

    private fun bookDir(owner: String, bookId: Int): File =
        File(ownerDir(owner), "book-$bookId")

    private fun coverFile(owner: String, bookId: Int): File =
        File(bookDir(owner, bookId), "cover.img")

    private fun nowSec(): Long = System.currentTimeMillis() / 1000

    private fun defaultFileName(idx: Int): String = "${idx.toString().padStart(4, '0')}.m4a"

    private fun sanitizeName(name: String): String {
        val cleaned = name.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_')
        return cleaned.ifBlank { "chapter.m4a" }
    }

    private fun networkMessage(error: IOException): String {
        val reason = error.message?.takeIf { it.isNotBlank() }
        return if (reason != null) "网络连接失败：$reason" else "网络连接失败，请检查网络后重试"
    }

    private fun parseFailure(resp: Response, raw: String?): DownloadHttpException {
        var code = ""
        var message = ""
        if (!raw.isNullOrBlank()) {
            val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            if (root != null) {
                val errorObj = root["error"] as? JsonObject
                if (errorObj != null) {
                    code = errorObj["code"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    message = errorObj["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
                } else {
                    val detail = root["detail"]
                    if (detail is JsonObject) {
                        code = detail["code"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        message = detail["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    } else if (detail is JsonPrimitive && detail.isString) {
                        message = detail.content
                    }
                }
            }
        }
        val mapped = when (code) {
            "chapter_cache_disabled" -> "服务端未开启按章节离线缓存，请联系管理员"
            "ffmpeg_missing" -> "服务端缺少 ffmpeg，无法生成章节切片"
            "transcode_disabled" -> "该音频格式需要转码，但服务端已关闭转码"
            "chapter_empty" -> "该章时长为空，无法下载"
            "media_missing" -> "源音频文件不存在或已移动，请重新扫描书库"
            "chapter_not_found" -> "章节不存在，请刷新章节目录"
            "slice_failed" -> "服务端切片失败，请稍后重试"
            "library_missing" -> "书库不存在"
            else -> message.ifBlank { httpError(resp.code) }
        }
        val fatal = resp.code == 401 || resp.code == 403 || resp.code == 503 ||
            code == "chapter_cache_disabled" ||
            code == "ffmpeg_missing" ||
            code == "transcode_disabled"
        val retryable = code == "slice_failed" || resp.code == 502
        return DownloadHttpException(
            status = resp.code,
            code = code,
            message = mapped,
            fatal = fatal,
            retryable = retryable,
        )
    }

    private fun httpError(code: Int): String = when (code) {
        401 -> "下载票据或登录已过期，请重试"
        403 -> "当前账号无权下载这本书"
        404 -> "章节或音频文件不存在"
        409 -> "该章时长为空，无法下载"
        416 -> "下载片段越界，已从头重新下载"
        502 -> "服务端切片失败，请稍后重试"
        503 -> "服务端暂不支持按章节下载"
        else -> "下载失败（HTTP $code）"
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (continuation.isActive) {
                continuation.resume(response)
            } else {
                runCatching { response.close() }
            }
        }
    })
}
