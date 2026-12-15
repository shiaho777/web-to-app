package com.webtoapp.core.webview

import com.webtoapp.core.adblock.AdBlocker
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.WebViewConfig

internal object BrowserCompatibilityScripts {
    fun build(
        config: WebViewConfig,
        conservativeMode: Boolean,
        adBlocker: AdBlocker?,
        host: () -> String?
    ): String {
        val scripts = mutableListOf<String>()
        if (config.enableZoomPolyfill && !conservativeMode) {
            scripts.add(zoom)
        }

        if (config.enableShareReceive) {
            scripts.add(com.webtoapp.core.share.SHARE_INBOX_BOOTSTRAP_JS)
        }

        if (config.enableNotificationPolyfill && !conservativeMode) {
            scripts.add(NotificationPolyfillHolder.SCRIPT)
        }

        if (config.enableOrientationPolyfill) {
            scripts.add(ORIENTATION_POLYFILL_JS)
        }

        if (config.enableClipboardPolyfill && !conservativeMode) {
            scripts.add(clipboard)
        }

        if (config.hideUrlPreview && !conservativeMode) {
            scripts.add(hideUrlPreview)
        }

        if (config.popupBlockerEnabled && !conservativeMode) {
            scripts.add(popupBlocker)
        }

        if (config.enableCompatPolyfills) {
            scripts.add(compatibility)
        }

        if (adBlocker?.isEnabled() == true) {
            val adPageHost = host().orEmpty()
            if (adPageHost.isNotEmpty()) {
                val cosmeticCss = adBlocker.getCosmeticFilterCss(adPageHost)
                if (cosmeticCss.isNotEmpty()) {
                    val escapedCss = cosmeticCss
                        .replace("\\", "\\\\")
                        .replace("'", "\\'")
                        .replace("\n", "\\n")
                        .replace("\r", "")
                    scripts.add("""
                        (function() {
                            'use strict';
                            if (window.__wta_cosmetic_filters__) return;
                            window.__wta_cosmetic_filters__ = true;
                            try {
                                if (!document.querySelector('style[data-wta="cosmetic"]')) {
                                    var style = document.createElement('style');
                                    style.setAttribute('type', 'text/css');
                                    style.setAttribute('data-wta', 'cosmetic');
                                    style.textContent = '$escapedCss';
                                    (document.head || document.documentElement).appendChild(style);
                                }
                            } catch(e) { console.warn('[WTA] Cosmetic filter injection error:', e); }
                        })();
                    """.trimIndent())
                    AppLogger.d("WebViewManager", "Cosmetic filters injected for: $adPageHost")
                }

                val antiAdblockScript = adBlocker.getAntiAdblockScript(adPageHost)
                if (antiAdblockScript.isNotEmpty()) {
                    scripts.add(antiAdblockScript)
                }
            }
        }

        return scripts.joinToString("\n\n")
    }

    const val CLIPBOARD_POLYFILL_JS = """
            (function() {
                'use strict';
                if (typeof window.NativeBridge === 'undefined') return;

                var clipboardProxy = {
                    writeText: function(text) {
                        return new Promise(function(resolve, reject) {
                            try {
                                var ok = window.NativeBridge.copyToClipboard(text);
                                if (ok) resolve(); else reject(new DOMException('Failed to copy', 'NotAllowedError'));
                            } catch(e) { reject(e); }
                        });
                    },
                    readText: function() {
                        return new Promise(function(resolve, reject) {
                            try {
                                var text = window.NativeBridge.getClipboardText();
                                resolve(text || '');
                            } catch(e) { reject(e); }
                        });
                    },
                    write: function(data) {
                        return new Promise(function(resolve, reject) {
                            try {
                                if (data && data.length > 0) {
                                    data[0].getType('text/plain').then(function(blob) {
                                        var reader = new FileReader();
                                        reader.onload = function() {
                                            window.NativeBridge.copyToClipboard(reader.result);
                                            resolve();
                                        };
                                        reader.readAsText(blob);
                                    }).catch(function() { resolve(); });
                                } else { resolve(); }
                            } catch(e) { resolve(); }
                        });
                    },
                    read: function() {
                        return new Promise(function(resolve, reject) {
                            try {
                                var text = window.NativeBridge.getClipboardText() || '';
                                var blob = new Blob([text], {type: 'text/plain'});
                                resolve([new ClipboardItem({'text/plain': blob})]);
                            } catch(e) { reject(e); }
                        });
                    }
                };

                try {
                    Object.defineProperty(navigator, 'clipboard', {
                        value: clipboardProxy,
                        writable: false,
                        configurable: true
                    });
                } catch(e) {
                    navigator.clipboard = clipboardProxy;
                }

                if (navigator.permissions && navigator.permissions.query) {
                    var origQuery = navigator.permissions.query.bind(navigator.permissions);
                    navigator.permissions.query = function(desc) {
                        if (desc && (desc.name === 'clipboard-read' || desc.name === 'clipboard-write')) {
                            return Promise.resolve({
                                state: 'granted',
                                status: 'granted',
                                onchange: null,
                                addEventListener: function(){},
                                removeEventListener: function(){}
                            });
                        }
                        return origQuery(desc);
                    };
                }
            })();
        """

