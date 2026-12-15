(function() {
    'use strict';
    var host = (window.location && window.location.hostname) ? window.location.hostname.toLowerCase() : '';
    var isAllowedDesktopHost =
        host === 'play.geforcenow.com' ||
        host.endsWith('.geforcenow.com') ||
        host.endsWith('.geforce.com') ||
        host === 'warplay.cloud' ||
        host.endsWith('.warplay.cloud');

    // Never run on login/OAuth domains (login.nvidia.com, login.live.com, steamcommunity.com, etc.)
    if (!isAllowedDesktopHost) return;
    if (window.__PC_SPOOF_ACTIVE__) return;
    window.__PC_SPOOF_ACTIVE__ = true;

    var isGfnHost = host === 'play.geforcenow.com' || host.endsWith('.geforcenow.com') || host.endsWith('.geforce.com');
    var major = '__CHROME_MAJOR__';
    var ua = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/' + major + '.0.0.0 Safari/537.36';
    var appVer = '5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/' + major + '.0.0.0 Safari/537.36';

    function defineProp(target, prop, getter) {
        if (!target) return;
        try {
            Object.defineProperty(target, prop, {
                get: getter,
                configurable: true,
                enumerable: true
            });
        } catch (e) {}
    }

    function defineOnNav(prop, getter) {
        defineProp(window.Navigator && Navigator.prototype, prop, getter);
        defineProp(navigator, prop, getter);
    }

    // 1. Core Windows 11 Desktop Chrome Navigator Identity (Prototype + Instance)
    var brands = [
        { brand: 'Google Chrome', version: major },
        { brand: 'Chromium', version: major },
        { brand: 'Not_A Brand', version: '24' }
    ];
    var fullVersionList = [
        { brand: 'Google Chrome', version: major + '.0.0.0' },
        { brand: 'Chromium', version: major + '.0.0.0' },
        { brand: 'Not_A Brand', version: '24.0.0.0' }
    ];
    var uaData = {
        brands: brands,
        mobile: false,
        platform: 'Windows',
        getHighEntropyValues: async function(hints) {
            return {
                architecture: 'x86',
                bitness: '64',
                brands: brands,
                fullVersionList: fullVersionList,
                mobile: false,
                model: '',
                platform: 'Windows',
                platformVersion: '15.0.0',
                uaFullVersion: major + '.0.0.0',
                wow64: false
            };
        },
        toJSON: function() {
            return {
                brands: brands,
                mobile: false,
                platform: 'Windows'
            };
        }
    };
    try {
        if (window.NavigatorUAData && NavigatorUAData.prototype) {
            Object.setPrototypeOf(uaData, NavigatorUAData.prototype);
        }
    } catch (e) {}

    defineOnNav('userAgent', function() { return ua; });
    defineOnNav('appVersion', function() { return appVer; });
    defineOnNav('platform', function() { return 'Win32'; });
    defineOnNav('vendor', function() { return 'Google Inc.'; });
    defineOnNav('maxTouchPoints', function() { return 0; });
    defineOnNav('webdriver', function() { return false; });
    defineOnNav('pdfViewerEnabled', function() { return true; });
    defineOnNav('hardwareConcurrency', function() { return 8; });
    defineOnNav('deviceMemory', function() { return 8; });
    defineOnNav('userAgentData', function() { return uaData; });

    // 2. Desktop Chrome Plugins (Android WebView exposes 0 plugins; Desktop Chrome exposes 5 PDF plugins)
    try {
        if (!navigator.plugins || navigator.plugins.length === 0) {
            var fakePlugins = [
                { name: 'PDF Viewer', filename: 'internal-pdf-viewer', description: 'Portable Document Format', length: 2 },
                { name: 'Chrome PDF Viewer', filename: 'internal-pdf-viewer', description: 'Portable Document Format', length: 2 },
                { name: 'Chromium PDF Viewer', filename: 'internal-pdf-viewer', description: 'Portable Document Format', length: 2 },
                { name: 'Microsoft Edge PDF Viewer', filename: 'internal-pdf-viewer', description: 'Portable Document Format', length: 2 },
                { name: 'WebKit built-in PDF', filename: 'internal-pdf-viewer', description: 'Portable Document Format', length: 2 }
            ];
            fakePlugins.item = function(i) { return fakePlugins[i] || null; };
            fakePlugins.namedItem = function(name) {
                for (var i = 0; i < fakePlugins.length; i++) {
                    if (fakePlugins[i].name === name) return fakePlugins[i];
                }
                return null;
            };
            fakePlugins.refresh = function() {};
            defineOnNav('plugins', function() { return fakePlugins; });
        }
    } catch (e) {}

    // 3. Complete Desktop window.chrome Object
    try {
        var chromeObj = window.chrome || {};
        if (!chromeObj.app) {
            chromeObj.app = {
                isInstalled: false,
                InstallState: { DISABLED: 'disabled', INSTALLED: 'installed', NOT_INSTALLED: 'not_installed' },
                RunningState: { CANNOT_RUN: 'cannot_run', READY_TO_RUN: 'ready_to_run', RUNNING: 'running' }
            };
        }
        if (!chromeObj.runtime) {
            chromeObj.runtime = {
                PlatformOs: { MAC: 'mac', WIN: 'win', ANDROID: 'android', CROS: 'cros', LINUX: 'linux', OPENBSD: 'openbsd' },
                PlatformArch: { ARM: 'arm', X86_32: 'x86-32', X86_64: 'x86-64' },
                OnInstalledReason: {},
                OnRestartRequiredReason: {},
                RequestUpdateCheckStatus: {}
            };
        }
        if (typeof chromeObj.csi !== 'function') {
            chromeObj.csi = function() { return { startE: Date.now(), onloadT: Date.now(), pageT: 100, tran: 15 }; };
        }
        if (typeof chromeObj.loadTimes !== 'function') {
            chromeObj.loadTimes = function() {
                var now = Date.now() / 1000;
                return {
                    commitLoadTime: now,
                    connectionInfo: 'h2',
                    finishDocumentLoadTime: now,
                    finishLoadTime: now,
                    firstPaintAfterLoadTime: 0,
                    firstPaintTime: now,
                    navigationType: 'Other',
                    npnNegotiatedProtocol: 'h2',
                    requestTime: now,
                    startLoadTime: now,
                    wasAlternateProtocolAvailable: false,
                    wasFetchedViaSpdy: true,
                    wasNpnNegotiated: true
                };
            };
        }
        Object.defineProperty(window, 'chrome', { value: chromeObj, configurable: true, writable: true });
    } catch (e) {}

    // 4. Remove Android/Mobile Detection Leaks (window.orientation, ontouchstart)
    try {
        delete window.orientation;
        Object.defineProperty(window, 'orientation', { get: function() { return undefined; }, configurable: true });
    } catch (e) {}
    if (isGfnHost) {
        try { delete window.ontouchstart; } catch (e) {}
        try { delete Document.prototype.ontouchstart; } catch (e) {}
        try { delete HTMLElement.prototype.ontouchstart; } catch (e) {}
    }

    // 5. Polyfill Desktop Streaming APIs Missing in Android WebView:
    //    - Pointer Lock API (required by GeForce NOW browser compatibility validator!)
    //    - Keyboard Lock API (navigator.keyboard)
    //    - Fullscreen API (document.fullscreenEnabled = true)
    try {
        var lockedEl = null;
        if (!('pointerLockElement' in document)) {
            Object.defineProperty(document, 'pointerLockElement', {
                get: function() { return lockedEl; },
                configurable: true
            });
        }
        if (!('webkitPointerLockElement' in document)) {
            Object.defineProperty(document, 'webkitPointerLockElement', {
                get: function() { return lockedEl; },
                configurable: true
            });
        }
        if (typeof document.exitPointerLock !== 'function') {
            document.exitPointerLock = function() {
                lockedEl = null;
                try { document.dispatchEvent(new Event('pointerlockchange')); } catch (e) {}
            };
        }
        if (typeof Element !== 'undefined' && Element.prototype && typeof Element.prototype.requestPointerLock !== 'function') {
            var shimRequestPointerLock = function() {
                lockedEl = this;
                try { document.dispatchEvent(new Event('pointerlockchange')); } catch (e) {}
                return Promise.resolve();
            };
            Element.prototype.requestPointerLock = shimRequestPointerLock;
            Element.prototype.webkitRequestPointerLock = shimRequestPointerLock;
            if (typeof HTMLElement !== 'undefined' && HTMLElement.prototype) {
                HTMLElement.prototype.requestPointerLock = shimRequestPointerLock;
            }
        }
    } catch (e) {}

    try {
        if (!navigator.keyboard) {
            var fakeKeyboard = {
                lock: async function() { return undefined; },
                unlock: function() {},
                getLayoutMap: async function() { return new Map(); }
            };
            defineOnNav('keyboard', function() { return fakeKeyboard; });
        }
    } catch (e) {}

    try {
        if (!document.fullscreenEnabled) {
            Object.defineProperty(document, 'fullscreenEnabled', { get: function() { return true; }, configurable: true });
        }
        if (!document.webkitFullscreenEnabled) {
            Object.defineProperty(document, 'webkitFullscreenEnabled', { get: function() { return true; }, configurable: true });
        }
    } catch (e) {}

    // 6. Desktop Screen Resolution & Media Queries (1920x1080 fine pointer + hover)
    try {
        if (window.screen && (window.screen.width < 1280 || window.screen.height < 720)) {
            defineProp(window.screen, 'width', function() { return 1920; });
            defineProp(window.screen, 'height', function() { return 1080; });
            defineProp(window.screen, 'availWidth', function() { return 1920; });
            defineProp(window.screen, 'availHeight', function() { return 1040; });
            defineProp(window.screen, 'colorDepth', function() { return 24; });
            defineProp(window.screen, 'pixelDepth', function() { return 24; });
        }
    } catch (e) {}

    try {
        var origMM = window.matchMedia ? window.matchMedia.bind(window) : null;
        if (origMM) {
            window.matchMedia = function(query) {
                var res = origMM(query);
                if (typeof query !== 'string') return res;
                var q = query.toLowerCase();
                var forced = null;
                if (q.indexOf('pointer: coarse') !== -1 || q.indexOf('any-pointer: coarse') !== -1 || q.indexOf('hover: none') !== -1 || q.indexOf('any-hover: none') !== -1) {
                    forced = false;
                } else if (q.indexOf('pointer: fine') !== -1 || q.indexOf('any-pointer: fine') !== -1 || q.indexOf('hover: hover') !== -1 || q.indexOf('any-hover: hover') !== -1) {
                    forced = true;
                }
                if (forced === null) return res;
                return {
                    matches: forced,
                    media: res.media || query,
                    onchange: null,
                    addListener: function() {},
                    removeListener: function() {},
                    addEventListener: function() {},
                    removeEventListener: function() {},
                    dispatchEvent: function() { return false; }
                };
            };
        }
    } catch (e) {}

    // 7. Spoof WebGL Unmasked GPU Vendor/Renderer (hides Samsung Xclipse / Mali / Adreno mobile GPUs)
    try {
        var spoofWebGL = function(proto) {
            if (!proto || typeof proto.getParameter !== 'function' || proto.__gfnWebglPatched) return;
            proto.__gfnWebglPatched = true;
            var origGetParam = proto.getParameter;
            proto.getParameter = function(pname) {
                if (pname === 37445) return 'Google Inc. (NVIDIA)';
                if (pname === 37446) return 'ANGLE (NVIDIA, NVIDIA GeForce RTX 3060 Direct3D11 vs_5_0 ps_5_0, D3D11)';
                return origGetParam.call(this, pname);
            };
        };
        if (typeof WebGLRenderingContext !== 'undefined') spoofWebGL(WebGLRenderingContext.prototype);
        if (typeof WebGL2RenderingContext !== 'undefined') spoofWebGL(WebGL2RenderingContext.prototype);
    } catch (e) {}

    // 8. Spoof Desktop Windows SpeechSynthesis Voices (prevents Chromium/Android voice-list detection)
    try {
        if (window.speechSynthesis && typeof window.speechSynthesis.getVoices === 'function') {
            var origGetVoices = window.speechSynthesis.getVoices.bind(window.speechSynthesis);
            window.speechSynthesis.getVoices = function() {
                var v = origGetVoices();
                if (v && v.length > 0) return v;
                return [
                    { default: true, lang: 'en-US', localService: true, name: 'Microsoft David - English (United States)', voiceURI: 'Microsoft David - English (United States)' },
                    { default: false, lang: 'en-US', localService: false, name: 'Google US English', voiceURI: 'Google US English' }
                ];
            };
        }
    } catch (e) {}

    // 9. Enforce Windows PC Headers & Platform Params on GeForce NOW API / GraphQL Requests
    if (isGfnHost) {
        try {
            function isNvidiaApiUrl(urlStr) {
                if (!urlStr || typeof urlStr !== 'string') return false;
                var lower = urlStr.toLowerCase();
                return lower.indexOf('geforce.com') !== -1 ||
                       lower.indexOf('geforcenow.com') !== -1 ||
                       lower.indexOf('nvidiagrid.net') !== -1;
            }

            function normalizeHeaderValue(name, value) {
                var k = (name || '').toLowerCase();
                if (k === 'nv-device-os') return 'WINDOWS';
                if (k === 'nv-browser-type') return 'CHROME';
                if (k === 'nv-device-type' && value && String(value).toUpperCase() !== 'DESKTOP') return 'DESKTOP';
                if (k === 'nv-client-type' && value && String(value).toUpperCase().indexOf('ANDROID') !== -1) return 'BROWSER';
                return value;
            }

            // Patch window.fetch
            if (typeof window.fetch === 'function') {
                var origFetch = window.fetch.bind(window);
                window.fetch = function(input, init) {
                    try {
                        var urlStr = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                        if (isNvidiaApiUrl(urlStr)) {
                            var newInit = init ? Object.assign({}, init) : {};
                            var headers = new Headers(newInit.headers || (input && input.headers) || undefined);
                            if (headers.has('nv-device-os')) headers.set('nv-device-os', 'WINDOWS');
                            if (headers.has('nv-browser-type')) headers.set('nv-browser-type', 'CHROME');
                            if (headers.has('nv-device-type')) headers.set('nv-device-type', 'DESKTOP');
                            newInit.headers = headers;

                            // Ensure GraphQL catalog queries never pass ANDROID / MOBILE device OS
                            if (typeof newInit.body === 'string' && urlStr.toLowerCase().indexOf('graphql') !== -1) {
                                newInit.body = newInit.body
                                    .replace(/"deviceOs"\s*:\s*"ANDROID"/gi, '"deviceOs":"WINDOWS"')
                                    .replace(/"osType"\s*:\s*"ANDROID"/gi, '"osType":"WINDOWS"')
                                    .replace(/"platform"\s*:\s*"ANDROID"/gi, '"platform":"WINDOWS"')
                                    .replace(/"clientType"\s*:\s*"ANDROID"/gi, '"clientType":"BROWSER"');
                            }
                            if (typeof input === 'string') {
                                return origFetch(input, newInit);
                            }
                            return origFetch(new Request(input, newInit));
                        }
                    } catch (e) {}
                    return origFetch(input, init);
                };
            }

            // Patch XMLHttpRequest
            if (typeof XMLHttpRequest !== 'undefined' && XMLHttpRequest.prototype) {
                var origXhrOpen = XMLHttpRequest.prototype.open;
                var origXhrSetHeader = XMLHttpRequest.prototype.setRequestHeader;
                var origXhrSend = XMLHttpRequest.prototype.send;

                XMLHttpRequest.prototype.open = function(method, url) {
                    this.__gfnUrl = typeof url === 'string' ? url : '';
                    return origXhrOpen.apply(this, arguments);
                };
                XMLHttpRequest.prototype.setRequestHeader = function(name, value) {
                    if (isNvidiaApiUrl(this.__gfnUrl)) {
                        value = normalizeHeaderValue(name, value);
                    }
                    return origXhrSetHeader.call(this, name, value);
                };
                XMLHttpRequest.prototype.send = function(body) {
                    if (typeof body === 'string' && this.__gfnUrl && this.__gfnUrl.toLowerCase().indexOf('graphql') !== -1) {
                        body = body
                            .replace(/"deviceOs"\s*:\s*"ANDROID"/gi, '"deviceOs":"WINDOWS"')
                            .replace(/"osType"\s*:\s*"ANDROID"/gi, '"osType":"WINDOWS"')
                            .replace(/"platform"\s*:\s*"ANDROID"/gi, '"platform":"WINDOWS"')
                            .replace(/"clientType"\s*:\s*"ANDROID"/gi, '"clientType":"BROWSER"');
                    }
                    return origXhrSend.call(this, body);
                };
            }
        } catch (e) {}
    }
})();
