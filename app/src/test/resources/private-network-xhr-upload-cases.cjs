const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const vm = require('node:vm');

class ProgressEvent extends Event {
    constructor(type, {loaded = 0, total = 0, lengthComputable = false} = {}) {
        super(type);
        Object.assign(this, {loaded, total, lengthComputable});
    }
}

class Upload extends EventTarget {
    dispatchEvent(event) {
        const result = super.dispatchEvent(event);
        this['on' + event.type]?.call(this, event);
        return result;
    }
}

const origin = 'http://127.0.0.1:4123';
const crossOriginUrl = 'http://127.0.0.1:4124/upload';
const nextTurn = () => new Promise(resolve => setImmediate(resolve));
const responseJson = JSON.stringify({ok: true, status: 200, headers: {}, bodyBase64: 'b2s='});

async function harness(engine, source) {
    const browserRequests = [];
    const bridgeRequests = [];
    class BrowserXHR extends EventTarget {
        upload = new Upload();
        readyState = 0;
        status = 0;
        timeout = 0;
        withCredentials = false;
        responseType = '';
        open(...args) {
            this.args = args;
            this.readyState = 1;
            this.dispatchEvent(new Event('readystatechange'));
        }
        send(body) {
            browserRequests.push({
                args: this.args, timeout: this.timeout, withCredentials: this.withCredentials, body
            });
            if (this.args.length === 2 || this.args[2]) {
                this.upload.dispatchEvent(new ProgressEvent('progress', {loaded: 3, total: 3, lengthComputable: true}));
            }
            this.status = 200;
            this.readyState = 4;
            this.dispatchEvent(new Event('readystatechange'));
            this.dispatchEvent(new Event('load'));
            this.dispatchEvent(new Event('loadend'));
        }
        abort() {
            this.readyState = 0;
        }
        setRequestHeader() {}
        getResponseHeader() { return null; }
        getAllResponseHeaders() { return ''; }
    }

    const window = {
        location: new URL(origin + '/page'),
        __wta_private_network_scope__: 'CORS_BYPASS',
        XMLHttpRequest: BrowserXHR,
        NativeBridge: {
            httpRequestStreamAsync(raw, id) {
                bridgeRequests.push({
                    request: JSON.parse(raw),
                    progress: (loaded, total) => window.__wtaNativeHttpUploadProgress(id, loaded, total),
                    finish: (result = responseJson) => window.__wtaNativeHttpResponse(id, result),
                    id,
                    cancelled: false
                });
            },
            cancelHttpRequest(id) {
                bridgeRequests.find(call => call.id === id).cancelled = true;
            }
        }
    };
    window.wrappedJSObject = window;
    const browser = {runtime: {
        async sendNativeMessage(name, raw) {
            assert.equal(JSON.parse(raw).op, 'scope');
            return JSON.stringify({scope: 'CORS_BYPASS'});
        },
        connectNative(name) {
            assert.equal(name, 'wta_native_bridge');
            const call = {cancelled: false};
            let receive;
            return {
                onMessage: {addListener(listener) { receive = listener; }},
                onDisconnect: {addListener() {}},
                postMessage(raw) {
                    call.request = JSON.parse(raw);
                    call.progress = (loaded, total) => receive({loaded, total});
                    call.finish = (result = responseJson) => receive({response: result});
                    bridgeRequests.push(call);
                },
                disconnect() { call.cancelled = true; }
            };
        }
    }};
    await vm.runInNewContext(source, {
        window, browser, URL, URLSearchParams, performance, console, DOMException, ProgressEvent,
        AbortController, setTimeout, clearTimeout, Response, FormData, Blob, Uint8Array, ArrayBuffer,
        TextEncoder, TextDecoder, btoa, atob
    });
    const create = () => new window.XMLHttpRequest();
    return {engine, create, browserRequests, bridgeRequests};
}

function observe(xhr) {
    const events = [];
    for (const type of ['loadstart', 'progress', 'load', 'loadend', 'error', 'abort', 'timeout']) {
        xhr.upload.addEventListener(type, event => {
            assert.equal(event.target, xhr.upload);
            events.push([type, event.loaded, event.total, event.lengthComputable]);
        });
    }
    return events;
}

