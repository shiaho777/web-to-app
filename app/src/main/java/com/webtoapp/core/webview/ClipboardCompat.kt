package com.webtoapp.core.webview

import com.webtoapp.data.model.BridgeAccess
import com.webtoapp.data.model.BridgeFeature
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.bridgeAccess

internal val WebViewConfig.usesClipboardCompat: Boolean
    get() = javaScriptEnabled && bridgeAccess(BridgeFeature.CLIPBOARD) == BridgeAccess.BOTH

internal object ClipboardCompat {
    val install = """
        function installClipboard(copy, read) {
            'use strict';
            if (window !== window.top || window.__webtoapp_clipboard_polyfill__) return;
            var clipboard = navigator.clipboard || {};
            var gesture = null;
            function remember(event) {
                if (event.isTrusted && !document.hidden) gesture = {time:performance.now()};
            }
            function forget() { gesture = null; }
            ['click', 'pointerup', 'keydown'].forEach(function(type) {
                window.addEventListener(type, remember, true);
            });
            window.addEventListener('pagehide', forget, true);
            document.addEventListener('visibilitychange', forget, true);
            function allowed(ticket) {
                if (!ticket || ticket !== gesture || document.hidden || performance.now() - ticket.time > 10000) return false;
                var policy = document.permissionsPolicy || document.featurePolicy;
                return !policy || !policy.allowsFeature ||
                    (policy.features && policy.features().indexOf('clipboard-write') < 0) ||
                    policy.allowsFeature('clipboard-write');
            }
            function plainText(items) {
                var item = items && items.length === 1 && items[0];
                if (!item || !item.types || item.types.indexOf('text/plain') < 0) {
                    throw new DOMException('No plain text representation', 'NotSupportedError');
                }
                return item.getType('text/plain').then(function(blob) {
                    if (blob.text) return blob.text();
                    return new Promise(function(resolve, reject) {
                        var reader = new FileReader();
                        reader.onerror = function() { reject(reader.error); };
                        reader.onload = function() { resolve(reader.result); };
                        reader.readAsText(blob);
                    });
                });
            }
            function install(method, fallback, writing) {
                var original = clipboard[method];
                function wrapped(value) {
                    var ticket = gesture;
                    function recover(error) {
                        if (error && error.name !== 'NotSupportedError' &&
                            !(writing && error.name === 'NotAllowedError')) throw error;
                        if (!writing) return fallback();
                        if (!allowed(ticket)) throw error || new DOMException('Clipboard', 'NotAllowedError');
                        return Promise.resolve(fallback(value)).then(function(text) {
                            if (!allowed(ticket)) throw new DOMException('Clipboard', 'NotAllowedError');
                            forget();
                            return copy(text);
                        }).then(function(ok) {
                            if (!ok) throw new DOMException('Clipboard', 'NotAllowedError');
                        });
                    }
                    if (typeof original !== 'function' || !window.isSecureContext) {
                        return Promise.resolve().then(function() { return recover(null); });
                    }
                    var result;
                    try {
                        result = original.apply(clipboard, arguments);
                    } catch (error) {
                        result = Promise.reject(error);
                    }
                    return Promise.resolve(result).then(function(value) {
                        if (writing && ticket === gesture) forget();
                        return value;
                    }, recover);
                }
                Object.defineProperty(clipboard, method, { configurable:true, writable:true, value:wrapped });
            }
            install('writeText', String, true);
            install('write', plainText, true);
            if (read) {
                install('readText', read, false);
                install('read', function() {
                    return [new ClipboardItem({'text/plain':new Blob([read()], {type:'text/plain'})})];
                }, false);
            }
            if (!navigator.clipboard) Object.defineProperty(navigator, 'clipboard', {configurable:true, value:clipboard});
            window.__webtoapp_clipboard_polyfill__ = true;
        }
    """.trimIndent()
}
