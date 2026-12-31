package com.webtoapp.ui.shell

import android.webkit.WebView
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.RuntimeSurface
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.webview.DocumentDownloadPolicy
import com.webtoapp.util.JsStrings

internal fun shouldTranslatePage(appType: String, url: String?): Boolean {
    if (url.isNullOrBlank() || url == "about:blank") return false
    return when (appType) {
        "HTML", "FRONTEND", "WORDPRESS", "NODEJS_APP", "PHP_APP", "PYTHON_APP", "GO_APP" ->
            !DocumentDownloadPolicy.isLoopbackUrl(url)
        else -> true
    }
}

internal fun translationButtonScript(colors: ColorScheme): String {
    fun Color.hex() = "#" + (toArgb() and 0xffffff).toString(16).padStart(6, '0')
    return """
            var translateButton, translateLabel, translateStatus, resetTranslateLabel;
            function setFabState(state) {
                var control = translateButton;
                if (!control) return;
                clearTimeout(resetTranslateLabel);
                var busy = state === 'translating';
                var done = state === 'translated';
                var failed = state === 'error';
                var label = busy ? ${JsStrings.quote(Strings.translationInProgressBadge)}
                    : done ? ${JsStrings.quote(Strings.translateOriginalAction)}
                    : failed ? ${JsStrings.quote(Strings.retry)}
                    : ${JsStrings.quote(Strings.featureTranslate)};
                translateLabel.textContent = label;
                translateStatus.style.display = busy || done ? 'block' : 'none';
                translateStatus.style.borderRadius = busy ? '50%' : '1px';
                translateStatus.style.width = busy ? '12px' : '6px';
                translateStatus.style.height = busy ? '12px' : '11px';
                translateStatus.style.borderWidth = busy ? '2px' : '0 2px 2px 0';
                translateStatus.style.borderTopColor = busy ? 'transparent' : 'currentColor';
                translateStatus.style.transform = busy ? 'none' : 'rotate(45deg) translate(-2px,-1px)';
                if (translateStatus.getAnimations) translateStatus.getAnimations().forEach(function(a){a.cancel()});
                if (busy && translateStatus.animate && !window.matchMedia('(prefers-reduced-motion:reduce)').matches) {
                    translateStatus.animate([{transform:'rotate(0deg)'},{transform:'rotate(360deg)'}],{duration:900,iterations:Infinity});
                }
                control.setAttribute('aria-label', label);
                control.setAttribute('aria-busy', String(busy));
                control.setAttribute('aria-pressed', String(done));
                control.style.backgroundColor = failed ? '${colors.errorContainer.hex()}' : done || busy
                    ? '${colors.primaryContainer.hex()}' : '${colors.primary.hex()}';
                control.style.color = failed ? '${colors.onErrorContainer.hex()}' : done || busy
                    ? '${colors.onPrimaryContainer.hex()}' : '${colors.onPrimary.hex()}';
                if (failed) resetTranslateLabel = setTimeout(function() { setFabState('idle'); }, 3000);
                if (control.style.left && control.style.left !== 'auto') {
                    control.style.left = Math.max(0, Math.min(parseFloat(control.style.left), innerWidth - control.offsetWidth)) + 'px';
                }
            }
            if (showBtn) {
                var fab = document.createElement('button');
                translateButton = fab;
                fab.type = 'button';
                fab.id = '_wta_translate_fab';
                fab.setAttribute('data-wta-translate', 'true');
                fab.setAttribute('translate', 'no');
                fab.setAttribute('dir', 'auto');
                fab.style.cssText = [
                    'all:initial','box-sizing:border-box','position:fixed','z-index:2147483647',
                    'bottom:calc(16px + env(safe-area-inset-bottom,0px))','right:16px',
                    'display:flex','align-items:center','justify-content:center','cursor:pointer',
                    'min-width:62px','max-width:calc(100vw - 32px)','min-height:48px','gap:9px',
                    'padding:10px 16px','border-radius:26px','user-select:none','touch-action:manipulation',
                    'font:600 14px/1.4 system-ui,sans-serif','box-shadow:0 3px 10px ${colors.scrim.hex()}29',
                    'transition:background-color .18s,color .18s','overflow-wrap:anywhere'
                ].join(';');
                translateStatus = document.createElement('span');
                translateStatus.style.cssText = 'all:unset;display:none;border:solid currentColor;flex:none;box-sizing:border-box';
                translateStatus.setAttribute('aria-hidden','true');
                translateLabel = document.createElement('span');
                translateLabel.style.cssText = 'all:unset;min-width:0;text-align:center;overflow-wrap:anywhere';
                fab.appendChild(translateStatus);
                fab.appendChild(translateLabel);
                fab.onfocus = function(){
                    if (!window.CSS || !CSS.supports('selector(:focus-visible)') || fab.matches(':focus-visible')) {
                        fab.style.outline='2px solid ${colors.primary.hex()}';fab.style.outlineOffset='3px';
                    }
                };
                fab.onblur = function(){fab.style.outline='none';};
                setFabState('idle');
                fab.onclick = function(e) {
                    e.preventDefault();
                    e.stopPropagation();
                    if (isTranslating) return;
                    if (isTranslated) {
                        restoreOriginal();
                    } else {
                        translatePage();
                    }
                };

                var isDragging = false, dragStartX = 0, dragStartY = 0, fabStartX = 0, fabStartY = 0, moved = false;
                fab.addEventListener('touchstart', function(e) {
                    if (e.touches.length !== 1) return;
                    isDragging = true; moved = false;
                    var touch = e.touches[0];
                    dragStartX = touch.clientX; dragStartY = touch.clientY;
                    var rect = fab.getBoundingClientRect();
                    fabStartX = rect.left; fabStartY = rect.top;
                }, { passive: true });
                fab.addEventListener('touchmove', function(e) {
                    if (!isDragging) return;
                    var touch = e.touches[0];
                    var dx = touch.clientX - dragStartX;
                    var dy = touch.clientY - dragStartY;
                    if (Math.abs(dx) > 5 || Math.abs(dy) > 5) moved = true;
                    if (moved) {
                        e.preventDefault();
                        var newX = fabStartX + dx;
                        var newY = fabStartY + dy;
                        newX = Math.max(0, Math.min(window.innerWidth - fab.offsetWidth, newX));
                        newY = Math.max(0, Math.min(window.innerHeight - fab.offsetHeight, newY));
                        fab.style.left = newX + 'px';
                        fab.style.right = 'auto';
                        fab.style.top = newY + 'px';
                        fab.style.bottom = 'auto';
                    }
                }, { passive: false });
                fab.addEventListener('touchend', function(e) {
                    if (moved) {
                        e.preventDefault();
                        var rect = fab.getBoundingClientRect();
                        var centerX = rect.left + rect.width / 2;
                        if (centerX < window.innerWidth / 2) {
                            fab.style.left = '16px'; fab.style.right = 'auto';
                        } else {
                            fab.style.left = 'auto'; fab.style.right = '16px';
                        }
                    }
                    isDragging = false;
                });

                document.body.appendChild(fab);
            }

    """.trimIndent()
}

