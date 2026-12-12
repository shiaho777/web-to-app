package com.webtoapp.core.update

import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class UpdateRoutes private constructor(val direct: String) {
    suspend fun <T> fetch(request: suspend (url: String, isMirror: Boolean) -> T): T {
        currentCoroutineContext().ensureActive()
        try {
            return request(direct, false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w("UpdateRoutes", "GitHub failed for $direct: ${e.message}")
        }
        currentCoroutineContext().ensureActive()
        return request("$MIRROR$direct", true)
    }

    companion object {
        const val OWNER = "shiaho777"
        const val REPO = "web-to-app"
        private const val MIRROR = "https://v6.gh-proxy.org/"
        private const val RELEASES = "https://api.github.com/repos/$OWNER/$REPO/releases"
        private const val ASSETS = "https://github.com/$OWNER/$REPO/releases/download/"

        val latest = UpdateRoutes("$RELEASES/latest")
        val history = UpdateRoutes("$RELEASES?per_page=100")

        fun apk(url: String): UpdateRoutes? {
            val direct = url.removePrefix(MIRROR)
            if (!direct.startsWith(ASSETS) || !direct.endsWith(".apk", ignoreCase = true)) return null
            return UpdateRoutes(direct)
        }
    }
}
