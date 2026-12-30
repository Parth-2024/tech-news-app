package com.parth.technews.account

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.parth.technews.BuildConfig
import java.io.IOException

/** Opens Google's own sign-in window over [activity]. Returns its token, or null if the reader closed it. */
suspend fun askGoogle(activity: Context): String? = try {
    val request = GetCredentialRequest(listOf(GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_CLIENT).build()))
    val answer = CredentialManager.create(activity).getCredential(activity, request).credential
    if (answer !is CustomCredential || answer.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) throw IOException("not a Google account")
    GoogleIdTokenCredential.createFrom(answer.data).idToken
} catch (_: GetCredentialCancellationException) {
    null
} catch (error: GetCredentialException) {
    throw IOException(error)
} catch (error: GoogleIdTokenParsingException) {
    throw IOException(error)
}
