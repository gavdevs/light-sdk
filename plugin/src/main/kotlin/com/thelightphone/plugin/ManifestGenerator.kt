package com.thelightphone.plugin

/**
 * Renders an `AndroidManifest.xml` from validated [LightToolMetadata].
 *
 * The skeleton mirrors what every Light SDK tool needs (LightSdkApplication +
 * LightActivity + LightSdkReceiver + SDK-marker query). The only variation
 * across tools is the label, optional launcher icon, and the set of
 * `<uses-permission>` entries.
 *
 * All user-controlled strings have already been validated, but we XML-escape
 * them anyway so a future loosening of the validators can't open a manifest
 * injection.
 */
object ManifestGenerator {
    fun render(metadata: LightToolMetadata): String = buildString {
        appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        appendLine("""<manifest xmlns:android="http://schemas.android.com/apk/res/android">""")
        // A capability declares what the tool does and the permissions it needs
        // follow from that, so they are unioned in here rather than written by the tool.
        // Some bare permissions likewise imply another one (e.g. FINE location
        // implies COARSE, to keep lint quiet), so those are unioned in too.
        val permissions = (
            metadata.permissions +
                metadata.permissions.flatMap {
                    LightToolPolicy.PERMISSION_IMPLIED_PERMISSIONS[it].orEmpty()
                } +
                metadata.capabilities.flatMap {
                    LightToolPolicy.CAPABILITY_IMPLIED_PERMISSIONS[it].orEmpty()
                }
        ).distinct()
        for (perm in permissions) {
            appendLine("""    <uses-permission android:name="${xmlAttr(perm)}" />""")
        }
        // Emit Play-Store-inferred hardware features as required="false" so
        // PermissionImpliesUnsupportedChromeOsHardware lint stays quiet and
        // we don't accidentally narrow the install pool. Deduped because
        // distinct permissions can map to overlapping feature sets.
        val features = permissions
            .flatMap { LightToolPolicy.PERMISSION_IMPLIED_FEATURES[it].orEmpty() }
            .toSet()
        for (feature in features) {
            appendLine("""    <uses-feature android:name="${xmlAttr(feature)}" android:required="false" />""")
        }
        val screenOrientation = metadata.orientation?.let {
            "\n            |            android:screenOrientation=\"${xmlAttr(it)}\""
        }.orEmpty()
        val iconAttr = metadata.icon?.let {
            "\n            |            android:icon=\"${xmlAttr(it)}\""
        }.orEmpty()
        val capabilityMarkers = marginBlock(
            metadata.capabilities.flatMap { capability ->
                listOf(
                    """        <meta-data""",
                    """            android:name="${xmlAttr(LightToolPolicy.capabilityMarker(capability))}"""",
                    """            android:value="true" />""",
                )
            }
        )
        val carMedia = LightToolPolicy.CAR_MEDIA in metadata.capabilities
        val carMediaMetadata = marginBlock(
            if (!carMedia) emptyList() else listOf(
                """        <meta-data""",
                """            android:name="com.google.android.gms.car.application"""",
                """            android:resource="@xml/light_sdk_car_media" />""",
            )
        )
        val carMediaBrowseAction = marginBlock(
            if (!carMedia) emptyList() else listOf(
                """                <action android:name="android.media.browse.MediaBrowserService" />""",
            )
        )
        // Only tools that opted in declare the audio service. Shipping it in the
        // SDK library manifest would put a mediaPlayback claim in every tool.
        val detachedAudioService = marginBlock(
            if (LightToolPolicy.DETACHED_AUDIO !in metadata.capabilities) emptyList() else listOf(
                """        <service""",
                """            android:name="com.thelightphone.sdk.audio.LightAudioService"""",
                """            android:foregroundServiceType="mediaPlayback"""",
                """            android:exported="$carMedia">""",
                """            <intent-filter>""",
                """                <action android:name="androidx.media3.session.MediaSessionService" />$carMediaBrowseAction""",
                """            </intent-filter>""",
                """        </service>""",
            )
        )

        val toolManagerProvider = marginBlock(
            if (LightToolPolicy.TOOL_MANAGER_PROVIDER !in metadata.capabilities) emptyList() else listOf(
                """        <provider""",
                """            android:name="com.thelightphone.toolmanager.LightFileProvider"""",
                """            android:authorities="${'$'}{applicationId}.lightfileprovider"""",
                """            android:exported="true">""",
                """            <meta-data""",
                """                android:name="${xmlAttr(LightToolPolicy.META_DATA_TOOL_MANAGER_PROVIDER)}"""",
                """                android:value="true" />""",
                """        </provider>""",
            )
        )

        val cleartext = marginBlock(
            if (LightToolPolicy.CLEARTEXT_HTTP !in metadata.capabilities) emptyList() else listOf(
                """        android:usesCleartextTraffic="true"""",
            )
        )

        // Package visibility for enumeration, plus the generated provider the
        // client uses to hand the notification listener its scope. The listener
        // only exists for tools that declared the capability, so a tool that
        // did not opt in carries no way to read another app's notifications.
        val appAccess = LightToolPolicy.APP_ACCESS in metadata.capabilities
        val appAccessQueries = marginBlock(
            if (!appAccess) emptyList() else listOf(
                """    <queries>""",
                """        <intent>""",
                """            <action android:name="android.intent.action.MAIN" />""",
                """            <category android:name="android.intent.category.LAUNCHER" />""",
                """        </intent>""",
                """    </queries>""",
            )
        )
        val appAccessService = marginBlock(
            if (!appAccess) emptyList() else listOf(
                """        <service""",
                """            android:name="com.thelightphone.sdk.apps.LightAppNotificationListener"""",
                """            android:exported="false"""",
                """            android:permission="${LightToolPolicy.APP_ACCESS_BIND_PERMISSION}">""",
                """            <intent-filter>""",
                """                <action android:name="android.service.notification.NotificationListenerService" />""",
                """            </intent-filter>""",
                """        </service>""",
            )
        )
        val packageInstallReceivers = marginBlock(
            if (LightToolPolicy.PACKAGE_INSTALL_REQUEST !in metadata.capabilities) emptyList() else listOf(
                """        <receiver""",
                """            android:name="com.thelightphone.sdk.install.LightPackageInstallReceiver"""",
                """            android:exported="false" />""",
                """        <receiver""",
                """            android:name="com.thelightphone.sdk.install.LightPackageUninstallReceiver"""",
                """            android:exported="false" />""",
            )
        )
        appendLine(
            """
            |    <application
            |        android:name="com.thelightphone.sdk.LightSdkApplication"
            |        android:label="${xmlAttr(metadata.label)}"$iconAttr
            |        android:supportsRtl="true"$cleartext
            |        android:theme="@style/LightSdk.Theme.Splash">
            |        <meta-data
            |            android:name="com.thelightphone.sdk.LIGHT_SERVER_PACKAGE"
            |            android:value="${xmlAttr(metadata.serverPackage)}" />$capabilityMarkers$carMediaMetadata
            |        <activity
            |            android:name="com.thelightphone.sdk.LightActivity"
            |            android:launchMode="singleTask"$screenOrientation
            |            android:exported="true">
            |            <intent-filter>
            |                <action android:name="android.intent.action.MAIN" />
            |                <category android:name="android.intent.category.LAUNCHER" />
            |            </intent-filter>
            |        </activity>
            |        <receiver
            |            android:name="com.thelightphone.sdk.LightSdkReceiver"
            |            android:enabled="true"
            |            android:exported="true"
            |            android:permission="normal">
            |            <intent-filter>
            |                <action android:name="com.thelightphone.sdk.ACTION_SDK_MARKER" />
            |            </intent-filter>
            |            <meta-data
            |                android:name="com.thelightphone.sdk.SDK_VERSION"
            |                android:value="${'$'}{sdkVersion}" />
            |        </receiver>$detachedAudioService$toolManagerProvider$appAccessService$packageInstallReceivers
            |    </application>
            |    <queries>
            |        <intent>
            |            <action android:name="com.thelightphone.sdk.ACTION_SDK_MARKER" />
            |        </intent>
            |    </queries>$appAccessQueries
            |</manifest>""".trimMargin()
        )
    }

    /**
     * Splices [lines] into the trimMargin template below. Interpolation happens
     * before trimMargin runs, so every inserted line carries its own margin.
     */
    private fun marginBlock(lines: List<String>): String =
        lines.joinToString("") { "\n            |$it" }

    private fun xmlAttr(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }
}