    const val ORIENTATION_POLYFILL_JS = """
            (function() {
                'use strict';

                if (window.__webtoapp_orientation_polyfill__) return;
                window.__webtoapp_orientation_polyfill__ = true;

                var bridge = window.NativeBridge;
                var screenObj = window.screen;
                if (!bridge || !screenObj) return;

                var listeners = [];
                var onchangeHandler = null;
                var lastRequestedType = null;
                var baseOrientation = screenObj.orientation && typeof screenObj.orientation === 'object'
                    ? screenObj.orientation
                    : {};

                function normalizeType(value) {
                    var normalized = String(value || '').toLowerCase();
                    switch (normalized) {
                        case 'portrait':
                        case 'portrait-primary':
                            return 'portrait-primary';
                        case 'portrait-secondary':
                            return 'portrait-secondary';
                        case 'landscape':
                        case 'landscape-primary':
                            return 'landscape-primary';
                        case 'landscape-secondary':
                            return 'landscape-secondary';
                        default:
                            return '';
                    }
                }

                function readNativeType() {
                    try {
                        var orientation = String(bridge.getOrientation() || '').toLowerCase();
                        if (orientation === 'landscape') return 'landscape-primary';
                        if (orientation === 'portrait') return 'portrait-primary';
                    } catch (e) {}
                    return lastRequestedType || 'portrait-primary';
                }

                function currentType() {
                    return normalizeType(lastRequestedType) || readNativeType();
                }

                function currentAngle() {
                    switch (currentType()) {
                        case 'portrait-secondary':
                            return 180;
                        case 'landscape-primary':
                            return 90;
                        case 'landscape-secondary':
                            return 270;
                        default:
                            return 0;
                    }
                }

                function createChangeEvent() {
                    try {
                        return new Event('change');
                    } catch (e) {
                        var legacyEvent = document.createEvent('Event');
                        legacyEvent.initEvent('change', false, false);
                        return legacyEvent;
                    }
                }

                function emitChange() {
                    var event = createChangeEvent();
                    if (typeof baseOrientation.onchange === 'function') {
                        try {
                            baseOrientation.onchange.call(baseOrientation, event);
                        } catch (e) {}
                    }
                    listeners.slice().forEach(function(listener) {
                        try {
                            listener.call(baseOrientation, event);
                        } catch (e) {}
                    });
                }

                function scheduleChange() {
                    setTimeout(emitChange, 0);
                }

                function applyLock(lockType) {
                    var requestedType = String(lockType || '').toLowerCase();
                    switch (requestedType) {
                        case 'portrait':
                        case 'portrait-primary':
                            bridge.setOrientation('portrait');
                            lastRequestedType = 'portrait-primary';
                            break;
                        case 'portrait-secondary':
                            bridge.setOrientation('reverse_portrait');
                            lastRequestedType = 'portrait-secondary';
                            break;
                        case 'landscape':
                        case 'landscape-primary':
                            bridge.setOrientation('landscape');
                            lastRequestedType = 'landscape-primary';
                            break;
                        case 'landscape-secondary':
                            bridge.setOrientation('reverse_landscape');
                            lastRequestedType = 'landscape-secondary';
                            break;
                        case 'any':
                        case 'auto':
                        case 'default':
                            bridge.unlockOrientation();
                            lastRequestedType = null;
                            break;
                        case 'natural':
                            bridge.lockOrientation();
                            lastRequestedType = readNativeType();
                            break;
                        default:
                            bridge.lockOrientation();
                            lastRequestedType = readNativeType();
                            break;
                    }
                    scheduleChange();
                }

                function safeDefineProperty(target, key, descriptor) {
                    try {
                        Object.defineProperty(target, key, descriptor);
                        return true;
                    } catch (e) {
                        return false;
                    }
                }

                function assignProperty(target, key, value) {
                    if (safeDefineProperty(target, key, {
                        configurable: true,
                        writable: true,
                        value: value
                    })) {
                        return true;
                    }
                    try {
                        target[key] = value;
                        return target[key] === value;
                    } catch (e) {
                        return false;
                    }
                }

                var lockFn = function(lockType) {
                    try {
                        applyLock(lockType);
                        return Promise.resolve();
                    } catch (error) {
                        return Promise.reject(error);
                    }
                };

                var unlockFn = function() {
                    bridge.unlockOrientation();
                    lastRequestedType = null;
                    scheduleChange();
                };

                var addEventListenerFn = function(type, listener) {
                    if (type !== 'change' || typeof listener !== 'function') return;
                    if (listeners.indexOf(listener) === -1) {
                        listeners.push(listener);
                    }
                };

                var removeEventListenerFn = function(type, listener) {
                    if (type !== 'change' || typeof listener !== 'function') return;
                    listeners = listeners.filter(function(item) {
                        return item !== listener;
                    });
                };

                assignProperty(baseOrientation, 'lock', lockFn);
                assignProperty(baseOrientation, 'unlock', unlockFn);
                assignProperty(baseOrientation, 'addEventListener', addEventListenerFn);
                assignProperty(baseOrientation, 'removeEventListener', removeEventListenerFn);

                if (typeof baseOrientation.dispatchEvent !== 'function') {
                    assignProperty(baseOrientation, 'dispatchEvent', function() {
                        return true;
                    });
                }

                safeDefineProperty(baseOrientation, 'type', {
                    configurable: true,
                    get: currentType
                });

                safeDefineProperty(baseOrientation, 'angle', {
                    configurable: true,
                    get: currentAngle
                });

                safeDefineProperty(baseOrientation, 'onchange', {
                    configurable: true,
                    get: function() {
                        return onchangeHandler;
                    },
                    set: function(listener) {
                        onchangeHandler = typeof listener === 'function' ? listener : null;
                    }
                });

                if (!screenObj.orientation) {
                    if (!safeDefineProperty(screenObj, 'orientation', {
                        configurable: true,
                        value: baseOrientation
                    })) {
                        try {
                            screenObj.orientation = baseOrientation;
                        } catch (e) {}
                    }
                }

                if (typeof screenObj.lockOrientation !== 'function') {
                    screenObj.lockOrientation = function(lockType) {
                        try {
                            applyLock(lockType);
                            return true;
                        } catch (e) {
                            return false;
                        }
                    };
                }

                if (typeof screenObj.unlockOrientation !== 'function') {
                    screenObj.unlockOrientation = function() {
                        try {
                            bridge.unlockOrientation();
                            lastRequestedType = null;
                            scheduleChange();
                            return true;
                        } catch (e) {
                            return false;
                        }
                    };
                }

                window.addEventListener('orientationchange', function() {
                    lastRequestedType = null;
                    emitChange();
                }, { passive: true });
            })();
        """

