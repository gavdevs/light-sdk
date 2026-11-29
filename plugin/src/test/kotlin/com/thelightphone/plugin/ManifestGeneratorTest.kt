package com.thelightphone.plugin

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ManifestGeneratorTest {

    private fun render(
        label: String = "My App",
        permissions: List<String> = emptyList(),
        capabilities: List<String> = emptyList(),
        serverPackage: String = "com.lightos",
        orientation: String? = null,
    ): String = ManifestGenerator.render(
        LightToolMetadata(
            toolId = "com.example.mytool",
            label = label,
            versionCode = 1,
            versionName = "1.0.0",
            permissions = permissions,
            capabilities = capabilities,
            serverPackage = serverPackage,
            orientation = orientation,
        )
    )

    @Test
    fun `cleartext-http capability sets usesCleartextTraffic on the application`() {
        val xml = render(capabilities = listOf(LightToolPolicy.CLEARTEXT_HTTP))
        assertTrue(xml.contains("""android:usesCleartextTraffic="true""""))
    }

    @Test
    fun `without cleartext-http the manifest never mentions cleartext`() {
        val xml = render(capabilities = emptyList())
        assertFalse(xml.contains("usesCleartextTraffic"))
    }

    @Test
    fun `empty permissions produces no uses-permission elements`() {
        val xml = render(permissions = emptyList())
        assertFalse(xml.contains("uses-permission"))
    }

    @Test
    fun `each permission becomes one uses-permission element`() {
        val xml = render(permissions = listOf(
            "android.permission.INTERNET",
            "android.permission.CAMERA",
        ))
        assertTrue(xml.contains("""<uses-permission android:name="android.permission.INTERNET" />"""))
        assertTrue(xml.contains("""<uses-permission android:name="android.permission.CAMERA" />"""))
    }

    @Test
    fun `label is xml-escaped`() {
        // The validator would never accept this label, but the generator
        // must still escape it as a second layer of defense.
        val xml = render(label = "Bobby & \"Tables\"")
        assertTrue(xml.contains("Bobby &amp; &quot;Tables&quot;"))
    }

    @Test
    fun `manifest carries the sdkVersion placeholder`() {
        val xml = render()
        // AGP substitutes ${sdkVersion} from manifestPlaceholders. The
        // generated manifest must keep that token intact.
        assertTrue(xml.contains("\${sdkVersion}"))
    }

    @Test
    fun `orientation is omitted by default`() {
        assertFalse(render().contains("screenOrientation"))
    }

    @Test
    fun `portrait orientation is emitted on activity`() {
        assertTrue(render(orientation = "portrait").contains("""android:screenOrientation="portrait"""))
    }

    @Test
    fun `camera permission emits a matching uses-feature`() {
        // Without this, lint trips PermissionImpliesUnsupportedChromeOsHardware.
        val xml = render(permissions = listOf("android.permission.CAMERA"))
        assertTrue(
            xml.contains("""<uses-feature android:name="android.hardware.camera" android:required="false" />"""),
            "expected android.hardware.camera uses-feature; got:\n$xml"
        )
    }

    @Test
    fun `record_audio permission emits microphone uses-feature`() {
        val xml = render(permissions = listOf("android.permission.RECORD_AUDIO"))
        assertTrue(xml.contains("""<uses-feature android:name="android.hardware.microphone" android:required="false" />"""))
    }

    @Test
    fun `nfc permission emits nfc uses-feature`() {
        val xml = render(permissions = listOf("android.permission.NFC"))
        assertTrue(xml.contains("""<uses-permission android:name="android.permission.NFC" />"""))
        assertTrue(
            xml.contains("""<uses-feature android:name="android.hardware.nfc" android:required="false" />"""),
            "expected android.hardware.nfc uses-feature; got:\n$xml"
        )
    }

    @Test
    fun `fine location permission also emits coarse location permission`() {
        // CoarseFineLocation lint wants COARSE declared alongside FINE; devs
        // shouldn't have to remember to list both themselves.
        val xml = render(permissions = listOf("android.permission.ACCESS_FINE_LOCATION"))
        assertTrue(xml.contains("""<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />"""))
        assertTrue(xml.contains("""<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />"""))
    }

    @Test
    fun `explicit fine and coarse location permissions are not duplicated`() {
        val xml = render(permissions = listOf(
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
        ))
        assertTrue(xml.split("android.permission.ACCESS_COARSE_LOCATION").size - 1 == 1)
    }

    @Test
    fun `coarse location alone does not imply fine location`() {
        val xml = render(permissions = listOf("android.permission.ACCESS_COARSE_LOCATION"))
        assertFalse(xml.contains("android.permission.ACCESS_FINE_LOCATION"))
    }

    @Test
    fun `permission without implied feature emits no uses-feature`() {
        val xml = render(permissions = listOf("android.permission.INTERNET"))
        assertFalse(xml.contains("uses-feature"))
    }

    @Test
    fun `detached-audio capability generates its foreground service permissions`() {
        val xml = render(capabilities = listOf("detached-audio"))

        assertTrue(xml.contains("""<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />"""))
        assertTrue(xml.contains("""<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />"""))
        assertTrue(xml.contains("""<uses-permission android:name="android.permission.WAKE_LOCK" />"""))
        // These permissions do not imply hardware or narrow the install pool.
        assertFalse(xml.contains("uses-feature"))
    }

    @Test
    fun `detached-audio capability emits its marker meta-data`() {
        val xml = render(capabilities = listOf("detached-audio"))

        assertTrue(
            xml.contains("""android:name="com.thelightphone.sdk.CAPABILITY_DETACHED_AUDIO""""),
            "expected the capability marker; got:\n$xml"
        )
    }

    @Test
    fun `detached-audio only manifest stays unchanged`() {
        val xml = render(capabilities = listOf("detached-audio"))

        assertEquals(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
                <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
                <uses-permission android:name="android.permission.WAKE_LOCK" />
                <application
                    android:name="com.thelightphone.sdk.LightSdkApplication"
                    android:label="My App"
                    android:supportsRtl="true"
                    android:theme="@style/LightSdk.Theme.Splash">
                    <meta-data
                        android:name="com.thelightphone.sdk.LIGHT_SERVER_PACKAGE"
                        android:value="com.lightos" />
                    <meta-data
                        android:name="com.thelightphone.sdk.CAPABILITY_DETACHED_AUDIO"
                        android:value="true" />
                    <activity
                        android:name="com.thelightphone.sdk.LightActivity"
                        android:launchMode="singleTask"
                        android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                    <receiver
                        android:name="com.thelightphone.sdk.LightSdkReceiver"
                        android:enabled="true"
                        android:exported="true"
                        android:permission="normal">
                        <intent-filter>
                            <action android:name="com.thelightphone.sdk.ACTION_SDK_MARKER" />
                        </intent-filter>
                        <meta-data
                            android:name="com.thelightphone.sdk.SDK_VERSION"
                            android:value="${'$'}{sdkVersion}" />
                    </receiver>
                    <service
                        android:name="com.thelightphone.sdk.audio.LightAudioService"
                        android:foregroundServiceType="mediaPlayback"
                        android:exported="false">
                        <intent-filter>
                            <action android:name="androidx.media3.session.MediaSessionService" />
                        </intent-filter>
                    </service>
                </application>
                <queries>
                    <intent>
                        <action android:name="com.thelightphone.sdk.ACTION_SDK_MARKER" />
                    </intent>
                </queries>
            </manifest>
            """.trimIndent() + "\n",
            xml,
        )
    }

    @Test
    fun `car-media exports the audio service with browse action and descriptor`() {
        val xml = render(capabilities = listOf("detached-audio", "car-media"))

        assertTrue(xml.contains(
            """
            <service
                android:name="com.thelightphone.sdk.audio.LightAudioService"
                android:foregroundServiceType="mediaPlayback"
                android:exported="true">
                <intent-filter>
                    <action android:name="androidx.media3.session.MediaSessionService" />
                    <action android:name="android.media.browse.MediaBrowserService" />
                </intent-filter>
            </service>
            """.trimIndent().prependIndent("        ")
        ))
        assertTrue(xml.substringBefore("<activity").contains(
            """
            <meta-data
                android:name="com.google.android.gms.car.application"
                android:resource="@xml/light_sdk_car_media" />
            """.trimIndent().prependIndent("        ")
        ))
        assertTrue(xml.contains(
            """
            <meta-data
                android:name="com.thelightphone.sdk.CAPABILITY_CAR_MEDIA"
                android:value="true" />
            """.trimIndent().prependIndent("        ")
        ))
    }

    @Test
    fun `server package is emitted as meta-data in application element`() {
        val xml = render(serverPackage = "com.lightos")
        assertTrue(
            xml.contains("""android:name="com.thelightphone.sdk.LIGHT_SERVER_PACKAGE""""),
            "expected LIGHT_SERVER_PACKAGE meta-data name; got:\n$xml"
        )
        assertTrue(
            xml.contains("""android:value="com.lightos""""),
            "expected com.lightos as meta-data value; got:\n$xml"
        )
    }

    @Test
    fun `without the capability nothing detached-audio is emitted`() {
        // A tool that never asked for detached playback must carry no service,
        // no mediaPlayback claim, no marker, and no foreground permissions.
        val xml = render(permissions = listOf("android.permission.RECORD_AUDIO"))

        assertFalse(xml.contains("<service"))
        assertFalse(xml.contains("android.permission.FOREGROUND_SERVICE"))
        assertFalse(xml.contains("foregroundServiceType"))
        assertFalse(xml.contains("CAPABILITY_DETACHED_AUDIO"))
    }

    @Test
    fun `package install capability generates installer and uninstaller permissions`() {
        val xml = render(capabilities = listOf("package-install-request"))

        assertTrue(xml.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        assertTrue(xml.contains("android.permission.QUERY_ALL_PACKAGES"))
        assertTrue(xml.contains("android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION"))
        assertTrue(xml.contains("android.permission.REQUEST_DELETE_PACKAGES"))
    }

    @Test
    fun `package install capability emits non-exported receivers and marker`() {
        val xml = render(capabilities = listOf("package-install-request"))

        assertTrue(xml.contains("com.thelightphone.sdk.CAPABILITY_PACKAGE_INSTALL_REQUEST"))
        listOf("LightPackageInstallReceiver", "LightPackageUninstallReceiver").forEach { receiver ->
            assertTrue(
                xml.contains("android:name=\"com.thelightphone.sdk.install.$receiver\""),
                "expected receiver $receiver; got:\n$xml",
            )
        }
        // Neither receiver is exported: install confirmation must come through
        // the tool that asked for it.
        assertFalse(
            Regex("sdk\\.install\\.LightPackage(Install|Uninstall)Receiver\"[^>]*exported=\"true\"")
                .containsMatchIn(xml),
        )
    }

    @Test
    fun `package install components are omitted without capability`() {
        val xml = render()

        assertFalse(xml.contains("LightPackageInstallReceiver"))
        assertFalse(xml.contains("LightPackageUninstallReceiver"))
        assertFalse(xml.contains("REQUEST_INSTALL_PACKAGES"))
    }

    @Test
    fun `tool-manager-provider capability declares the LightFileProvider marker`() {
        val xml = render(capabilities = listOf("tool-manager-provider"))

        assertTrue(
            xml.contains("""android:name="com.thelightphone.toolmanager.LightFileProvider""""),
            "expected LightFileProvider; got:\n$xml"
        )
        assertTrue(xml.contains("""android:authorities="${'$'}{applicationId}.lightfileprovider""""))
        assertTrue(
            xml.contains("""android:name="com.thelightphone.toolmanager.TOOL_MANAGER_PROVIDER""""),
            "expected the tool manager provider marker; got:\n$xml"
        )
    }

    @Test
    fun `without the capability no tool manager provider is emitted`() {
        val xml = render()

        assertFalse(xml.contains("<provider"))
        assertFalse(xml.contains("TOOL_MANAGER_PROVIDER"))
    }
}
