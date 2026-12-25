package com.seerflix.tv.feature.iptv

import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.iptv.IptvAuthException
import com.seerflix.tv.core.iptv.IptvMetadataRepository
import com.seerflix.tv.core.iptv.IptvRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class IptvAccountCallbacks(
    val onResetProvider: () -> Unit,
    val onRebindPersonal: () -> Unit,
    val onSignedIn: () -> Unit
)

/** Manages Xtream sign-in form state, authentication, sign-out, and localized error mapping. */
internal class IptvAccountDelegate(
    private val repository: IptvRepository,
    private val metadata: IptvMetadataRepository,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<IptvUiState>,
    private val strings: () -> UiStrings,
    private val callbacks: IptvAccountCallbacks
) {
    fun updateServer(value: String) = state.update { it.copy(formServer = value, formError = null) }
    fun updateUsername(value: String) = state.update { it.copy(formUsername = value, formError = null) }
    fun updatePassword(value: String) = state.update { it.copy(formPassword = value, formError = null) }
    fun updateUserAgent(value: String) = state.update { it.copy(formUserAgent = value, formError = null) }
    fun showAccount(show: Boolean) = state.update { it.copy(showAccount = show) }

    fun setHideAdult(hide: Boolean) {
        scope.launch { repository.setHideAdult(hide) }
    }

    fun signIn() {
        val s = state.value
        if (s.signingIn) return
        state.update { it.copy(signingIn = true, formError = null) }
        scope.launch {
            val result = repository.signIn(s.formServer, s.formUsername, s.formPassword, s.formUserAgent)
            result.onSuccess {
                metadata.clear()
                callbacks.onResetProvider()
                callbacks.onRebindPersonal()
                state.update { it.copy(signingIn = false, signedIn = true, showAccount = false, formPassword = "") }
                callbacks.onSignedIn()
            }.onFailure { e ->
                state.update { it.copy(signingIn = false, formError = friendlyError(e)) }
            }
        }
    }

    fun signOut() {
        scope.launch {
            metadata.clear()
            callbacks.onResetProvider()
            repository.signOut()
            state.update { IptvUiState(accountChecked = true) }
        }
    }

    fun friendlyError(e: Throwable): String {
        val str = strings()
        val message = e.message.orEmpty()
        // The repository / client speak English; show their known messages in the profile's language.
        val known = when {
            message == "Wrong username or password" -> str.iptvErrWrongLogin
            message.startsWith("Subscription is ") ->
                str.iptvErrSubscription.format(message.removePrefix("Subscription is "))
            message.startsWith("Login rejected") ->
                str.iptvErrLoginRejected + message.removePrefix("Login rejected")
            message == "Enter the server address from your provider" -> str.iptvErrEnterServer
            message == "Enter your username and password" -> str.iptvErrEnterLogin
            message == "The server didn't answer like an Xtream Codes panel" -> str.iptvErrNotPanel
            message.startsWith("Not signed in") -> str.iptvErrNotSignedIn
            else -> null
        }
        return known ?: when (e) {
            is IptvAuthException -> str.iptvErrLoginRejected
            is IllegalArgumentException -> str.iptvErrCheckDetails
            is java.net.UnknownHostException -> str.iptvErrUnknownHost
            is java.net.SocketTimeoutException -> str.iptvErrTimeout
            is java.net.ConnectException -> str.iptvErrConnect
            is javax.net.ssl.SSLException -> str.iptvErrSsl
            else -> message.ifBlank { str.iptvErrGeneric }
        }
    }
}
