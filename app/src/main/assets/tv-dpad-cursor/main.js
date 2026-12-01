(function () {
    if (window.__wtaTvCursorActive) return;
    window.__wtaTvCursorActive = true;

    var S = {
        cursorSpeed: parseInt(hcj.config.get('cursorSpeed', '10'), 10) || 10,
        fastSpeed:   parseInt(hcj.config.get('fastSpeed', '24'), 10)   || 24,
        accelFrames: parseInt(hcj.config.get('accelFrames', '18'), 10) || 18,
        scrollSpeed: parseInt(hcj.config.get('scrollSpeed', '14'), 10) || 14,
        scrollZone:  parseInt(hcj.config.get('scrollZone', '80'), 10)  || 80,
        idleHideMs:  parseInt(hcj.config.get('idleHideMs', '5000'), 10),
        highlight:   String(hcj.config.get('highlight', 'false')) === 'true',
        pageZoom:    parseInt(hcj.config.get('pageZoom', '100'), 10)   || 100
    };

    var CURSOR_SIZE   = 24;
    var LONG_PRESS_MS = 800;
    var LS_KEY        = 'wta-tv-cursor-settings';
    var ZOOM_ID       = 'wta-tv-zoom-style';

    var x = window.innerWidth / 2;
    var y = window.innerHeight / 2;
    var heldKeys = {};
    var menuKeys = new Set();
    var frameCount = {};
    var idleTimer = null;
    var cursorEl = null;
    var gearEl = null;
    var lastTarget = null;
    var menuOpen = false;
    var menuIndex = 0;
    var menuRows = [];
    var longPressTimer = null;
    var didLongPress = false;
    var rafId = null;
    var scrollTick = 0;
    var ready = false;

    function loadOverrides() {
        try {
            var raw = localStorage.getItem(LS_KEY);
            if (raw) {
                var saved = JSON.parse(raw);
                if (saved && typeof saved === 'object') {
                    for (var k in saved) {
                        if (saved.hasOwnProperty(k) && S.hasOwnProperty(k)) {
                            S[k] = saved[k];
                        }
                    }
                }
            }
        } catch (e) {}
    }

    function saveOverrides() {
        try {
            localStorage.setItem(LS_KEY, JSON.stringify(S));
        } catch (e) {}
    }

    loadOverrides();

    function applyZoom() {
        var existing = document.getElementById(ZOOM_ID);
        if (S.pageZoom === 100) {
            if (existing) existing.remove();
            return;
        }
        if (!existing) {
            existing = document.createElement('style');
            existing.id = ZOOM_ID;
            (document.head || document.documentElement).appendChild(existing);
        }
        var z = S.pageZoom / 100;
        existing.textContent =
            'html { transform: scale(' + z + '); transform-origin: 0 0; ' +
            'width: ' + (100 / z) + '%; height: ' + (100 / z) + '%; }';
    }

    function onReady(fn) {
        if (document.body) {
            fn();
        } else {
            var observer = new MutationObserver(function () {
                if (document.body) {
                    observer.disconnect();
                    fn();
                }
            });
            observer.observe(document, { childList: true, subtree: true });
        }
    }

    function buildCursor() {
        if (cursorEl) return;
        cursorEl = document.createElement('div');
        cursorEl.id = 'wta-tv-cursor';
        document.body.appendChild(cursorEl);
        updateTransform();
    }

    function buildGear() {
        if (gearEl) return;
        gearEl = document.createElement('div');
        gearEl.id = 'wta-tv-gear';
        gearEl.textContent = '\u2699';
        document.body.appendChild(gearEl);
    }

    function clampPos() {
        var half = CURSOR_SIZE / 2;
        x = Math.max(half, Math.min(window.innerWidth - half, x));
        y = Math.max(half, Math.min(window.innerHeight - half, y));
    }

    function updateTransform() {
        if (!cursorEl) return;
        clampPos();
        cursorEl.style.transform = 'translate(' + x + 'px, ' + y + 'px)';

        cursorEl.classList.remove('idle');
        if (idleTimer) clearTimeout(idleTimer);
        if (S.idleHideMs > 0) {
            idleTimer = setTimeout(function () {
                if (cursorEl) cursorEl.classList.add('idle');
            }, S.idleHideMs);
        }

        if (!menuOpen && S.highlight) {
            checkHover();
        } else {
            clearHighlights();
        }

        checkGearHover();
    }

    function clearHighlights() {
        if (lastTarget) {
            lastTarget.classList.remove('wta-tv-hover-target');
            lastTarget = null;
        }
    }

    function isClickable(el) {
        if (!el || el === document) return false;
        var s = window.getComputedStyle(el);
        if (s.display === 'none' || s.visibility === 'hidden' || parseFloat(s.opacity) === 0) {
            return false;
        }
        var tag = el.tagName;
        if (tag === 'A' || tag === 'BUTTON' || tag === 'INPUT' || tag === 'SELECT' ||
            tag === 'TEXTAREA' || tag === 'VIDEO' || tag === 'LABEL') {
            return true;
        }
        if (el.closest('a') || el.closest('button') || el.closest('[role="button"]') ||
            el.closest('label') || el.closest('video') || el.closest('[onclick]')) {
            return true;
        }
        return false;
    }

    function elementAt(px, py) {
        var el = document.elementFromPoint(px, py);
        while (el && el.shadowRoot && el.shadowRoot.elementFromPoint) {
            var inner = el.shadowRoot.elementFromPoint(px, py);
            if (!inner || inner === el || inner.getRootNode() !== el.shadowRoot) break;
            el = inner;
        }
        return el;
    }

    function elementUnderCursor() {
        return elementAt(x, y);
    }

    function checkHover() {
        var el = elementUnderCursor();
        if (el === lastTarget) return;
        if (lastTarget) {
            lastTarget.dispatchEvent(new MouseEvent('mouseout', { bubbles: true, relatedTarget: el }));
            lastTarget.classList.remove('wta-tv-hover-target');
        }
        lastTarget = el;
        if (el) {
            el.dispatchEvent(new MouseEvent('mouseover', { bubbles: true }));
            if (isClickable(el)) el.classList.add('wta-tv-hover-target');
        }
    }

    function checkGearHover() {
        if (!gearEl) return;
        var r = gearEl.getBoundingClientRect();
        var over = x >= r.left && x <= r.right && y >= r.top && y <= r.bottom;
        gearEl.classList.toggle('focused', over);
    }

    function fireEvents(type, button) {
        var el = elementUnderCursor() || document.documentElement;
        var opts = {
            bubbles: true,
            composed: true,
            cancelable: true,
            view: window,
            detail: 1,
            screenX: x + window.screenX,
            screenY: y + window.screenY,
            clientX: x,
            clientY: y,
            ctrlKey: false,
            altKey: false,
            shiftKey: false,
            metaKey: false,
            button: button,
            buttons: (type === 'mousedown') ? (1 << button) : 0,
            relatedTarget: null
        };

        if (typeof PointerEvent !== 'undefined' && (type === 'mousedown' || type === 'mouseup')) {
            el.dispatchEvent(new PointerEvent(type === 'mousedown' ? 'pointerdown' : 'pointerup', opts));
        }
        el.dispatchEvent(new MouseEvent(type, opts));
        return el;
    }

    function click(button) {
        if (!cursorEl) return;
        button = button || 0;

        if (gearEl && !menuOpen) {
            var r = gearEl.getBoundingClientRect();
            if (x >= r.left && x <= r.right && y >= r.top && y <= r.bottom) {
                cursorEl.classList.add('clicking');
                toggleMenu(true);
                setTimeout(function () { cursorEl.classList.remove('clicking'); }, 180);
                return;
            }
        }

        cursorEl.classList.add('clicking');
        var el = fireEvents('mousedown', button);
        if (button === 0 && el.focus) el.focus();
        fireEvents('mouseup', button);
        fireEvents('click', button);
        if (button === 2) {
            fireEvents('contextmenu', 2);
        }
        setTimeout(function () { cursorEl.classList.remove('clicking'); }, 180);
    }

    function teleportToGear() {
        if (!gearEl || !cursorEl) return;
        var r = gearEl.getBoundingClientRect();
        x = r.left + r.width / 2;
        y = r.top + r.height / 2;
        cursorEl.classList.add('teleporting');
        updateTransform();
        setTimeout(function () {
            if (cursorEl) cursorEl.classList.remove('teleporting');
        }, 300);
    }

    function startCursorLoop() {
        if (ready && rafId === null && Object.keys(heldKeys).length > 0) {
            rafId = requestAnimationFrame(cursorLoop);
        }
    }

    function canScroll(el, vertical, delta, direction) {
        var position = vertical ? Math.abs(el.scrollTop) : Math.abs(el.scrollLeft);
        var extent = vertical ? el.scrollHeight - el.clientHeight : el.scrollWidth - el.clientWidth;
        if (vertical) return delta < 0 ? el.scrollTop > 0 : el.scrollTop < extent - 1;
        if (direction === 'rtl') {
            return delta < 0 ? position < extent - 1 : position > 0;
        }
        return delta < 0 ? position > 0 : position < extent - 1;
    }

    function nearScrollEdge(position, delta, start, end) {
        if (!delta || end <= start) return false;
        var zone = Math.min(S.scrollZone, (end - start) / 3);
        return delta < 0 ? position < start + zone : position > end - zone;
    }

    function moveCursor(dx, dy, scrollStep) {
        var previousX = x;
        var previousY = y;
        x += dx;
        y += dy;
        clampPos();
        if (!S.scrollSpeed) return;

        var viewportWidth = window.innerWidth;
        var viewportHeight = window.innerHeight;
        var root = document.scrollingElement;
        var scrollX = Math.sign(dx) * S.scrollSpeed;
        var scrollY = Math.sign(dy) * S.scrollSpeed;
        for (var el = elementAt(previousX, previousY); el && (scrollX || scrollY);) {
            if (el.nodeType === 1 && el !== root) {
                var style = window.getComputedStyle(el);
                var canX = scrollX && /^(auto|scroll|overlay)$/.test(style.overflowX) && canScroll(el, false, scrollX, style.direction);
                var canY = scrollY && /^(auto|scroll|overlay)$/.test(style.overflowY) && canScroll(el, true, scrollY, style.direction);
                if (canX || canY) {
                    var rect = el.getBoundingClientRect();
                    var left = Math.max(0, rect.left);
                    var top = Math.max(0, rect.top);
                    var right = Math.min(viewportWidth, rect.right);
                    var bottom = Math.min(viewportHeight, rect.bottom);
                    canX = canX && nearScrollEdge(x, scrollX, left, right);
                    canY = canY && nearScrollEdge(y, scrollY, top, bottom);
                    if (scrollStep && (canX || canY)) {
                        el.scrollBy({ left: canX ? scrollX : 0, top: canY ? scrollY : 0, behavior: 'instant' });
                    }
                    if (canX) {
                        x = scrollX < 0 ? Math.max(x, left) : Math.min(x, right - 1);
                        scrollX = 0;
                    }
                    if (canY) {
                        y = scrollY < 0 ? Math.max(y, top) : Math.min(y, bottom - 1);
                        scrollY = 0;
                    }
                }
            }
            el = el.assignedSlot || el.parentElement || (el.getRootNode && el.getRootNode().host);
        }
        if (scrollStep) {
            if (!nearScrollEdge(x, scrollX, 0, viewportWidth)) scrollX = 0;
            if (!nearScrollEdge(y, scrollY, 0, viewportHeight)) scrollY = 0;
            if (scrollX || scrollY) window.scrollBy({ left: scrollX, top: scrollY, behavior: 'instant' });
        }
    }

    function cursorLoop() {
        rafId = null;

        var dx = 0, dy = 0, fast = false;

        for (var key in heldKeys) {
            if (!heldKeys.hasOwnProperty(key) || !heldKeys[key]) continue;
            frameCount[key] = (frameCount[key] || 0) + 1;
            if (frameCount[key] > S.accelFrames) fast = true;
        }

        var spd = fast ? S.fastSpeed : S.cursorSpeed;

        if (heldKeys['ArrowUp'])    dy -= spd;
        if (heldKeys['ArrowDown'])  dy += spd;
        if (heldKeys['ArrowLeft'])  dx -= spd;
        if (heldKeys['ArrowRight']) dx += spd;

        if (dx !== 0 || dy !== 0) {
            moveCursor(dx, dy, ++scrollTick % 3 === 0);
            updateTransform();
        }

        startCursorLoop();
    }

    function buildMenu() {
        var existing = document.getElementById('wta-tv-menu');
        if (existing) existing.remove();

        var menu = document.createElement('div');
        menu.id = 'wta-tv-menu';

        var items = [
            { id: 'cursorSpeed', label: 'Cursor Speed',    type: 'range',  min: 1,  max: 40,  step: 1 },
            { id: 'fastSpeed',   label: 'Fast Speed',       type: 'range',  min: 10, max: 60,  step: 1 },
            { id: 'accelFrames', label: 'Accel Delay',      type: 'range',  min: 0,  max: 60,  step: 1 },
            { id: 'scrollSpeed', label: 'Scroll Speed',     type: 'range',  min: 0,  max: 40,  step: 1 },
            { id: 'highlight',   label: 'Highlight',         type: 'toggle' },
            { id: 'pageZoom',    label: 'Page Zoom',         type: 'range',  min: 50, max: 200, step: 10, suffix: '%' },
            { id: 'close',       label: 'Close Menu',        type: 'action' }
        ];

        var html = '<h2>TV Cursor Settings</h2>';
        for (var i = 0; i < items.length; i++) {
            var it = items[i];
            var val;
            if (it.type === 'toggle') {
                val = S[it.id] ? 'ON' : 'OFF';
            } else if (it.type === 'action') {
                val = '';
            } else {
                val = S[it.id] + (it.suffix || '');
            }
            var hint = it.type === 'toggle' ? '\u23ce toggle' :
                       it.type === 'action'  ? '\u23ce or Back' :
                       '\u25c0 \u25b6 adjust';
            html += '<div class="wta-tv-row' + (i === 0 ? ' active' : '') +
                    '" data-idx="' + i + '" data-type="' + it.type + '" data-id="' + it.id + '">' +
                    '<span class="label">' + it.label +
                    ' <span class="wta-tv-arrows">\u25c0 \u25b6</span></span>' +
                    '<span class="hint">' + hint + '</span>' +
                    '<span class="value" id="wta-tv-val-' + it.id + '">' + val + '</span>' +
                    '</div>';
        }
        menu.innerHTML = html;
        document.body.appendChild(menu);
        menuRows = Array.prototype.slice.call(menu.querySelectorAll('.wta-tv-row'));
    }

    function updateMenuHighlight() {
        for (var i = 0; i < menuRows.length; i++) {
            menuRows[i].classList.toggle('active', i === menuIndex);
        }
        menuRows[menuIndex].scrollIntoView({ block: 'nearest' });
    }

    function cancelCursorPresses() {
        heldKeys = {};
        frameCount = {};
        clearTimeout(longPressTimer);
        longPressTimer = null;
        didLongPress = false;
        if (rafId !== null) cancelAnimationFrame(rafId);
        rafId = null;
    }

    function releaseKeys() {
        cancelCursorPresses();
        menuKeys.clear();
    }

    function toggleMenu(show) {
        cancelCursorPresses();
        if (show) {
            buildMenu();
            menuOpen = true;
            menuIndex = 0;
            var m = document.getElementById('wta-tv-menu');
            if (m) m.classList.add('open');
            if (gearEl) gearEl.classList.add('active');
            if (cursorEl) cursorEl.classList.add('hidden');
            clearHighlights();
        } else {
            menuOpen = false;
            var m2 = document.getElementById('wta-tv-menu');
            if (m2) m2.classList.remove('open');
            if (gearEl) gearEl.classList.remove('active', 'focused');
            if (cursorEl) cursorEl.classList.remove('hidden');
        }
    }

    function adjustMenuValue(dir) {
        var row = menuRows[menuIndex];
        if (!row) return;
        var type = row.dataset.type;
        var id = row.dataset.id;
        if (type !== 'range') return;

        var ranges = {
            cursorSpeed: { min: 1,  max: 40,  step: 1 },
            fastSpeed:   { min: 10, max: 60,  step: 1 },
            accelFrames: { min: 0,  max: 60,  step: 1 },
            scrollSpeed: { min: 0,  max: 40,  step: 1 },
            pageZoom:    { min: 50, max: 200, step: 10 }
        };
        var r = ranges[id];
        if (!r) return;

        S[id] = Math.max(r.min, Math.min(r.max, S[id] + dir * r.step));
        var valEl = document.getElementById('wta-tv-val-' + id);
        if (valEl) valEl.textContent = S[id] + (id === 'pageZoom' ? '%' : '');
        saveOverrides();
        if (id === 'pageZoom') applyZoom();
    }

    function activateMenuItem() {
        var row = menuRows[menuIndex];
        if (!row) return;
        var id = row.dataset.id;
        if (id === 'close') {
            toggleMenu(false);
            return;
        }
        if (row.dataset.type === 'toggle') {
            S[id] = !S[id];
            var valEl = document.getElementById('wta-tv-val-' + id);
            if (valEl) valEl.textContent = S[id] ? 'ON' : 'OFF';
            saveOverrides();
        }
    }

    function pageHandlesKeys(e) {
        var el = e.composedPath ? e.composedPath()[0] : e.target;
        return e.isComposing || !!document.fullscreenElement ||
            (el && (el.isContentEditable || (el.closest && el.closest('input, textarea, select, video, audio'))));
    }

    function onKeyDown(e) {
        var k = e.key;
        var menuKeyHeld = menuKeys.has(k);
        if (menuKeyHeld && !menuOpen && (k === 'Enter' || k === 'Menu' || k === 'ContextMenu' || k === 'm' || k === 'M')) {
            e.preventDefault();
            e.stopPropagation();
            return;
        }
        if (!menuOpen && pageHandlesKeys(e)) return;

        if (k === 'Menu' || k === 'ContextMenu' || k === 'm' || k === 'M') {
            e.preventDefault();
            e.stopPropagation();
            menuKeys.add(k);
            if (!menuKeyHeld && !e.repeat) toggleMenu(!menuOpen);
            return;
        }

        if (menuOpen) {
            switch (k) {
                case 'ArrowUp':
                case 'ArrowDown':
                    menuIndex = (menuIndex + (k === 'ArrowUp' ? -1 : 1) + menuRows.length) % menuRows.length;
                    updateMenuHighlight();
                    break;
                case 'ArrowLeft':
                case 'ArrowRight':
                    adjustMenuValue(k === 'ArrowLeft' ? -1 : 1);
                    break;
                case 'Enter':
                    if (!menuKeyHeld && !e.repeat) activateMenuItem();
                    break;
                case 'Back':
                case 'Escape':
                    toggleMenu(false);
                    break;
                default:
                    return;
            }
            menuKeys.add(k);
            e.preventDefault();
            e.stopPropagation();
            return;
        }

        if (k === 'ArrowUp' || k === 'ArrowDown' || k === 'ArrowLeft' || k === 'ArrowRight') {
            e.preventDefault();
            e.stopPropagation();
            if (!heldKeys[k]) {
                heldKeys[k] = true;
                frameCount[k] = 0;
                var dx = k === 'ArrowLeft' ? -S.cursorSpeed : k === 'ArrowRight' ? S.cursorSpeed : 0;
                var dy = k === 'ArrowUp' ? -S.cursorSpeed : k === 'ArrowDown' ? S.cursorSpeed : 0;
                moveCursor(dx, dy, true);
                updateTransform();
                startCursorLoop();
            }
            return;
        }

        if (k === 'Enter') {
            e.preventDefault();
            e.stopPropagation();
            if (e.repeat || longPressTimer) return;
            didLongPress = false;
            longPressTimer = setTimeout(function () {
                didLongPress = true;
            }, LONG_PRESS_MS);
            return;
        }

    }

    function onKeyUp(e) {
        var k = e.key;
        if (menuKeys.delete(k)) {
            e.preventDefault();
            e.stopPropagation();
            return;
        }
        if (k === 'Enter' ? !longPressTimer : !heldKeys[k]) return;

        if (k === 'Enter') {
            if (longPressTimer) {
                clearTimeout(longPressTimer);
                longPressTimer = null;
            }
            if (didLongPress) teleportToGear();
            else click(0);
            didLongPress = false;
            e.preventDefault();
            e.stopPropagation();
            return;
        }

        if (k === 'ArrowUp' || k === 'ArrowDown' || k === 'ArrowLeft' || k === 'ArrowRight') {
            delete heldKeys[k];
            delete frameCount[k];
            e.preventDefault();
            e.stopPropagation();
            return;
        }
    }

    function onResize() {
        clampPos();
        if (cursorEl) cursorEl.style.transform = 'translate(' + x + 'px, ' + y + 'px)';
    }

    onReady(function () {
        x = window.innerWidth / 2;
        y = window.innerHeight / 2;
        buildCursor();
        buildGear();
        applyZoom();
        ready = true;
        startCursorLoop();
    });

    window.addEventListener('keydown', onKeyDown, true);
    window.addEventListener('keyup', onKeyUp, true);
    window.addEventListener('resize', onResize);
    window.addEventListener('blur', releaseKeys);
    window.addEventListener('pagehide', releaseKeys);
    document.addEventListener('visibilitychange', function () {
        if (document.hidden) releaseKeys();
    });
    window.addEventListener('wta:tv-cursor-back', function (event) {
        if (!menuOpen) return;
        toggleMenu(false);
        event.preventDefault();
    });
    window.addEventListener('wta:tv-site-picker', function (event) {
        if (menuOpen) event.preventDefault();
        releaseKeys();
    });

})();