    private val zoom by lazy {
        """
                    (function() {
                        'use strict';
                        if (window.__webtoapp_zoom_polyfill__) return;
                        window.__webtoapp_zoom_polyfill__ = true;
                        var originalWidths = new WeakMap();

                        function convertZoomToTransform(el) {
                            if (!el || !el.style) return;

                            var zoom = el.style.zoom;
                            if (zoom && zoom !== '1' && zoom !== 'normal' && zoom !== 'initial' && zoom !== '') {
                                var scale = parseFloat(zoom);
                                if (zoom.indexOf('%') !== -1) {
                                    scale = parseFloat(zoom) / 100;
                                }
                                if (!isNaN(scale) && scale > 0 && scale !== 1) {
                                    if (!originalWidths.has(el)) {
                                        originalWidths.set(el, el.style.width || '');
                                    }
                                    el.style.zoom = '';
                                    el.style.transform = 'scale(' + scale + ')';
                                    el.style.transformOrigin = 'top left';
                                    if (scale < 1) {
                                        el.style.width = (100 / scale) + '%';
                                    }
                                }
                            }
                        }

                        var observer = new MutationObserver(function(mutations) {
                            mutations.forEach(function(mutation) {
                                if (mutation.type === 'attributes' && mutation.attributeName === 'style') {
                                    convertZoomToTransform(mutation.target);
                                }
                                if (mutation.addedNodes) {
                                    mutation.addedNodes.forEach(function(node) {
                                        if (node.nodeType === 1) {
                                            convertZoomToTransform(node);
                                            if (node.querySelectorAll) {
                                                node.querySelectorAll('*').forEach(function(child) {
                                                    convertZoomToTransform(child);
                                                });
                                            }
                                        }
                                    });
                                }
                            });
                        });

                        function setupObserver() {
                            var observerTarget = document.documentElement || document.body;
                            if (observerTarget instanceof Node) {
                                observer.observe(observerTarget, {
                                    attributes: true,
                                    childList: true,
                                    subtree: true,
                                    attributeFilter: ['style']
                                });
                                if (document.body) {
                                    convertZoomToTransform(document.body);
                                    document.body.querySelectorAll('*').forEach(function(el) {
                                        convertZoomToTransform(el);
                                    });
                                }
                            }
                        }

                        if (document.readyState === 'loading') {
                            document.addEventListener('DOMContentLoaded', setupObserver);
                        } else {
                            setupObserver();
                        }

                        try {
                            var zoomDescriptor = Object.getOwnPropertyDescriptor(CSSStyleDeclaration.prototype, 'zoom');
                            Object.defineProperty(CSSStyleDeclaration.prototype, 'zoom', {
                                set: function(value) {
                                    if (value && value !== '1' && value !== 'normal' && value !== 'initial' && value !== '') {
                                        var scale = parseFloat(value);
                                        if (String(value).indexOf('%') !== -1) {
                                            scale = parseFloat(value) / 100;
                                        }
                                        if (!isNaN(scale) && scale > 0 && scale !== 1) {
                                            this.transform = 'scale(' + scale + ')';
                                            this.transformOrigin = 'top left';
                                            if (scale < 1) {
                                                this.width = (100 / scale) + '%';
                                            }
                                            return;
                                        }
                                    }
                                    if (value === '' || value === '1' || value === 'normal' || value === 'initial') {
                                        this.transform = '';
                                        this.transformOrigin = '';
                                    }
                                    if (zoomDescriptor && zoomDescriptor.set) {
                                        zoomDescriptor.set.call(this, value);
                                    }
                                },
                                get: function() {
                                    var transform = this.transform;
                                    if (transform && transform.indexOf('scale(') !== -1) {
                                        var match = transform.match(/scale\(([\d.]+)\)/);
                                        if (match) {
                                            return match[1];
                                        }
                                    }
                                    if (zoomDescriptor && zoomDescriptor.get) {
                                        return zoomDescriptor.get.call(this);
                                    }
                                    return '1';
                                },
                                configurable: true
                            });
                        } catch(e) {
                            console.warn('[WebToApp] Failed to override zoom setter:', e);
                        }
                    })();
                """.trimIndent()
    }

