package com.example.guitartuner.net

import android.util.Log
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.Socket
import java.net.SocketAddress
import java.nio.channels.SocketChannel
import java.security.Provider
import java.security.Security
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLServerSocketFactory
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Ensures legacy TLS protocol calls (like TLSv1 or TLSv1.1) do not crash
 * modern Android devices running Conscrypt security provider.
 */
object TlsCompat {
    private const val TAG = "TlsCompat"

    fun install() {
        try {
            // 1. Insert Security Provider at position 1 to intercept legacy SSLContext.getInstance("TLSv1"), etc.
            val provider = TlsCompatProvider()
            Security.insertProviderAt(provider, 1)

            // 2. Set default SSLSocketFactory and HttpsURLConnection SSLSocketFactory
            val defaultContext = SSLContext.getInstance("TLS")
            defaultContext.init(null, null, null)
            val defaultFactory = defaultContext.socketFactory
            val wrappedFactory = TlsCompatSSLSocketFactory(defaultFactory)

            SSLSocketFactory.setDefault(wrappedFactory)
            HttpsURLConnection.setDefaultSSLSocketFactory(wrappedFactory)

            Log.i(TAG, "TlsCompat successfully installed.")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to install TlsCompat", t)
        }
    }
}

/**
 * Custom Security Provider to handle requests for TLSv1, TLSv1.1, SSLv3, etc.
 */
private class TlsCompatProvider : Provider(
    "TlsCompatProvider",
    1.0,
    "TLS Compatibility Provider to prevent legacy TLS protocol crashes"
) {
    init {
        put("SSLContext.TLSv1", TlsCompatSSLContextSpi::class.java.name)
        put("SSLContext.TLSv1.1", TlsCompatSSLContextSpi::class.java.name)
        put("SSLContext.SSLv3", TlsCompatSSLContextSpi::class.java.name)
    }
}

/**
 * SSLContextSpi fallback that delegates to TLSv1.2 or default TLS context.
 */
class TlsCompatSSLContextSpi : javax.net.ssl.SSLContextSpi() {
    private val delegateContext: SSLContext by lazy {
        try {
            SSLContext.getInstance("TLSv1.2").apply { init(null, null, null) }
        } catch (t: Throwable) {
            SSLContext.getInstance("TLS").apply { init(null, null, null) }
        }
    }

    override fun engineInit(
        km: Array<out javax.net.ssl.KeyManager>?,
        tm: Array<out javax.net.ssl.TrustManager>?,
        sr: java.security.SecureRandom?
    ) {
        delegateContext.init(km, tm, sr)
    }

    override fun engineGetSocketFactory(): SSLSocketFactory {
        return TlsCompatSSLSocketFactory(delegateContext.socketFactory)
    }

    override fun engineGetServerSocketFactory(): SSLServerSocketFactory {
        return delegateContext.serverSocketFactory
    }

    override fun engineCreateSSLEngine(): SSLEngine {
        return delegateContext.createSSLEngine().apply {
            sanitizeEngineProtocols(this)
        }
    }

    override fun engineCreateSSLEngine(host: String?, port: Int): SSLEngine {
        return delegateContext.createSSLEngine(host, port).apply {
            sanitizeEngineProtocols(this)
        }
    }

    override fun engineGetServerSessionContext(): javax.net.ssl.SSLSessionContext {
        return delegateContext.serverSessionContext
    }

    override fun engineGetClientSessionContext(): javax.net.ssl.SSLSessionContext {
        return delegateContext.clientSessionContext
    }

    private fun sanitizeEngineProtocols(engine: SSLEngine) {
        try {
            val supported = engine.supportedProtocols.toSet()
            val enabled = engine.enabledProtocols.filter {
                it in supported && it != "TLSv1" && it != "TLSv1.1" && it != "SSLv3"
            }
            if (enabled.isNotEmpty()) {
                engine.enabledProtocols = enabled.toTypedArray()
            }
        } catch (t: Throwable) {
            // Ignore
        }
    }
}

/**
 * SSLSocketFactory that wraps created SSLSockets in [TlsCompatSSLSocket].
 */
class TlsCompatSSLSocketFactory(private val delegate: SSLSocketFactory) : SSLSocketFactory() {
    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket {
        val socket = delegate.createSocket(s, host, port, autoClose)
        return wrapSocket(socket)
    }

    override fun createSocket(host: String?, port: Int): Socket {
        val socket = delegate.createSocket(host, port)
        return wrapSocket(socket)
    }

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket {
        val socket = delegate.createSocket(host, port, localHost, localPort)
        return wrapSocket(socket)
    }

    override fun createSocket(host: InetAddress?, port: Int): Socket {
        val socket = delegate.createSocket(host, port)
        return wrapSocket(socket)
    }

    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket {
        val socket = delegate.createSocket(address, port, localAddress, localPort)
        return wrapSocket(socket)
    }

    private fun wrapSocket(socket: Socket): Socket {
        return if (socket is SSLSocket) TlsCompatSSLSocket(socket) else socket
    }
}

/**
 * SSLSocket wrapper that intercepts [setEnabledProtocols] and filters out unsupported protocols.
 */
class TlsCompatSSLSocket(private val delegate: SSLSocket) : SSLSocket() {

    override fun getEnabledProtocols(): Array<String> = delegate.enabledProtocols

