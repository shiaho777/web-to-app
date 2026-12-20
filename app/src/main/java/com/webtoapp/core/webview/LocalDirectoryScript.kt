package com.webtoapp.core.webview

internal object LocalDirectoryScript {
    const val SOURCE: String = """
(function(){
  if (window.WtaDirectory) return;
  var CHUNK = 192 * 1024;
  function parse(raw) {
    try { return JSON.parse(raw); } catch (e) {
      return { ok: false, error: 'BAD_RESPONSE', message: String(raw) };
    }
  }
  function bytesToBase64(bytes) {
    var bin = '';
    for (var i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
    return btoa(bin);
  }
  function base64ToBytes(data) {
    var bin = atob(data || '');
    var out = new Uint8Array(bin.length);
    for (var i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
  }
  function fileUrl(raw) {
    var file = parse(raw);
    if (!file.ok) throw Object.assign(new Error(file.message || file.error), file);
    return file.url;
  }
  var pendingPick = false;
  window.WtaDirectory = {
    info: function() { return parse(NativeBridge.directoryInfo()); },
    pick: function() {
      return new Promise(function(resolve, reject) {
        if (pendingPick) {
          reject(new DOMException('A folder picker is already open', 'InvalidStateError'));
          return;
        }
        var id = 'dir-' + Date.now() + '-' + Math.random();
        var previous = window.NativeBridgeDirectoryResult;
        function restore() {
          pendingPick = false;
          if (window.NativeBridgeDirectoryResult === receive) window.NativeBridgeDirectoryResult = previous;
        }
        function receive(requestId, payload) {
          if (requestId === id) {
            restore();
            resolve(payload);
          } else if (typeof previous === 'function') {
            previous(requestId, payload);
          }
        }
        pendingPick = true;
        window.NativeBridgeDirectoryResult = receive;
        try {
          var immediate = parse(NativeBridge.pickDirectory(id));
          if (!immediate.ok || !immediate.pending) receive(id, immediate);
        } catch (error) {
          restore();
          reject(error);
        }
      });
    },
    release: function() { return parse(NativeBridge.releaseDirectory()); },
    list: function(path) { return parse(NativeBridge.listDirectory(path || '')); },
    openUrl: function(path) { return fileUrl(NativeBridge.openDirectoryFileUrl(path)); },
    closeUrl: function(url) { NativeBridge.releaseStreamUrl(url); },
    read: async function(path) {
      if (typeof NativeBridge.openDirectoryReadUrl === 'function') {
        var url = fileUrl(NativeBridge.openDirectoryReadUrl(path));
        try {
          var response = await fetch(url, { cache: 'no-store' });
          if (!response.ok) throw new Error('Could not read the file (HTTP ' + response.status + ')');
          return new Uint8Array(await response.arrayBuffer());
        } finally {
          NativeBridge.releaseStreamUrl(url);
        }
      }
      var parts = [];
      var offset = 0;
      var size = 0;
      for (;;) {
        var page = parse(NativeBridge.readDirectoryFile(path, offset, CHUNK));
        if (!page.ok) throw Object.assign(new Error(page.message || page.error), page);
        size = page.size || 0;
        if (page.data) parts.push(base64ToBytes(page.data));
        var got = page.length || 0;
        offset += got;
        if (page.eof || got === 0) break;
      }
      var out = new Uint8Array(size);
      var cursor = 0;
      for (var i = 0; i < parts.length; i++) {
        out.set(parts[i], cursor);
        cursor += parts[i].length;
      }
      return out;
    },
    write: async function(path, data) {
      var bytes = data instanceof Uint8Array ? data : new Uint8Array(data || []);
      if (bytes.length === 0) {
        var empty = parse(NativeBridge.writeDirectoryFile(path, '', false));
        if (!empty.ok) throw Object.assign(new Error(empty.message || empty.error), empty);
        return empty;
      }
      var offset = 0;
      while (offset < bytes.length) {
        var end = Math.min(bytes.length, offset + CHUNK);
        var slice = bytes.subarray(offset, end);
        var res = parse(NativeBridge.writeDirectoryFile(path, bytesToBase64(slice), offset !== 0));
        if (!res.ok) throw Object.assign(new Error(res.message || res.error), res);
        offset = end;
      }
      return { ok: true, size: bytes.length };
    },
    remove: function(path) { return parse(NativeBridge.deleteDirectoryEntry(path)); }
  };

  if (window.top !== window || typeof window.showDirectoryPicker === 'function' ||
      typeof WritableStream !== 'function' || !window.isSecureContext) return;

  const api = window.WtaDirectory;
  const states = new WeakMap();
  const errors = {
    CANCELLED: 'AbortError', NOT_FOUND: 'NotFoundError', NO_GRANT: 'NotAllowedError',
    DISABLED: 'NotAllowedError', READ_ONLY: 'NotAllowedError', CALLER_NOT_ALLOWED: 'SecurityError',
    NOT_A_DIRECTORY: 'TypeMismatchError', NOT_A_FILE: 'TypeMismatchError',
    TYPE_MISMATCH: 'TypeMismatchError', BAD_PATH: 'TypeMismatchError'
  };
  function checked(result) {
    if (result.ok) return result;
    throw new DOMException(result.message || result.error, errors[result.error] || 'UnknownError');
  }
  function mode(options) {
    const value = options && options.mode !== undefined ? options.mode : 'read';
    if (value !== 'read' && value !== 'readwrite') throw new TypeError('Invalid permission mode');
    return value;
  }
  function requireGrant(id, write) {
    const info = checked(api.info());
    if (!info.granted || info.grantId !== id || (write && !info.writable)) {
      throw new DOMException('Folder permission is unavailable', 'NotAllowedError');
    }
    return info;
  }
  function childPath(parent, name) {
    if (typeof name !== 'string' || !name || name === '.' || name === '..' || /[\\/\0]/.test(name)) {
      throw new TypeError('Expected a single entry name');
    }
    return parent ? parent + '/' + name : name;
  }
  function entry(id, path, directory, create) {
    return checked(parse(NativeBridge.directoryHandleEntry(id, path, directory, create)));
  }
  class Handle {
    constructor(id, path, name, kind) {
      states.set(this, {id, path});
      Object.defineProperties(this, {name: {value: name}, kind: {value: kind}});
    }
    async queryPermission(options) {
      const write = mode(options) === 'readwrite';
      const info = api.info();
      return info.ok && info.granted && info.grantId === states.get(this).id &&
        (!write || info.writable) ? 'granted' : 'denied';
    }
    requestPermission(options) {
      return this.queryPermission(options);
    }
    async isSameEntry(other) {
      const a = states.get(this), b = states.get(other);
      return !!b && a.id === b.id && a.path === b.path && this.kind === other.kind;
    }
  }
  class DirectoryHandle extends Handle {
    constructor(id, path, name) { super(id, path, name, 'directory'); }
    async getFileHandle(name, options) {
      const {id, path} = states.get(this);
      const child = childPath(path, name);
      entry(id, child, false, !!(options && options.create));
      return new FileHandle(id, child, name);
    }
    async getDirectoryHandle(name, options) {
      const {id, path} = states.get(this);
      const child = childPath(path, name);
      entry(id, child, true, !!(options && options.create));
      return new DirectoryHandle(id, child, name);
    }
    async *entries() {
      const {id, path} = states.get(this);
      requireGrant(id, false);
      const list = checked(api.list(path));
      requireGrant(id, false);
      if (list.truncated) throw new DOMException('Folder listing is incomplete', 'QuotaExceededError');
      for (const item of list.entries) {
        const Child = item.directory ? DirectoryHandle : FileHandle;
        yield [item.name, new Child(id, childPath(path, item.name), item.name)];
      }
    }
    [Symbol.asyncIterator]() { return this.entries(); }
    async *keys() { for await (const [name] of this.entries()) yield name; }
    async *values() { for await (const [, handle] of this.entries()) yield handle; }
  }
  class FileHandle extends Handle {
    constructor(id, path, name) { super(id, path, name, 'file'); }
    async getFile() {
      const {id, path} = states.get(this);
      const meta = entry(id, path, false, false);
      const bytes = await api.read(path);
      requireGrant(id, false);
      return new File([bytes], this.name, {type: meta.type, lastModified: meta.lastModified});
    }
    async createWritable(options) {
      const {id, path} = states.get(this);
      requireGrant(id, true);
      entry(id, path, false, false);
      const initial = options && options.keepExistingData ? await this.getFile() : new Blob();
      return writable(id, path, initial);
    }
  }
  const writes = new Map();
  function writable(id, path, data) {
    let position = 0;
    function offset(value) {
      if (!Number.isSafeInteger(value) || value < 0) throw new TypeError('Invalid file offset');
      return value;
    }
    function resize(size) {
      if (size > data.size) data = new Blob([data, new Uint8Array(size - data.size)]);
      else data = data.slice(0, size);
    }
    const stream = new WritableStream({
      write(value) {
        if (value && typeof value === 'object' && !(value instanceof Blob) &&
            !(value instanceof ArrayBuffer) && !ArrayBuffer.isView(value)) {
          if (value.type === 'seek') { position = offset(value.position); return; }
          if (value.type === 'truncate') {
            resize(offset(value.size));
            position = Math.min(position, data.size);
            return;
          }
          if (value.type !== 'write' || value.data == null) throw new TypeError('Invalid write command');
          if (value.position != null) position = offset(value.position);
          value = value.data;
        }
        const bytes = new Blob([value]);
        if (position > data.size) resize(position);
        data = new Blob([data.slice(0, position), bytes, data.slice(position + bytes.size)]);
        position += bytes.size;
      },
      async close() {
        const key = id + '/' + path;
        const previous = writes.get(key);
        const commit = async () => {
          requireGrant(id, true);
          for (let start = 0; start < data.size || start === 0; start += CHUNK) {
            const bytes = new Uint8Array(await data.slice(start, start + CHUNK).arrayBuffer());
            checked(parse(NativeBridge.writeDirectoryHandleChunk(id, path, bytesToBase64(bytes), start !== 0)));
          }
        };
        const pending = previous ? previous.then(commit, commit) : commit();
        writes.set(key, pending);
        try {
          await pending;
        } finally {
          if (writes.get(key) === pending) writes.delete(key);
          data = null;
        }
      },
      abort() { data = null; }
    });
    stream.write = async function(value) {
      const writer = stream.getWriter();
      try { return writer.write(value); } finally { writer.releaseLock(); }
    };
    stream.seek = position => stream.write({type: 'seek', position});
    stream.truncate = size => stream.write({type: 'truncate', size});
    return stream;
  }
  function root(info, write) {
    checked(info);
    if (!info.granted || !info.grantId || (write && !info.writable)) {
      throw new DOMException('Folder permission is unavailable', 'NotAllowedError');
    }
    return new DirectoryHandle(info.grantId, '', info.name);
  }
  window.showDirectoryPicker = async function(options) {
    const write = mode(options) === 'readwrite';
    if (!navigator.userActivation || !navigator.userActivation.isActive) {
      throw new DOMException('A user gesture is required', 'SecurityError');
    }
    return root(await api.pick(), write);
  };
  api.restoreHandle = async function(options) {
    return root(api.info(), mode(options) === 'readwrite');
  };
})();
"""
}
