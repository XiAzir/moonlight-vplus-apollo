package com.limelight.nvstream.http

import java.io.StringReader
import java.security.PrivateKey
import java.security.cert.X509Certificate
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NvHttpApolloProtocolTest {

    @Test
    fun parsesApolloServerInfoFieldsAndPreservesNonApolloCompatibility() {
        val pinned = certificate("apollo-host")
        MockWebServer().use { httpServer ->
            MockWebServer().use { httpsServer ->
                configureHttps(httpsServer, pinned)
                httpServer.start()
                httpsServer.start()
                val xml = """
                    <?xml version="1.0" encoding="utf-8"?>
                    <root status_code="200">
                        <hostname>APOLLO-PC</hostname>
                        <uniqueid>apollo-uuid-1</uniqueid>
                        <HttpsPort>${httpsServer.port}</HttpsPort>
                        <ExternalPort>47989</ExternalPort>
                        <LocalIP>10.9.0.2</LocalIP>
                        <ExternalIP>10.9.0.2</ExternalIP>
                        <mac>00:11:22:33:44:55</mac>
                        <PairStatus>1</PairStatus>
                        <state>SUNSHINE_SERVER_BUSY</state>
                        <currentgame>42</currentgame>
                        <currentgameuuid>APP-UUID-42</currentgameuuid>
                        <appversion>7.1.431.-1</appversion>
                        <GfeVersion>3.23.0.74</GfeVersion>
                        <Permission>119406336</Permission>
                        <VirtualDisplayCapable>true</VirtualDisplayCapable>
                        <VirtualDisplayDriverReady>true</VirtualDisplayDriverReady>
                        <ServerCommand>Sleep Display</ServerCommand>
                        <ServerCommand>Toggle HDR</ServerCommand>
                    </root>
                """.trimIndent()
                httpsServer.enqueue(MockResponse.Builder().code(200).body(xml).build())

                val details = client(httpServer, httpsServer, pinned, "Vivo X200 Pro").getComputerDetails(true)
                assertTrue(details.isApolloHost)
                assertEquals(119406336, details.permission)
                assertTrue(details.vDisplaySupported)
                assertTrue(details.vDisplayDriverReady)
                assertEquals("APP-UUID-42", details.runningGameUUID)
                assertEquals(listOf("Sleep Display", "Toggle HDR"), details.serverCommands)
            }
        }
    }

    @Test
    fun parsesApolloAppListUuidAndIndexAlongsideSuperCmds() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <root status_code="200">
                <App>
                    <AppTitle>Desktop</AppTitle>
                    <ID>881448767</ID>
                    <UUID>DESKTOP-UUID-1</UUID>
                    <IDX>0</IDX>
                    <IsHdrSupported>1</IsHdrSupported>
                </App>
                <App>
                    <AppTitle>Virtual Display</AppTitle>
                    <ID>123456</ID>
                    <UUID>${NvApp.REMOTE_INPUT_UUID}</UUID>
                    <IDX>1</IDX>
                    <IsHdrSupported>0</IsHdrSupported>
                </App>
            </root>
        """.trimIndent()
        val apps = NvHTTP.getAppListByReader(StringReader(xml))
        assertEquals(2, apps.size)
        assertEquals("DESKTOP-UUID-1", apps[0].appUUID)
        assertEquals(0, apps[0].appIndex)
        assertTrue(apps[0].isHdrSupported())
        assertEquals(NvApp.REMOTE_INPUT_UUID, apps[1].appUUID)
        assertEquals(1, apps[1].appIndex)
    }

    @Test
    fun apolloLaunchParamsAvoidDoubleScalingAndKeepFoundationUntouched() {
        // Case 1: Apollo with native scaleFactor=150 and V+ resolutionScale=100
        val apolloScaled = ApolloLaunchParams.resolve(
            isApolloHost = true,
            negotiatedWidth = 2800,
            negotiatedHeight = 1260,
            reqWidth = 2800,
            reqHeight = 1260,
            resolutionScale = 100,
            apolloScaleFactor = 150,
            appUuid = "DESKTOP-UUID-1",
            explicitVirtualDisplay = true,
            useVdd = null,
        )
        assertEquals(2800, apolloScaled.modeWidth)
        assertEquals(1260, apolloScaled.modeHeight)
        assertEquals("DESKTOP-UUID-1", apolloScaled.appUuid)
        assertEquals(150, apolloScaled.scaleFactor)
        assertEquals(true, apolloScaled.virtualDisplay)

        // Case 2: Apollo when V+ resolutionScale is already 150 -> pin scaleFactor=100
        val apolloNoDoubleScale = ApolloLaunchParams.resolve(
            isApolloHost = true,
            negotiatedWidth = 1920,
            negotiatedHeight = 1080,
            reqWidth = 2880,
            reqHeight = 1620,
            resolutionScale = 150,
            apolloScaleFactor = 150,
            appUuid = null,
            explicitVirtualDisplay = null,
            useVdd = true,
        )
        assertEquals(2880, apolloNoDoubleScale.modeWidth)
        assertEquals(1620, apolloNoDoubleScale.modeHeight)
        assertEquals(100, apolloNoDoubleScale.scaleFactor)
        assertEquals(true, apolloNoDoubleScale.virtualDisplay)

        // Case 3: Non-Apollo Foundation Sunshine host stays untouched
        val foundation = ApolloLaunchParams.resolve(
            isApolloHost = false,
            negotiatedWidth = 1920,
            negotiatedHeight = 1080,
            reqWidth = 2880,
            reqHeight = 1620,
            resolutionScale = 150,
            apolloScaleFactor = 150,
            appUuid = null,
            explicitVirtualDisplay = null,
            useVdd = true,
        )
        assertEquals(2880, foundation.modeWidth)
        assertEquals(1620, foundation.modeHeight)
        assertNull(foundation.scaleFactor)
        assertNull(foundation.virtualDisplay)
    }

    @Test
    fun apolloClipboardUsesMultiSegmentPathAndDistinguishesEmpty200FromXml404() {
        val pinned = certificate("apollo-host")
        MockWebServer().use { httpServer ->
            MockWebServer().use { httpsServer ->
                configureHttps(httpsServer, pinned)
                httpServer.start()
                httpsServer.start()

                httpsServer.enqueue(MockResponse.Builder().code(200).body("hello from pc").build())
                httpsServer.enqueue(MockResponse.Builder().code(200).body("").build())
                httpsServer.enqueue(MockResponse.Builder().code(200).body("<root status_code=\"404\"/>").build())

                val http = client(httpServer, httpsServer, pinned, "Vivo X200 Pro")
                assertEquals("hello from pc", http.getApolloClipboard())
                val getReq = httpsServer.takeRequest()
                assertEquals("/actions/clipboard", getReq.url.encodedPath)
                assertEquals("text", getReq.url.queryParameter("type"))

                assertTrue(http.sendApolloClipboard("hello from phone"))
                val postOkReq = httpsServer.takeRequest()
                assertEquals("POST", postOkReq.method)
                assertEquals("/actions/clipboard", postOkReq.url.encodedPath)
                assertEquals("hello from phone", postOkReq.body?.utf8())

                assertFalse(http.sendApolloClipboard("should fail on non-apollo 200-404"))
            }
        }
    }

    @Test
    fun pairingUsesNormalizedDeviceNameInsteadOfHardcodedRoth() {
        val pinned = certificate("apollo-host")
        MockWebServer().use { httpServer ->
            MockWebServer().use { httpsServer ->
                configureHttps(httpsServer, pinned)
                httpServer.start()
                httpsServer.start()
                httpServer.enqueue(MockResponse.Builder().code(200).body("""<root status_code="200"><paired>1</paired></root>""").build())

                val http = client(httpServer, httpsServer, pinned, "Vivo X200 Pro")
                http.executePairingCommand("phrase=getservercert", true)
                val req = httpServer.takeRequest()
                assertEquals("VivoX200Pro", req.url.queryParameter("devicename"))
                assertEquals("Vivo X200 Pro", req.url.queryParameter("clientname"))
            }
        }
    }

    private fun client(
        httpServer: MockWebServer,
        httpsServer: MockWebServer,
        pinned: HeldCertificate?,
        clientName: String,
    ): NvHTTP {
        val clientIdentity = certificate("client")
        return NvHTTP(
            ComputerDetails.AddressTuple(httpServer.hostName, httpServer.port),
            httpsServer.port,
            "test-client-id",
            clientName,
            pinned?.certificate,
            TestCryptoProvider(clientIdentity),
        )
    }

    private fun configureHttps(server: MockWebServer, certificate: HeldCertificate) {
        val certificates = HandshakeCertificates.Builder()
            .heldCertificate(certificate)
            .build()
        server.useHttps(certificates.sslSocketFactory())
    }

    private fun certificate(commonName: String): HeldCertificate =
        HeldCertificate.Builder()
            .commonName(commonName)
            .addSubjectAlternativeName("localhost")
            .build()

    private class TestCryptoProvider(
        private val identity: HeldCertificate
    ) : LimelightCryptoProvider {
        override fun getClientCertificate(): X509Certificate = identity.certificate
        override fun getClientPrivateKey(): PrivateKey = identity.keyPair.private
        override fun getPemEncodedClientCertificate(): ByteArray =
            identity.certificatePem().toByteArray(Charsets.UTF_8)
        override fun encodeBase64String(data: ByteArray): String =
            java.util.Base64.getEncoder().encodeToString(data)
    }
}
