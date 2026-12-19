package com.echoshelf.app

import android.content.Context
import androidx.media3.datasource.HttpDataSource
import com.echoshelf.app.data.ApiErrorBody
import com.echoshelf.app.data.AuthStore
import com.echoshelf.app.data.Book
import com.echoshelf.app.data.BookDetail
import com.echoshelf.app.data.BookList
import com.echoshelf.app.data.Bookmark
import com.echoshelf.app.data.BookmarkCreate
import com.echoshelf.app.data.BookmarkUpdate
import com.echoshelf.app.data.Chapter
import com.echoshelf.app.data.CollectionBookCreate
import com.echoshelf.app.data.CollectionDetail
import com.echoshelf.app.data.CollectionName
import com.echoshelf.app.data.CollectionOut
import com.echoshelf.app.data.EchoShelfApi
import com.echoshelf.app.data.DownloadManager
import com.echoshelf.app.data.Health
import com.echoshelf.app.data.ListeningStats
import com.echoshelf.app.data.LocalProgress
import com.echoshelf.app.data.LoginRequest
import com.echoshelf.app.data.Prefs
import com.echoshelf.app.data.ProgressHistoryList
import com.echoshelf.app.data.ProgressOut
import com.echoshelf.app.data.ProgressPut
import com.echoshelf.app.data.ProgressResult
import com.echoshelf.app.data.RecentProgress
import com.echoshelf.app.data.RecentProgressList
import com.echoshelf.app.data.RefreshRequest
import com.echoshelf.app.data.SeriesOut
import com.echoshelf.app.data.TokenResponse
import com.echoshelf.app.player.BearerHttpDataSourceFactory
import com.echoshelf.app.player.PlayerController
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import retrofit2.HttpException
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

class ApiException(message: String) : Exception(message)

fun normalizeServer(raw: String): String {
    var value = raw.trim().trimEnd('/')
    if (value.isBlank()) return value
    if (!value.startsWith("http://") && !value.startsWith("https://")) {
        value = "http://$value"
    }
    return value
}

/** 手写依赖图：第一版继续不引入 Hilt/Room，减少构建变量；后续可平滑替换。 */
class AppGraph(context: Context) {
    private val appContext = context.applicationContext
    val auth = AuthStore(appContext)
    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val bareClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val client: OkHttpClient = bareClient.newBuilder()
        .addInterceptor(AuthInterceptor(auth))
        .authenticator(TokenAuthenticator(auth, bareClient, json))
        .build()

    /** 章节下载专用：不带 Authorization/Authenticator，只带 X-Download-Token；首字节切片可能较慢。 */
    private val downloadClient: OkHttpClient = bareClient.newBuilder()
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    val httpDataSourceFactory: HttpDataSource.Factory = BearerHttpDataSourceFactory(auth)

    val downloads = DownloadManager(appContext, auth, client, downloadClient, json)

    private val _offline = MutableStateFlow(false)
    val offline: StateFlow<Boolean> = _offline.asStateFlow()

    fun markOffline(value: Boolean) {
        _offline.value = value
    }

    @Volatile
    private var api: EchoShelfApi = createApi()

    val player = PlayerController(appContext, this)

    private fun createApi(): EchoShelfApi = Retrofit.Builder()
        .baseUrl(auth.apiBaseUrl())
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(EchoShelfApi::class.java)

    private fun currentApi(): EchoShelfApi = api

    private fun rebuildApi(): EchoShelfApi {
        val built = createApi()
        api = built
        return built
    }

    private suspend fun <T> call(block: suspend (EchoShelfApi) -> T): T {
        try {
            val result = block(currentApi())
            _offline.value = false
            return result
        } catch (error: HttpException) {
            throw ApiException(parseError(error))
        } catch (error: java.io.IOException) {
            _offline.value = true
            throw error
        }
    }

