package com.parth.technews.work

import com.parth.technews.account.Account
import com.parth.technews.account.AccountGoneException
import com.parth.technews.data.Help
import com.parth.technews.data.HelpException
import com.parth.technews.data.Settings
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** Tells the owner of feedback they have not heard of yet. On everyone else's phone it does nothing. */
class ReaderFeedback @Inject constructor(private val account: Account, private val help: Help, private val settings: Settings, private val notifier: Notifier) {
    suspend fun check() {
        if (!help.available || account.reader.value?.owner != true) return
        val list = try {
            help.feedback(account.pass()?.token ?: return)
        } catch (_: HelpException) {
            return
        } catch (_: IOException) {
            return
        } catch (_: AccountGoneException) {
            return
        }
        val seen = settings.feedbackSeen.first()
        val new = list.filter { it.id > seen }
        val latest = new.maxByOrNull { it.id } ?: return
        notifier.tellOfFeedback(new.size, latest.text)
        settings.setFeedbackSeen(latest.id)
    }
}
