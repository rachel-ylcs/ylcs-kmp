package io.ktor.network.tls

actual class TLSConfig internal constructor(
    internal val serverName: String?,
    internal val trustedCertificatesPem: String?
)

actual class TLSConfigBuilder {
    actual var serverName: String? = null

    /** A PEM trust bundle for this connection. The default uses the OpenHarmony system roots. */
    var trustedCertificatesPem: String? = null

    actual fun build(): TLSConfig = TLSConfig(serverName, trustedCertificatesPem)
}

actual fun TLSConfigBuilder.takeFrom(other: TLSConfigBuilder) {
    serverName = other.serverName
    trustedCertificatesPem = other.trustedCertificatesPem
}