    private fun parseError(error: HttpException): String {
        val raw = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
        val parsed = raw?.let { runCatching { json.decodeFromString<ApiErrorBody>(it) }.getOrNull() }
        return parsed?.error?.message?.takeIf { it.isNotBlank() }
            ?: parsed?.detail?.takeIf { it.isNotBlank() }
            ?: when (error.code()) {
                401 -> "用户名或密码不正确"
                429 -> "尝试次数过多，请稍后再试"
                else -> "请求失败（HTTP ${error.code()}）"
            }
    }

    suspend fun login(server: String, username: String, password: String): TokenResponse {
        val normalized = normalizeServer(server)
        if (normalized.isBlank()) throw ApiException("请填写服务器地址")
        val previous = auth.serverUrl
        auth.serverUrl = normalized
        rebuildApi()
        return try {
            val response = call { api ->
                api.login(LoginRequest(username, password, auth.deviceInfo()))
            }
            auth.saveSession(response)
            // 新会话不再沿用上一个账号的本机播放进度缓存。
            _lastPlayed.value = null
            _localProgress.value = emptyMap()
            Prefs.lastPlayedJson = null
            Prefs.localProgressJson = null
            response
        } catch (error: Exception) {
            // 登录失败不能污染已保存的服务器地址。
            auth.serverUrl = previous
            rebuildApi()
            throw error
        }
    }

    suspend fun logout() {
        val refresh = auth.refreshToken
        if (refresh != null) {
            runCatching { call { it.logout(RefreshRequest(refresh)) } }
        }
        booksCache = null
        downloads.pauseActive()
        player.stop()
        _lastPlayed.value = null
        _localProgress.value = emptyMap()
        Prefs.lastPlayedJson = null
        Prefs.localProgressJson = null
        auth.clear()
    }

    private val _lastPlayed = MutableStateFlow<RecentProgress?>(null)
    val lastPlayed: StateFlow<RecentProgress?> = _lastPlayed.asStateFlow()

    private val _localProgress = MutableStateFlow<Map<Int, LocalProgress>>(emptyMap())
    val localProgress: StateFlow<Map<Int, LocalProgress>> = _localProgress.asStateFlow()

    init {
        // 冷启动先用本机缓存占位，播放 tab 不必等网络就能看到上次进度；
        // 随后 refreshLastPlayed() 再与服务端结果合并。
        if (auth.isLoggedIn) {
            val raw = Prefs.lastPlayedJson
            if (!raw.isNullOrBlank()) {
                _lastPlayed.value = runCatching {
                    json.decodeFromString<RecentProgress>(raw)
                }.getOrNull()
            }
            val rawProgress = Prefs.localProgressJson
            if (!rawProgress.isNullOrBlank()) {
                _localProgress.value = runCatching {
                    json.decodeFromString<Map<Int, LocalProgress>>(rawProgress)
                }.getOrDefault(emptyMap())
            }
        }
    }

    fun localProgressFor(bookId: Int): LocalProgress? = _localProgress.value[bookId]

    private fun persistLocalProgress() {
        Prefs.localProgressJson = runCatching {
            json.encodeToString(_localProgress.value)
        }.getOrNull()
    }

    private fun persistLastPlayed(item: RecentProgress?) {
        Prefs.lastPlayedJson = item?.let { runCatching { json.encodeToString(it) }.getOrNull() }
    }

    /** 从服务端拉取最近一次播放记录，并与本机缓存按更新时间合并，供播放页显示「继续播放」。 */
    suspend fun refreshLastPlayed() {
        val result = runCatching { call { it.recentProgress(limit = 1) }.items.firstOrNull() }
        result.onSuccess { remote ->
            val local = _lastPlayed.value
            val merged = when {
                remote == null -> null
                local != null && local.updatedAt > remote.updatedAt -> local
                else -> remote
            }
            _lastPlayed.value = merged
            if (merged != local) persistLastPlayed(merged)
        }
        // 请求失败时保留本机缓存，不把卡片清掉。
    }

