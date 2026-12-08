package com.kibotu.ruler.analysis.apk

import com.android.bundle.Commands.BuildApksResult
import com.android.bundle.Devices
import com.android.tools.build.bundletool.androidtools.Aapt2Command
import com.android.tools.build.bundletool.commands.BuildApksCommand
import com.android.tools.build.bundletool.device.DeviceSpecParser
import com.android.tools.build.bundletool.model.Password
import com.android.tools.build.bundletool.model.SigningConfiguration
import com.kibotu.ruler.analysis.DeviceSpec
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File
import java.io.StringReader
import java.util.Optional

/**
 * Splits an app bundle into the APKs that one device receives.
 *
 * @param aapt2 The aapt2 of the build, which the Android Gradle plugin picks, so that two machines
 *  measure with the same tool whatever else their SDK holds.
 */
class ApkCreator(private val aapt2: File) {

    /**
     * @param targetDir Where to write the APKs. Ruler deletes the current contents.
     * @return Each module of the bundle, mapped to its APKs.
     */
    fun createSplitApks(
        bundleFile: File,
        deviceSpec: DeviceSpec,
        targetDir: File,
    ): Map<String, List<File>> {
        targetDir.listFiles()?.forEach(File::deleteRecursively)

        BuildApksCommand.builder()
            .setBundlePath(bundleFile.toPath())
            .setOutputFile(targetDir.toPath())
            .setDeviceSpec(deviceSpec.toBundletoolSpec())
            .setAapt2Command(Aapt2Command.createFromExecutablePath(aapt2.toPath()))
            .setOutputFormat(BuildApksCommand.OutputFormat.DIRECTORY)
            .setSigningConfiguration(debugSigningConfiguration())
            .build()
            .execute()

        return parseSplitApkDirectory(targetDir)
    }

    /** Ruler's singular abi and locale become bundletool's repeated supported_abis and locales. */
    private fun DeviceSpec.toBundletoolSpec(): Devices.DeviceSpec {
        val json = buildJsonObject {
            putJsonArray("supportedAbis") { add(JsonPrimitive(abi)) }
            putJsonArray("supportedLocales") { add(JsonPrimitive(locale)) }
            put("screenDensity", screenDensity)
            put("sdkVersion", sdkVersion)
        }
        return DeviceSpecParser.parseDeviceSpec(StringReader(json.toString()))
    }

    /** Signs with Ruler's own debug key so that bundletool writes the /META-INF entries that the APKs
     *  from the Play Store also have. Without them the measured size is too small. The key is public
     *  on purpose and protects nothing: the APKs are measured, never installed or shipped. */
    private fun debugSigningConfiguration(): SigningConfiguration {
        val keystore = checkNotNull(javaClass.classLoader.getResourceAsStream(KEYSTORE_RESOURCE)) {
            "Unable to load $KEYSTORE_RESOURCE"
        }
        val keystoreFile = File.createTempFile("rulerDebug", ".keystore").apply { deleteOnExit() }
        keystore.use { input -> keystoreFile.outputStream().use(input::copyTo) }

        return SigningConfiguration.extractFromKeystore(
            keystoreFile.toPath(),
            KEY_ALIAS,
            Optional.of(Password.createFromStringValue("pass:$KEYSTORE_PASSWORD")),
            Optional.empty(),
        )
    }

    /** Reads bundletool's table of contents to find which APKs belong to which module. */
    private fun parseSplitApkDirectory(targetDir: File): Map<String, List<File>> {
        val result = BuildApksResult.parseFrom(targetDir.resolve("toc.pb").readBytes())
        // Ruler targets one device, so bundletool produces exactly one variant.
        val variant = checkNotNull(result.variantList.singleOrNull()) {
            "Expected one APK variant for the device spec, bundletool built ${result.variantList.size}. " +
                "Check ruler { abi, locale, screenDensity, sdkVersion } against the bundle."
        }

        return variant.apkSetList.associate { apkSet ->
            apkSet.moduleMetadata.name to apkSet.apkDescriptionList.map { targetDir.resolve(it.path) }
        }
    }

    companion object {
        /** Name of the feature that holds the main app, without any dynamic feature module. */
        const val BASE_FEATURE_NAME = "base"

        private const val KEYSTORE_RESOURCE = "rulerDebug.keystore"
        private const val KEYSTORE_PASSWORD = "rulerpassword"
        private const val KEY_ALIAS = "rulerdebugkey"
    }
}
