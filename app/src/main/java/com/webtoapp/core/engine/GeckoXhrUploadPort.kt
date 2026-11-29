package com.webtoapp.core.engine

import android.os.Handler
import android.os.Looper
import com.webtoapp.core.webview.BridgeHttpCancellation
import com.webtoapp.core.webview.NativeBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension

internal object GeckoXhrUploadPort {
    fun attach(port: WebExtension.Port, bridge: NativeBridge, callerUrl: String, scope: CoroutineScope) {
        val transfer = BridgeHttpCancellation()
        val handler = Handler(Looper.getMainLooper())
        var started = false
        port.setDelegate(object : WebExtension.PortDelegate {
            override fun onPortMessage(message: Any, port: WebExtension.Port) {
                if (started || transfer.isClosed()) return
                started = true
                scope.launch(Dispatchers.IO) {
                    val response = bridge.httpRequestWithUploadProgress(
                        message.toString(), callerUrl, transfer
                    ) { loaded, total ->
                        handler.post {
                            if (!transfer.isClosed()) {
                                port.postMessage(JSONObject().put("loaded", loaded).put("total", total))
                            }
                        }
                    }
                    handler.post {
                        if (!transfer.isClosed()) port.postMessage(JSONObject().put("response", response))
                    }
                }
            }

            override fun onDisconnect(port: WebExtension.Port) {
                transfer.close()
            }
        })
    }
}
