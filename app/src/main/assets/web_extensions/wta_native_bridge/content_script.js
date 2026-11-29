(function () {
  if (window.wrappedJSObject.__wta_gecko_bridge_installed__) return;

  function isPrivateHost(host) {
    if (!host) return false;
    host = String(host).toLowerCase().replace(/^\[/, '').replace(/\]$/, '');
    if (host === 'localhost' || host === '127.0.0.1' || host === '10.0.2.2' || host === '::1') return true;
    if (host.endsWith('.local')) return true;
    const parts = host.split('.');
    if (parts.length !== 4) return false;
    const nums = [];
    for (let i = 0; i < parts.length; i++) {
      if (!/^\d+$/.test(parts[i])) return false;
      const n = Number(parts[i]);
      if (n < 0 || n > 255) return false;
      nums.push(n);
    }
    return nums[0] === 10 ||
      (nums[0] === 172 && nums[1] >= 16 && nums[1] <= 31) ||
      (nums[0] === 192 && nums[1] === 168) ||
      nums[0] === 127;
  }

  if (!isPrivateHost(window.location.hostname)) return;

  const NATIVE_APP = "wta_native_bridge";

  function sandboxSendNative(payloadJson, resolve, reject, progress, attachDisconnect) {
    const payload = payloadJson == null ? '' : String(payloadJson);
    const ok = (value) => {
      try { resolve(value == null ? '' : String(value)); } catch (e) {}
    };
    const fail = (value) => {
      const message = value == null ? 'Native message failed' : String(value);
      try { reject(message); } catch (e) {}
    };
    let closePort;
    try {
      if (typeof progress === 'function') {
        const port = browser.runtime.connectNative(NATIVE_APP);
        let finished = false;
        closePort = () => {
          if (finished) return;
          finished = true;
          port.disconnect();
        };
        port.onDisconnect.addListener(() => {
          if (finished) return;
          finished = true;
          fail('Native upload disconnected');
        });
        port.onMessage.addListener(message => {
          if (finished) return;
          if (typeof message.response === 'string') {
            closePort();
            ok(message.response);
          } else {
            progress(message.loaded, message.total);
          }
        });
        attachDisconnect(typeof exportFunction === 'function' ? exportFunction(closePort, window) : closePort);
        if (!finished) port.postMessage(payload);
        return;
      }
      browser.runtime.sendNativeMessage(NATIVE_APP, payload, (response) => {
        const err = browser.runtime.lastError;
        if (err) {
          fail(typeof err === 'string' ? err : (err.message || 'Native message failed'));
          return;
        }
        ok(response);
      });
    } catch (e) {
      if (closePort) closePort();
      fail(e && e.message ? e.message : e);
    }
  }

  const pageWorldSetup = function (sendNativeExported, readScope) {
    if (window.__wta_gecko_bridge_installed__) return;
    window.__wta_gecko_bridge_installed__ = true;

    function bytesToBase64(bytes) {
      let binary = '';
      const chunkSize = 0x8000;
      for (let i = 0; i < bytes.length; i += chunkSize) {
        const chunk = bytes.subarray(i, i + chunkSize);
        binary += String.fromCharCode.apply(null, chunk);
      }
      return btoa(binary);
    }
    function textToBase64(t) { return bytesToBase64(new TextEncoder().encode(String(t))); }
    function base64ToBytes(b64) {
      const binary = atob(b64 || '');
      const bytes = new Uint8Array(binary.length);
      for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
      return bytes;
    }
    function headersToObject(headers) {
      const obj = {};
      try {
        if (!headers) return obj;
        if (typeof Headers !== 'undefined' && headers instanceof Headers) {
          headers.forEach((v, k) => { obj[k] = String(v); });
        } else if (Array.isArray(headers)) {
          headers.forEach((p) => { if (p && p.length >= 2) obj[String(p[0])] = String(p[1]); });
        } else if (typeof headers === 'object') {
          Object.keys(headers).forEach((k) => { obj[k] = String(headers[k]); });
        }
      } catch (e) {}
      return obj;
    }
    function bodyToBase64(body) {
      if (body == null) return Promise.resolve('');
      if (typeof body === 'string') return Promise.resolve(textToBase64(body));
      if (typeof URLSearchParams !== 'undefined' && body instanceof URLSearchParams) return Promise.resolve(textToBase64(body.toString()));
      if (body instanceof ArrayBuffer) return Promise.resolve(bytesToBase64(new Uint8Array(body)));
      if (ArrayBuffer.isView(body)) return Promise.resolve(bytesToBase64(new Uint8Array(body.buffer, body.byteOffset, body.byteLength)));
      if (typeof Blob !== 'undefined' && body instanceof Blob) {
        return new Promise((resolve, reject) => {
          const reader = new FileReader();
          reader.onload = () => { const r = String(reader.result || ''); resolve(r.indexOf(',') >= 0 ? r.split(',').pop() : ''); };
          reader.onerror = () => reject(reader.error || new Error('Blob read failed'));
          reader.readAsDataURL(body);
        });
      }
      if (typeof Response !== 'undefined') {
        const canWrap = (typeof FormData !== 'undefined' && body instanceof FormData) ||
          (typeof Request !== 'undefined' && body instanceof Request) ||
          (typeof ReadableStream !== 'undefined' && body instanceof ReadableStream);
        if (canWrap) {
          try { return new Response(body).arrayBuffer().then((buf) => bytesToBase64(new Uint8Array(buf))); }
          catch (e) {}
        }
      }
      try { return Promise.resolve(textToBase64(JSON.stringify(body))); }
      catch (e) { return Promise.resolve(textToBase64(String(body))); }
    }
    function normalizeFetchInput(input, init) {
      let url = '', method = 'GET', headers = {}, body = null;
      if (typeof Request !== 'undefined' && input instanceof Request) {
        url = input.url; method = input.method || method;
        headers = headersToObject(input.headers);
        if (!init && method !== 'GET' && method !== 'HEAD') body = input.clone();
      } else { url = String(input); }
      if (init) {
        if (init.method) method = String(init.method);
        Object.assign(headers, headersToObject(init.headers));
        if ('body' in init) body = init.body;
      }
      return { url, method: method.toUpperCase(), headers, body };
    }
    function isHttpUrl(u) {
      try { return new URL(String(u), window.location.href).protocol === 'http:' || new URL(String(u), window.location.href).protocol === 'https:'; }
      catch (e) { return false; }
    }
    function isPrivateHost(host) {
      if (!host) return false;
      host = String(host).toLowerCase().replace(/^\[/, '').replace(/\]$/, '');
      if (host === 'localhost' || host === '127.0.0.1' || host === '10.0.2.2' || host === '::1') return true;
      if (host.endsWith('.local')) return true;
      const parts = host.split('.');
      if (parts.length !== 4) return false;
      const nums = [];
      for (let i = 0; i < parts.length; i++) {
        if (!/^\d+$/.test(parts[i])) return false;
        const n = Number(parts[i]);
        if (n < 0 || n > 255) return false;
        nums.push(n);
      }
      return nums[0] === 10 ||
        (nums[0] === 172 && nums[1] >= 16 && nums[1] <= 31) ||
        (nums[0] === 192 && nums[1] === 168) ||
        nums[0] === 127;
    }
    function bridgeScope() {
      try {
        if (typeof readScope === 'function') {
          const value = readScope();
          if (value) return String(value);
        }
      } catch (e) {}
      return 'CORS_BYPASS';
    }
    function shouldBridge(url) {
      let parsed;
      try { parsed = new URL(String(url), window.location.href); }
      catch (e) { return false; }
      if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return false;
      if (parsed.hostname.toLowerCase() === window.location.hostname.toLowerCase() &&
          String(parsed.port) === String(window.location.port)) return false;
      const scope = bridgeScope();
      if (scope === 'CORS_BYPASS') return true;
      if (scope === 'LOCAL_ONLY' && !isPrivateHost(parsed.hostname)) return false;
      return true;
    }
    function callNative(payloadJson, progress, signal) {
      return new Promise((resolve, reject) => {
        if (!progress) {
          sendNativeExported(String(payloadJson), resolve, reject);
          return;
        }
        let disconnect;
        const settle = (callback, value) => {
          signal.removeEventListener('abort', abort);
          callback(value);
        };
        const abort = () => {
          if (disconnect) disconnect();
          settle(reject, signal.reason);
        };
        try {
          if (signal.aborted) return abort();
          signal.addEventListener('abort', abort, { once: true });
          sendNativeExported(String(payloadJson), value => settle(resolve, value), error => settle(reject, error),
            progress, cancel => {
              disconnect = cancel;
              if (signal.aborted) cancel();
            });
        } catch (e) {
          settle(reject, e);
        }
      });
    }
    function nativeHttpRequest(payload, progress, signal) {
      return bodyToBase64(payload.body).then((bodyBase64) => {
        return callNative(JSON.stringify({
          url: payload.url, method: payload.method || 'GET', headers: payload.headers || {}, bodyBase64,
          reportUpload: progress ? true : undefined
        }), progress, signal);
      }).then((raw) => {
        const result = JSON.parse(String(raw || '{}'));
        if (!result.ok) {
          const code = String(result.error || '');
          if (code === 'URL_NOT_ALLOWED' || code === 'CALLER_NOT_ALLOWED') {
            const err = new Error(code);
            err.wtaUseBrowserStack = true;
            throw err;
          }
          throw new TypeError(result.message || result.error || 'Native HTTP request failed');
        }
        return result;
      });
    }

    window.NativeBridge = window.NativeBridge || {};
    window.NativeBridge.httpRequest = function (requestJson) {
      let parsed; try { parsed = JSON.parse(requestJson); } catch (e) { return Promise.reject(new TypeError('Invalid httpRequest JSON')); }
      return nativeHttpRequest(parsed);
    };

    const nativeFetch = window.fetch ? window.fetch.bind(window) : null;
    if (nativeFetch) {
      window.fetch = function (input, init) {
        const payload = normalizeFetchInput(input, init);
        if (!isHttpUrl(payload.url) || !shouldBridge(payload.url)) return nativeFetch(input, init);
        return nativeHttpRequest(payload).then((result) => {
          const bytes = base64ToBytes(result.bodyBase64 || '');
          return new Response(bytes, { status: Number(result.status || 0), statusText: String(result.statusText || ''), headers: result.headers || {} });
        }).catch((err) => {
          if (err && err.wtaUseBrowserStack) return nativeFetch(input, init);
          throw err;
        });
      };
    }

    const NativeXHR = window.XMLHttpRequest;
    if (NativeXHR) {
      function BridgedXHR() {
        this._xhr = new NativeXHR();
        this._listeners = Object.create(null);
        this._generation = 0;
        this.readyState = 0;
        this.response = null;
        this.responseText = '';
        this.responseURL = '';
        this.status = 0;
        this.statusText = '';
        for (const name of ['readystatechange', 'loadstart', 'load', 'error', 'loadend', 'timeout', 'abort', 'progress']) {
          this._xhr.addEventListener(name, event => {
            if (!this._native) return;
            this._syncFromNative();
            this._dispatch(name, event);
          });
        }
      }
      BridgedXHR.prototype._syncFromNative = function () {
        const xhr = this._xhr;
        const type = xhr.responseType || '';
        this.readyState = xhr.readyState;
        this.response = xhr.response;
        this.responseText = type === '' || type === 'text' ? (xhr.responseText || '') : '';
        this.responseURL = xhr.responseURL || '';
        this.status = xhr.status || 0;
        this.statusText = xhr.statusText || '';
        this.responseXML = type === '' || type === 'document' ? xhr.responseXML : null;
      };
      BridgedXHR.prototype._dispatch = function (type, sourceEvent) {
        const event = sourceEvent || { type, target: this, currentTarget: this };
        const list = (this._listeners[type] || []).slice();
        for (const listener of [...list, this['on' + type]]) {
          try {
            if (typeof listener === 'function') listener.call(this, event);
            else if (listener && listener.handleEvent) listener.handleEvent(event);
          } catch (error) {
            if (typeof reportError === 'function') reportError(error);
            else setTimeout(() => { throw error; }, 0);
          }
        }
      };
      BridgedXHR.prototype.open = function (method, url, async, user, password) {
        this._generation++;
        if (this._controller) this._controller.abort();
        this._controller = null;
        this._uploadState = null;
        this._native = false;
        this._xhr.abort();
        this._sent = false;
        this._headers = Object.create(null);
        this._responseHeaders = null;
        this.readyState = 0;
        this.response = null;
        this.responseText = '';
        this.responseURL = '';
        this.responseXML = null;
        this.status = 0;
        this.statusText = '';
        this._method = String(method).toUpperCase();
        this._url = new URL(String(url), window.location.href).href;
        this._openArguments = Array.from(arguments);
        const asynchronous = arguments.length < 3 || Boolean(async);
        this._native = !asynchronous || user != null || password != null || !shouldBridge(this._url);
        if (this._native) {
          this._xhr.open.apply(this._xhr, arguments);
          if (this.responseType) this._xhr.responseType = this.responseType;
        } else {
          this.readyState = 1;
          this._dispatch('readystatechange');
        }
      };
      BridgedXHR.prototype.setRequestHeader = function (name, value) {
        if (this._native) return this._xhr.setRequestHeader(name, value);
        if (this.readyState !== 1 || this._sent) throw new DOMException('XHR is not open', 'InvalidStateError');
        const key = String(name).toLowerCase();
        this._headers[key] = Object.prototype.hasOwnProperty.call(this._headers, key)
          ? this._headers[key] + ', ' + value : String(value);
      };
      BridgedXHR.prototype.getResponseHeader = function (name) {
        if (this._native) return this._xhr.getResponseHeader(name);
        return this._responseHeaders?.[String(name).toLowerCase()] ?? null;
      };
      BridgedXHR.prototype.getAllResponseHeaders = function () {
        if (this._native) return this._xhr.getAllResponseHeaders();
        const headers = this._responseHeaders || {};
        return Object.keys(headers).map(name => name + ': ' + headers[name] + '\r\n').join('');
      };
      BridgedXHR.prototype._sendNative = function (body) {
        this._native = true;
        this._xhr.open.apply(this._xhr, this._openArguments);
        if (this.responseType) this._xhr.responseType = this.responseType;
        for (const name of Object.keys(this._headers)) this._xhr.setRequestHeader(name, this._headers[name]);
        this._xhr.send(body);
      };
      BridgedXHR.prototype._dispatchUpload = function (type, state) {
        this.upload.dispatchEvent(new ProgressEvent(type, {
          loaded: state.loaded, total: state.total, lengthComputable: state.total > 0
        }));
      };
      BridgedXHR.prototype._finishUpload = function (type) {
        const state = this._uploadState;
        if (!state) return;
        this._uploadState = null;
        const generation = this._generation;
        this._dispatchUpload(type, state);
        if (this._generation === generation) this._dispatchUpload('loadend', state);
      };
      BridgedXHR.prototype._reportUpload = function (loaded, total) {
        const state = this._uploadState;
        if (!state || total !== state.total || loaded <= state.loaded || loaded > total) return;
        state.loaded = loaded;
        this._dispatchUpload('progress', state);
        if (this._uploadState === state && loaded === total) this._finishUpload('load');
      };
      BridgedXHR.prototype.send = function (body) {
        if (this._native) return this._xhr.send(body);
        if (this.readyState !== 1 || this._sent) throw new DOMException('XHR is not open', 'InvalidStateError');
        if (this.withCredentials) return this._sendNative(body);
        this._sent = true;
        this._sendBridge(body);
      };
      BridgedXHR.prototype._sendBridge = async function (body) {
        const controller = new AbortController();
        this._controller = controller;
        this._dispatch('loadstart');
        if (this._controller !== controller) return;
        const timer = this.timeout > 0 ? setTimeout(() => {
          if (this._controller !== controller) return;
          controller.abort();
          this._finishBridge('timeout');
        }, this.timeout) : null;
        const headers = { ...this._headers };
        try {
          let bytes = null, report;
          if (body != null && this._method !== 'GET' && this._method !== 'HEAD') {
            const encoded = new Response(body);
            const contentType = encoded.headers.get('content-type');
            bytes = await encoded.arrayBuffer();
            if (this._controller !== controller) return;
            if (contentType && !headers['content-type']) headers['content-type'] = contentType;
            this._uploadState = { loaded: 0, total: bytes.byteLength };
            this._dispatchUpload('loadstart', this._uploadState);
            if (this._controller !== controller) return;
            report = (loaded, total) => {
              if (this._controller === controller) this._reportUpload(loaded, total);
            };
          }
          const result = await nativeHttpRequest({ url: this._url, method: this._method, headers, body: bytes },
            report, controller.signal);
          if (this._controller !== controller) return;
          this._responseHeaders = Object.create(null);
          for (const name of Object.keys(result.headers || {})) {
            this._responseHeaders[name.toLowerCase()] = String(result.headers[name]);
          }
          this.status = Number(result.status || 0);
          this.statusText = String(result.statusText || '');
          this.responseURL = String(result.url || this._url);
          const reply = base64ToBytes(result.bodyBase64 || '');
          if (this.responseType === 'arraybuffer') this.response = reply.buffer;
          else if (this.responseType === 'blob') {
            this.response = new Blob([reply], { type: this._responseHeaders['content-type'] || '' });
          } else {
            const text = new TextDecoder().decode(reply);
            if (this.responseType === 'json') {
              try { this.response = JSON.parse(text); } catch (error) { this.response = null; }
            } else {
              this.response = this.responseText = text;
            }
          }
          this._finishBridge('load');
        } catch (error) {
          if (this._controller !== controller) return;
          if (error && error.wtaUseBrowserStack && !(this._uploadState?.loaded > 0)) {
            this._uploadState = null;
            try {
              this._sendNative(body);
              if (this._controller === controller) this._controller = null;
              return;
            } catch (error) {
              if (this._controller !== controller) return;
            }
          }
          this._finishBridge('error');
        } finally {
          if (timer !== null) clearTimeout(timer);
        }
      };
      BridgedXHR.prototype._finishBridge = function (type) {
        const generation = this._generation;
        this._controller = null;
        this.readyState = 4;
        this._dispatch('readystatechange');
        if (this._generation !== generation) return;
        this._finishUpload(type);
        if (this._generation !== generation) return;
        this._dispatch(type);
        if (this._generation === generation) this._dispatch('loadend');
      };
      BridgedXHR.prototype.abort = function () {
        if (this._native) return this._xhr.abort();
        const generation = this._generation;
        if (this._controller) {
          this._controller.abort();
          this._finishBridge('abort');
        }
        if (this._generation === generation) this.readyState = 0;
      };
      BridgedXHR.prototype.addEventListener = function (type, listener) {
        const list = this._listeners[type] || (this._listeners[type] = []);
        if (listener && !list.includes(listener)) list.push(listener);
      };
      BridgedXHR.prototype.removeEventListener = function (type, listener) {
        const list = this._listeners[type] || [];
        const index = list.indexOf(listener);
        if (index >= 0) list.splice(index, 1);
      };
      Object.defineProperty(BridgedXHR.prototype, 'upload', {
        get: function () { return this._xhr.upload; }
      });
      ['timeout', 'withCredentials'].forEach(name => {
        Object.defineProperty(BridgedXHR.prototype, name, {
          get: function () { return this._xhr[name]; },
          set: function (value) { this._xhr[name] = value; }
        });
      });
      Object.defineProperty(BridgedXHR.prototype, 'responseType', {
        get: function () { return this._responseType || ''; },
        set: function (value) {
          this._responseType = value;
          if (this._native) this._xhr.responseType = value;
        }
      });
      window.XMLHttpRequest = BridgedXHR;
    }
  };

  let bridgeScope = 'CORS_BYPASS';
  function currentBridgeScope() { return bridgeScope; }
  try {
    browser.runtime.sendNativeMessage(NATIVE_APP, JSON.stringify({ op: 'scope' }), (response) => {
      try {
        const parsed = JSON.parse(String(response || '{}'));
        if (parsed && typeof parsed.scope === 'string' && parsed.scope) bridgeScope = parsed.scope;
      } catch (e) {}
    });
  } catch (e) {}

  try {
    if (typeof exportFunction === 'function') {
      exportFunction(sandboxSendNative, window, {
        defineAs: '__wtaSendNative',
        allowCrossOriginArguments: true
      });
      exportFunction(currentBridgeScope, window, { defineAs: '__wtaBridgeScope' });
      window.wrappedJSObject.__wta_gecko_bridge_installed__ = false;
      const setupSrc = '(' + pageWorldSetup.toString() + ')(window.__wtaSendNative, window.__wtaBridgeScope);';
      window.wrappedJSObject.eval(setupSrc);
    } else {
      pageWorldSetup(sandboxSendNative, currentBridgeScope);
    }
  } catch (e) {
    console.error('[WTA Native Bridge] install failed:', e);
  }
})();
