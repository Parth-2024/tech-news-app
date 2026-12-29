package com.parth.technews.audio

import android.app.PendingIntent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.parth.technews.MainActivity

/** Whether only this recording is missing and another follows. Without a connection, the next would fail too. */
fun Player.canSkip(error: PlaybackException): Boolean =
    hasNextMediaItem() && error.errorCode in listOf(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)

/** Plays recordings, also with the screen off. Android shows its media controls for it. */
class ListenService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val speech = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build()
        // Pauses for calls, and when headphones are pulled out.
        val player = ExoPlayer.Builder(this).setAudioAttributes(speech, true).setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK).build()
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                // At the end, let the controls go away.
                if (state == Player.STATE_ENDED) player.clearMediaItems()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!player.canSkip(error)) return
                player.seekToNextMediaItem()
                player.prepare()
            }
        })
        val open = PendingIntent.getActivity(this, 1, MainActivity.open(this), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, player).setSessionActivity(open).setCallback(Requests).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /** An item's address is not sent along by default, so [StoryPlayer] puts it in the request. */
    private object Requests : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { it.buildUpon().setUri(it.requestMetadata.mediaUri).build() })
    }
}
