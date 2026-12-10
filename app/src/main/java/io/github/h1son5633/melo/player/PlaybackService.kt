package io.github.h1son5633.melo.player

import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject lateinit var controller: PlayerController

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        // 先以前台服务形式站住（startForegroundService 的 5 秒约束），随后由 Media3 通知接管内容。
        val channel = android.app.NotificationChannel(
            "melo_playback", getString(io.github.h1son5633.melo.R.string.playback_channel),
            android.app.NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(android.app.NotificationManager::class.java).createNotificationChannel(channel)
        val notification = android.app.Notification.Builder(this, "melo_playback")
            .setContentTitle("Melo")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
        startForeground(1001, notification)
        mediaSession = MediaSession.Builder(this, controller.playerPublic).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player != null && !player.playWhenReady) stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        mediaSession?.run { player.pause(); release() }
        mediaSession = null
        super.onDestroy()
    }
}