    private val clipboard by lazy {
        """
                    (function() {
                        'use strict';

                        if (window.__webtoapp_clipboard_polyfill__) return;
                        window.__webtoapp_clipboard_polyfill__ = true;

                        var hasBridge = typeof NativeBridge !== 'undefined';
                        if (!hasBridge) {
                            return;
                        }

                        var isSecureContext = window.isSecureContext;
                        var needsPolyfill = !isSecureContext ||
                            !navigator.clipboard ||
                            typeof navigator.clipboard.readText !== 'function';

                        if (!needsPolyfill) {
                            var originalWriteText = navigator.clipboard.writeText.bind(navigator.clipboard);
                            var originalReadText = navigator.clipboard.readText.bind(navigator.clipboard);

                            navigator.clipboard.writeText = function(text) {
                                return originalWriteText(text).catch(function(err) {
                                    try {
                                        NativeBridge.copyToClipboard(String(text));
                                        return Promise.resolve();
                                    } catch(e) {
                                        return Promise.reject(e);
                                    }
                                });
                            };

                            navigator.clipboard.readText = function() {
                                return originalReadText().catch(function(err) {
                                    try {
                                        var text = NativeBridge.getClipboardText();
                                        return Promise.resolve(text || '');
                                    } catch(e) {
                                        return Promise.reject(e);
                                    }
                                });
                            };

                            return;
                        }

                        var clipboardPolyfill = {
                            writeText: function(text) {
                                return new Promise(function(resolve, reject) {
                                    try {
                                        NativeBridge.copyToClipboard(String(text));
                                        resolve();
                                    } catch(e) {
                                        console.error('[WebToApp] Clipboard writeText error:', e);
                                        reject(e);
                                    }
                                });
                            },
                            readText: function() {
                                return new Promise(function(resolve, reject) {
                                    try {
                                        var text = NativeBridge.getClipboardText();
                                        resolve(text || '');
                                    } catch(e) {
                                        console.error('[WebToApp] Clipboard readText error:', e);
                                        reject(e);
                                    }
                                });
                            },
                            write: function(data) {
                                return new Promise(function(resolve, reject) {
                                    try {
                                        if (data && data.length > 0) {
                                            var item = data[0];
                                            if (item.getType) {
                                                item.getType('text/plain').then(function(blob) {
                                                    return blob.text();
                                                }).then(function(text) {
                                                    NativeBridge.copyToClipboard(text);
                                                    resolve();
                                                }).catch(function() {
                                                    resolve();
                                                });
                                            } else {
                                                resolve();
                                            }
                                        } else {
                                            resolve();
                                        }
                                    } catch(e) {
                                        reject(e);
                                    }
                                });
                            },
                            read: function() {
                                return new Promise(function(resolve, reject) {
                                    try {
                                        var text = NativeBridge.getClipboardText();
                                        var blob = new Blob([text || ''], { type: 'text/plain' });
                                        var item = new ClipboardItem({ 'text/plain': blob });
                                        resolve([item]);
                                    } catch(e) {
                                        reject(e);
                                    }
                                });
                            },
                            addEventListener: function() {},
                            removeEventListener: function() {},
                            dispatchEvent: function() { return true; }
                        };

                        try {
                            Object.defineProperty(navigator, 'clipboard', {
                                value: clipboardPolyfill,
                                writable: true,
                                configurable: true,
                                enumerable: true
                            });
                        } catch(e) {
                            try {
                                navigator.clipboard = clipboardPolyfill;
                            } catch(e2) {
                                console.warn('[WebToApp] Cannot override navigator.clipboard:', e2);
                            }
                        }

                        if (navigator.permissions && navigator.permissions.query) {
                            var originalQuery = navigator.permissions.query.bind(navigator.permissions);
                            navigator.permissions.query = function(desc) {
                                if (desc && (desc.name === 'clipboard-read' || desc.name === 'clipboard-write')) {
                                    return Promise.resolve({
                                        state: 'granted',
                                        status: 'granted',
                                        onchange: null,
                                        addEventListener: function() {},
                                        removeEventListener: function() {}
                                    });
                                }
                                return originalQuery(desc);
                            };
                        }

                        var originalExecCommand = document.execCommand.bind(document);
                        document.execCommand = function(command) {
                            if (command === 'copy') {
                                try {
                                    var selection = window.getSelection();
                                    if (selection && selection.toString()) {
                                        NativeBridge.copyToClipboard(selection.toString());
                                        return true;
                                    }
                                } catch(e) {}
                            }
                            return originalExecCommand.apply(document, arguments);
                        };
                    })();
                """.trimIndent()
    }

