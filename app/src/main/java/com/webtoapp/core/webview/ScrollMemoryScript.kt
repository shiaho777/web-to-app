package com.webtoapp.core.webview

internal object ScrollMemoryScript {
    const val INSTALL = """(function(){
        'use strict';
        if(window.__wtaScrollMemory && window.__wtaScrollMemory.installed) return;

        var pending = null;
        var saveTimer;
        var restoreTimers = [];
        var interactionUntil = 0;

        function pageKey() {
            var url = location.href;
            if (/[?#&](code|access_token|id_token|refresh_token)=/i.test(url)) return null;
            return '__wta_scroll_' + url;
        }

        function scrollY() {
            return window.scrollY || window.pageYOffset || document.documentElement.scrollTop || 0;
        }

        function flush() {
            clearTimeout(saveTimer);
            if (!pending) return;
            var entry = pending;
            pending = null;
            try {
                sessionStorage.setItem(entry.key, String(entry.y));
            } catch (e) {}
        }

        function rememberPosition() {
            var key = pageKey();
            if (pending && pending.key !== key) flush();
            if (!key) return;
            pending = { key: key, y: scrollY() };
            clearTimeout(saveTimer);
            saveTimer = setTimeout(flush, 180);
        }

        function cancelRestore() {
            restoreTimers.forEach(clearTimeout);
            restoreTimers = [];
        }

        function interact() {
            interactionUntil = Date.now() + 1500;
            cancelRestore();
        }

        function restore(key, attempts) {
            if (!key || key !== pageKey() || Date.now() < interactionUntil) return false;
            var y;
            try {
                y = parseInt(sessionStorage.getItem(key), 10);
            } catch (e) { return false; }
            if (!(y > 0) || scrollY() >= y - 5) return false;
            var height = Math.max(
                document.documentElement.scrollHeight,
                document.documentElement.offsetHeight,
                document.body ? document.body.scrollHeight : 0,
                document.body ? document.body.offsetHeight : 0
            );
            if (height < y + window.innerHeight && attempts > 1) {
                restoreTimers.push(setTimeout(function(){ restore(key, attempts - 1); }, 120));
            } else {
                window.scrollTo(0, y);
            }
            return true;
        }

        function scheduleRestore() {
            cancelRestore();
            var key = pageKey();
            if (!key) return;
            var delay = Math.max(0, interactionUntil - Date.now());
            restoreTimers.push(setTimeout(function(){ restore(key, 60); }, delay));
        }

        function suspend() {
            cancelRestore();
            flush();
        }

        window.__wtaScrollMemory = {
            installed: true,
            save: function(){ rememberPosition(); flush(); },
            restore: function(attempts){ return restore(pageKey(), attempts || 60); },
            scheduleRestore: scheduleRestore
        };
        window.addEventListener('pagehide', suspend);
        window.addEventListener('pageshow', scheduleRestore);
        window.addEventListener('popstate', scheduleRestore);
        window.addEventListener('hashchange', scheduleRestore);
        window.addEventListener('load', scheduleRestore);
        document.addEventListener('visibilitychange', function(){
            if (document.visibilityState === 'hidden') suspend();
            else if (document.visibilityState === 'visible') scheduleRestore();
        });
        window.addEventListener('scroll', function(){
            interact();
            rememberPosition();
        }, {passive: true});
        window.addEventListener('touchstart', interact, {passive: true});
        window.addEventListener('touchend', interact, {passive: true});
    })();"""
}
