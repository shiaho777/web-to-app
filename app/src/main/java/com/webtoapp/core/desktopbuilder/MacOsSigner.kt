package com.webtoapp.core.desktopbuilder

import android.graphics.Bitmap
import android.util.Xml
import androidx.annotation.Keep
import com.webtoapp.core.i18n.Strings
import java.io.DataOutputStream
import java.io.File

@Keep
internal object MacOsSigner {
    init {
        System.loadLibrary("wta_macos_sign")
    }

    private external fun sign(path: String)

    fun seal(bundle: File, project: DesktopProject, icon: Bitmap) {
        val contents = File(bundle, "Contents")
        val png = icon.desktopPng()
        DataOutputStream(File(contents, "Resources/AppIcon.icns").outputStream()).use {
            it.writeBytes("icns")
            it.writeInt(16 + png.size)
            it.writeBytes("ic08")
            it.writeInt(8 + png.size)
            it.write(png)
        }
        File(contents, "Info.plist").outputStream().use { stream ->
            with(Xml.newSerializer()) {
                setOutput(stream, "UTF-8")
                startDocument("UTF-8", null)
                docdecl(" plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\" \"http://www.apple.com/DTDs/PropertyList-1.0.dtd\"")
                startTag(null, "plist").attribute(null, "version", "1.0")
                startTag(null, "dict")
                mapOf(
                    "CFBundleExecutable" to "WebToApp",
                    "CFBundleIdentifier" to project.identifier,
                    "CFBundleName" to project.name,
                    "CFBundleDisplayName" to project.name,
                    "CFBundleIconFile" to "AppIcon.icns",
                    "CFBundlePackageType" to "APPL",
                    "CFBundleVersion" to project.code.toString(),
                    "CFBundleShortVersionString" to project.version,
                    "LSMinimumSystemVersion" to "11.0"
                ).forEach { (key, value) ->
                    startTag(null, "key").text(key).endTag(null, "key")
                    startTag(null, "string").text(value).endTag(null, "string")
                }
                if (!project.gecko) {
                    fun usage(key: String, purpose: String) {
                        startTag(null, "key").text(key).endTag(null, "key")
                        startTag(null, "string").text("${project.name} · $purpose").endTag(null, "string")
                    }
                    if (project.camera) usage("NSCameraUsageDescription", Strings.cameraAccessDesc)
                    if (project.microphone) usage("NSMicrophoneUsageDescription", Strings.microphoneAccessDesc)
                    if (project.location) {
                        usage("NSLocationUsageDescription", Strings.geolocationDesc)
                        usage("NSLocationWhenInUseUsageDescription", Strings.geolocationDesc)
                    }
                }
                if (project.systemFiles) {
                    startTag(null, "key").text("CFBundleDocumentTypes").endTag(null, "key")
                    startTag(null, "array")
                    startTag(null, "dict")
                    mapOf("CFBundleTypeName" to project.name, "CFBundleTypeRole" to "Viewer",
                        "LSHandlerRank" to "Alternate").forEach { (key, value) ->
                        startTag(null, "key").text(key).endTag(null, "key")
                        startTag(null, "string").text(value).endTag(null, "string")
                    }
                    startTag(null, "key").text("CFBundleTypeExtensions").endTag(null, "key")
                    startTag(null, "array")
                    for (suffix in com.webtoapp.core.share.ShareReceiveContract.OPEN_WITH_EXTENSIONS) {
                        startTag(null, "string").text(suffix).endTag(null, "string")
                    }
                    endTag(null, "array")
                    endTag(null, "dict")
                    endTag(null, "array")
                }
                val policy = project.cleartext
                if (!project.gecko && (project.server != null || policy.allowAll || policy.hosts.isNotEmpty())) {
                    startTag(null, "key").text("NSAppTransportSecurity").endTag(null, "key")
                    startTag(null, "dict")
                    if (project.server != null) {
                        startTag(null, "key").text("NSAllowsLocalNetworking").endTag(null, "key")
                        startTag(null, "true").endTag(null, "true")
                    }
                    if (policy.allowAll) {
                        startTag(null, "key").text("NSAllowsArbitraryLoadsInWebContent").endTag(null, "key")
                        startTag(null, "true").endTag(null, "true")
                    } else {
                        startTag(null, "key").text("NSExceptionDomains").endTag(null, "key")
                        startTag(null, "dict")
                        for (host in policy.hosts.sorted()) {
                            startTag(null, "key").text(host).endTag(null, "key")
                            startTag(null, "dict")
                            startTag(null, "key").text("NSExceptionAllowsInsecureHTTPLoads").endTag(null, "key")
                            startTag(null, "true").endTag(null, "true")
                            endTag(null, "dict")
                        }
                        endTag(null, "dict")
                    }
                    endTag(null, "dict")
                }
                endTag(null, "dict")
                endTag(null, "plist")
                endDocument()
            }
        }
        sign(bundle.absolutePath)
        check(File(contents, "_CodeSignature/CodeResources").length() > 0)
    }
}
