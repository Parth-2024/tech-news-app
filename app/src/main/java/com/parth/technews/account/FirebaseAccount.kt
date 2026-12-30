package com.parth.technews.account

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.GoogleAuthProvider
import com.parth.technews.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

/** Accounts from Firebase Authentication, with Google as the only way in. */
@Singleton
class FirebaseAccount @Inject constructor(@ApplicationContext context: Context) : Account {
    override val available = BuildConfig.FIREBASE_PROJECT.isNotEmpty()

    private val auth: FirebaseAuth? = if (!available) null else FirebaseAuth.getInstance(
        FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder().setProjectId(BuildConfig.FIREBASE_PROJECT).setApplicationId(BuildConfig.FIREBASE_APP).setApiKey(BuildConfig.FIREBASE_KEY).build(),
        )
    )
    private val now = MutableStateFlow(current())
    override val reader: StateFlow<Reader?> = now

    init {
        auth?.addAuthStateListener { now.value = current() }
    }

    private fun current(): Reader? = auth?.currentUser?.let { Reader(it.uid, it.displayName, it.email) }

    override suspend fun signIn(googleToken: String) {
        network { auth?.signInWithCredential(GoogleAuthProvider.getCredential(googleToken, null))?.await() }
    }

    override fun signOut() {
        auth?.signOut()
    }

    override suspend fun pass(): Pass? {
        val user = auth?.currentUser ?: return null
        val token = network { user.getIdToken(false).await().token } ?: return null
        return Pass(user.uid, token)
    }

    override suspend fun confirm(googleToken: String) {
        network { auth?.currentUser?.reauthenticate(GoogleAuthProvider.getCredential(googleToken, null))?.await() }
    }

    override suspend fun delete() {
        network { auth?.currentUser?.delete()?.await() }
    }

    private suspend fun <T> network(block: suspend () -> T): T = try {
        block()
    } catch (error: FirebaseNetworkException) {
        throw IOException(error)
    } catch (_: FirebaseAuthInvalidUserException) {
        throw AccountGoneException()
    } catch (error: FirebaseException) {
        throw IOException(error)
    }
}
