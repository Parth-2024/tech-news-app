package com.parth.technews

import com.parth.technews.account.FirestoreCloud
import com.parth.technews.account.Pass
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** The app's own requests against a local copy of Firestore with firebase/firestore.rules. Runs in the "Account storage" workflow. */
class CloudRulesTest {
    private val host = System.getenv("FIRESTORE_EMULATOR_HOST")
    private val cloud = FirestoreCloud("http://$host/v1", PROJECT)
    private val ann = pass("ann" + System.nanoTime())
    private val bob = pass("bob" + System.nanoTime())

    @Before fun onlyWithTheLocalCopy() = assumeTrue(host != null)

    /** The local copy takes unsigned tokens. */
    private fun pass(id: String): Pass {
        fun part(json: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
        val now = System.currentTimeMillis() / 1000
        val token = part("""{"alg":"none","typ":"JWT"}""") + "." +
            part("""{"iss":"https://securetoken.google.com/$PROJECT","aud":"$PROJECT","sub":"$id","user_id":"$id","iat":$now,"exp":${now + 3600}}""") + "."
        return Pass(id, token)
    }

    private suspend fun refused(block: suspend () -> Unit) {
        try {
            block()
        } catch (_: IOException) {
            return
        }
        fail("should have been refused")
    }

    @Test fun `a reader keeps, reads and changes their own things`() = runTest {
        assertNull(cloud.read(ann))
        val stories = (1..450).associate { "s$it" to "{\"id\":\"s$it\"}" }
        assertTrue(cloud.write(ann, "one", null, stories, emptyList()))
        assertFalse("someone else wrote first", cloud.write(ann, "two", null, emptyMap(), emptyList()))
        val first = cloud.read(ann)!!
        assertEquals("one", first.text)
        assertEquals(stories, cloud.stories(ann, stories.keys + "gone"))
        assertTrue(cloud.write(ann, "two", first.version, emptyMap(), stories.keys.drop(5)))
        assertFalse("an old version", cloud.write(ann, "three", first.version, emptyMap(), emptyList()))
        assertEquals(5, cloud.stories(ann, stories.keys).size)
    }

    @Test fun `deleting leaves nothing, also stories the account's text doesn't name`() = runTest {
        cloud.write(ann, "one", null, (1..350).associate { "s$it" to "{}" }, emptyList())
        cloud.write(bob, "bob's", null, mapOf("b" to "{}"), emptyList())
        cloud.erase(ann)
        assertNull(cloud.read(ann))
        assertTrue(cloud.stories(ann, (1..350).map { "s$it" }).isEmpty())
        assertNotNull("others keep theirs", cloud.read(bob))
        cloud.erase(ann)
    }

    @Test fun `nobody reaches another reader's things`() = runTest {
        cloud.write(ann, "one", null, mapOf("s" to "{}"), emptyList())
        for (stranger in listOf(Pass(ann.reader, bob.token), Pass(ann.reader, "nonsense"))) {
            refused { cloud.read(stranger) }
            refused { cloud.stories(stranger, listOf("s")) }
            refused { cloud.write(stranger, "mine now", null, emptyMap(), emptyList()) }
            refused { cloud.erase(stranger) }
        }
        assertEquals("one", cloud.read(ann)!!.text)
        assertEquals(1, cloud.stories(ann, listOf("s")).size)
    }

    @Test fun `too much text is refused`() = runTest {
        refused { cloud.write(ann, "x".repeat(100_000), null, emptyMap(), emptyList()) }
    }

    private companion object {
        const val PROJECT = "demo-tech-news"
    }
}
