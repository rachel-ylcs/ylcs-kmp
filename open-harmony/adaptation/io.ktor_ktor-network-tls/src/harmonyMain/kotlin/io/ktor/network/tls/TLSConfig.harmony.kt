package io.ktor.network.tls

public actual class TLSConfig internal constructor(
    internal val serverName: String?,
    internal val trustedCertificatesPem: String?
)

public actual class TLSConfigBuilder {
    public actual var serverName: String? = null

    /** A PEM trust bundle for this connection. The default uses the OpenHarmony system roots. */
    public var trustedCertificatesPem: String? = null

    public actual fun build(): TLSConfig = TLSConfig(serverName, trustedCertificatesPem)
}

public actual fun TLSConfigBuilder.takeFrom(other: TLSConfigBuilder) {
    serverName = other.serverName
    trustedCertificatesPem = other.trustedCertificatesPem
}