    override fun setEnabledProtocols(protocols: Array<out String>?) {
        if (protocols == null) {
            try {
                delegate.enabledProtocols = null
            } catch (t: Throwable) {
                // Ignore
            }
            return
        }

        val supported = try {
            delegate.supportedProtocols.toSet()
        } catch (t: Throwable) {
            emptySet()
        }

        val filtered = protocols.filter { proto ->
            proto != "TLSv1" && proto != "TLSv1.1" && proto != "SSLv3" &&
                (supported.isEmpty() || proto in supported)
        }.toTypedArray()

        try {
            if (filtered.isNotEmpty()) {
                delegate.enabledProtocols = filtered
            } else if (supported.isNotEmpty()) {
                delegate.enabledProtocols = supported.toTypedArray()
            }
        } catch (e: IllegalArgumentException) {
            try {
                val safeProtocols = delegate.supportedProtocols.filter {
                    it != "TLSv1" && it != "TLSv1.1" && it != "SSLv3"
                }.toTypedArray()
                if (safeProtocols.isNotEmpty()) {
                    delegate.enabledProtocols = safeProtocols
                }
            } catch (t: Throwable) {
                // Ignore
            }
        }
    }

    override fun getSupportedProtocols(): Array<String> = delegate.supportedProtocols
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites
    override fun getEnabledCipherSuites(): Array<String> = delegate.enabledCipherSuites
    override fun setEnabledCipherSuites(suites: Array<out String>?) { delegate.enabledCipherSuites = suites }
    override fun getSession(): SSLSession = delegate.session
    override fun getHandshakeSession(): SSLSession = delegate.handshakeSession
    override fun startHandshake() = delegate.startHandshake()
    override fun setUseClientMode(mode: Boolean) { delegate.useClientMode = mode }
    override fun getUseClientMode(): Boolean = delegate.useClientMode
    override fun setNeedClientAuth(need: Boolean) { delegate.needClientAuth = need }
    override fun getNeedClientAuth(): Boolean = delegate.needClientAuth
    override fun setWantClientAuth(want: Boolean) { delegate.wantClientAuth = want }
    override fun getWantClientAuth(): Boolean = delegate.wantClientAuth
    override fun setEnableSessionCreation(flag: Boolean) { delegate.enableSessionCreation = flag }
    override fun getEnableSessionCreation(): Boolean = delegate.enableSessionCreation
    override fun getSSLParameters(): SSLParameters = delegate.sslParameters
    override fun setSSLParameters(params: SSLParameters?) {
        if (params != null) {
            try {
                val p = params.protocols
                if (p != null) {
                    val supported = try { delegate.supportedProtocols.toSet() } catch (t: Throwable) { emptySet() }
                    val filtered = p.filter {
                        it != "TLSv1" && it != "TLSv1.1" && it != "SSLv3" &&
                            (supported.isEmpty() || it in supported)
                    }.toTypedArray()
                    if (filtered.isNotEmpty()) {
                        params.protocols = filtered
                    }
                }
            } catch (t: Throwable) {
                // Ignore
            }
        }
        try {
            delegate.sslParameters = params
        } catch (t: Throwable) {
            // Fallback
        }
    }

    override fun connect(endpoint: SocketAddress?) = delegate.connect(endpoint)
    override fun connect(endpoint: SocketAddress?, timeout: Int) = delegate.connect(endpoint, timeout)
    override fun bind(bindpoint: SocketAddress?) = delegate.bind(bindpoint)
    override fun getInetAddress(): InetAddress? = delegate.inetAddress
    override fun getLocalAddress(): InetAddress = delegate.localAddress
    override fun getPort(): Int = delegate.port
    override fun getLocalPort(): Int = delegate.localPort
    override fun getRemoteSocketAddress(): SocketAddress? = delegate.remoteSocketAddress
    override fun getLocalSocketAddress(): SocketAddress? = delegate.localSocketAddress
    override fun getChannel(): SocketChannel? = delegate.channel
    override fun getInputStream(): InputStream = delegate.inputStream
    override fun getOutputStream(): OutputStream = delegate.outputStream
    override fun setTcpNoDelay(on: Boolean) { delegate.tcpNoDelay = on }
    override fun getTcpNoDelay(): Boolean = delegate.tcpNoDelay
    override fun setSoLinger(on: Boolean, linger: Int) { delegate.setSoLinger(on, linger) }
    override fun getSoLinger(): Int = delegate.soLinger
    override fun sendOOBInline(data: Int) = delegate.sendOOBInline(data)
    override fun getOOBInline(): Boolean = delegate.oobInline
    override fun setSoTimeout(timeout: Int) { delegate.soTimeout = timeout }
    override fun getSoTimeout(): Int = delegate.soTimeout
    override fun setSendBufferSize(size: Int) { delegate.sendBufferSize = size }
    override fun getSendBufferSize(): Int = delegate.sendBufferSize
    override fun setReceiveBufferSize(size: Int) { delegate.receiveBufferSize = size }
    override fun getReceiveBufferSize(): Int = delegate.receiveBufferSize
    override fun setKeepAlive(on: Boolean) { delegate.keepAlive = on }
    override fun getKeepAlive(): Boolean = delegate.keepAlive
    override fun setTrafficClass(tc: Int) { delegate.trafficClass = tc }
    override fun getTrafficClass(): Int = delegate.trafficClass
    override fun setReuseAddress(on: Boolean) { delegate.reuseAddress = on }
    override fun getReuseAddress(): Boolean = delegate.reuseAddress
    override fun close() = delegate.close()
    override fun shutdownInput() = delegate.shutdownInput()
    override fun shutdownOutput() = delegate.shutdownOutput()
    override fun isConnected(): Boolean = delegate.isConnected
    override fun isBound(): Boolean = delegate.isBound
    override fun isClosed(): Boolean = delegate.isClosed
    override fun isInputShutdown(): Boolean = delegate.isInputShutdown
    override fun isOutputShutdown(): Boolean = delegate.isOutputShutdown
    override fun setPerformancePreferences(connectionTime: Int, latency: Int, bandwidth: Int) {
        delegate.setPerformancePreferences(connectionTime, latency, bandwidth)
    }
}
