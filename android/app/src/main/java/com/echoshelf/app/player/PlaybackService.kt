package com.echoshelf.app.player

import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.echoshelf.app.ShelfApp

/** 后台播放：MediaSessionService + ExoPlayer，系统媒体通知由 media3 托管。 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val graph = (applicationContext as ShelfApp).graph
        // 本地下载文件走 file://，远端流走带鉴权的 HTTP；DefaultDataSource 按 scheme 分流。
        val dataSourceFactory = DefaultDataSource.Factory(this, graph.httpDataSourceFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(dataSourceFactory)
        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        player = exoPlayer
        // 状态栏/锁屏封面由 MediaSession 用 BitmapLoader 按 artworkUri 拉取；
        // 后端封面接口需要 Bearer 鉴权，media3 默认的 DataSourceBitmapLoader 不带鉴权头会 401，
        // 这里改用与音频流相同的带鉴权 DataSource（本地 file:// 封面走 DefaultDataSource 的 file 分支）。
        val bitmapLoader = DataSourceBitmapLoader(
            DataSourceBitmapLoader.DEFAULT_EXECUTOR_SERVICE.get(),
            dataSourceFactory,
        )
        session = MediaSession.Builder(this, exoPlayer)
            .setBitmapLoader(bitmapLoader)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.release()
        session = null
        player?.release()
        player = null
        super.onDestroy()
    }

    // 从最近任务划掉视为停止收听：先同步当前位置，再停止播放并结束服务。
    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val graph = (applicationContext as ShelfApp).graph
        graph.player.flushAndStopAsync { stopSelf() }
    }
}