async function nextRequest(requests, count) {
    for (let i = 0; i < 25 && requests.length < count; i++) await nextTurn();
    assert.equal(requests.length, count);
    return requests[count - 1];
}

async function test({engine, create, browserRequests, bridgeRequests}) {
    const native = create();
    const form = new FormData();
    form.append('file', new Blob([new Uint8Array([42, 27, 19])]), 'payload.bin');
    const nativeUploadEvents = observe(native);
    let propertyEvents = 0;
    native.upload.onprogress = () => propertyEvents++;
    native.open('POST', '/upload');
    native.timeout = 750;
    native.withCredentials = true;
    native.send(form);
    assert.deepEqual(Array.from(browserRequests[0].args), ['POST', '/upload']);
    assert.equal(browserRequests[0].body, form);
    assert.equal(browserRequests[0].timeout, 750);
    assert.equal(browserRequests[0].withCredentials, true);
    assert.equal(nativeUploadEvents.length, 1);
    assert.equal(propertyEvents, 1);

    const credentialed = create();
    credentialed.open('POST', crossOriginUrl);
    credentialed.withCredentials = true;
    credentialed.send(form);
    const synchronous = create();
    synchronous.open('POST', crossOriginUrl, false);
    synchronous.send(form);
    assert.equal(browserRequests[1].withCredentials, true);
    assert.deepEqual(Array.from(browserRequests[2].args), ['POST', crossOriginUrl, false]);
    assert.equal(bridgeRequests.length, 0);

    const bridged = create();
    const uploaded = observe(bridged);
    const ended = new Promise(resolve => { bridged.onloadend = resolve; });
    let responseEnded = false;
    bridged.onload = () => { responseEnded = true; };
    bridged.open('POST', crossOriginUrl);
    bridged.send(form);
    const call = await nextRequest(bridgeRequests, 1);
    assert.equal(call.request.reportUpload, true);
    assert.equal(call.request.method, 'POST');
    const content = Uint8Array.from(atob(call.request.bodyBase64), c => c.charCodeAt(0));
    const parsed = await new Response(content, {headers: call.request.headers}).formData();
    assert.equal(parsed.get('file').name, 'payload.bin');
    assert.deepEqual(Array.from(new Uint8Array(await parsed.get('file').arrayBuffer())), [42, 27, 19]);
    const size = content.byteLength;
    call.progress(17, size);
    call.progress(10, size);
    call.progress(size, size);
    assert.deepEqual(uploaded, [
        ['loadstart', 0, size, true], ['progress', 17, size, true], ['progress', size, size, true],
        ['load', size, size, true], ['loadend', size, size, true]
    ]);
    assert.equal(responseEnded, false);
    call.finish();
    await ended;
    assert.equal(bridged.responseText, 'ok');
    assert.equal(responseEnded, true);

    for (const [terminal, timeout] of [['abort', 0], ['timeout', 80], ['error', 0]]) {
        const failed = create();
        const events = observe(failed);
        const done = new Promise(resolve => { failed.onloadend = resolve; });
        failed.open('POST', crossOriginUrl);
        failed.timeout = timeout;
        failed.send('four');
        const pending = await nextRequest(bridgeRequests, bridgeRequests.length + 1);
        pending.progress(2, 4);
        if (terminal === 'abort') failed.abort();
        if (terminal === 'error') pending.finish(JSON.stringify({ok: false, message: 'Network error'}));
        await done;
        pending.progress(4, 4);
        assert.deepEqual(events, [
            ['loadstart', 0, 4, true], ['progress', 2, 4, true],
            [terminal, 2, 4, true], ['loadend', 2, 4, true]
        ], engine + ' ' + terminal);
        if (terminal !== 'error') assert.equal(pending.cancelled, true);
    }
    assert.equal(browserRequests.length, 3);
}

(async () => {
    for (const [i, engine] of ['webview', 'gecko'].entries()) {
        await test(await harness(engine, readFileSync(process.argv[i + 2], 'utf8')));
    }
})().catch(error => {
    console.error(error);
    process.exitCode = 1;
});
