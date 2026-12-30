package com.parth.technews

import com.parth.technews.account.Reader
import com.parth.technews.data.Feedback
import com.parth.technews.data.Help
import com.parth.technews.data.HelpException
import com.parth.technews.data.HelpProblem
import com.parth.technews.data.Settings
import com.parth.technews.data.Story
import com.parth.technews.data.helpProblem
import com.parth.technews.ui.Asked
import com.parth.technews.ui.HelpAction
import com.parth.technews.ui.HelpViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HelpTest {
    private class FakeHelp : Help {
        override val available = true
        var problem: HelpProblem? = null
        var wait: CompletableDeferred<Unit>? = null
        val questions = mutableListOf<String>()
        val kept = mutableListOf<Feedback>()
        private suspend fun work() { wait?.await(); problem?.let { throw HelpException(it) } }
        override suspend fun ask(story: Story, question: String): String { questions += question; work(); return "Answer to $question" }
        override suspend fun send(text: String, story: Story?, app: String) { work(); kept += Feedback(kept.size + 1L, "", text, story?.headline, app) }
        override suspend fun feedback(token: String): List<Feedback> { work(); return kept.reversed() }
        override suspend fun remove(token: String, id: Long) { work(); kept.removeAll { it.id == id } }
    }

    private val help = FakeHelp()
    private val settings = Settings(MemoryStore())
    private val account = FakeAccount("ann")
    private val story = Story("1", "Headline", "S", "W", "AI", "A", "https://a.com/1", "2026-12-28T10:00:00+00:00")
    private lateinit var model: HelpViewModel

    @Before fun start() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        model = HelpViewModel(help, account, settings)
    }

    @After fun stop() = Dispatchers.resetMain()

    @Test fun `each refusal has its own meaning`() {
        assertEquals(HelpProblem.StoryGone, helpProblem(404, """{"error":"gone"}"""))
        assertEquals(HelpProblem.MyLimit, helpProblem(429, """{"error":"yours"}"""))
        assertEquals(HelpProblem.EveryonesLimit, helpProblem(429, """{"error":"everyone"}"""))
        assertEquals(HelpProblem.Offline, helpProblem(503, ""))
    }

    @Test fun `an answer arrives under its question, one at a time`() = runTest {
        help.wait = CompletableDeferred()
        model.onAction(HelpAction.Ask(story, " Why? "))
        assertEquals(listOf(Asked("1", "Why?")), model.state.value.asked)
        model.onAction(HelpAction.Ask(story, "And now?"))
        model.onAction(HelpAction.Ask(story, "  "))
        assertEquals("nothing else is asked while one is waiting", listOf("Why?"), help.questions)
        help.wait!!.complete(Unit)
        assertEquals(listOf(Asked("1", "Why?", "Answer to Why?")), model.state.value.asked)
    }

    @Test fun `trying again replaces the failed question`() = runTest {
        help.problem = HelpProblem.Offline
        model.onAction(HelpAction.Ask(story, "Why?"))
        assertEquals(R.string.ask_failed, model.state.value.asked.single().problem)
        help.problem = null
        model.onAction(HelpAction.Ask(story, "Why?"))
        assertEquals(Asked("1", "Why?", "Answer to Why?"), model.state.value.asked.single())
    }

    @Test fun `feedback names the story, and a failure keeps the sheet open`() = runTest {
        help.problem = HelpProblem.Offline
        model.onAction(HelpAction.Send("Wrong date", story))
        assertEquals(R.string.feedback_failed, model.state.value.sendProblem)
        help.problem = null
        model.onAction(HelpAction.Send("Wrong date", story))
        model.sent.first()
        assertEquals("Wrong date" to "Headline", help.kept.single().let { it.text to it.headline })
        assertNull(model.state.value.sendProblem)
        assertFalse(model.state.value.sending)
    }

    @Test fun `only the owner is shown what readers wrote`() = runTest {
        assertFalse(model.state.value.owner)
        account.reader.value = Reader(BuildConfig.OWNER, null, null)
        assertTrue(model.state.value.owner)
    }

    @Test fun `reading feedback marks it as seen, and removing one keeps the rest`() = runTest {
        help.kept += listOf(Feedback(1, "", "One"), Feedback(2, "", "Two"))
        model.onAction(HelpAction.LoadFeedback)
        assertEquals(listOf(2L, 1L), model.state.value.feedback?.map { it.id })
        assertEquals(2L, settings.feedbackSeen.first())
        model.onAction(HelpAction.Remove(2))
        assertEquals(listOf(1L), model.state.value.feedback?.map { it.id })
        assertEquals("an older one can't undo that", 2L, settings.feedbackSeen.first())
        help.problem = HelpProblem.Offline
        model.onAction(HelpAction.LoadFeedback)
        assertTrue(model.state.value.loadFailed)
        assertEquals("the old list stays", 1, model.state.value.feedback?.size)
    }
}