internal fun translatePageScript(
    targetLanguage: String,
    showButton: Boolean,
    autoOnLoad: Boolean = true,
    preferredEngine: String = "AUTO"
): String = """
        (function() {
            if (window._translateInjected) return;
            window._translateInjected = true;

            var targetLang = ${JsStrings.quote(targetLanguage)};
            var preferredEngine = ${JsStrings.quote(preferredEngine)};
            var engineOrder = ['GOOGLE', 'MYMEMORY', 'LIBRE', 'LINGVA'];
            var firstEngine = Math.max(0, engineOrder.indexOf(preferredEngine));
            if (preferredEngine !== 'AUTO' && window._nativeTranslate && window._nativeTranslate.setEngine) {
                window._nativeTranslate.setEngine(preferredEngine);
            }
            var showBtn = $showButton;
            var pendingCallbacks = {};
            var callbackIdCounter = 0;
            var translateCache = {};
            var isTranslated = false;
            var originalTexts = new WeakMap();
            var translatedNodes = [];
            var isTranslating = false;
            window._translateCallback = function(callbackId, resultsJson, error) {
                var cb = pendingCallbacks[callbackId];
                if (cb) {
                    delete pendingCallbacks[callbackId];
                    if (error) {
                        cb.reject(error);
                    } else {
                        try {
                            var parsed = (typeof resultsJson === 'string') ? JSON.parse(resultsJson) : resultsJson;
                            if (!Array.isArray(parsed)) throw new Error('bad translation payload');
                            cb.resolve(parsed);
                        } catch(e) {
                            cb.reject(e.message);
                        }
                    }
                }
            };

            function nativeTranslate(texts) {
                return new Promise(function(resolve, reject) {
                    var callbackId = 'cb_' + (++callbackIdCounter);
                    pendingCallbacks[callbackId] = { resolve: resolve, reject: reject };
                    setTimeout(function() {
                        if (pendingCallbacks[callbackId]) {
                            delete pendingCallbacks[callbackId];
                            reject('Translation timeout');
                        }
                    }, 120000);

                    if (window._nativeTranslate && window._nativeTranslate.translate) {
                        window._nativeTranslate.translate(JSON.stringify(texts), targetLang, callbackId);
                    } else {
                        fallbackTranslate(texts, callbackId);
                    }
                });
            }
            function fallbackTranslate(texts, callbackId) {
                var combined = texts.join('\n');
                var engines = [
                    function() {
                        var url = 'https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=' + targetLang + '&dt=t&q=' + encodeURIComponent(combined);
                        return fetch(url).then(function(r) { return r.json(); }).then(function(data) {
                            if (data && data[0]) {
                                var translations = data[0].map(function(item) { return item[0]; });
                                return translations.join('').split('\n');
                            }
                            throw new Error('Invalid Google response');
                        });
                    },
                    function() {
                        var url = 'https://api.mymemory.translated.net/get?q=' + encodeURIComponent(combined) + '&langpair=autodetect|' + targetLang;
                        return fetch(url).then(function(r) { return r.json(); }).then(function(data) {
                            if (data && data.responseData) {
                                return data.responseData.translatedText.split('\n');
                            }
                            throw new Error('Invalid MyMemory response');
                        });
                    },
                    function() {
                        return fetch('https://libretranslate.com/translate', {
                            method: 'POST',
                            headers: { 'Content-Type': 'application/json' },
                            body: JSON.stringify({ q: combined, source: 'auto', target: targetLang, format: 'text' })
                        }).then(function(r) { return r.json(); }).then(function(data) {
                            if (data && data.translatedText) {
                                return data.translatedText.split('\n');
                            }
                            throw new Error('Invalid LibreTranslate response');
                        });
                    },
                    function() {
                        var url = 'https://lingva.ml/api/v1/auto/' + targetLang + '/' + encodeURIComponent(combined);
                        return fetch(url).then(function(r) { return r.json(); }).then(function(data) {
                            if (data && data.translation) {
                                return data.translation.split('\n');
                            }
                            throw new Error('Invalid Lingva response');
                        });
                    }
                ];

                function tryEngine(index) {
                    if (index >= engines.length) {
                        window._translateCallback(callbackId, null, 'All engines failed');
                        return;
                    }
                    engines[(firstEngine + index) % engines.length]()
                        .then(function(results) {
                            window._translateCallback(callbackId, JSON.stringify(results), null);
                        })
                        .catch(function() {
                            tryEngine(index + 1);
                        });
                }
                tryEngine(0);
            }

            var SKIP_TAGS = { SCRIPT:1, STYLE:1, NOSCRIPT:1, IFRAME:1, TEXTAREA:1, INPUT:1, SELECT:1, CODE:1, PRE:1, SVG:1, MATH:1, CANVAS:1 };

            function isVisible(el) {
                if (!el || !el.offsetParent && el.style && el.style.position !== 'fixed' && el.style.position !== 'sticky') return false;
                var style = window.getComputedStyle(el);
                return style.display !== 'none' && style.visibility !== 'hidden' && parseFloat(style.opacity) > 0;
            }

            function collectTextNodes() {
                var texts = [];
                var elements = [];
                var seen = new Set();

                var walker = document.createTreeWalker(
                    document.body,
                    NodeFilter.SHOW_TEXT,
                    { acceptNode: function(node) {
                        var parent = node.parentNode;
                        if (!parent) return NodeFilter.FILTER_REJECT;
                        var tag = parent.tagName;
                        if (SKIP_TAGS[tag]) return NodeFilter.FILTER_REJECT;
                        if (parent.isContentEditable) return NodeFilter.FILTER_REJECT;
                        if (!isVisible(parent)) return NodeFilter.FILTER_REJECT;
                        var text = node.textContent.trim();
                        if (text.length < 2) return NodeFilter.FILTER_REJECT;
                        if (/^[\s\d\p{P}\p{S}]+$/u.test(text)) return NodeFilter.FILTER_REJECT;
                        if (parent.id === '_wta_translate_fab' || parent.closest('#_wta_translate_fab')) return NodeFilter.FILTER_REJECT;
                        return NodeFilter.FILTER_ACCEPT;
                    }}
                );

                while (walker.nextNode()) {
                    var text = walker.currentNode.textContent.trim();
                    if (text) {
                        texts.push(text);
                        elements.push(walker.currentNode);
                    }
                }

                return { texts: texts, elements: elements };
            }

            ${translationButtonScript(RuntimeSurface.colors)}

            function restoreOriginal() {
                translatedNodes.forEach(function(node) {
                    if (originalTexts.has(node)) {
                        node.textContent = originalTexts.get(node);
                    }
                });
                translatedNodes = [];
                isTranslated = false;
                setFabState('idle');
            }

            async function translatePage() {
                if (isTranslating) return;
                isTranslating = true;
                setFabState('translating');

                var collected = collectTextNodes();
                var texts = collected.texts;
                var elements = collected.elements;

                if (texts.length === 0) {
                    isTranslating = false;
                    setFabState('idle');
                    return;
                }

                var uncachedTexts = [];
                var uncachedIndices = [];
                var cachedResults = new Array(texts.length);
                var uniqueUncached = new Set();

                for (var i = 0; i < texts.length; i++) {
                    var cacheKey = texts[i] + '|' + targetLang;
                    if (translateCache[cacheKey]) {
                        cachedResults[i] = translateCache[cacheKey];
                    } else if (!uniqueUncached.has(texts[i])) {
                        uniqueUncached.add(texts[i]);
                        uncachedTexts.push(texts[i]);
                        uncachedIndices.push(i);
                    }
                }

                if (uncachedTexts.length > 0) {
                    var batchSize = 20;
                    var batchResults = [];
                    var hasError = false;

                    for (var b = 0; b < uncachedTexts.length; b += batchSize) {
                        var batch = uncachedTexts.slice(b, b + batchSize);
                        try {
                            var results = await nativeTranslate(batch);
                            batchResults = batchResults.concat(results);
                        } catch(e) {
                            console.warn('[WTA Translate] Batch error:', e);
                            for (var f = 0; f < batch.length; f++) batchResults.push('');
                            hasError = true;
                        }
                    }

                    for (var r = 0; r < uncachedIndices.length && r < batchResults.length; r++) {
                        var origIdx = uncachedIndices[r];
                        cachedResults[origIdx] = batchResults[r];
                        if (batchResults[r] && batchResults[r].trim()) {
                            var ck = texts[origIdx] + '|' + targetLang;
                            translateCache[ck] = batchResults[r];
                        }
                    }

                    for (var d = 0; d < texts.length; d++) {
                        if (!cachedResults[d]) {
                            var dk = texts[d] + '|' + targetLang;
                            if (translateCache[dk]) cachedResults[d] = translateCache[dk];
                        }
                    }

                    if (hasError && batchResults.every(function(r) { return !r || !r.trim(); })) {
                        isTranslating = false;
                        setFabState('error');
                        return;
                    }
                }

                for (var k = 0; k < elements.length && k < cachedResults.length; k++) {
                    var translated = cachedResults[k];
                    if (translated && translated.trim()) {
                        originalTexts.set(elements[k], elements[k].textContent);
                        elements[k].textContent = translated;
                        translatedNodes.push(elements[k]);
                    }
                }

                isTranslated = true;
                isTranslating = false;
                setFabState('translated');
                startDynamicObserver();
            }

            var dynamicObserver = null;
            var dynamicTranslateTimer = null;

            function startDynamicObserver() {
                if (dynamicObserver || !isTranslated) return;

                dynamicObserver = new MutationObserver(function(mutations) {
                    if (!isTranslated || isTranslating) return;

                    var hasNewText = false;
                    for (var m = 0; m < mutations.length; m++) {
                        var nodes = mutations[m].addedNodes;
                        for (var n = 0; n < nodes.length; n++) {
                            var node = nodes[n];
                            if (node.nodeType === 1 && !node.closest('#_wta_translate_fab')) {
                                hasNewText = true;
                                break;
                            }
                        }
                        if (hasNewText) break;
                    }

                    if (hasNewText) {
                        clearTimeout(dynamicTranslateTimer);
                        dynamicTranslateTimer = setTimeout(function() {
                            if (isTranslated && !isTranslating) translatePage();
                        }, 800);
                    }
                });

                var dynamicObserverTarget = document.body || document.documentElement;
                if (dynamicObserverTarget instanceof Node) {
                    dynamicObserver.observe(dynamicObserverTarget, { childList: true, subtree: true });
                }
            }

            if ($autoOnLoad) {
                setTimeout(function() {
                    if (!isTranslated && !isTranslating) translatePage();
                }, 1500);
            }
        })();
""".trimIndent()

internal fun ShellConfig.injectPageTranslation(webView: WebView, url: String?) {
    if (translateEnabled && shouldTranslatePage(appType, url)) {
        injectTranslateScript(webView, translateTargetLanguage, translateShowButton, translateAutoOnLoad, translatePreferredEngine)
    }
}

internal fun injectTranslateScript(
    webView: WebView,
    targetLanguage: String,
    showButton: Boolean,
    autoOnLoad: Boolean = true,
    preferredEngine: String = "AUTO"
) {
    webView.evaluateJavascript(translatePageScript(targetLanguage, showButton, autoOnLoad, preferredEngine), null)
}
