package com.webtoapp.core.apkbuilder

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal suspend fun assembleUnsignedApk(
    plan: IncrementalPlan,
    template: File,
    output: File,
    onFallback: (Exception) -> Unit,
    modify: suspend (File, ModifyApkMode) -> Unit
): IncrementalPlan {
    currentCoroutineContext().ensureActive()
    if (plan.mode == IncrementalBuildMode.FULL) {
        modify(template, ModifyApkMode.FULL)
        return plan
    }

    val cached = checkNotNull(plan.cachedUnsigned) { "${plan.mode} without cache file" }
    try {
        if (!cached.isFile || cached.length() == 0L) throw IOException("Unsigned APK cache unavailable")
        when (plan.mode) {
            IncrementalBuildMode.REUSE_UNSIGNED -> cached.copyTo(output, overwrite = true, bufferSize = 256 * 1024)
            IncrementalBuildMode.CONTENT_OVERLAY -> modify(cached, ModifyApkMode.CONTENT_OVERLAY)
            IncrementalBuildMode.FULL -> error("Unexpected full build")
        }
        return plan
    } catch (e: CancellationException) {
        throw e
    } catch (failure: Exception) {
        currentCoroutineContext().ensureActive()
        onFallback(failure)
        if (output.exists() && !output.delete()) throw IOException("Cannot remove partial APK: $output", failure)
        modify(template, ModifyApkMode.FULL)
        return plan.copy(mode = IncrementalBuildMode.FULL, cachedUnsigned = null, reason = "fallbackFull:${plan.reason}")
    }
}
