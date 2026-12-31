package com.webtoapp.core.webview

internal object FormDownloads {
    const val SCRIPT = """
        (function() {
            if (window.__wtaFormDownloads || !/^https?:$/.test(location.protocol) || !window.fetch) return;
            const proto = HTMLFormElement.prototype;
            const submit = proto.submit;
            const fetchResponse = window.fetch.bind(window);
            const attr = Function.call.bind(Element.prototype.getAttribute);
            const downloadHint = /(?:^|[^a-z])(?:download|export|backup|attachment)(?:[^a-z]|$)|\.(?:zip|gz|pdf|xlsx?|docx?|csv|tar|7z)(?:$|[?#])/i;
            function request(form, button, direct) {
                const bridge = window.AndroidDownload;
                if (!bridge || !bridge.startResponseDownload || !form.isConnected) return;
                function field(key) {
                    const override = button && attr(button, 'form' + key);
                    return override == null ? attr(form, key) : override;
                }
                if ((field('method') || '').toLowerCase() !== 'post') return;
                let action;
                try {
                    action = new URL(field('action') || location.href, document.baseURI);
                } catch (error) {
                    return;
                }
                if (action.origin !== location.origin || action.username || action.password) return;
                if (form.querySelector('input[type=password],input[type=file],input[autocomplete=one-time-code]')) return;
                const hint = [action.pathname.split('/').pop(), action.searchParams.get('action'),
                    action.searchParams.get('format'), attr(form,'id'), attr(form,'name'),
                    button && button.name, button && button.value, button && button.textContent].join(' ');
                const marked = downloadHint.test(hint) || attr(form,'download') !== null ||
                    (button && attr(button,'download') !== null);
                if (!marked && !(direct && !field('target') && form.querySelector('input[type=hidden]') &&
                    !form.querySelector('button,textarea,select,input:not([type=hidden])'))) return;
                const type = (field('enctype') || 'application/x-www-form-urlencoded').toLowerCase();
                if (type !== 'application/x-www-form-urlencoded' && type !== 'multipart/form-data') return;
                return {action, type, bridge, marked};
            }
            function encode(form, button, type) {
                const data = button ? new FormData(form, button) : new FormData(form);
                let body = data;
                if (type !== 'multipart/form-data') {
                    body = new URLSearchParams();
                    const lines = s => s.replace(/\r\n|\r|\n/g,'\r\n');
                    data.forEach((v,k) => body.append(lines(k), lines(typeof v === 'string' ? v : v.name)));
                }
                return body;
            }
            async function save({action, bridge}, body) {
                let id = '', status = 0;
                try {
                    const response = await fetchResponse(action.href, {
                        method:'POST', mode:'same-origin', credentials:'same-origin', body
                    });
                    status = response.status;
                    if (!response.ok) throw Error();
                    const disposition = response.headers.get('content-disposition') || '';
                    const mime = (response.headers.get('content-type') || '').split(';')[0].trim().toLowerCase();
                    if (!/^\s*attachment\b/i.test(disposition) &&
                        /^(?:text\/html|application\/(?:json|xhtml\+xml))$/.test(mime)) {
                        if (response.redirected && response.url !== location.href) {
                            location.assign(response.url);
                            return;
                        }
                        throw Error();
                    }
                    const blob = await response.blob();
                    id = bridge.startResponseDownload(response.url, disposition, mime || 'application/octet-stream', blob.size);
                    if (!id) return;
                    const size = 192 * 1024;
                    const total = Math.ceil(blob.size / size);
                    for (let i = 0; i < total; i++) {
                        const bytes = new Uint8Array(await blob.slice(i * size, (i+1) * size).arrayBuffer());
                        let raw = '';
                        for (let j = 0; j < bytes.length; j += 8192)
                            raw += String.fromCharCode.apply(null, bytes.subarray(j,j+8192));
                        bridge.appendChunk(id, btoa(raw), i, total);
                    }
                    bridge.finishChunkedDownload(id);
                } catch (error) {
                    bridge.failResponseDownload(id, status);
                }
            }
            proto.submit = function() {
                const job = request(this, null, true);
                if (!job) return submit.call(this);
                if (job.marked) return void save(job, encode(this, null, job.type));
                const snapshot = this.cloneNode(true);
                Promise.resolve().then(() => {
                    if (this.isConnected) submit.call(this);
                    else save(job, encode(snapshot, null, job.type));
                });
            };
            window.addEventListener('submit', event => {
                if (!event.isTrusted || !event.cancelable || event.defaultPrevented) return;
                const job = request(event.target, event.submitter, false);
                if (!job) return;
                const body = encode(event.target, event.submitter, job.type);
                event.preventDefault();
                save(job, body);
            });
            window.__wtaFormDownloads = true;
        })();
    """
}