    /**
     * 本机记录正在播放/刚停止的进度，用于划掉 app 重进后立即展示并继续。
     * [updatedAt] 为服务端返回的更新时间，缺省用本机当前秒。
     */
    fun rememberPlayback(
        book: BookDetail,
        positionSec: Double,
        totalDurationSec: Double,
        finished: Boolean = false,
        updatedAt: Long = 0L,
    ) {
        if (finished) {
            val current = _lastPlayed.value
            if (current == null || current.bookId == book.id) {
                _lastPlayed.value = null
                persistLastPlayed(null)
            }
            if (_localProgress.value.containsKey(book.id)) {
                _localProgress.value = _localProgress.value - book.id
                persistLocalProgress()
            }
            return
        }
        val total = totalDurationSec.coerceAtLeast(book.totalDurationSec).coerceAtLeast(0.0)
        val pos = positionSec.coerceAtLeast(0.0).let { if (total > 0) it.coerceAtMost(total) else it }
        val percent = if (total > 0) (pos / total * 100.0).coerceIn(0.0, 100.0) else 0.0
        val stamp = if (updatedAt > 0) updatedAt else System.currentTimeMillis() / 1000
        val item = RecentProgress(
            bookId = book.id,
            title = book.title,
            author = book.author,
            coverUrl = book.coverUrl,
            positionSec = pos,
            totalDurationSec = total,
            percent = percent,
            updatedAt = stamp,
            deviceId = auth.deviceId,
        )
        _lastPlayed.value = item
        persistLastPlayed(item)
        _localProgress.value = _localProgress.value + (
            book.id to LocalProgress(
                positionSec = pos,
                percent = percent,
                updatedAt = stamp,
            )
            )
        persistLocalProgress()
    }

    private var booksCache: List<Book>? = null

    /** 书库列表：自动翻页拿全，首页/书架/搜索共用同一份缓存。 */
    suspend fun books(force: Boolean = false): List<Book> {
        if (!force && booksCache != null) return booksCache!!
        val all = mutableListOf<Book>()
        var page = 1
        var total = Int.MAX_VALUE
        while (all.size < total && page <= 50) {
            val chunk = call { it.books(page = page, pageSize = 100) }
            all += chunk.items
            total = chunk.total
            if (chunk.items.isEmpty() || chunk.items.size < 100) break
            page += 1
        }
        booksCache = all
        return all
    }

    fun invalidateBooks() {
        booksCache = null
    }

    suspend fun searchBooks(query: String, limit: Int = 50): BookList =
        call { it.books(q = query, page = 1, pageSize = limit) }

    suspend fun series(): List<SeriesOut> = call { it.series() }.items

    suspend fun collections(bookId: Int? = null): List<CollectionOut> =
        call { it.collections(bookId) }.items

    suspend fun collection(id: Int): CollectionDetail = call { it.collection(id) }

    suspend fun createCollection(name: String): CollectionOut =
        call { it.createCollection(CollectionName(name)) }

    suspend fun updateCollection(id: Int, name: String): CollectionOut =
        call { it.updateCollection(id, CollectionName(name)) }

    suspend fun deleteCollection(id: Int) = call { it.deleteCollection(id) }

    suspend fun addBookToCollection(collectionId: Int, bookId: Int): CollectionOut =
        call { it.addBookToCollection(collectionId, CollectionBookCreate(bookId)) }

    suspend fun removeBookFromCollection(collectionId: Int, bookId: Int) =
        call { it.removeBookFromCollection(collectionId, bookId) }

    suspend fun book(id: Int): BookDetail = call { it.book(id) }

    /** 至少下载了一章的书直接读本地元数据，断网也能打开详情/播放；否则走服务端。 */
    suspend fun bookForOffline(id: Int): BookDetail {
        downloads.localBook(id)?.let { return it }
        return call { it.book(id) }
    }