    private val hideUrlPreview by lazy {
        """
                (function() {
                    'use strict';
                    if (window.__wtaLinkPreviewHidden) return;
                    window.__wtaLinkPreviewHidden = true;

                    var style = document.createElement('style');
                    style.id = 'webtoapp-hide-url-preview';
                    style.textContent = '\n' +
                        'a, a * {\n' +
                        '  -webkit-touch-callout: none !important;\n' +
                        '  -webkit-user-select: none !important;\n' +
                        '  user-select: none !important;\n' +
                        '}\n';
                    (document.head || document.documentElement).appendChild(style);

                    function findAnchorParent(el) {
                        var current = el;
                        var depth = 0;
                        while (current && depth < 15) {
                            if (current.tagName && current.tagName.toUpperCase() === 'A') return current;
                            current = current.parentElement;
                            depth++;
                        }
                        return null;
                    }

                    document.addEventListener('contextmenu', function(e) {
                        if (findAnchorParent(e.target)) {
                            e.preventDefault();
                            e.stopImmediatePropagation();
                            return false;
                        }
                    }, true);

                    document.addEventListener('selectstart', function(e) {
                        if (findAnchorParent(e.target)) {
                            e.preventDefault();
                        }
                    }, true);

                    function removeAllTitles() {
                        document.querySelectorAll('a[title]').forEach(function(link) {
                            link.removeAttribute('title');
                        });
                    }

                    if (document.readyState === 'loading') {
                        document.addEventListener('DOMContentLoaded', removeAllTitles);
                    } else {
                        removeAllTitles();
                    }

                    var titleObserver = new MutationObserver(function(mutations) {
                        mutations.forEach(function(mutation) {
                            mutation.addedNodes.forEach(function(node) {
                                if (node.nodeType === 1) {
                                    if (node.tagName === 'A' && node.hasAttribute('title')) {
                                        node.removeAttribute('title');
                                    }
                                    node.querySelectorAll && node.querySelectorAll('a[title]').forEach(function(link) {
                                        link.removeAttribute('title');
                                    });
                                }
                            });
                        });
                    });

                    if (document.body instanceof Node) {
                        titleObserver.observe(document.body, { childList: true, subtree: true });
                    } else {
                        document.addEventListener('DOMContentLoaded', function() {
                            if (document.body instanceof Node) {
                                titleObserver.observe(document.body, { childList: true, subtree: true });
                            }
                        });
                    }

                    var originalSetAttribute = Element.prototype.setAttribute;
                    Element.prototype.setAttribute = function(name, value) {
                        if (this.tagName === 'A' && name.toLowerCase() === 'title') {
                            return;
                        }
                        return originalSetAttribute.call(this, name, value);
                    };
                })();
            """.trimIndent()
    }

