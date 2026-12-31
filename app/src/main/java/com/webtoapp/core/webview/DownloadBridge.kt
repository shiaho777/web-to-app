package com.webtoapp.core.webview

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.DownloadLocationMode
import android.os.Environment
import android.util.Base64
import android.webkit.JavascriptInterface
import android.widget.Toast
import com.webtoapp.core.i18n.Strings
import com.webtoapp.util.DownloadArtifact
import com.webtoapp.util.ApkDownloadHandoff
import com.webtoapp.util.DownloadNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.webtoapp.util.DownloadStorage
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.io.InputStream

class DownloadBridge(
    private val context: Context,
    private val scope: CoroutineScope,
    private val downloadLocationMode: DownloadLocationMode = DownloadLocationMode.SYSTEM_DOWNLOAD,
    private val customDownloadDirUri: String = "",
    private val mediaAlbumName: String = "",
    private val openDownloadedApks: Boolean = false,
    private val currentPageUrl: () -> String? = { null }
) {
    private val storage = DownloadStorage(context, downloadLocationMode, customDownloadDirUri, mediaAlbumName)
    private val notificationManager = DownloadNotificationManager.getInstance(context)

    private data class ChunkedDownload(
        val filename: String,
        val mimeType: String,
        val totalSize: Long,
        val outputStream: java.io.OutputStream,
        val file: File,
        val notificationId: Int,
        val handoff: ApkDownloadHandoff?,
        var receivedChunks: Int = 0,
        var totalChunks: Int = 0
    )
    private val chunkedDownloads = java.util.concurrent.ConcurrentHashMap<String, ChunkedDownload>()
    companion object {
        const val JS_INTERFACE_NAME = "AndroidDownload"

        private val UNSAFE_FILENAME_CHARS_REGEX = Regex("[/\\\\:*?\"<>|]")

        private const val BLOB_CACHE_HOOK_JS = """
            (function() {
                if (window._wtaBlobCacheHooked) return;
                window._wtaBlobCacheHooked = true;
                const blobUrlMap = window.__wtaBlobMap || (window.__wtaBlobMap = new Map());
                const blobNameMap = window.__wtaBlobNameMap || (window.__wtaBlobNameMap = new Map());
                const BLOB_CACHE_CAP = 200;
                const blobCachePut = function(url, blob) {
                    if (blobUrlMap.has(url)) blobUrlMap.delete(url);
                    blobUrlMap.set(url, blob);
                    while (blobUrlMap.size > BLOB_CACHE_CAP) {
                        blobUrlMap.delete(blobUrlMap.keys().next().value);
                    }
                };
                const originalCreateObjectURL = URL.createObjectURL.bind(URL);
                const originalRevokeObjectURL = URL.revokeObjectURL.bind(URL);
                URL.createObjectURL = function(blob) {
                    const url = originalCreateObjectURL(blob);
                    if (blob instanceof Blob) {
                        blobCachePut(url, blob);
                        if (blob.name) blobNameMap.set(url, blob.name);
                    }
                    return url;
                };
                URL.revokeObjectURL = function(url) {
                    setTimeout(function() { blobUrlMap.delete(url); blobNameMap.delete(url); }, 30000);
                    return originalRevokeObjectURL(url);
                };
                document.addEventListener('click', function(e) {
                    var target = e.target;
                    while (target && target.tagName !== 'A') {
                        target = target.parentElement;
                    }
                    if (!target || target.tagName !== 'A') return;
                    var href = target.href || '';
                    if (href.indexOf('blob:') !== 0 && href.indexOf('data:') !== 0) return;
                    var dl = target.getAttribute('download');
                    if (dl) blobNameMap.set(href, dl);
                }, true);

                const blobSeenQueries = new Set();
                window.addEventListener('message', function(e) {
                    const d = e && e.data;
                    if (!d || d.__wta_blob_q__ !== true) return;
                    const hit = blobUrlMap.get(d.url);
                    if (hit && e.source) {
                        try { e.source.postMessage({__wta_blob_a__: true, id: d.id, url: d.url, blob: hit}, '*'); } catch (err) {}
                    }
                    if (!blobSeenQueries.has(d.id)) {
                        blobSeenQueries.add(d.id);
                        if (blobSeenQueries.size > 200) blobSeenQueries.clear();
                        const frames = document.querySelectorAll('iframe,frame');
                        for (let i = 0; i < frames.length; i++) {
                            try { if (frames[i].contentWindow) frames[i].contentWindow.postMessage(d, '*'); } catch (err) {}
                        }
                    }
                });
                window.addEventListener('message', function(e) {
                    const d = e && e.data;
                    if (!d || d.__wta_blob_a__ !== true) return;
                    const pending = window.__wtaBlobPending;
                    const cb = pending && pending[d.id];
                    if (cb) {
                        delete pending[d.id];
                        if (d.blob instanceof Blob) blobCachePut(d.url, d.blob);
                        cb(d.blob instanceof Blob ? d.blob : null);
                    }
                });
                window.__wtaQueryBlobFromFrames = function(url, timeoutMs) {
                    return new Promise(function(resolve) {
                        const pending = window.__wtaBlobPending || (window.__wtaBlobPending = {});
                        const id = 'q' + Math.random().toString(36).slice(2) + Date.now();
                        let done = false;
                        const finish = function(b) { if (!done) { done = true; delete pending[id]; resolve(b); } };
                        pending[id] = finish;
                        const msg = {__wta_blob_q__: true, id: id, url: url};
                        try { if (window.parent && window.parent !== window) window.parent.postMessage(msg, '*'); } catch (e) {}
                        try { if (window.top && window.top !== window && window.top !== window.parent) window.top.postMessage(msg, '*'); } catch (e) {}
                        const frames = document.querySelectorAll('iframe,frame');
                        for (let i = 0; i < frames.length; i++) {
                            try { if (frames[i].contentWindow) frames[i].contentWindow.postMessage(msg, '*'); } catch (e) {}
                        }
                        setTimeout(function() { finish(null); }, timeoutMs || 1500);
                    });
                };
                window.__wtaResolveBlob = async function(url) {
                    const local = blobUrlMap.get(url);
                    if (local) return local;
                    const remote = await window.__wtaQueryBlobFromFrames(url, 1500);
                    if (remote) return remote;
                    try {
                        const response = await fetch(url);
                        return await response.blob();
                    } catch (e) {
                        return null;
                    }
                };

                if (window.Worker && !window.__wtaWorkerPatched) {
                    window.__wtaWorkerPatched = true;
                    const OriginalWorker = window.Worker;
                    const workerPreamble =
                        "(function(){var _c=self.URL.createObjectURL.bind(self.URL);" +
                        "self.URL.createObjectURL=function(b){var u=_c(b);" +
                        "if(b instanceof Blob){try{self.postMessage({__wta_blob_reg__:1,url:u,blob:b});}catch(e){}}" +
                        "return u;};})();\n";
                    window.Worker = function(scriptURL, options) {
                        try {
                            if (options && options.type === 'module') {
                                return new OriginalWorker(scriptURL, options);
                            }
                            var absUrl = new URL(String(scriptURL),
                                (document.baseURI || location.href)).href;
                            var wrapped = new Blob(
                                [workerPreamble, "importScripts(" + JSON.stringify(absUrl) + ");\n"],
                                {type: 'text/javascript'}
                            );
                            const w = new OriginalWorker(URL.createObjectURL(wrapped), options);
                            let userOnMessage = null;
                            const userListeners = [];
                            w.addEventListener('message', function(e) {
                                const d = e.data;
                                if (d && d.__wta_blob_reg__ === 1) {
                                    if (d.blob instanceof Blob) blobCachePut(d.url, d.blob);
                                    return;
                                }
                                if (userOnMessage) userOnMessage.call(w, e);
                                for (let i = 0; i < userListeners.length; i++) userListeners[i].call(w, e);
                            });
                            w.addEventListener = function(type, fn, opts) {
                                if (type === 'message') { userListeners.push(fn); return; }
                                OriginalWorker.prototype.addEventListener.call(w, type, fn, opts);
                            };
                            w.removeEventListener = function(type, fn, opts) {
                                if (type === 'message') {
                                    const idx = userListeners.indexOf(fn);
                                    if (idx >= 0) userListeners.splice(idx, 1);
                                    return;
                                }
                                OriginalWorker.prototype.removeEventListener.call(w, type, fn, opts);
                            };
                            Object.defineProperty(w, 'onmessage', {
                                get: function() { return userOnMessage; },
                                set: function(fn) { userOnMessage = fn; }
                            });
                            return w;
                        } catch (e) {
                            return new OriginalWorker(scriptURL, options);
                        }
                    };
                    window.Worker.prototype = OriginalWorker.prototype;
                    try { Object.setPrototypeOf(window.Worker, OriginalWorker); } catch (e) {}
                }
            })();
        """

        fun getBlobCacheHookScript(): String = BLOB_CACHE_HOOK_JS

        fun getInjectionScript(): String {

            val msgPreparingDownload = Strings.preparingDownload
            val msgCannotGetFileData = Strings.cannotGetFileData
            val msgDownloadUnavailable = Strings.downloadUnavailable
            val msgProcessFileFailed = Strings.processFileFailed
            val msgReadFileFailed = Strings.readFileFailed
            val msgDownloadFailed = Strings.downloadFailedPrefix

            return """
            (function() {
                if (window._downloadBridgeInjected) return;
                window._downloadBridgeInjected = true;

                console.log('[DownloadBridge] Starting injection...');
                const originalCreateElement = document.createElement.bind(document);
                ${getBlobCacheHookScript()}
                const blobUrlMap = window.__wtaBlobMap || (window.__wtaBlobMap = new Map());
                function downloadNamedLink(link, href, filename) {
                    const metaPolicy = document.querySelector('meta[name="referrer" i]')?.content || '';
                    const policy = link.relList.contains('noreferrer') ? 'no-referrer' : link.referrerPolicy || metaPolicy;
                    window.AndroidDownload.downloadNamed(href, filename, navigator.userAgent || '', policy);
                }
                document.createElement = function(tagName) {
                    const element = originalCreateElement(tagName);

                    if (tagName.toLowerCase() === 'a') {
                        const originalClick = element.click.bind(element);
                        element.click = function() {
                            const href = element.href || '';
                            const download = element.getAttribute('download');

                            console.log('[DownloadBridge] <a>.click() intercepted:', href.substring(0, 100), 'download:', download);

                            if (element.getAttribute('data-wta-bypass') === '1') {
                                return originalClick();
                            }

                            if (href.startsWith('blob:') && download) {
                                console.log('[DownloadBridge] Handling blob download programmatically');
                                handleBlobDownload(href, download);
                                return;
                            }

                            if (href.startsWith('data:') && download) {
                                console.log('[DownloadBridge] Handling data URL download programmatically');
                                handleDataUrlDownload(href, download);
                                return;
                            }

                            if (download && (href.startsWith('http:') || href.startsWith('https:')) &&
                                window.AndroidDownload && window.AndroidDownload.downloadNamed) {
                                downloadNamedLink(element, href, download);
                                return;
                            }

                            return originalClick();
                        };
                    }

                    return element;
                };

                document.addEventListener('click', function(e) {
                    let target = e.target;
                    while (target && target.tagName !== 'A') {
                        target = target.parentElement;
                    }

                    if (target && target.tagName === 'A') {
                        const href = target.href || '';
                        const download = target.getAttribute('download');

                        if (href.startsWith('blob:') && download) {
                            if (target.getAttribute('data-wta-bypass') === '1') return true;
                            e.preventDefault();
                            e.stopPropagation();
                            console.log('[DownloadBridge] Handling blob download from click event');
                            handleBlobDownload(href, download);
                            return false;
                        }

                        if (href.startsWith('data:') && download) {
                            e.preventDefault();
                            e.stopPropagation();
                            console.log('[DownloadBridge] Handling data URL download from click event');
                            handleDataUrlDownload(href, download);
                            return false;
                        }

                        if (download && (href.startsWith('http:') || href.startsWith('https:')) &&
                            window.AndroidDownload && window.AndroidDownload.downloadNamed) {
                            e.preventDefault();
                            e.stopPropagation();
                            downloadNamedLink(target, href, download);
                            return false;
                        }
                    }
                }, true);

                const originalWindowOpen = window.open;
                if (originalWindowOpen) {
                    window.open = function(url, target, features) {
                        if (typeof url === 'string' &&
                            (url.indexOf('blob:') === 0 || url.indexOf('data:') === 0)) {
                            (async function() {
                                if (url.indexOf('data:') === 0) {
                                    handleDataUrlDownload(url, '');
                                    return;
                                }
                                const blob = await window.__wtaResolveBlob(url);
                                if (blob) {
                                    const remembered = (window.__wtaBlobNameMap && window.__wtaBlobNameMap.get(url)) || blob.name || '';
                                    handleBlobDownload(url, remembered);
                                } else {
                                    try { originalWindowOpen.call(window, url, target, features); } catch (e) {}
                                }
                            })();
                            return null;
                        }
                        return originalWindowOpen.apply(window, arguments);
                    };
                }

                const LARGE_FILE_THRESHOLD = 10 * 1024 * 1024;
                const CHUNK_SIZE = 512 * 1024;
                function shouldInterceptBlob(blob) {
                    var scope = (typeof window.__wta_blob_intercept_scope__ === 'string')
                        ? window.__wta_blob_intercept_scope__ : 'ALL';
                    if (scope === 'ALL') return true;
                    var threshold = (typeof window.__wta_blob_intercept_threshold_bytes__ === 'number')
                        ? window.__wta_blob_intercept_threshold_bytes__ : 0;
                    return !!(blob && typeof blob.size === 'number' && blob.size > threshold);
                }
                async function handleBlobDownload(blobUrl, filename) {
                    try {
                        console.log('[DownloadBridge] handleBlobDownload:', blobUrl, filename);

                        if (window.AndroidDownload && window.AndroidDownload.showToast) {
                            window.AndroidDownload.showToast('$msgPreparingDownload' + filename);
                        }

                        let blob = await window.__wtaResolveBlob(blobUrl);

                        if (!blob) {
                            console.error('[DownloadBridge] Blob unresolvable (map miss, no frame answer, fetch failed)');
                            alert('$msgCannotGetFileData');
                            return;
                        }

                        if (!filename) {
                            filename = (window.__wtaBlobNameMap && window.__wtaBlobNameMap.get(blobUrl)) || blob.name || '';
                        }
                        console.log('[DownloadBridge] Blob obtained, type:', blob.type, 'size:', blob.size, 'name:', filename);

                        if (!shouldInterceptBlob(blob)) {
                            console.log('[DownloadBridge] Below intercept threshold, deferring to native download');
                            try {
                                var a = document.createElement('a');
                                a.setAttribute('data-wta-bypass', '1');
                                a.href = blobUrl;
                                a.download = filename || '';
                                a.style.display = 'none';
                                document.body.appendChild(a);
                                a.click();
                                document.body.removeChild(a);
                            } catch (e) {
                                console.warn('[DownloadBridge] Native fallback failed', e);
                            }
                            return;
                        }

                        const mimeType = blob.type || getMimeTypeFromFilename(filename) || 'application/octet-stream';

                        if (blob.size <= LARGE_FILE_THRESHOLD) {
                            await processSmallBlob(blob, filename, mimeType);
                        } else {
                            await processLargeBlobInChunks(blob, filename, mimeType);
                        }
                    } catch (error) {
                        console.error('[DownloadBridge] Blob download error:', error);
                        alert('$msgDownloadFailed' + error.message);
                    }
                }

                async function processSmallBlob(blob, filename, mimeType) {
                    return new Promise((resolve, reject) => {
                        const reader = new FileReader();

                        reader.onloadend = function() {
                            try {
                                const base64Data = reader.result.split(',')[1];
                                console.log('[DownloadBridge] Sending to native, base64 length:', base64Data ? base64Data.length : 0);

                                if (window.AndroidDownload && window.AndroidDownload.saveBase64File) {
                                    window.AndroidDownload.saveBase64File(base64Data, filename, mimeType);
                                    resolve();
                                } else {
                                    console.error('[DownloadBridge] AndroidDownload bridge not available');
                                    alert('$msgDownloadUnavailable');
                                    reject(new Error('Bridge not available'));
                                }
                            } catch (e) {
                                console.error('[DownloadBridge] Error processing blob:', e);
                                alert('$msgProcessFileFailed' + e.message);
                                reject(e);
                            }
                        };

                        reader.onerror = function() {
                            console.error('[DownloadBridge] FileReader error');
                            alert('$msgReadFileFailed');
                            reject(new Error('FileReader error'));
                        };

                        reader.readAsDataURL(blob);
                    });
                }

                async function processLargeBlobInChunks(blob, filename, mimeType) {
                    console.log('[DownloadBridge] Processing large file in chunks:', blob.size, 'bytes');

                    if (window.AndroidDownload && window.AndroidDownload.startChunkedDownload) {
                        const downloadId = window.AndroidDownload.startChunkedDownload(filename, mimeType, blob.size);
                        if (!downloadId) return;

                        let offset = 0;
                        const totalChunks = Math.ceil(blob.size / CHUNK_SIZE);
                        let currentChunk = 0;

                        function uint8ToBase64(uint8Array) {
                            const SUB_BATCH = 8192;
                            const parts = [];
                            for (let i = 0; i < uint8Array.length; i += SUB_BATCH) {
                                parts.push(String.fromCharCode.apply(null, uint8Array.subarray(i, i + SUB_BATCH)));
                            }
                            return btoa(parts.join(''));
                        }

                        const processNextChunk = () => {
                            if (offset >= blob.size) {
                                window.AndroidDownload.finishChunkedDownload(downloadId);
                                console.log('[DownloadBridge] Large file download complete');
                                return;
                            }

                            const chunk = blob.slice(offset, offset + CHUNK_SIZE);
                            chunk.arrayBuffer().then(function(arrayBuffer) {
                                const bytes = new Uint8Array(arrayBuffer);
                                const base64Chunk = uint8ToBase64(bytes);

                                window.AndroidDownload.appendChunk(downloadId, base64Chunk, currentChunk, totalChunks);

                                offset += CHUNK_SIZE;
                                currentChunk++;

                                setTimeout(processNextChunk, 0);
                            }).catch(function() {
                                window.AndroidDownload.finishChunkedDownload(downloadId);
                            });
                        };

                        processNextChunk();
                    } else {
                        console.warn('[DownloadBridge] Chunked download not supported, falling back to regular processing');
                        await processSmallBlob(blob, filename, mimeType);
                    }
                }

                function handleDataUrlDownload(dataUrl, filename) {
                    try {
                        console.log('[DownloadBridge] handleDataUrlDownload:', filename);

                        const parts = dataUrl.split(',');
                        const meta = parts[0];
                        const base64Data = parts[1];

                        const mimeMatch = meta.match(/data:([^;]+)/);
                        const mimeType = mimeMatch ? mimeMatch[1] : getMimeTypeFromFilename(filename) || 'application/octet-stream';

                        if (window.AndroidDownload && window.AndroidDownload.saveBase64File) {
                            window.AndroidDownload.saveBase64File(base64Data, filename, mimeType);
                        } else {
                            console.error('[DownloadBridge] AndroidDownload bridge not available');
                            alert('$msgDownloadUnavailable');
                        }
                    } catch (error) {
                        console.error('[DownloadBridge] Data URL download error:', error);
                        alert('$msgDownloadFailed' + error.message);
                    }
                }

                function getMimeTypeFromFilename(filename) {
                    const ext = filename.split('.').pop().toLowerCase();
                    const mimeTypes = {
                        'json': 'application/json',
                        'txt': 'text/plain',
                        'html': 'text/html',
                        'htm': 'text/html',
                        'css': 'text/css',
                        'js': 'application/javascript',
                        'xml': 'application/xml',
                        'csv': 'text/csv',
                        'pdf': 'application/pdf',
                        'zip': 'application/zip',
                        'png': 'image/png',
                        'jpg': 'image/jpeg',
                        'jpeg': 'image/jpeg',
                        'gif': 'image/gif',
                        'webp': 'image/webp',
                        'svg': 'image/svg+xml',
                        'mp3': 'audio/mpeg',
                        'mp4': 'video/mp4',
                        'webm': 'video/webm'
                    };
                    return mimeTypes[ext] || null;
                }

                window.nativeDownload = function(data, filename, mimeType) {
                    mimeType = mimeType || getMimeTypeFromFilename(filename) || 'application/octet-stream';

                    console.log('[DownloadBridge] nativeDownload called:', filename, mimeType);

                    if (typeof data === 'string') {
                        const base64 = btoa(unescape(encodeURIComponent(data)));
                        if (window.AndroidDownload && window.AndroidDownload.saveBase64File) {
                            window.AndroidDownload.saveBase64File(base64, filename, mimeType);
                        }
                    } else if (data instanceof Blob) {
                        const reader = new FileReader();
                        reader.onloadend = function() {
                            const base64Data = reader.result.split(',')[1];
                            if (window.AndroidDownload && window.AndroidDownload.saveBase64File) {
                                window.AndroidDownload.saveBase64File(base64Data, filename, mimeType);
                            }
                        };
                        reader.readAsDataURL(data);
                    } else if (data instanceof ArrayBuffer) {
                        const bytes = new Uint8Array(data);
                        let binary = '';
                        for (let i = 0; i < bytes.byteLength; i++) {
                            binary += String.fromCharCode(bytes[i]);
                        }
                        const base64 = btoa(binary);
                        if (window.AndroidDownload && window.AndroidDownload.saveBase64File) {
                            window.AndroidDownload.saveBase64File(base64, filename, mimeType);
                        }
                    }
                };

                window.nativeDownloadJSON = function(obj, filename) {
                    const json = JSON.stringify(obj, null, 2);
                    window.nativeDownload(json, filename || 'data.json', 'application/json');
                };

                window.nativeDownloadText = function(text, filename) {
                    window.nativeDownload(text, filename || 'text.txt', 'text/plain');
                };

                window.isNativeDownloadAvailable = function() {
                    return !!(window.AndroidDownload && window.AndroidDownload.saveBase64File);
                };

                console.log('[DownloadBridge] Injection complete, bridge available:', window.isNativeDownloadAvailable());
            })();
        """.trimIndent()
        }
    }

    @JavascriptInterface
    fun showToast(message: String) {
        scope.launch(Dispatchers.Main) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    @JavascriptInterface
    fun startResponseDownload(url: String, disposition: String, type: String, size: Long): String {
        val name = com.webtoapp.util.DownloadHelper.parseFileName(url, disposition, type)
        return startChunkedDownload(name, type, size)
    }

    @JavascriptInterface
    fun failResponseDownload(id: String, status: Int) {
        val error = IOException(if (status in 400..599) Strings.httpErrorCode(status) else Strings.downloadFailed)
        if (id.isEmpty()) {
            showToast(error.message ?: Strings.downloadFailed)
            return
        }
        val download = chunkedDownloads.remove(id) ?: return
        try {
            download.outputStream.close()
        } catch (e: IOException) {
            error.addSuppressed(e)
        } finally {
            download.file.delete()
        }
        scope.launch { reportFailure(download.filename, download.notificationId, error) }
    }

    @JavascriptInterface
    fun startChunkedDownload(filename: String, mimeType: String, totalSize: Long): String {
        val downloadId = java.util.UUID.randomUUID().toString()
        val safeFilename = sanitizeFilename(filename)

        try {

            val tempDir = context.cacheDir
            val tempFile = File(tempDir, "download_$downloadId.part")
            val outputStream = java.io.FileOutputStream(tempFile)

            val notificationId = notificationManager.showIndeterminateProgress(safeFilename)

            chunkedDownloads[downloadId] = ChunkedDownload(
                filename = safeFilename,
                mimeType = mimeType,
                totalSize = totalSize,
                outputStream = outputStream,
                file = tempFile,
                notificationId = notificationId,
                handoff = ApkDownloadHandoff.capture(context, openDownloadedApks)
            )

            AppLogger.d("DownloadBridge", "Starting chunked download: id=$downloadId, file=$safeFilename, size=$totalSize")

            scope.launch(Dispatchers.Main) {
                Toast.makeText(context, Strings.startDownload.replace("%s", safeFilename), Toast.LENGTH_SHORT).show()
            }

            return downloadId
        } catch (e: Exception) {
            scope.launch(Dispatchers.Main) { Toast.makeText(context, Strings.saveFailed, Toast.LENGTH_SHORT).show() }
            AppLogger.e("DownloadBridge", "Failed to create chunked download", e)
            return ""
        }
    }

    @JavascriptInterface
    fun appendChunk(downloadId: String, base64Chunk: String, chunkIndex: Int, totalChunks: Int) {
        val download = chunkedDownloads[downloadId] ?: return
        try {
            if (totalChunks <= 0 || chunkIndex != download.receivedChunks || chunkIndex >= totalChunks ||
                (download.totalChunks != 0 && download.totalChunks != totalChunks)
            ) throw IOException(Strings.downloadFailed)
            download.totalChunks = totalChunks
            download.outputStream.write(Base64.decode(base64Chunk, Base64.DEFAULT))
            download.receivedChunks++
            val progress = (download.receivedChunks * 100L / totalChunks).toInt()
            if (progress % 5 == 0) {
                notificationManager.updateProgress(download.notificationId, download.filename, progress)
            }
        } catch (e: Exception) {
            if (chunkedDownloads.remove(downloadId, download)) {
                try {
                    download.outputStream.close()
                } catch (closeError: IOException) {
                    e.addSuppressed(closeError)
                }
                download.file.delete()
                scope.launch { reportFailure(download.filename, download.notificationId, e) }
            }
        }
    }

    @JavascriptInterface
    fun finishChunkedDownload(downloadId: String) {
        val download = chunkedDownloads.remove(downloadId) ?: return
        scope.launch(Dispatchers.IO) {
            try {
                download.outputStream.close()
                if (download.receivedChunks != download.totalChunks ||
                    (download.totalSize > 0 && download.file.length() != download.totalSize)
                ) throw IOException(Strings.downloadFailed)
                persist(download.filename, download.mimeType, download.notificationId, download.handoff, download.file.length()) {
                    download.file.inputStream()
                }
            } catch (e: Exception) {
                reportFailure(download.filename, download.notificationId, e)
            } finally {
                download.file.delete()
            }
        }
    }

    fun saveExternalDownload(input: InputStream, filename: String, mimeType: String) {
        saveStream(filename) { file ->
            input.use { stream -> file.outputStream().use { stream.copyTo(it, 65536) } }
            mimeType
        }
    }

    internal fun downloadUrl(url: String, filename: String, mimeType: String, headers: Map<String, String> = emptyMap()) {
        saveStream(filename) { file ->
            val address = java.net.URL(url)
            if (address.protocol != "http" && address.protocol != "https") throw IOException(Strings.downloadFailed)
            val connection = address.openConnection() as java.net.HttpURLConnection
            try {
                connection.connectTimeout = 30000
                connection.readTimeout = 30000
                if (mimeType.isEmpty() && headers.keys.none { it.equals("User-Agent", true) }) {
                    connection.setRequestProperty("User-Agent",
                        "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.120 Mobile Safari/537.36")
                }
                headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
                val status = connection.responseCode
                if (status != 200) throw IOException(Strings.httpErrorCode(status))
                val type = mimeType.ifBlank { connection.contentType.orEmpty() }
                if (DownloadArtifact.isApk(filename, type) && connection.contentType?.startsWith("text/html", true) == true) {
                    throw IOException(Strings.downloadFailed)
                }
                connection.inputStream.use { input -> file.outputStream().use { input.copyTo(it, 65536) } }
                type
            } finally {
                connection.disconnect()
            }
        }
    }

    internal fun saveStream(filename: String, stage: suspend (File) -> String) {
        val name = sanitizeFilename(filename)
        val handoff = ApkDownloadHandoff.capture(context, openDownloadedApks)
        scope.launch(Dispatchers.IO) {
            val id = notificationManager.showIndeterminateProgress(name)
            val temp = File(context.cacheDir, "download_${java.util.UUID.randomUUID()}.part")
            try {
                val mime = stage(temp)
                persist(name, mime, id, handoff, temp.length()) { temp.inputStream() }
            } catch (e: Exception) {
                reportFailure(name, id, e)
            } finally {
                temp.delete()
            }
        }
    }

    @JavascriptInterface
    fun saveBase64File(base64Data: String, filename: String, mimeType: String) {
        val name = sanitizeFilename(filename)
        val handoff = ApkDownloadHandoff.capture(context, openDownloadedApks)
        scope.launch(Dispatchers.IO) {
            val id = notificationManager.showIndeterminateProgress(name)
            try {
                val bytes = Base64.decode(base64Data, Base64.DEFAULT)
                persist(name, mimeType, id, handoff, bytes.size.toLong()) { bytes.inputStream() }
            } catch (e: Exception) {
                reportFailure(name, id, e)
            }
        }
    }

    private suspend fun persist(
        name: String, mime: String, id: Int, handoff: ApkDownloadHandoff?, size: Long, source: () -> InputStream
    ) {
        if (size == 0L && DownloadArtifact.isApk(name, mime)) throw IOException(Strings.notifDownloadEmptyResponse)
        val saved = storage.save(name, mime, source = source)
        storage.report(saved, name, mime, id, handoff)
    }

    private suspend fun reportFailure(name: String, id: Int, error: Exception) {
        if (error is CancellationException) {
            notificationManager.cancelProgress(id)
            throw error
        }
        AppLogger.e("DownloadBridge", "Download failed", error)
        withContext(Dispatchers.Main) {
            val reason = error.message ?: Strings.cannotWriteFile
            Toast.makeText(context, Strings.saveFailedWithReason.replace("%s", reason), Toast.LENGTH_LONG).show()
            notificationManager.showSaveFailed(name, reason, id)
        }
    }

    @JavascriptInterface
    fun saveTextFile(content: String, filename: String) {
        val base64Data = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.DEFAULT)
        saveBase64File(base64Data, filename, "text/plain")
    }

    @JavascriptInterface
    fun saveJsonFile(jsonContent: String, filename: String) {
        val base64Data = Base64.encodeToString(jsonContent.toByteArray(Charsets.UTF_8), Base64.DEFAULT)
        val safeFilename = if (filename.endsWith(".json")) filename else "$filename.json"
        saveBase64File(base64Data, safeFilename, "application/json")
    }

    @JavascriptInterface
    fun downloadNamed(url: String, filename: String, userAgent: String) =
        downloadNamed(url, filename, userAgent, "")

    @JavascriptInterface
    fun downloadNamed(url: String, filename: String, userAgent: String, referrerPolicy: String) {
        val safe = sanitizeFilename(filename).ifBlank { return }
        val quoted = safe.replace("\"", "")
        scope.launch(Dispatchers.Main) {
            com.webtoapp.util.DownloadHelper.handleDownload(
                context = context,
                url = url,
                userAgent = userAgent,
                contentDisposition = "attachment; filename=\"$quoted\"",
                mimeType = "",
                referrer = WebDownloadReferrer.fromPage(url, currentPageUrl(), referrerPolicy),
                downloadLocationMode = downloadLocationMode,
                customDownloadDirUri = customDownloadDirUri,
                albumName = mediaAlbumName,
                openDownloadedApks = openDownloadedApks
            )
        }
    }

    @JavascriptInterface
    fun isAvailable(): Boolean = true

    @JavascriptInterface
    fun getDownloadPath(): String {
        return when (downloadLocationMode) {
            DownloadLocationMode.APP_PRIVATE -> {
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.absolutePath
                    ?: context.filesDir.absolutePath
            }
            DownloadLocationMode.ASK -> ""
            DownloadLocationMode.CUSTOM -> {
                storage.customLocation()
            }
            DownloadLocationMode.SYSTEM_DOWNLOAD -> getPublicDownloadsDir().absolutePath
        }
    }

    @Suppress("DEPRECATION")
    private fun getPublicDownloadsDir(): File =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    private fun sanitizeFilename(filename: String): String {

        var safe = filename.replace(UNSAFE_FILENAME_CHARS_REGEX, "_")

        if (safe.length > 200) {
            val ext = safe.substringAfterLast(".", "")
            val name = safe.substringBeforeLast(".")
            safe = if (ext.isNotEmpty()) {
                "${name.take(190)}.$ext"
            } else {
                name.take(200)
            }
        }

        if (safe.isBlank()) {
            safe = "download_${System.currentTimeMillis()}"
        }

        return safe
    }
}
