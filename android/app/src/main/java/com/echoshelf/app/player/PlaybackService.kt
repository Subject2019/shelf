package com.echoshelf.app.player

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.echoshelf.app.ShelfApp

/** 后台播放：MediaSessionService + ExoPlayer，系统媒体通知由 media3 托管。 */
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
        session = MediaSession.Builder(this, exoPlayer).build()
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