    suspend fun chaptersAll(bookId: Int): List<Chapter> {
        val all = mutableListOf<Chapter>()
        var page = 1
        var total = Int.MAX_VALUE
        while (all.size < total && page <= 50) {
            val chunk = call { it.chapters(bookId, page = page, pageSize = 500) }
            all += chunk.items
            total = chunk.total
            if (chunk.items.isEmpty() || chunk.items.size < 500) break
            page += 1
        }
        return all
    }

    suspend fun progress(bookId: Int): ProgressOut = call { it.progress(bookId) }

    suspend fun progressHistory(bookId: Int): ProgressHistoryList = call { it.progressHistory(bookId) }

    suspend fun recentProgress(limit: Int = 10): RecentProgressList = call { it.recentProgress(limit) }

    suspend fun health(): Health = call { it.health() }

    suspend fun stats(days: Int = 7): ListeningStats = call { it.stats(days) }

    suspend fun bookmarks(bookId: Int): List<Bookmark> = call { it.bookmarks(bookId) }

    suspend fun createBookmark(
        bookId: Int,
        positionSec: Double,
        trackId: Int?,
        note: String?,
    ): Bookmark = call { it.createBookmark(bookId, BookmarkCreate(positionSec, trackId, note)) }

    suspend fun updateBookmark(bookmarkId: Int, note: String?): Bookmark =
        call { it.updateBookmark(bookmarkId, BookmarkUpdate(note)) }

    suspend fun deleteBookmark(bookmarkId: Int) = call { it.deleteBookmark(bookmarkId) }

    private val progressClock = java.util.concurrent.atomic.AtomicLong(0)

    /** 同一秒内多次上报时递增时间戳，避免服务端按「时间戳不新于旧值」直接拒绝。 */
    private fun nextProgressTimestamp(): Long {
        val now = System.currentTimeMillis() / 1000
        return progressClock.updateAndGet { previous -> if (now > previous) now else previous + 1 }
    }

    suspend fun putProgress(
        bookId: Int,
        positionSec: Double,
        rate: Double,
        finished: Boolean = false,
        explicitSeek: Boolean = false,
        trackId: Int? = null,
    ): ProgressResult = call { api ->
        api.putProgress(
            bookId,
            ProgressPut(
                positionSec = positionSec,
                playbackRate = rate,
                deviceId = auth.deviceId,
                clientUpdatedAt = nextProgressTimestamp(),
                explicitSeek = explicitSeek,
                finished = finished,
                trackId = trackId,
            ),
        )
    }
}

private class AuthInterceptor(private val auth: AuthStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = auth.accessToken
        val request = if (token.isNullOrBlank()) {
            chain.request()
        } else {
            chain.request().newBuilder().header("Authorization", "Bearer $token").build()
        }
        return chain.proceed(request)
    }
}

private class TokenAuthenticator(
    private val auth: AuthStore,
    private val bareClient: OkHttpClient,
    private val json: Json,
) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.request.header("Authorization") == null) return null
        synchronized(this) {
            val failedToken = response.request.header("Authorization")?.removePrefix("Bearer ")
            val latest = auth.accessToken
            if (!latest.isNullOrBlank() && latest != failedToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $latest")
                    .build()
            }
            val refresh = auth.refreshToken ?: return null
            val body = json.encodeToString(RefreshRequest(refresh))
                .toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url(auth.apiBaseUrl() + "auth/refresh")
                .post(body)
                .build()
            val token = runCatching {
                bareClient.newCall(request).execute().use { refreshResponse ->
                    if (!refreshResponse.isSuccessful) return null
                    val parsed = json.decodeFromString<TokenResponse>(refreshResponse.body!!.string())
                    auth.saveSession(parsed)
                    parsed.accessToken
                }
            }.getOrNull() ?: run {
                auth.clear()
                null
            } ?: return null
            return response.request.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        }
    }
}
