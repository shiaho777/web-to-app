package com.webtoapp.core.webview

internal object PrivateNetworkApiBridgeScriptHolder {
    val SCRIPT: String = """
            (function() {
                'use strict';

                function isPrivateHost(host) {
                    if (!host) return false;
                    host = String(host).toLowerCase().replace(/^\[/, '').replace(/\]$/, '');
                    if (host === 'localhost' || host === '127.0.0.1' || host === '10.0.2.2' || host === '::1') return true;
                    if (host.endsWith('.local')) return true;
                    var parts = host.split('.');
                    if (parts.length !== 4) return false;
                    var nums = [];
                    for (var i = 0; i < parts.length; i++) {
                        if (!/^\d+$/.test(parts[i])) return false;
                        var n = Number(parts[i]);
                        if (n < 0 || n > 255) return false;
                        nums.push(n);
                    }
                    return nums[0] === 10 ||
                        (nums[0] === 172 && nums[1] >= 16 && nums[1] <= 31) ||
                        (nums[0] === 192 && nums[1] === 168) ||
                        nums[0] === 127;
                }

                function isLocalPackagedPage() {
                    return isPrivateHost(window.location.hostname);
                }

                if (!isLocalPackagedPage()) return;
                if (window.__wta_private_network_api_bridge__) return;
                window.__wta_private_network_api_bridge__ = true;

                var nativeFetch = window.fetch ? window.fetch.bind(window) : null;
                var NativeXHR = window.XMLHttpRequest;

                function shouldBridge(url) {
                    try {
                        var parsed = new URL(String(url), window.location.href);
                        if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return false;
                        var scope = (typeof window.__wta_private_network_scope__ === 'string')
                            ? window.__wta_private_network_scope__ : 'LOCAL_ONLY';
                        if (parsed.hostname.toLowerCase() === window.location.hostname.toLowerCase() && parsed.port === window.location.port) {
                            return false;
                        }
                        if (scope === 'CORS_BYPASS') return true;
                        if (scope === 'LOCAL_ONLY' && !isPrivateHost(parsed.hostname)) return false;
                        return true;
                    } catch (e) {
                        return false;
                    }
                }

                function bytesToBase64(bytes) {
                    var binary = '';
                    var chunkSize = 0x8000;
                    for (var i = 0; i < bytes.length; i += chunkSize) {
                        var chunk = bytes.subarray(i, i + chunkSize);
                        binary += String.fromCharCode.apply(null, chunk);
                    }
                    return btoa(binary);
                }

                function textToBase64(text) {
                    return bytesToBase64(new TextEncoder().encode(String(text)));
                }

                function base64ToBytes(base64) {
                    var binary = atob(base64 || '');
                    var bytes = new Uint8Array(binary.length);
                    for (var i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
                    return bytes;
                }

                function bodyToBase64(body) {
                    if (body == null) return Promise.resolve('');
                    if (typeof body === 'string') return Promise.resolve(textToBase64(body));
                    if (body instanceof URLSearchParams) return Promise.resolve(textToBase64(body.toString()));
                    if (body instanceof ArrayBuffer) return Promise.resolve(bytesToBase64(new Uint8Array(body)));
                    if (ArrayBuffer.isView(body)) return Promise.resolve(bytesToBase64(new Uint8Array(body.buffer, body.byteOffset, body.byteLength)));
                    if (typeof Blob !== 'undefined' && body instanceof Blob) {
                        return new Promise(function(resolve, reject) {
                            var reader = new FileReader();
                            reader.onload = function() {
                                var result = String(reader.result || '');
                                resolve(result.indexOf(',') >= 0 ? result.split(',').pop() : '');
                            };
                            reader.onerror = function() { reject(reader.error || new Error('Blob read failed')); };
                            reader.readAsDataURL(body);
                        });
                    }
                    if (typeof Response !== 'undefined') {
                        var canWrap = (typeof FormData !== 'undefined' && body instanceof FormData) ||
                            (typeof Request !== 'undefined' && body instanceof Request) ||
                            (typeof ReadableStream !== 'undefined' && body instanceof ReadableStream);
                        if (canWrap) {
                            try {
                                return new Response(body).arrayBuffer().then(function(buf) {
                                    return bytesToBase64(new Uint8Array(buf));
                                });
                            } catch (e) {}
                        }
                    }
                    try {
                        return Promise.resolve(textToBase64(JSON.stringify(body)));
                    } catch (e) {
                        return Promise.resolve(textToBase64(String(body)));
                    }
                }

                function needsBrowserFetch(request, init) {
                    return request.mode !== 'cors' || request.credentials === 'include' ||
                        (request.redirect && request.redirect !== 'follow') || request.keepalive || request.integrity ||
                        request.cache === 'force-cache' ||
                        (typeof request.referrer === 'string' && request.referrer !== 'about:client') ||
                        request.referrerPolicy || (init && typeof ReadableStream !== 'undefined' &&
                            init.body instanceof ReadableStream);
                }

                function abortReason(signal) {
                    return signal.reason === undefined ? new DOMException('Request aborted', 'AbortError') : signal.reason;
                }

                window.__wtaNativeHttpPending = window.__wtaNativeHttpPending || {};
                window.__wtaNativeHttpResponse = function(id, raw) {
                    var p = window.__wtaNativeHttpPending[id];
                    if (p) { delete window.__wtaNativeHttpPending[id]; p(raw); }
                };
                window.__wtaNativeHttpUploadProgress = function(id, loaded, total) {
                    var pending = window.__wtaNativeHttpPending[id];
                    if (pending && pending.upload) pending.upload(loaded, total);
                };
                var nativeHttpSeq = 0;

                function parseBridgeResult(raw) {
                    var result = JSON.parse(raw || '{}');
                    if (!result.ok) {
                        throw new TypeError(result.message || result.error || 'Private network request failed');
                    }
                    return result;
                }

                function hasNativeHttpRequest() {
                    return window.NativeBridge && (typeof window.NativeBridge.httpRequestStreamAsync === 'function' ||
                        typeof window.NativeBridge.httpRequestAsync === 'function' ||
                        typeof window.NativeBridge.httpRequest === 'function');
                }

                function nativeHttpRequest(payload, signal, stream, uploadProgress) {
                    if (!hasNativeHttpRequest()) {
                        return Promise.reject(new TypeError(
                            'Native private network bridge is unavailable. ' +
                            'Enable "Private network bridge" (or CORS bypass) for this app in the WebToApp editor and rebuild.'
                        ));
                    }
                    return bodyToBase64(payload.body).then(function(bodyBase64) {
                        if (signal && signal.aborted) throw abortReason(signal);
                        var requestJson = JSON.stringify({
                            url: payload.url,
                            method: payload.method || 'GET',
                            headers: payload.headers || {},
                            bodyBase64: bodyBase64,
                            reportUpload: uploadProgress ? true : undefined
                        });
                        var asyncRequest = stream && typeof window.NativeBridge.httpRequestStreamAsync === 'function'
                            ? window.NativeBridge.httpRequestStreamAsync : window.NativeBridge.httpRequestAsync;
                        if (typeof asyncRequest === 'function') {
                            return new Promise(function(resolve, reject) {
                                var id = 'h' + (++nativeHttpSeq) + '_' + Date.now() + '_' + Math.random().toString(36).slice(2);
                                var handoffTimer;
                                function cleanup() {
                                    clearTimeout(handoffTimer);
                                    delete window.__wtaNativeHttpPending[id];
                                    if (signal) signal.removeEventListener('abort', onAbort);
                                }
                                function cancel(reason) {
                                    cleanup();
                                    if (typeof window.NativeBridge.cancelHttpRequest === 'function') {
                                        window.NativeBridge.cancelHttpRequest(id);
                                    }
                                    reject(reason);
                                }
                                function onAbort() {
                                    cancel(abortReason(signal));
                                }
                                handoffTimer = setTimeout(function() {
                                    cancel(new DOMException('Native HTTP response timed out', 'TimeoutError'));
                                }, 120000);
                                window.__wtaNativeHttpPending[id] = function(raw) {
                                    cleanup();
                                    resolve(raw);
                                };
                                window.__wtaNativeHttpPending[id].upload = uploadProgress;
                                if (signal) signal.addEventListener('abort', onAbort, { once: true });
                                try {
                                    asyncRequest.call(window.NativeBridge, requestJson, id);
                                } catch (e) {
                                    cleanup();
                                    reject(e);
                                }
                            }).then(parseBridgeResult);
                        }
                        var raw = window.NativeBridge.httpRequest(requestJson);
                        if (raw && typeof raw.then === 'function') return raw.then(parseBridgeResult);
                        return parseBridgeResult(raw);
                    });
                }

                var bodyReads = Object.create(null);
                window.__wtaNativeHttpChunk = function(id, chunk) {
                    var read = bodyReads[id];
                    if (read) read(chunk);
                };

                function releaseBridgeBody(result) {
                    if (result.bodyId) {
                        window.NativeBridge.cancelHttpRequest(result.bodyId);
                        result.bodyId = null;
                    }
                }

                function bridgeBody(result, signal) {
                    if (!result.bodyId) return result.bodyBase64 ? base64ToBytes(result.bodyBase64) : null;
                    var id = result.bodyId;
                    var controller;
                    var pending;
                    var timer;

                    function finishRead() {
                        clearTimeout(timer);
                        delete bodyReads[id];
                        if (pending) pending();
                        pending = null;
                    }

                    function close() {
                        finishRead();
                        if (signal) signal.removeEventListener('abort', onAbort);
                        releaseBridgeBody(result);
                    }

                    function fail(error) {
                        close();
                        controller.error(error);
                    }

                    function onAbort() {
                        fail(abortReason(signal));
                    }

                    return new ReadableStream({
                        start: function(stream) {
                            controller = stream;
                            if (signal && signal.aborted) onAbort();
                            else if (signal) signal.addEventListener('abort', onAbort, { once: true });
                        },
                        pull: function() {
                            return new Promise(function(resolve) {
                                pending = resolve;
                                bodyReads[id] = function(chunk) {
                                    finishRead();
                                    if (chunk === null) return fail(new TypeError('Native HTTP response interrupted'));
                                    if (chunk === '') {
                                        close();
                                        controller.close();
                                        return;
                                    }
                                    try {
                                        controller.enqueue(base64ToBytes(chunk));
                                    } catch (error) {
                                        fail(error);
                                    }
                                };
                                timer = setTimeout(function() {
                                    fail(new DOMException('Native HTTP read timed out', 'TimeoutError'));
                                }, 125000);
                                try {
                                    if (!window.NativeBridge.readHttpBody(id)) {
                                        fail(new TypeError('Native HTTP response is unavailable'));
                                    }
                                } catch (error) {
                                    fail(error);
                                }
                            });
                        },
                        cancel: close
                    }, {
                        highWaterMark: 65536,
                        size: function(bytes) { return bytes.byteLength; }
                    });
                }

                async function fetchViaBridge(request, isWrite) {
                    var signal = request.signal;
                    if (signal && signal.aborted) throw abortReason(signal);
                    var headers = Object.create(null);
                    request.headers.forEach(function(value, key) { headers[key] = value; });
                    if (isWrite) headers.origin = typeof window.origin === 'string' ? window.origin : window.location.origin;
                    var result = await nativeHttpRequest({
                        url: request.url,
                        method: request.method,
                        headers: headers,
                        body: request.body === null ? null : await request.arrayBuffer()
                    }, signal, true);
                    var status = Number(result.status || 0);
                    try {
                        if (signal && signal.aborted) throw abortReason(signal);
                        var body = request.method === 'HEAD' || status === 204 || status === 205 || status === 304
                            ? null : bridgeBody(result, signal);
                        return new Response(body, {
                            status: status,
                            statusText: String(result.statusText || ''),
                            headers: result.headers || {}
                        });
                    } catch (error) {
                        releaseBridgeBody(result);
                        throw error;
                    }
                }

                if (nativeFetch) {
                    window.fetch = async function(input, init) {
                        var request = new Request(input, init);
                        var isCorsBypass = window.__wta_private_network_scope__ === 'CORS_BYPASS';
                        var method = request.method.toUpperCase();
                        var isRead = method === 'GET' || method === 'HEAD';
                        var isWrite = method === 'POST' || method === 'PUT' || method === 'PATCH' || method === 'DELETE';
                        if (!shouldBridge(request.url) || !hasNativeHttpRequest() ||
                            (!isRead && (!isCorsBypass || !isWrite)) || (isCorsBypass && needsBrowserFetch(request, init))) {
                            return nativeFetch(request);
                        }
                        if (isCorsBypass && isRead) {
                            try {
                                return await nativeFetch(request);
                            } catch (error) {
                                if (!error || error.name !== 'TypeError' || (request.signal && request.signal.aborted)) throw error;
                            }
                        }
                        return fetchViaBridge(request, isWrite);
                    };
                }

                ${PrivateNetworkXhrScript.SOURCE}
            })();
        """.trimIndent()
}
