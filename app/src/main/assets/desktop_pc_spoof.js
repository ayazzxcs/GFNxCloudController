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
    if (!/^\d+$/.test(major)) major = '131';
    var profile = '__PC_PROFILE__';
    if (profile !== 'windows' && profile !== 'chromeos') {
        profile = isGfnHost ? 'chromeos' : 'windows';
    }
    var isChromeOs = profile === 'chromeos';

    var ua = isChromeOs
        ? ('Mozilla/5.0 (X11; CrOS x86_64 14541.0.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/' + major + '.0.0.0 Safari/537.36')
        : ('Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/' + major + '.0.0.0 Safari/537.36');
    var appVer = isChromeOs
        ? ('5.0 (X11; CrOS x86_64 14541.0.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/' + major + '.0.0.0 Safari/537.36')
        : ('5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/' + major + '.0.0.0 Safari/537.36');
    var navPlatform = isChromeOs ? 'Linux x86_64' : 'Win32';
    var chPlatform = isChromeOs ? 'Chrome OS' : 'Windows';
    var chPlatformVersion = isChromeOs ? '14541.0.0' : '15.0.0';
    var gfnDeviceOs = isChromeOs ? 'CHROMEOS' : 'WINDOWS';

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

    // 1. Core Desktop Chrome / ChromeOS Navigator Identity (Prototype + Instance)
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
        platform: chPlatform,
        getHighEntropyValues: async function(hints) {
            return {
                architecture: 'x86',
                bitness: '64',
                brands: brands,
                fullVersionList: fullVersionList,
                mobile: false,
                model: '',
                platform: chPlatform,
                platformVersion: chPlatformVersion,
                uaFullVersion: major + '.0.0.0',
                wow64: false
            };
        },
        toJSON: function() {
            return {
                brands: brands,
                mobile: false,
                platform: chPlatform
            };
        }
    };
    try {
        if (typeof Symbol !== 'undefined' && Symbol.toStringTag) {
            Object.defineProperty(uaData, Symbol.toStringTag, { value: 'NavigatorUAData', configurable: true });
        }
    } catch (e) {}

    defineOnNav('userAgent', function() { return ua; });
    defineOnNav('appVersion', function() { return appVer; });
    defineOnNav('platform', function() { return navPlatform; });
    defineOnNav('vendor', function() { return 'Google Inc.'; });
    defineOnNav('maxTouchPoints', function() { return 0; });
    defineOnNav('webdriver', function() { return false; });
    defineOnNav('pdfViewerEnabled', function() { return true; });
    defineOnNav('hardwareConcurrency', function() { return 8; });
    defineOnNav('deviceMemory', function() { return 8; });
    defineOnNav('userAgentData', function() { return uaData; });

    // 2. Desktop Chrome Plugins & MimeTypes (Android WebView exposes 0; Desktop Chrome exposes 5 PDF plugins + 2 mimeTypes)
    try {
        var fakeMimeTypes = [
            { type: 'application/pdf', suffixes: 'pdf', description: 'Portable Document Format' },
            { type: 'text/pdf', suffixes: 'pdf', description: 'Portable Document Format' }
        ];
        fakeMimeTypes.item = function(i) { return fakeMimeTypes[i] || null; };
        fakeMimeTypes.namedItem = function(name) {
            for (var i = 0; i < fakeMimeTypes.length; i++) {
                if (fakeMimeTypes[i].type === name) return fakeMimeTypes[i];
            }
            return null;
        };

        var fakePlugins = [
            { name: 'PDF Viewer', filename: 'internal-pdf-viewer', description: 'Portable Document Format', length: 2, 0: fakeMimeTypes[0], 1: fakeMimeTypes[1] },
            { name: 'Chrome PDF Viewer', filename: 'internal-pdf-viewer', description: 'Portable Document Format', length: 2, 0: fakeMimeTypes[0], 1: fakeMimeTypes[1] },
            { name: 'Chromium PDF Viewer', filename: 'internal-pdf-viewer', description: 'Portable Document Format', length: 2, 0: fakeMimeTypes[0], 1: fakeMimeTypes[1] },
            { name: 'Microsoft Edge PDF Viewer', filename: 'internal-pdf-viewer', description: 'Portable Document Format', length: 2, 0: fakeMimeTypes[0], 1: fakeMimeTypes[1] },
            { name: 'WebKit built-in PDF', filename: 'internal-pdf-viewer', description: 'Portable Document Format', length: 2, 0: fakeMimeTypes[0], 1: fakeMimeTypes[1] }
        ];
        fakeMimeTypes[0].enabledPlugin = fakePlugins[0];
        fakeMimeTypes[1].enabledPlugin = fakePlugins[0];
        fakePlugins.item = function(i) { return fakePlugins[i] || null; };
        fakePlugins.namedItem = function(name) {
            for (var i = 0; i < fakePlugins.length; i++) {
                if (fakePlugins[i].name === name) return fakePlugins[i];
            }
            return null;
        };
        fakePlugins.refresh = function() {};

        if (!navigator.plugins || navigator.plugins.length === 0) {
            defineOnNav('plugins', function() { return fakePlugins; });
        }
        if (!navigator.mimeTypes || navigator.mimeTypes.length === 0) {
            defineOnNav('mimeTypes', function() { return fakeMimeTypes; });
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

    // 4. CRITICAL: Unconditional Google Chrome SpeechSynthesis Voices
    //    GeForce NOW explicitly inspects window.speechSynthesis.getVoices() for "Google" voices
    //    to verify genuine Google Chrome (Android WebView either lacks speechSynthesis entirely
    //    or returns Samsung/Android TTS voices without "Google US English"!).
    try {
        var fakeVoices = [
            { default: true, lang: 'en-US', localService: false, name: 'Google US English', voiceURI: 'Google US English' },
            { default: false, lang: 'en-GB', localService: false, name: 'Google UK English Female', voiceURI: 'Google UK English Female' },
            { default: false, lang: 'en-GB', localService: false, name: 'Google UK English Male', voiceURI: 'Google UK English Male' },
            { default: false, lang: 'es-ES', localService: false, name: 'Google español', voiceURI: 'Google español' },
            { default: false, lang: 'en-US', localService: true, name: isChromeOs ? 'Chrome OS US English' : 'Microsoft David - English (United States)', voiceURI: isChromeOs ? 'Chrome OS US English' : 'Microsoft David - English (United States)' }
        ];

        var getFakeVoices = function() { return fakeVoices.slice(); };

        if (!window.speechSynthesis) {
            var voiceListeners = [];
            var synthShim = {
                paused: false,
                pending: false,
                speaking: false,
                onvoiceschanged: null,
                getVoices: getFakeVoices,
                speak: function() {},
                cancel: function() {},
                pause: function() {},
                resume: function() {},
                addEventListener: function(type, fn) {
                    if (type === 'voiceschanged' && typeof fn === 'function') {
                        voiceListeners.push(fn);
                        setTimeout(function() { try { fn(new Event('voiceschanged')); } catch (e) {} }, 0);
                    }
                },
                removeEventListener: function(type, fn) {
                    voiceListeners = voiceListeners.filter(function(l) { return l !== fn; });
                },
                dispatchEvent: function(evt) {
                    if (evt && evt.type === 'voiceschanged') {
                        if (typeof synthShim.onvoiceschanged === 'function') {
                            try { synthShim.onvoiceschanged(evt); } catch (e) {}
                        }
                        voiceListeners.forEach(function(fn) {
                            try { fn(evt); } catch (e) {}
                        });
                    }
                    return true;
                }
            };
            Object.defineProperty(window, 'speechSynthesis', {
                get: function() { return synthShim; },
                configurable: true,
                enumerable: true
            });
        } else {
            try {
                if (typeof SpeechSynthesis !== 'undefined' && SpeechSynthesis.prototype) {
                    SpeechSynthesis.prototype.getVoices = getFakeVoices;
                }
            } catch (e) {}
            try {
                Object.defineProperty(window.speechSynthesis, 'getVoices', {
                    value: getFakeVoices,
                    configurable: true,
                    writable: true
                });
            } catch (e) {
                try { window.speechSynthesis.getVoices = getFakeVoices; } catch (e2) {}
            }
            setTimeout(function() {
                try {
                    if (typeof window.speechSynthesis.onvoiceschanged === 'function') {
                        window.speechSynthesis.onvoiceschanged(new Event('voiceschanged'));
                    }
                    if (typeof window.speechSynthesis.dispatchEvent === 'function') {
                        window.speechSynthesis.dispatchEvent(new Event('voiceschanged'));
                    }
                } catch (e) {}
            }, 50);
        }
    } catch (e) {}

    // 5. Remove Android/Mobile Detection Leaks (window.orientation, ontouchstart)
    try {
        delete window.orientation;
        Object.defineProperty(window, 'orientation', { get: function() { return undefined; }, configurable: true });
    } catch (e) {}
    if (isGfnHost) {
        try { delete window.ontouchstart; } catch (e) {}
        try { delete Document.prototype.ontouchstart; } catch (e) {}
        try { delete HTMLElement.prototype.ontouchstart; } catch (e) {}
    }

    // 6. Polyfill Desktop Chrome APIs Missing in Android WebView:
    //    - Pointer Lock API (Document.prototype + document + Element.prototype + HTMLElement.prototype)
    //    - Keyboard Lock API (navigator.keyboard)
    //    - Fullscreen API (document.fullscreenEnabled = true)
    //    - Notification API (window.Notification)
    //    - Picture-in-Picture & getDisplayMedia
    try {
        var lockedEl = null;
        if (!('pointerLockElement' in document)) {
            defineProp(Document.prototype, 'pointerLockElement', function() { return lockedEl; });
            defineProp(document, 'pointerLockElement', function() { return lockedEl; });
        }
        if (!('webkitPointerLockElement' in document)) {
            defineProp(Document.prototype, 'webkitPointerLockElement', function() { return lockedEl; });
            defineProp(document, 'webkitPointerLockElement', function() { return lockedEl; });
        }
        var shimExitPointerLock = function() {
            lockedEl = null;
            try { document.dispatchEvent(new Event('pointerlockchange')); } catch (e) {}
        };
        if (typeof document.exitPointerLock !== 'function') {
            Document.prototype.exitPointerLock = shimExitPointerLock;
            document.exitPointerLock = shimExitPointerLock;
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
            defineProp(Document.prototype, 'fullscreenEnabled', function() { return true; });
            defineProp(document, 'fullscreenEnabled', function() { return true; });
        }
        if (!document.webkitFullscreenEnabled) {
            defineProp(Document.prototype, 'webkitFullscreenEnabled', function() { return true; });
            defineProp(document, 'webkitFullscreenEnabled', function() { return true; });
        }
        if (!('pictureInPictureEnabled' in document) || !document.pictureInPictureEnabled) {
            defineProp(Document.prototype, 'pictureInPictureEnabled', function() { return true; });
            defineProp(document, 'pictureInPictureEnabled', function() { return true; });
        }
    } catch (e) {}

    try {
        if (typeof window.Notification === 'undefined') {
            var FakeNotification = function(title, options) {
                this.title = title;
                this.options = options || {};
                this.close = function() {};
            };
            FakeNotification.permission = 'default';
            FakeNotification.requestPermission = function(cb) {
                var res = 'denied';
                if (typeof cb === 'function') { try { cb(res); } catch (e) {} }
                return Promise.resolve(res);
            };
            window.Notification = FakeNotification;
        }
    } catch (e) {}

    try {
        if (navigator.mediaDevices && typeof navigator.mediaDevices.getDisplayMedia !== 'function') {
            navigator.mediaDevices.getDisplayMedia = function() {
                return Promise.reject(new DOMException('NotAllowedError', 'NotAllowedError'));
            };
        }
    } catch (e) {}

    // 7. Prefer hardware-accelerated smooth codecs (H.264/VP9/HEVC) without forcing software AV1 fallback
    if (isGfnHost) {
        try {
            if (navigator.mediaCapabilities && typeof navigator.mediaCapabilities.decodingInfo === 'function') {
                var origDecodingInfo = navigator.mediaCapabilities.decodingInfo.bind(navigator.mediaCapabilities);
                navigator.mediaCapabilities.decodingInfo = async function(config) {
                    try {
                        var res = await origDecodingInfo(config);
                        var vType = (config && config.video && config.video.contentType) ? String(config.video.contentType).toLowerCase() : '';
                        var aType = (config && config.audio && config.audio.contentType) ? String(config.audio.contentType).toLowerCase() : '';
                        var isHwFriendly = vType.indexOf('avc') !== -1 || vType.indexOf('h264') !== -1 ||
                                           vType.indexOf('vp8') !== -1 || vType.indexOf('vp9') !== -1 ||
                                           vType.indexOf('hev') !== -1 || vType.indexOf('hvc') !== -1 ||
                                           aType.indexOf('opus') !== -1;
                        if (res && res.supported) {
                            if (isHwFriendly && (!res.smooth || !res.powerEfficient)) {
                                return {
                                    supported: true,
                                    smooth: true,
                                    powerEfficient: true,
                                    keySystemAccess: res.keySystemAccess
                                };
                            }
                            return res;
                        }
                        if (isHwFriendly) {
                            return { supported: true, smooth: true, powerEfficient: true };
                        }
                        return res;
                    } catch (e) {
                        return { supported: true, smooth: true, powerEfficient: true };
                    }
                };
            }
        } catch (e) {}
    }

    // 8. Desktop Screen Resolution, Outer Window Size, Viewport & Fine Pointer Media Queries
    try {
        if (window.screen && (window.screen.width < 1280 || window.screen.height < 720)) {
            defineProp(window.screen, 'width', function() { return 1920; });
            defineProp(window.screen, 'height', function() { return 1080; });
            defineProp(window.screen, 'availWidth', function() { return 1920; });
            defineProp(window.screen, 'availHeight', function() { return 1040; });
            defineProp(window.screen, 'colorDepth', function() { return 24; });
            defineProp(window.screen, 'pixelDepth', function() { return 24; });
        }
        if (window.outerWidth < 1280) {
            defineProp(window, 'outerWidth', function() { return 1920; });
        }
        if (window.outerHeight < 720) {
            defineProp(window, 'outerHeight', function() { return 1080; });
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

    // Enforce desktop-wide viewport (>= 1280px) immediately on DOMContentLoaded
    function ensureDesktopViewport() {
        try {
            if (!document.head) return;
            var meta = document.querySelector('meta[name="viewport"]');
            var desired = 'width=1280, initial-scale=1.0, maximum-scale=2.0, user-scalable=yes';
            if (!meta) {
                meta = document.createElement('meta');
                meta.name = 'viewport';
                meta.content = desired;
                document.head.appendChild(meta);
            } else if (meta.content.indexOf('width=1280') === -1) {
                meta.content = desired;
            }
        } catch (e) {}
    }
    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', ensureDesktopViewport, { once: true });
    } else {
        ensureDesktopViewport();
    }

    // 9. Spoof WebGL Unmasked GPU Vendor/Renderer (hides Samsung Xclipse / Mali / Adreno mobile GPUs)
    try {
        var spoofWebGL = function(proto) {
            if (!proto || typeof proto.getParameter !== 'function' || proto.__gfnWebglPatched) return;
            proto.__gfnWebglPatched = true;
            var origGetParam = proto.getParameter;
            proto.getParameter = function(pname) {
                if (pname === 37445) return isChromeOs ? 'Google Inc. (Intel)' : 'Google Inc. (NVIDIA)';
                if (pname === 37446) {
                    return isChromeOs
                        ? 'ANGLE (Intel, Mesa Intel(R) Iris(R) Xe Graphics (TGL GT2), OpenGL 4.6)'
                        : 'ANGLE (NVIDIA, NVIDIA GeForce RTX 3060 Direct3D11 vs_5_0 ps_5_0, D3D11)';
                }
                return origGetParam.call(this, pname);
            };
        };
        if (typeof WebGLRenderingContext !== 'undefined') spoofWebGL(WebGLRenderingContext.prototype);
        if (typeof WebGL2RenderingContext !== 'undefined') spoofWebGL(WebGL2RenderingContext.prototype);
    } catch (e) {}

    // 10. One-time Angular Service Worker (ngsw-worker.js) & CacheStorage purge on GFN v2.2 upgrade
    //     Preserves NVIDIA login cookies while removing cached unsupported-browser scripts/state.
    if (isGfnHost) {
        try {
            var swResetKey = 'gfn_sw_reset_v2_2_' + profile;
            if (!window.localStorage || !window.localStorage.getItem(swResetKey)) {
                try { window.localStorage.setItem(swResetKey, '1'); } catch (e) {}
                var tasks = [];
                var hadSw = false;
                if (navigator.serviceWorker && typeof navigator.serviceWorker.getRegistrations === 'function') {
                    tasks.push(
                        navigator.serviceWorker.getRegistrations().then(function(regs) {
                            if (regs && regs.length > 0) hadSw = true;
                            return Promise.all((regs || []).map(function(r) { return r.unregister(); }));
                        }).catch(function() {})
                    );
                }
                if (window.caches && typeof window.caches.keys === 'function') {
                    tasks.push(
                        window.caches.keys().then(function(keys) {
                            return Promise.all((keys || []).map(function(k) { return window.caches.delete(k); }));
                        }).catch(function() {})
                    );
                }
                if (tasks.length > 0) {
                    Promise.all(tasks).then(function() {
                        if (hadSw) {
                            try { window.location.reload(); } catch (e) {}
                        }
                    });
                }
            }
        } catch (e) {}
    }

    // 11. Capture relevant browser-support console notes for live Settings diagnostics
    window.__gfnDiagNotes = [];
    if (isGfnHost) {
        try {
            ['warn', 'error'].forEach(function(level) {
                var origFn = console[level];
                if (typeof origFn !== 'function') return;
                console[level] = function() {
                    try {
                        var msg = Array.prototype.slice.call(arguments).map(function(a) {
                            if (typeof a === 'string') return a;
                            try { return JSON.stringify(a); } catch (e) { return String(a); }
                        }).join(' ');
                        if (/browser|support|device|platform|voice|codec|webrtc|widevine|chrome/i.test(msg)) {
                            if (window.__gfnDiagNotes.length < 3) {
                                window.__gfnDiagNotes.push(msg.slice(0, 90));
                            }
                        }
                    } catch (e) {}
                    return origFn.apply(console, arguments);
                };
            });
        } catch (e) {}
    }

    // 12. Enforce PC Headers & Platform Params on GeForce NOW API / GraphQL Requests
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
                if (k === 'nv-device-os') return gfnDeviceOs;
                if (k === 'nv-browser-type') return 'CHROME';
                if (k === 'nv-device-type' && value && String(value).toUpperCase() !== 'DESKTOP') return 'DESKTOP';
                if (k === 'nv-client-type' && value && String(value).toUpperCase().indexOf('ANDROID') !== -1) return 'BROWSER';
                return value;
            }

            function rewriteGraphqlBody(bodyStr) {
                return bodyStr
                    .replace(/"deviceOs"\s*:\s*"ANDROID"/gi, '"deviceOs":"' + gfnDeviceOs + '"')
                    .replace(/"osType"\s*:\s*"ANDROID"/gi, '"osType":"' + gfnDeviceOs + '"')
                    .replace(/"platform"\s*:\s*"ANDROID"/gi, '"platform":"' + gfnDeviceOs + '"')
                    .replace(/"clientType"\s*:\s*"ANDROID"/gi, '"clientType":"BROWSER"');
            }

            if (typeof window.fetch === 'function') {
                var origFetch = window.fetch.bind(window);
                window.fetch = function(input, init) {
                    try {
                        var urlStr = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                        if (isNvidiaApiUrl(urlStr)) {
                            var isGql = urlStr.toLowerCase().indexOf('graphql') !== -1;
                            var rawHeaders = (init && init.headers) || (typeof input !== 'string' && input && input.headers) || null;
                            var needsHeaderRewrite = false;
                            if (rawHeaders) {
                                if (typeof rawHeaders.has === 'function') {
                                    needsHeaderRewrite = rawHeaders.has('nv-device-os') || rawHeaders.has('nv-browser-type') || rawHeaders.has('nv-device-type');
                                } else {
                                    needsHeaderRewrite = true;
                                }
                            }
                            if (needsHeaderRewrite || (isGql && init && typeof init.body === 'string')) {
                                var newInit = init ? Object.assign({}, init) : {};
                                if (needsHeaderRewrite) {
                                    var headers = new Headers(rawHeaders);
                                    if (headers.has('nv-device-os')) headers.set('nv-device-os', gfnDeviceOs);
                                    if (headers.has('nv-browser-type')) headers.set('nv-browser-type', 'CHROME');
                                    if (headers.has('nv-device-type')) headers.set('nv-device-type', 'DESKTOP');
                                    newInit.headers = headers;
                                }
                                if (isGql && typeof newInit.body === 'string') {
                                    newInit.body = rewriteGraphqlBody(newInit.body);
                                }
                                if (typeof input === 'string') {
                                    return origFetch(input, newInit);
                                }
                                return origFetch(new Request(input, newInit));
                            }
                        }
                    } catch (e) {}
                    return origFetch(input, init);
                };
            }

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
                        body = rewriteGraphqlBody(body);
                    }
                    return origXhrSend.call(this, body);
                };
            }
        } catch (e) {}
    }

    // 13. Live Diagnostics helper for Settings UI
    window.__getPcSpoofDiagnostics = function() {
        try {
            var voices = (window.speechSynthesis && typeof window.speechSynthesis.getVoices === 'function')
                ? window.speechSynthesis.getVoices() : [];
            var hasGoogleVoice = false;
            for (var i = 0; i < voices.length; i++) {
                if (voices[i] && voices[i].name && voices[i].name.indexOf('Google') !== -1) {
                    hasGoogleVoice = true;
                    break;
                }
            }
            var uaTag = navigator.userAgent.indexOf('CrOS') !== -1 ? 'CrOS' :
                        (navigator.userAgent.indexOf('Windows') !== -1 ? 'Win' : 'Other');
            var hasAndroidLeak = /android|\bwv\b/i.test(navigator.userAgent);
            var chPlat = (navigator.userAgentData && navigator.userAgentData.platform) ? navigator.userAgentData.platform : 'n/a';
            var fsOk = !!document.fullscreenEnabled;
            var plOk = !!(Element.prototype && typeof Element.prototype.requestPointerLock === 'function');
            var kbOk = !!navigator.keyboard;
            var wcOk = typeof window.VideoDecoder === 'function';
            var rtcCert = !!(window.RTCPeerConnection && typeof window.RTCPeerConnection.generateCertificate === 'function');
            var summary = 'Profile=' + (isChromeOs ? 'ChromeOS' : 'Win11') +
                ' | UA=' + uaTag + (hasAndroidLeak ? '(LEAK!)' : '') +
                ' | CH=' + chPlat +
                ' | GoogleVoice=' + (hasGoogleVoice ? 'OK(' + voices.length + ')' : 'MISSING') +
                ' | FS=' + (fsOk ? 'OK' : 'NO') +
                ' | PL=' + (plOk ? 'OK' : 'NO') +
                ' | KB=' + (kbOk ? 'OK' : 'NO') +
                ' | WC=' + (wcOk ? 'OK' : 'NO') +
                ' | RTC=' + (rtcCert ? 'OK' : 'NO') +
                ' | View=' + window.innerWidth + 'x' + window.innerHeight;
            if (window.__gfnDiagNotes && window.__gfnDiagNotes.length > 0) {
                summary += ' | Note: ' + window.__gfnDiagNotes[0];
            }
            return summary;
        } catch (e) {
            return 'Diag error: ' + e.message;
        }
    };
})();