    private val popupBlocker by lazy {
        """
                    (function() {
                        'use strict';
                        window.__webtoapp_popup_blocker_enabled__ = true;

                        var blockedCount = 0;
                        var allowedDomains = [];
                        var originalOpen = window.open;
                        var originalAlert = window.alert;
                        var originalConfirm = window.confirm;
                        function isSuspiciousUrl(url) {
                            if (!url) return true;
                            var lowerUrl = url.toLowerCase();
                            var suspiciousPatterns = [
                                'doubleclick', 'googlesyndication', 'googleadservices',
                                'facebook.com/tr', 'analytics', 'tracker',
                                'popup', 'popunder', 'clickunder',
                                'adserver', 'adservice', 'adsense',
                                'javascript:void', 'about:blank',
                                'data:text/html'
                            ];
                            return suspiciousPatterns.some(function(pattern) {
                                return lowerUrl.indexOf(pattern) !== -1;
                            });
                        }

                        function isDomainAllowed(url) {
                            if (!url || allowedDomains.length === 0) return false;
                            try {
                                var urlObj = new URL(url, window.location.href);
                                return allowedDomains.some(function(domain) {
                                    return urlObj.hostname.indexOf(domain) !== -1;
                                });
                            } catch(e) {
                                return false;
                            }
                        }

                        window.open = function(url, target, features) {
                            if (!window.__webtoapp_popup_blocker_enabled__) {
                                return originalOpen.apply(window, arguments);
                            }

                            var isSameOrigin = false;
                            try {
                                if (url) {
                                    var urlObj = new URL(url, window.location.href);
                                    isSameOrigin = urlObj.origin === window.location.origin;
                                }
                            } catch(e) { }

                            var shouldBlock = false;
                            if (isSameOrigin) {
                                shouldBlock = false;
                            }
                            else if (url && url.indexOf('javascript:') === 0) {
                                shouldBlock = true;
                            }
                            else if (!url || url === 'about:blank') {
                                if (target || features) {
                                    shouldBlock = false;
                                } else {
                                    shouldBlock = true;
                                }
                            }
                            else if (isSuspiciousUrl(url) && !isDomainAllowed(url)) {
                                shouldBlock = true;
                            }

                            if (shouldBlock) {
                                blockedCount++;
                                console.log('[WebToApp PopupBlocker] Blocked popup #' + blockedCount + ':', url || '(empty)');
                                return {
                                    closed: true,
                                    close: function() {},
                                    focus: function() {},
                                    blur: function() {},
                                    postMessage: function() {},
                                    location: { href: '' },
                                    document: { write: function() {}, close: function() {} }
                                };
                            }

                            var result = originalOpen.apply(window, arguments);
                            if (!result) {
                                return {
                                    closed: false,
                                    close: function() {},
                                    focus: function() {},
                                    blur: function() {},
                                    postMessage: function() {},
                                    location: { href: url || '' }
                                };
                            }
                            return result;
                        };

                        var originalSetTimeout = window.setTimeout;
                        var originalSetInterval = window.setInterval;

                        window.setTimeout = function(fn, delay) {
                            if (delay === 0 && typeof fn === 'string' && fn.indexOf('window.open(') !== -1) {
                                console.log('[WebToApp PopupBlocker] Blocked setTimeout popup trigger');
                                return 0;
                            }
                            return originalSetTimeout.apply(window, arguments);
                        };

                        window.__webtoapp_toggle_popup_blocker__ = function(enabled) {
                            window.__webtoapp_popup_blocker_enabled__ = enabled;
                            console.log('[WebToApp PopupBlocker] ' + (enabled ? 'Enabled' : 'Disabled'));
                        };

                        window.__webtoapp_popup_blocker_stats__ = function() {
                            return { blocked: blockedCount, enabled: window.__webtoapp_popup_blocker_enabled__ };
                        };
                    })();
                """.trimIndent()
    }

    private val compatibility by lazy {
        """
                    (function() {
                        'use strict';
                        if (!window.requestIdleCallback) {
                            window.requestIdleCallback = function(callback, options) {
                                var timeout = (options && options.timeout) || 1;
                                var start = Date.now();
                                return setTimeout(function() {
                                    callback({
                                        didTimeout: false,
                                        timeRemaining: function() {
                                            return Math.max(0, 50 - (Date.now() - start));
                                        }
                                    });
                                }, timeout);
                            };
                            window.cancelIdleCallback = function(id) {
                                clearTimeout(id);
                            };
                        }

                        if (!window.ResizeObserver) {
                            window.ResizeObserver = function(callback) {
                                this.callback = callback;
                                this.elements = [];
                            };
                            window.ResizeObserver.prototype.observe = function(el) {
                                this.elements.push(el);
                            };
                            window.ResizeObserver.prototype.unobserve = function(el) {
                                this.elements = this.elements.filter(function(e) { return e !== el; });
                            };
                            window.ResizeObserver.prototype.disconnect = function() {
                                this.elements = [];
                            };
                        }
                    })();
                """.trimIndent()
    }
}
