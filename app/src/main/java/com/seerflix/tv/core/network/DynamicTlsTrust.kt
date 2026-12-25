package com.seerflix.tv.core.network

import android.net.http.X509TrustManagerExtensions
import okhttp3.OkHttpClient
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Per-server "trust self-signed certificates": the platform's checks apply everywhere, and a host
 * with the toggle on may instead show the certificate remembered for it (see [TlsPinStore]).
 */
internal fun OkHttpClient.Builder.applyDynamicSelfSignedTrust(prefs: SessionPreferences): OkHttpClient.Builder {
    val systemDefaultTm: X509TrustManager? = runCatching {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(null as KeyStore?)
        tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
    }.getOrNull()

    // If the platform trust manager could not be loaded, fail closed instead of silently
    // trusting every certificate while the self-signed toggle is OFF.
    fun platformTm(): X509TrustManager = systemDefaultTm
        ?: throw CertificateException("System trust store unavailable")

    // "Trust self-signed certificates" is per server, but X509TrustManager is not told the host.
    // While at least one server has the toggle on, capture the handshake's real authType on the
    // connection thread and defer chain validation to hostnameVerifier (which runs synchronously on
    // the same thread right after handshake and knows the host). Using a ThreadLocal avoids sticky
    // global state once all self-signed toggles are turned off and preserves the true TLS authType.
    val deferredAuthType = ThreadLocal<String?>()

    val delegatingTm = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
            platformTm().checkClientTrusted(chain, authType)
        }

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            if (prefs.anySelfSignedTrusted) {
                deferredAuthType.set(authType.ifBlank { "RSA" })
            } else {
                deferredAuthType.remove()
                platformTm().checkServerTrusted(chain, authType)
            }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> =
            systemDefaultTm?.acceptedIssuers ?: emptyArray()
    }

    val sslContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf<TrustManager>(delegatingTm), SecureRandom())
    }
    sslSocketFactory(sslContext.socketFactory, delegatingTm)
    val defaultVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
    hostnameVerifier { hostname, session ->
        val deferred = deferredAuthType.get()
        deferredAuthType.remove()
        // The check that was deferred from the trust manager: a normal, authority-signed chain.
        val platformTrusts = {
            val authType = deferred ?: "RSA"
            val chainOk = runCatching {
                val chain = session.peerCertificates
                    .filterIsInstance<X509Certificate>()
                    .toTypedArray()
                val tm = platformTm()
                runCatching {
                    X509TrustManagerExtensions(tm).checkServerTrusted(chain, authType, hostname)
                }.getOrElse {
                    tm.checkServerTrusted(chain, authType)
                }
            }.isSuccess
            chainOk && defaultVerifier.verify(hostname, session)
        }
        when {
            // A host with the toggle on that has a proper certificate (it was renewed, or never
            // was self-signed) needs no pin. Otherwise it must be the certificate seen before.
            prefs.trustsSelfSignedHost(hostname) -> platformTrusts() ||
                runCatching {
                    prefs.acceptsSelfSignedCertificate(hostname, certificateSha256(session.peerCertificates.first()))
                }.getOrDefault(false)
            deferred != null || prefs.anySelfSignedTrusted -> platformTrusts()
            else -> defaultVerifier.verify(hostname, session)
        }
    }
    return this
}

private fun certificateSha256(certificate: Certificate): String =
    MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
        .joinToString("") { "%02x".format(it) }
