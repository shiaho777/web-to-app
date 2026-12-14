package com.webtoapp.core.playstore.aab

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import java.io.File

class AabExporter(
    private val context: Context,
    private val progressStart: Int = 0
) {

    companion object {
        private const val TAG = "AabExporter"
    }

    private fun scaled(percent: Int): Int =
        progressStart + (100 - progressStart) * percent.coerceIn(0, 100) / 100

    enum class Stage {
        STARTING,
        BUILDING_APK,
        ASSEMBLING,
        ASSEMBLED,
        SIGNING,
        VALIDATING,
        SIGNED;
    }

    data class Result(
        val signedAab: File,
        val assembleStats: ApkToAabAssembler.AssembleStats
    )

    fun export(
        sourceApk: File,
        outputAab: File,
        targetSdkOverride: Int? = null,
        signingIdentity: com.webtoapp.core.apkbuilder.JarSigner.SigningIdentity? = null,
        onProgress: ((stage: Stage, percent: Int) -> Unit)? = null
    ): Result {
        require(sourceApk.exists()) {
            "Input APK not found: ${sourceApk.absolutePath}"
        }
        outputAab.parentFile?.mkdirs()

        val unsignedAab = File.createTempFile("aab-export-", ".tmp", context.cacheDir)
        var staged: File? = null
        try {

            onProgress?.invoke(Stage.ASSEMBLING, scaled(10))
            AppLogger.d(TAG, "Stage 1: assembling unsigned AAB from ${sourceApk.name}")

            val stats = try {
                ApkToAabAssembler().assemble(sourceApk, unsignedAab, targetSdkOverride)
            } catch (e: Exception) {
                throw AabExportException(
                    failureStage = FailureStage.ASSEMBLE,
                    message = "Failed to assemble AAB: ${e.message}",
                    cause = e
                )
            }
            AppLogger.d(TAG, "Stage 1 done: $stats")
            onProgress?.invoke(Stage.ASSEMBLED, scaled(70))

            onProgress?.invoke(Stage.SIGNING, scaled(75))
            AppLogger.d(TAG, "Stage 2: signing AAB")

            val candidate = File.createTempFile(".aab-", ".part", outputAab.absoluteFile.parentFile)
            staged = candidate
            val signed = try {
                AabSigner(context).sign(unsignedAab, candidate, signingIdentity)
            } catch (e: Exception) {
                throw AabExportException(
                    failureStage = FailureStage.SIGN,
                    message = "Failed to sign AAB: ${e.message}",
                    cause = e
                )
            }
            if (!signed) {
                throw AabExportException(
                    failureStage = FailureStage.SIGN,
                    message = "AAB signer returned false (see log for details)"
                )
            }
            onProgress?.invoke(Stage.VALIDATING, scaled(95))
            val validationResult = AabValidationHelper.validateAab(candidate)
            if (!validationResult.isValid) {
                throw AabExportException(
                    failureStage = FailureStage.VALIDATE,
                    message = validationResult.issues.joinToString(", ")
                )
            }

            onProgress?.invoke(Stage.SIGNED, scaled(100))
            if (!candidate.renameTo(outputAab)) {
                throw AabExportException(FailureStage.SAVE, outputAab.name)
            }
            return Result(signedAab = outputAab, assembleStats = stats)
        } finally {
            for (temporary in listOfNotNull(unsignedAab, staged)) {
                if (temporary.exists() && !temporary.delete()) AppLogger.w(TAG, temporary.name)
            }
        }
    }
}

enum class FailureStage {
    BUILD_APK,
    ASSEMBLE,
    SIGN,
    VALIDATE,
    SAVE,
    UNKNOWN,
}

class AabExportException(
    val failureStage: FailureStage,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)
