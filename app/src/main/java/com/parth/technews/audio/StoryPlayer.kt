package com.parth.technews.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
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
import com.parth.technews.data.Edition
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

/** What is being read aloud. [id] is a story's id or an edition's headlinesId. */
data class Listening(val id: String, val playing: Boolean, val loading: Boolean, val queue: Queue? = null)

/** Stories being read in a row. [key] says which ones, and [title] is the headline of the story that is on, number [number]. */
data class Queue(val key: String, val title: String, val number: Int, val count: Int, val speed: Float)

/** Starts, pauses and restarts recordings in [ListenService]. Plays one recording, or an edition's stories in a row. Call it on the main thread. */
@Singleton
class StoryPlayer @Inject constructor(@ApplicationContext private val context: Context) {
    private val now = MutableStateFlow<Listening?>(null)
    private val problems = Channel<Unit>(Channel.CONFLATED)
    private var queueKey: String? = null
    private var connection: ListenableFuture<MediaController>? = null

    val listening: StateFlow<Listening?> = now.asStateFlow()

    /** One item each time a recording can't be played. */
    val failed = problems.receiveAsFlow()

    /** Plays [story], or pauses or resumes it if it's the current one. If it's in the row being read, skips to it. */
    fun toggle(story: Story) {
        if (queueKey == null || now.value == null) return toggle(story.id, story.headline, PhonePhotos.recording(context, story), story.image?.toUri())
        if (now.value?.id == story.id) return playOrPause()
        control { player ->
            val index = (0 until player.mediaItemCount).find { player.getMediaItemAt(it).mediaId == story.id }
            if (index == null) start(story.id, story.headline, PhonePhotos.recording(context, story) ?: return@control, story.image?.toUri())
            else {
                player.seekToDefaultPosition(index)
                player.play()
            }
        }
    }

    /** Reads [stories] one after another, or pauses or resumes if [key] is already on. */
    fun toggleAll(key: String, stories: List<Story>, speed: Float) {
        if (queueKey == key && now.value != null) return playOrPause()
        val items = stories.mapNotNull { story -> PhonePhotos.recording(context, story)?.let { item(story.id, story.headline, it, story.image?.toUri()) } }
        if (items.isNotEmpty()) start(items, key, stories.first().headline, speed)
    }

    fun playOrPause() = control { if (it.playWhenReady) it.pause() else it.play() }

    fun next() = control { it.seekToNextMediaItem() }

    /** Back to the start of this story, or to the one before if it has only just begun. */
    fun previous() = control { it.seekToPrevious() }

    fun setSpeed(speed: Float) = control { it.setPlaybackSpeed(speed) }

    fun stop() = control { it.clearMediaItems() }

    /** The same for the headlines of [edition]. */
    fun toggle(edition: Edition) =
        toggle(edition.headlinesId, context.getString(R.string.headlines_title), edition.headlinesAudio?.toUri(), null)

    private fun toggle(id: String, title: String, recording: Uri?, picture: Uri?) {
        if (now.value?.id != id) return start(id, title, recording ?: return, picture)
        playOrPause()
    }

    fun restart() = control {
        it.seekTo(0)
        it.play()
    }

    private fun start(id: String, title: String, recording: Uri, picture: Uri?) = start(listOf(item(id, title, recording, picture)), null, title, 1f)

    private fun start(items: List<MediaItem>, key: String?, title: String, speed: Float) {
        queueKey = key
        now.value = Listening(items[0].mediaId, playing = true, loading = true, key?.let { Queue(it, title, 1, items.size, speed) })
        control {
            it.setMediaItems(items)
            it.setPlaybackSpeed(speed)
            it.prepare()
            it.play()
        }
    }

    private fun item(id: String, title: String, recording: Uri, picture: Uri?): MediaItem {
        val about = MediaMetadata.Builder().setTitle(title).setArtist(context.getString(R.string.app_name)).setArtworkUri(picture).build()
        val request = MediaItem.RequestMetadata.Builder().setMediaUri(recording).build()
        return MediaItem.Builder().setMediaId(id).setMediaMetadata(about).setRequestMetadata(request).build()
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
                item == null || player.playbackState == Player.STATE_ENDED || player.playerError?.let(player::canSkip) == false -> null
                else -> Listening(item.mediaId, player.playWhenReady, player.playbackState != Player.STATE_READY, queueKey?.let {
                    Queue(it, item.mediaMetadata.title?.toString().orEmpty(), player.currentMediaItemIndex + 1, player.mediaItemCount, player.playbackParameters.speed)
                })
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val player = connection?.get()
            if (player?.canSkip(error) == true) return  // the service goes on with the next story
            fail()
            player?.clearMediaItems()
        }
    }
}
