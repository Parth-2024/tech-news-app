package com.parth.technews.audio

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.parth.technews.R
import com.parth.technews.data.PhonePhotos
import com.parth.technews.data.Story
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ExecutionException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/** The story being read aloud. */
data class Listening(val storyId: String, val playing: Boolean, val loading: Boolean)

/** Starts, pauses and restarts recordings in [ListenService]. One story plays at a time. Call it on the main thread. */
@Singleton
class StoryPlayer @Inject constructor(@ApplicationContext private val context: Context) {
    private val now = MutableStateFlow<Listening?>(null)
    private val problems = Channel<Unit>(Channel.CONFLATED)
    private var connection: ListenableFuture<MediaController>? = null

    val listening: StateFlow<Listening?> = now.asStateFlow()

    /** One item each time a recording can't be played. */
    val failed = problems.receiveAsFlow()

    /** Plays [story], or pauses or resumes it if it's the current one. */
    fun toggle(story: Story) {
        if (now.value?.storyId != story.id) return start(story)
        control { if (it.playWhenReady) it.pause() else it.play() }
    }

    fun restart() = control {
        it.seekTo(0)
        it.play()
    }

    private fun start(story: Story) {
        val recording = PhonePhotos.recording(context, story) ?: return
        now.value = Listening(story.id, playing = true, loading = true)
        val about = MediaMetadata.Builder().setTitle(story.headline).setArtist(context.getString(R.string.app_name)).setArtworkUri(story.image?.toUri()).build()
        val request = MediaItem.RequestMetadata.Builder().setMediaUri(recording).build()
        control {
            it.setMediaItem(MediaItem.Builder().setMediaId(story.id).setMediaMetadata(about).setRequestMetadata(request).build())
            it.prepare()
            it.play()
        }
    }

    private fun control(command: (MediaController) -> Unit) {
        val current = connection ?: MediaController.Builder(context, SessionToken(context, ComponentName(context, ListenService::class.java)))
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    connection = null
                    now.value = null
                }
            }).buildAsync().also { connection = it }
        current.addListener({
            try {
                val controller = current.get()
                // Adding the same listener again has no effect.
                controller.addListener(events)
                command(controller)
            } catch (_: ExecutionException) {
                connection = null
                fail()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun fail() {
        now.value = null
        problems.trySend(Unit)
    }

    private val events = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            val item = player.currentMediaItem
            now.value = when {
                item == null || player.playbackState == Player.STATE_ENDED || player.playerError != null -> null
                else -> Listening(item.mediaId, player.playWhenReady, player.playbackState != Player.STATE_READY)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            fail()
            connection?.get()?.clearMediaItems()
        }
    }
}
