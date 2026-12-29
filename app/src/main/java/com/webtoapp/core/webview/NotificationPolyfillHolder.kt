package com.webtoapp.core.webview

internal object NotificationPolyfillHolder {
    val SCRIPT: String = """
            (function() {
                'use strict';

                if (window.__webtoapp_notification_polyfill__) return;
                if (typeof NativeBridge === 'undefined') return;
                window.__webtoapp_notification_polyfill__ = true;

                function getPermission() {
                    try {
                        return NativeBridge.getNotificationPermissionState() || 'default';
                    } catch (e) {
                        return 'default';
                    }
                }

                function requestPermission(callback) {
                    return new Promise(function(resolve) {
                        var result = 'default';
                        try {
                            result = NativeBridge.requestNotificationPermission() || getPermission();
                        } catch (e) {}
                        var deadline = Date.now() + 30000;
                        var lostFocus = false;
                        function settle() {
                            if (!document.hasFocus()) lostFocus = true;
                            result = getPermission();
                            if (result === 'default' && Date.now() < deadline && !(lostFocus && document.hasFocus())) {
                                setTimeout(settle, 250);
                                return;
                            }
                            resolve(result);
                            if (callback) callback(result);
                        }
                        settle();
                    });
                }

                if (typeof NativeBridge.smartNotificationOptions === 'function') {
                    (${SmartPageNotifications.script})(JSON.parse(NativeBridge.smartNotificationOptions()),
                        function(item) { return NativeBridge.showSmartNotification(JSON.stringify(item)); },
                        function() { return getPermission() === 'granted'; },
                        function(source) { NativeBridge.smartNotificationSource(source); });
                }

                function showNativeNotification(title, options) {
                    options = options || {};
                    var ok = window.WebToAppNotifications ? window.WebToAppNotifications.show(title, options) : NativeBridge.showWebNotification(
                        String(title || ''),
                        String(options.body || ''),
                        String(options.tag || '')
                    );
                    if (!ok) {
                        throw new DOMException('Notification permission denied', 'NotAllowedError');
                    }
                }

                function WebToAppNotification(title, options) {
                    showNativeNotification(title, options);
                    this.title = String(title || '');
                    this.body = String((options && options.body) || '');
                    this.tag = String((options && options.tag) || '');
                    this.data = options && options.data;
                    this.close = function() {};
                }

                Object.defineProperty(WebToAppNotification, 'permission', {
                    get: getPermission,
                    configurable: true
                });
                WebToAppNotification.requestPermission = requestPermission;
                WebToAppNotification.maxActions = 0;
                window.Notification = WebToAppNotification;

                if (navigator.permissions && navigator.permissions.query) {
                    var originalQuery = navigator.permissions.query.bind(navigator.permissions);
                    navigator.permissions.query = function(desc) {
                        if (desc && desc.name === 'notifications') {
                            var state = getPermission();
                            return Promise.resolve({
                                state: state,
                                onchange: null,
                                addEventListener: function(){},
                                removeEventListener: function(){}
                            });
                        }
                        return originalQuery(desc);
                    };
                }

                if (typeof window.PushManager === 'undefined') {
                    function WebToAppPushManager() {}
                    WebToAppPushManager.supportedContentEncodings = ['aes128gcm'];
                    WebToAppPushManager.prototype.subscribe = function(opts) {
                        return Promise.reject(new DOMException(
                            'Push subscription is not available in this WebView; falling back to local notifications.',
                            'NotAllowedError'
                        ));
                    };
                    WebToAppPushManager.prototype.getSubscription = function() {
                        return Promise.resolve(null);
                    };
                    WebToAppPushManager.prototype.permissionState = function(opts) {
                        return Promise.resolve(getPermission());
                    };
                    window.PushManager = WebToAppPushManager;
                }

                if (typeof window.PushSubscription === 'undefined') {
                    function WebToAppPushSubscription() {}
                    WebToAppPushSubscription.prototype.unsubscribe = function() {
                        return Promise.resolve(true);
                    };
                    WebToAppPushSubscription.prototype.toJSON = function() {
                        return { endpoint: '', expirationTime: null, keys: {} };
                    };
                    window.PushSubscription = WebToAppPushSubscription;
                }

                function showFromPage(title, options) {
                    return new Promise(function(resolve, reject) {
                        try {
                            showNativeNotification(title, options);
                            resolve();
                        } catch (e) {
                            reject(e);
                        }
                    });
                }

                if (navigator.serviceWorker && navigator.serviceWorker.ready) {
                    navigator.serviceWorker.ready.then(function(reg) {
                        reg.showNotification = function(title, options) {
                            return showFromPage(title, options);
                        };
                        if (!reg.pushManager) {
                            try {
                                reg.pushManager = new window.PushManager();
                            } catch (e) {}
                        }
                        if (typeof reg.getNotifications !== 'function') {
                            reg.getNotifications = function() { return Promise.resolve([]); };
                        }
                    }).catch(function(){});
                }

                if (navigator.serviceWorker && navigator.serviceWorker.register &&
                        !navigator.serviceWorker.__wtaRegisterPatched) {
                    var originalRegister = navigator.serviceWorker.register.bind(navigator.serviceWorker);
                    navigator.serviceWorker.__wtaRegisterPatched = true;
                    navigator.serviceWorker.register = function(scriptURL, options) {
                        try {
                            if (options && options.type === 'module') {
                                return originalRegister(scriptURL, options);
                            }
                            var abs = new URL(scriptURL, window.location.href);
                            if (abs.protocol !== 'http:' && abs.protocol !== 'https:') {
                                return originalRegister(scriptURL, options);
                            }
                            if (abs.origin !== window.location.origin || abs.pathname === '${WebNotificationBridge.BRIDGE_PATH}') {
                                return originalRegister(scriptURL, options);
                            }
                            var scopeUrl = (options && options.scope)
                                ? new URL(options.scope, window.location.href)
                                : new URL('./', abs);
                            var proxy = new URL('${WebNotificationBridge.BRIDGE_PATH}', window.location.origin);
                            proxy.searchParams.set('src', abs.href);
                            proxy.searchParams.set('wta', '${WebNotificationBridge.WRAPPER_VERSION}');
                            var opts = {};
                            if (options) {
                                for (var key in options) {
                                    if (Object.prototype.hasOwnProperty.call(options, key)) opts[key] = options[key];
                                }
                            }
                            opts.scope = scopeUrl.href;
                            return originalRegister(proxy.href, opts);
                        } catch (e) {
                            return originalRegister(scriptURL, options);
                        }
                    };
                    navigator.serviceWorker.addEventListener('message', function(event) {
                        var data = event.data;
                        if (!data || data.__wtaShowNotification !== 1) return;
                        if (window.top !== window) return;
                        showFromPage(data.title, data).catch(function(){});
                    });
                }

            })();
        """.trimIndent()
}
