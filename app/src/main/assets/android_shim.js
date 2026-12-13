(function () {
    'use strict';
    if (window.__TCOAAL_SHIM_LOADED__) return;
    window.__TCOAAL_SHIM_LOADED__ = true;

    const B = window.TcoaalBridge;
    function logErr(msg) { try { if (B) B.log(String(msg)); } catch (_) {} }

    window.addEventListener('error', e => logErr('[ERR] ' + e.message + ' @ ' + e.filename + ':' + e.lineno));
    window.addEventListener('unhandledrejection', e => logErr('[PROMISE] ' + (e.reason && e.reason.stack ? e.reason.stack : e.reason)));
    let errCount = 0;
    const origErr = console.error.bind(console);
    console.error = function () {
        const msg = Array.from(arguments).join(' ');
        if (errCount < 5) {
            errCount++;
            logErr('[CONSOLE] ' + msg + '\n' + (new Error().stack || '').split('\n').slice(1, 5).join('\n'));
        }
        origErr.apply(console, arguments);
    };
    const fsSeen = new Set();
    function traceFs(op, p, res) {
        const k = op + ':' + p;
        if (fsSeen.size < 80 && !fsSeen.has(k)) {
            fsSeen.add(k);
            logErr('[FS] ' + op + '(' + p + ') -> ' + res);
        }
    }

    function toBytes(input, enc) {
        if (input instanceof Uint8Array) return input;
        if (input instanceof ArrayBuffer) return new Uint8Array(input);
        if (Array.isArray(input)) return new Uint8Array(input);
        if (typeof input === 'string') {
            if (enc === 'base64') {
                const bin = atob(input), out = new Uint8Array(bin.length);
                for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
                return out;
            }
            return new TextEncoder().encode(input);
        }
        return new Uint8Array(0);
    }

    function bytesToBase64(u8) {
        let bin = '';
        for (let i = 0; i < u8.length; i += 0x8000) {
            bin += String.fromCharCode.apply(null, u8.subarray(i, i + 0x8000));
        }
        return btoa(bin);
    }

    function makeBuffer(u8) {
        const buf = (u8 instanceof Uint8Array) ? u8 : toBytes(u8);
        buf.toString = function (enc, s, e) {
            const sl = (s !== undefined || e !== undefined) ? buf.subarray(s || 0, e) : buf;
            if (enc === 'base64') return bytesToBase64(sl);
            if (enc === 'hex') return Array.from(sl, b => b.toString(16).padStart(2, '0')).join('');
            return new TextDecoder('utf-8').decode(sl);
        };
        buf.slice = function (s, e) { return makeBuffer(Uint8Array.prototype.slice.call(buf, s, e)); };
        buf.readUInt8 = o => buf[o || 0];
        buf.readUInt16LE = o => new DataView(buf.buffer, buf.byteOffset, buf.byteLength).getUint16(o || 0, true);
        buf.readUInt16BE = o => new DataView(buf.buffer, buf.byteOffset, buf.byteLength).getUint16(o || 0, false);
        buf.readUInt32LE = o => new DataView(buf.buffer, buf.byteOffset, buf.byteLength).getUint32(o || 0, true);
        buf.readUInt32BE = o => new DataView(buf.buffer, buf.byteOffset, buf.byteLength).getUint32(o || 0, false);
        buf.readInt32LE = o => new DataView(buf.buffer, buf.byteOffset, buf.byteLength).getInt32(o || 0, true);
        buf.copy = (target, tStart, sStart, sEnd) => {
            const sub = buf.subarray(sStart || 0, sEnd === undefined ? buf.length : sEnd);
            target.set(sub, tStart || 0);
            return sub.length;
        };
        return buf;
    }

    window.Buffer = {
        from: (d, enc) => makeBuffer(toBytes(d, enc)),
        alloc: n => makeBuffer(new Uint8Array(n)),
        isBuffer: o => o instanceof Uint8Array,
        concat: list => {
            const out = new Uint8Array(list.reduce((a, b) => a + b.length, 0));
            let off = 0;
            for (const a of list) { out.set(a, off); off += a.length; }
            return makeBuffer(out);
        }
    };

    const pathMod = {
        sep: '/', normalize: p => String(p || '').replace(/\\/g, '/').replace(/\/+/g, '/'), isAbsolute: p => String(p || '').startsWith('/'),
        join: function () { return Array.from(arguments).filter(Boolean).join('/').replace(/\/+/g, '/'); },
        resolve: function () { const p = this.join.apply(this, arguments); return p.startsWith('/') ? p : '/' + p; },
        dirname: p => { p = String(p || '').replace(/\/+$/, ''); const i = p.lastIndexOf('/'); return i <= 0 ? '/' : p.slice(0, i); },
        basename: (p, ext) => {
            p = String(p || '').replace(/\/+$/, '');
            const b = p.slice(p.lastIndexOf('/') + 1);
            return (ext && b.endsWith(ext)) ? b.slice(0, -ext.length) : b;
        },
        extname: function (p) { const b = this.basename(p), i = b.lastIndexOf('.'); return i > 0 ? b.slice(i) : ''; }
    };

    const fsModRaw = {
        existsSync: p => { const r = B ? B.existsSync(String(p)) : false; traceFs('exists', p, r); return r; },
        mkdirSync: p => { traceFs('mkdir', p, 'ok'); if (B) B.mkdirSync(String(p)); },
        unlinkSync: p => { if (B) B.unlinkSync(String(p)); },
        readdirSync: p => { if (!B) return []; try { const r = JSON.parse(B.readdirSync(String(p))); traceFs('readdir', p, r.length); return r; } catch (_) { return []; } },
        statSync: p => {
            const info = B ? JSON.parse(B.statSync(String(p))) : { isDir: false, isFile: false, size: 0 };
            return { size: info.size, isDirectory: () => !!info.isDir, isFile: () => !!info.isFile };
        },
        readFileSync: (p, opts) => {
            if (!B) throw new Error('Bridge unavailable');
            const enc = typeof opts === 'string' ? opts : (opts && opts.encoding);
            if (enc && enc.toLowerCase().replace('-', '') === 'utf8') {
                const res = B.readFileUtf8(String(p));
                if (res === null) { traceFs('readUtf8_MISS', p, 'ENOENT'); throw new Error('ENOENT: ' + p); }
                return res;
            }
            const b64 = B.readFileBase64(String(p));
            if (b64 === null) { traceFs('readBin_MISS', p, 'ENOENT'); throw new Error('ENOENT: ' + p); }
            return makeBuffer(toBytes(b64, 'base64'));
        },
        writeFileSync: (p, data) => {
            if (!B) return;
            if (typeof data === 'string') B.writeFileUtf8(String(p), data);
            else B.writeFileBase64(String(p), bytesToBase64(toBytes(data)));
        },
        appendFileSync: (p, data) => {
            if (!B) return;
            const prev = B.existsSync(String(p)) ? (B.readFileUtf8(String(p)) || '') : '';
            B.writeFileUtf8(String(p), prev + String(data));
        },
        appendFile: (p, data, opts, cb) => {
            if (typeof opts === 'function') cb = opts;
            try { fsModRaw.appendFileSync(p, data); if (cb) cb(null); } catch (e) { if (cb) cb(e); }
        },
        writeFile: (p, data, opts, cb) => {
            if (typeof opts === 'function') cb = opts;
            try { fsModRaw.writeFileSync(p, data); if (cb) cb(null); } catch (e) { if (cb) cb(e); }
        },
        readFile: (p, opts, cb) => {
            if (typeof opts === 'function') { cb = opts; opts = undefined; }
            try { const r = fsModRaw.readFileSync(p, opts); if (cb) cb(null, r); } catch (e) { if (cb) cb(e); }
        },
        lstatSync: p => fsModRaw.statSync(p),
        realpathSync: p => pathMod.resolve(p),
        rmSync: p => fsModRaw.unlinkSync(p),
        rmdirSync: p => fsModRaw.unlinkSync(p),
        copyFileSync: (src, dst) => fsModRaw.writeFileSync(dst, fsModRaw.readFileSync(src))
    };
    const fsMod = new Proxy(fsModRaw, {
        get: (t, prop) => {
            if (prop in t) return t[prop];
            if (typeof prop === 'string') logErr('[FS_MISS] ' + prop);
            return undefined;
        }
    });

    const noop = () => {};
    const nwWin = {
        title: 'The Coffin of Andy and Leyley', x: 0, y: 0, width: 1280, height: 720, isFullscreen: true,
        showDevTools: noop, enterFullscreen: noop, leaveFullscreen: noop, toggleFullscreen: noop,
        setResizable: noop, resizeTo: noop, moveBy: noop, focus: noop, show: noop, on: noop, once: noop,
        close: () => { if (B) B.exitGame(); }
    };
    const nwObj = {
        Window: { get: () => nwWin },
        App: { argv: [], dataPath: '/www/save', manifest: { window: { width: 1280, height: 720 } }, quit: () => { if (B) B.exitGame(); } },
        Screen: { Init: noop, screens: [{ bounds: { width: 1280, height: 720 } }] }
    };

    window.nw = nwObj;
    const procRaw = {
        platform: 'linux', arch: 'arm64', pid: 1000, ppid: 1, title: 'nw',
        argv: [], execPath: '/www/Game.exe',
        env: { HOME: '/www', USERPROFILE: '/www', APPDATA: '/www/save', LOCALAPPDATA: '/www/save' },
        versions: { node: '12.18.0', nw: '0.44.0' },
        mainModule: { filename: '/www/index.html' },
        stdout: { write: noop }, stderr: { write: noop },
        cwd: () => '/www', chdir: noop, umask: () => 0,
        exit: () => { if (B) B.exitGame(); }, abort: noop, kill: noop,
        uptime: () => performance.now() / 1000,
        nextTick: (fn, ...a) => Promise.resolve().then(() => fn(...a)),
        hrtime: prev => {
            const ms = performance.now(), s = Math.floor(ms / 1000), ns = Math.floor((ms % 1000) * 1e6);
            return prev ? [s - prev[0], ns - prev[1]] : [s, ns];
        },
        memoryUsage: () => ({ rss: 67108864, heapTotal: 33554432, heapUsed: 16777216, external: 0 }),
        on: noop, once: noop, off: noop, addListener: noop,
        removeListener: noop, removeAllListeners: noop,
        emit: () => false, listeners: () => []
    };
    window.process = new Proxy(procRaw, {
        get: (t, prop) => {
            if (prop in t) return t[prop];
            if (typeof prop === 'string' && prop !== 'then') logErr('[PROC_MISS] ' + prop);
            return undefined;
        }
    });
    window.global = window;
    if (!window.setImmediate) window.setImmediate = (fn, ...a) => setTimeout(() => fn(...a), 0);
    if (!window.clearImmediate) window.clearImmediate = id => clearTimeout(id);


    function runZlib(mode, input) {
        if (!B) throw new Error('Bridge unavailable');
        const res = B.zlibProcess(mode, bytesToBase64(toBytes(input)));
        if (res === null) throw new Error('zlib ' + mode + ' failed');
        return makeBuffer(toBytes(res, 'base64'));
    }
    const zlibMod = {};
    ['inflate', 'deflate', 'inflateRaw', 'deflateRaw', 'gunzip', 'gzip', 'unzip'].forEach(m => {
        zlibMod[m + 'Sync'] = data => runZlib(m, data);
        zlibMod[m] = (data, opts, cb) => {
            if (typeof opts === 'function') cb = opts;
            try { const r = runZlib(m, data); if (cb) cb(null, r); }
            catch (e) { if (cb) cb(e); }
        };
    });

    const gwMethods = {
        init: () => true,
        initAPI: () => true,
        isSteamRunning: () => true,
        isSubscribedApp: () => true,
        restartAppIfNecessary: () => false,
        isCloudEnabled: () => false,
        isCloudEnabledForUser: () => false,
        getCurrentGameLanguage: () => 'english',
        getCurrentUILanguage: () => 'english',
        getAchievementNames: () => [],
        getNumberOfAchievements: () => 0,
        getSteamId: () => ({
            screenName: 'Player', steamId: '76561198000000000',
            accountId: 0, staticAccountId: '0', level: 1, isValid: () => true
        }),
        activateAchievement: (n, ok) => { if (typeof ok === 'function') ok(); },
        clearAchievement: (n, ok) => { if (typeof ok === 'function') ok(); },
        getAchievement: (n, ok) => { if (typeof ok === 'function') ok(false); },
        on: noop, once: noop, removeListener: noop, enableCloud: noop
    };
    const dummyGreenworks = new Proxy(gwMethods, {
        get: (t, prop) => {
            if (prop in t) return t[prop];
            return function () { logErr('[GW] stub: ' + String(prop)); return true; };
        }
    });

    window.require = function (name) {
        if (name === 'fs') return fsMod;
        if (name === 'path') return pathMod;
        if (name === 'zlib') return zlibMod;
        if (name === 'nw.gui') return nwObj;
        if (name === 'os') return { platform: () => 'linux', homedir: () => '/www' };
        if (name === 'child_process') return { exec: noop, execSync: () => '', spawn: () => ({ on: noop }) };
        if (String(name).indexOf('greenworks') !== -1) return dummyGreenworks;
        logErr('[REQUIRE] stubbed: ' + name);
        return {};
    };

    window.__tcoaalKey = function (key, code, keyCode, down) {
        const ev = new KeyboardEvent(down ? 'keydown' : 'keyup', {
            key: key, code: code, keyCode: keyCode, which: keyCode, bubbles: true, cancelable: true
        });
        Object.defineProperty(ev, 'keyCode', { get: () => keyCode });
        Object.defineProperty(ev, 'which', { get: () => keyCode });
        window.dispatchEvent(ev);
        document.dispatchEvent(ev);
    };

    const origWarn = console.warn.bind(console);
    console.warn = function () {
        logErr('[WARN] ' + Array.from(arguments).join(' '));
        origWarn.apply(console, arguments);
    };
    function dumpState(tag) {
        try {
            const sm = window.SceneManager;
            const sc = sm && sm._scene ? sm._scene.constructor.name : 'null';
            const dm = window.DataManager ? DataManager.isDatabaseLoaded() : 'no_DM';
            const im = window.ImageManager ? ImageManager.isReady() : 'no_IM';
            const gr = window.Graphics;
            const font = gr && gr.isFontLoaded ? gr.isFontLoaded('GameFont') : 'no_GR';
            const cv = Array.from(document.querySelectorAll('canvas'))
                .map(c => (c.id || 'c') + ':' + c.width + 'x' + c.height).join(',');
            logErr('[STATE ' + tag + '] scene=' + sc + ' stopped=' + (sm && sm._stopped) +
                ' db=' + dm + ' img=' + im + ' font=' + font +
                ' win=' + window.innerWidth + 'x' + window.innerHeight + ' canvas=[' + cv + ']');
        } catch (e) { logErr('[STATE_ERR] ' + e.message); }
    }
    setTimeout(() => dumpState('3s'), 3000);
    setTimeout(() => dumpState('6s'), 6000);
})();
