(function() {
    'use strict';
    // Immediate safety guard: Never execute on third-party login, account, or OAuth endpoints
    const currentHref = (window.location && window.location.href) ? window.location.href.toLowerCase() : "";
    const currentHost = (window.location && window.location.hostname) ? window.location.hostname.toLowerCase() : "";
    const isXboxHost = currentHost.includes("xbox.com");
    const isWarplayHost = currentHost.includes("warplay.cloud") || currentHost.includes("warplay.");
    const isGfnHost = currentHost.includes("geforcenow.com");
    const isDesktopMode = !isXboxHost && (
        isWarplayHost ||
        isGfnHost ||
        (window.AndroidBridge && typeof window.AndroidBridge.isDesktopModeRequired === 'function' && window.AndroidBridge.isDesktopModeRequired())
    );
    const isVirtualGamepadEnabled = (
        !(window.AndroidBridge && typeof window.AndroidBridge.isVirtualGamepadEnabled === 'function')
            ? true
            : window.AndroidBridge.isVirtualGamepadEnabled()
    );

    if (
        currentHref.includes("login.live.com") ||
        currentHref.includes("login.microsoftonline.com") ||
        currentHref.includes("account.live.com") ||
        currentHref.includes("account.microsoft.com") ||
        currentHref.includes("xboxlive.com") ||
        currentHref.includes("login.nvidia.com") ||
        currentHref.includes("accounts.nvidia.com") ||
        currentHref.includes("id.nvidia.com") ||
        currentHref.includes("auth.nvidia.com") ||
        currentHref.includes("accounts.google.com") ||
        currentHref.includes("steamcommunity.com") ||
        currentHref.includes("store.steampowered.com") ||
        currentHref.includes("epicgames.com") ||
        currentHref.includes("ubisoft.com") ||
        currentHref.includes("battle.net") ||
        currentHref.includes("discord.com/oauth2") ||
        currentHref.includes("appleid.apple.com") ||
        currentHref.includes("oauth") ||
        (!isWarplayHost && !isGfnHost && (currentHref.includes("/auth") || currentHref.includes("signin")))
    ) {
        return;
    }

    if (window.__GFN_CONTROLLER_INJECTED__) {
        if (isVirtualGamepadEnabled && typeof window.onControllerWake === 'function') {
            window.onControllerWake();
        }
        return;
    }
    window.__GFN_CONTROLLER_INJECTED__ = true;

    console.log("[GFNxCloud] Initializing injector v2.0 (desktopMode=" + isDesktopMode + ", virtualGamepad=" + isVirtualGamepadEnabled + ")...");

    const rawButtons = new Float32Array(17);
    const rawAxes = new Float32Array(4);
    const lastPolledButtons = new Float32Array(17);
    const lastPolledAxes = new Float32Array(4);

    // Action button minimum hold state (buttons 0..11, 16)
    const buttonPendingPress = new Uint8Array(17);
    const buttonPressStartTime = new Float64Array(17);
    const buttonPolledCount = new Uint16Array(17);
    const ACTION_MIN_HOLD_MS = 55;

    // D-Pad state machine (buttons 12..15):
    // 0 = IDLE
    // 1 = INITIAL_PULSE (45ms & >= 2 polls single-step pulse)
    // 2 = PRE_REPEAT_DELAY (0.0 output until 450ms hold threshold)
    // 3 = REPEAT_PULSE (45ms & >= 2 polls discrete repeat step while held >= 450ms)
    // 4 = REPEAT_GAP (135ms 0.0 gap between repeat steps so game never enters runaway turbo scroll)
    const dpadState = new Uint8Array(17);
    const dpadTouchStartTime = new Float64Array(17);
    const dpadPhaseStartTime = new Float64Array(17);
    const dpadPolledCount = new Uint16Array(17);

    const DPAD_PULSE_MS = 45;
    const DPAD_HOLD_DELAY_MS = 450;
    const DPAD_REPEAT_GAP_MS = 135;

    // Left stick menu flick stabilizer & continuous 3D analog state:
    // 0..45ms (and >= 2 polls): output latched deflection so a quick flick always steps 1 menu item
    // 45..220ms: output 0.0 pause window so a flick (< 220ms) never triggers RE Engine's 1-round turbo scroll
    // >= 220ms: seamless continuous live analog output for 3D walking/running
    let prevRawLeftStickMag = 0.0;
    let leftStickPulseActive = 0;
    let leftStickStartTime = 0;
    let leftStickPolledCount = 0;
    let leftStickLatchedX = 0.0;
    let leftStickLatchedY = 0.0;

    let lastTimestamp = performance.now();
    let hasBeenPolledByGame = false;
    let hasDispatchedInitialWindowEvent = false;
    let lastFocusDispatchTime = 0;
    let lastFocusCheckTime = 0;

    const notifiedGamepadListeners = typeof WeakSet !== 'undefined' ? new WeakSet() : null;

    function nextMonotonicTimestamp() {
        const now = performance.now();
        lastTimestamp = now > lastTimestamp ? now : (lastTimestamp + 0.01);
        return lastTimestamp;
    }

    const vibrationActuator = {
        type: "dual-rumble",
        reset: function() {
            if (window.AndroidBridge && window.AndroidBridge.cancelVibration) {
                try { window.AndroidBridge.cancelVibration(); } catch (e) {}
            }
            return Promise.resolve("complete");
        },
        playEffect: function(type, params) {
            if (window.__vibrationEnabled === false) {
                return Promise.resolve("complete");
            }
            try {
                if (window.AndroidBridge && window.AndroidBridge.vibrate) {
                    if (typeof window.AndroidBridge.isVibrationEnabled === 'function' && !window.AndroidBridge.isVibrationEnabled()) {
                        return Promise.resolve("complete");
                    }
                    const duration = (params && params.duration) ? params.duration : 150;
                    const strong = (params && params.strongMagnitude) ? params.strongMagnitude : 0.5;
                    const weak = (params && params.weakMagnitude) ? params.weakMagnitude : 0.5;
                    window.AndroidBridge.vibrate(duration, strong, weak);
                }
            } catch (e) {
                console.error("[GFNxCloud] Rumble error", e);
            }
            return Promise.resolve("complete");
        }
    };

    function createButtonSnapshot(val) {
        const numVal = Number(val) || 0.0;
        const btn = {
            pressed: numVal > 0.1,
            touched: numVal > 0.0,
            value: numVal
        };
        if (window.GamepadButton && window.GamepadButton.prototype) {
            try { Object.setPrototypeOf(btn, window.GamepadButton.prototype); } catch (e) {}
        }
        return btn;
    }

    const GAMEPAD_ID = "Xbox 360 Controller (XInput STANDARD GAMEPAD)";
    const effButtons = new Float32Array(17);

    // Pre-allocate static prototype-linked button & axis pools to eliminate GC churn during gameplay
    const buttonPoolA = Array.from({ length: 17 }, () => createButtonSnapshot(0.0));
    const buttonPoolB = Array.from({ length: 17 }, () => createButtonSnapshot(0.0));
    const axesPoolA = [0.0, 0.0, 0.0, 0.0];
    const axesPoolB = [0.0, 0.0, 0.0, 0.0];
    let usePoolA = false;
    let axisReleaseTailUntil = 0;
    let lastAxisReleaseTailEmit = 0;
    let lastActiveHoldEmit = 0;

    function createRawGamepadObject(ts, axesArr, buttonsArr) {
        const pad = {
            id: GAMEPAD_ID,
            index: 0,
            connected: true,
            timestamp: ts,
            mapping: "standard",
            axes: axesArr,
            buttons: buttonsArr,
            vibrationActuator: vibrationActuator,
            hapticActuators: []
        };
        if (window.Gamepad && window.Gamepad.prototype) {
            try { Object.setPrototypeOf(pad, window.Gamepad.prototype); } catch (e) {}
        }
        return pad;
    }

    let currentSnapshot = createRawGamepadObject(
        lastTimestamp,
        axesPoolA,
        buttonPoolA
    );
    if (isVirtualGamepadEnabled) {
        window.__virtualGamepad = currentSnapshot;
        try {
            if (window.Gamepad && typeof Symbol !== 'undefined' && Symbol.hasInstance) {
                const origHasInstance = Function.prototype[Symbol.hasInstance];
                Object.defineProperty(window.Gamepad, Symbol.hasInstance, {
                    value: function(instance) {
                        if (instance && (instance === currentSnapshot || instance.id === GAMEPAD_ID)) return true;
                        return origHasInstance ? origHasInstance.call(this, instance) : false;
                    },
                    configurable: true
                });
            }
        } catch (e) {}
    }

    // Build or reuse IMMUTABLE gamepad snapshot:
    // CRITICAL: A new Gamepad snapshot and incremented timestamp are ONLY created when
    // an effective button or axis value actually changes (`stateChanged === true`).
    // This guarantees that 120Hz polling on Samsung Galaxy M56 never generates duplicate
    // timestamp frames while a button or stick is held.
    function buildGamepadSnapshot(isFromGetGamepadsPoll) {
        const now = performance.now();
        let stateChanged = false;

        for (let i = 0; i < 17; i++) {
            const rawVal = Number(rawButtons[i]) || 0.0;
            let numVal = 0.0;

            if (isDesktopMode) {
                // Direct 1:1 instant pass-through for GeForce NOW & Warplay (0ms D-Pad hold or release delay)
                numVal = rawVal;
            } else if (i >= 12 && i <= 15) {
                // D-Pad (Up, Down, Left, Right):
                // Single step per tap (< 450ms), discrete step pulses on long hold (>= 450ms)
                const state = dpadState[i];
                const phaseElapsed = now - dpadPhaseStartTime[i];
                const holdElapsed = now - dpadTouchStartTime[i];

                if (state === 1) {
                    // INITIAL_PULSE: output 1.0 for 45ms and at least 2 polls
                    if (phaseElapsed < DPAD_PULSE_MS || (dpadPolledCount[i] < 2 && phaseElapsed < 110)) {
                        numVal = 1.0;
                        if (isFromGetGamepadsPoll) {
                            dpadPolledCount[i]++;
                        }
                    } else {
                        if (rawVal > 0.1) {
                            dpadState[i] = 2; // PRE_REPEAT_DELAY
                            dpadPhaseStartTime[i] = now;
                        } else {
                            dpadState[i] = 0; // IDLE
                        }
                        numVal = 0.0;
                    }
                } else if (state === 2) {
                    // PRE_REPEAT_DELAY: output 0.0 until held >= 450ms
                    if (rawVal <= 0.1) {
                        dpadState[i] = 0;
                        numVal = 0.0;
                    } else if (holdElapsed >= DPAD_HOLD_DELAY_MS) {
                        dpadState[i] = 3; // REPEAT_PULSE
                        dpadPhaseStartTime[i] = now;
                        dpadPolledCount[i] = isFromGetGamepadsPoll ? 1 : 0;
                        numVal = 1.0;
                    } else {
                        numVal = 0.0;
                    }
                } else if (state === 3) {
                    // REPEAT_PULSE: output 1.0 for 45ms and >= 2 polls, then enter REPEAT_GAP
                    if (rawVal <= 0.1) {
                        dpadState[i] = 0;
                        numVal = 0.0;
                    } else if (phaseElapsed < DPAD_PULSE_MS || (dpadPolledCount[i] < 2 && phaseElapsed < 110)) {
                        numVal = 1.0;
                        if (isFromGetGamepadsPoll) {
                            dpadPolledCount[i]++;
                        }
                    } else {
                        dpadState[i] = 4; // REPEAT_GAP
                        dpadPhaseStartTime[i] = now;
                        numVal = 0.0;
                    }
                } else if (state === 4) {
                    // REPEAT_GAP: output 0.0 for 135ms between long-hold steps
                    if (rawVal <= 0.1) {
                        dpadState[i] = 0;
                        numVal = 0.0;
                    } else if (phaseElapsed >= DPAD_REPEAT_GAP_MS) {
                        dpadState[i] = 3; // Next REPEAT_PULSE
                        dpadPhaseStartTime[i] = now;
                        dpadPolledCount[i] = isFromGetGamepadsPoll ? 1 : 0;
                        numVal = 1.0;
                    } else {
                        numVal = 0.0;
                    }
                } else {
                    numVal = 0.0;
                }
            } else {
                // Action & Shoulder Buttons (0..11, 16):
                const elapsed = now - buttonPressStartTime[i];
                if (rawVal > 0.1) {
                    numVal = rawVal;
                    if (isFromGetGamepadsPoll) {
                        buttonPolledCount[i]++;
                    }
                } else if (buttonPendingPress[i] === 1) {
                    if (elapsed < ACTION_MIN_HOLD_MS || (buttonPolledCount[i] < 2 && elapsed < 110)) {
                        numVal = 1.0;
                        if (isFromGetGamepadsPoll) {
                            buttonPolledCount[i]++;
                        }
                    } else {
                        buttonPendingPress[i] = 0;
                        numVal = 0.0;
                    }
                } else {
                    numVal = 0.0;
                }
            }

            effButtons[i] = numVal;
            if (Math.abs(numVal - lastPolledButtons[i]) > 0.001) {
                stateChanged = true;
            }
        }

        // Left Stick (axes[0], axes[1]):
        // On GeForce NOW & Warplay (Desktop Mode): 0ms instantaneous continuous analog response.
        // On Xbox Cloud: menu flick anti-turbo latch preserved.
        const rawMag = Math.hypot(rawAxes[0], rawAxes[1]);
        let ax0 = 0.0;
        let ax1 = 0.0;
        if (isDesktopMode) {
            ax0 = rawMag > 0.01 ? Number(rawAxes[0]) : 0.0;
            ax1 = rawMag > 0.01 ? Number(rawAxes[1]) : 0.0;
        } else if (leftStickPulseActive === 1) {
            const stickElapsed = now - leftStickStartTime;
            if (stickElapsed < DPAD_PULSE_MS || (leftStickPolledCount < 2 && stickElapsed < 110)) {
                ax0 = leftStickLatchedX;
                ax1 = leftStickLatchedY;
                if (isFromGetGamepadsPoll) {
                    leftStickPolledCount++;
                }
            } else if (stickElapsed < 220) {
                ax0 = 0.0;
                ax1 = 0.0;
                if (rawMag <= 0.18) {
                    leftStickPulseActive = 0;
                }
            } else {
                if (rawMag > 0.01) {
                    ax0 = Number(rawAxes[0]);
                    ax1 = Number(rawAxes[1]);
                } else {
                    leftStickPulseActive = 0;
                    ax0 = 0.0;
                    ax1 = 0.0;
                }
            }
        } else if (rawMag > 0.01) {
            ax0 = Number(rawAxes[0]);
            ax1 = Number(rawAxes[1]);
        }

        const ax2 = Math.abs(rawAxes[2]) > 0.01 ? Number(rawAxes[2]) : 0.0;
        const ax3 = Math.abs(rawAxes[3]) > 0.01 ? Number(rawAxes[3]) : 0.0;

        const axisDelta =
            Math.abs(ax0 - lastPolledAxes[0]) > 0.001 ||
            Math.abs(ax1 - lastPolledAxes[1]) > 0.001 ||
            Math.abs(ax2 - lastPolledAxes[2]) > 0.001 ||
            Math.abs(ax3 - lastPolledAxes[3]) > 0.001;

        if (axisDelta) {
            stateChanged = true;
            // Whenever a stick returns to neutral (0,0) after deflection, keep emitting fresh
            // neutral snapshots for 120ms so WebRTC DataChannels never drop the final stop-rotation packet.
            const returnedLeftToZero = (ax0 === 0.0 && ax1 === 0.0) && (Math.abs(lastPolledAxes[0]) > 0.01 || Math.abs(lastPolledAxes[1]) > 0.01);
            const returnedRightToZero = (ax2 === 0.0 && ax3 === 0.0) && (Math.abs(lastPolledAxes[2]) > 0.01 || Math.abs(lastPolledAxes[3]) > 0.01);
            if (returnedLeftToZero || returnedRightToZero) {
                axisReleaseTailUntil = now + 120;
                lastAxisReleaseTailEmit = now;
            }
        } else if (now < axisReleaseTailUntil && (now - lastAxisReleaseTailEmit) >= 16) {
            stateChanged = true;
            lastAxisReleaseTailEmit = now;
        } else if (isDesktopMode && (ax0 !== 0.0 || ax1 !== 0.0 || ax2 !== 0.0 || ax3 !== 0.0) && (now - lastActiveHoldEmit) >= 50) {
            // Lightweight 20Hz keepalive ONLY while a stick is actively held deflected (0Hz when idle)
            stateChanged = true;
        }

        // Strict state-change snapshot reuse: never increment timestamp or allocate objects when state is unchanged
        if (!stateChanged && currentSnapshot) {
            return currentSnapshot;
        }

        lastActiveHoldEmit = now;
        usePoolA = !usePoolA;
        const buttonsSnap = usePoolA ? buttonPoolA : buttonPoolB;
        const axesSnap = usePoolA ? axesPoolA : axesPoolB;

        const ts = nextMonotonicTimestamp();
        for (let i = 0; i < 17; i++) {
            const val = effButtons[i];
            lastPolledButtons[i] = val;
            const b = buttonsSnap[i];
            b.value = val;
            b.pressed = val > 0.1;
            b.touched = val > 0.0;
        }

        lastPolledAxes[0] = ax0;
        lastPolledAxes[1] = ax1;
        lastPolledAxes[2] = ax2;
        lastPolledAxes[3] = ax3;
        axesSnap[0] = ax0;
        axesSnap[1] = ax1;
        axesSnap[2] = ax2;
        axesSnap[3] = ax3;

        const snapshot = createRawGamepadObject(ts, axesSnap, buttonsSnap);
        currentSnapshot = snapshot;
        window.__virtualGamepad = snapshot;

        return snapshot;
    }

    // Override navigator.vibrate so any web/game stream calls respect the vibration setting
    const _origVibrate = navigator.vibrate ? navigator.vibrate.bind(navigator) : null;
    navigator.vibrate = function(pattern) {
        if (window.__vibrationEnabled === false) return false;
        if (window.AndroidBridge && typeof window.AndroidBridge.isVibrationEnabled === 'function') {
            if (!window.AndroidBridge.isVibrationEnabled()) return false;
        }
        if (_origVibrate) {
            try { return _origVibrate(pattern); } catch (e) { return false; }
        }
        return false;
    };

    function createGamepadEvent(type, gamepadObj) {
        let ev;
        try {
            ev = new Event(type, { bubbles: false, cancelable: false });
        } catch (e) {
            ev = new CustomEvent(type, { detail: { gamepad: gamepadObj } });
        }
        ev.gamepad = gamepadObj;
        return ev;
    }

    function notifyPendingOngamepadconnected() {
        if (!isVirtualGamepadEnabled) return;
        try {
            const fn = window.ongamepadconnected;
            if (typeof fn === 'function') {
                if (!notifiedGamepadListeners || !notifiedGamepadListeners.has(fn)) {
                    if (notifiedGamepadListeners) notifiedGamepadListeners.add(fn);
                    const ev = createGamepadEvent("gamepadconnected", currentSnapshot);
                    fn.call(window, ev);
                }
            }
        } catch (e) {}
    }

    function dispatchGamepadConnected() {
        if (!isVirtualGamepadEnabled) return;
        notifyPendingOngamepadconnected();
        if (!hasDispatchedInitialWindowEvent && !hasBeenPolledByGame) {
            hasDispatchedInitialWindowEvent = true;
            try {
                const ev = createGamepadEvent("gamepadconnected", currentSnapshot);
                window.dispatchEvent(ev);
            } catch (e) {}
        }
    }

    window.__dispatchGamepadConnected = dispatchGamepadConnected;

    // Prevent window blur / visibilitychange from pausing stream input,
    // and (only when virtual gamepad is active) block phantom Android sensor devices from firing native gamepad events.
    try {
        window.addEventListener('blur', function(e) {
            e.stopImmediatePropagation();
            e.stopPropagation();
        }, true);
        document.addEventListener('visibilitychange', function(e) {
            e.stopImmediatePropagation();
            e.stopPropagation();
        }, true);
        document.addEventListener('webkitvisibilitychange', function(e) {
            e.stopImmediatePropagation();
            e.stopPropagation();
        }, true);

        if (isVirtualGamepadEnabled) {
            window.addEventListener('gamepadconnected', function(e) {
                if (e && e.gamepad && e.gamepad.id !== GAMEPAD_ID) {
                    e.stopImmediatePropagation();
                    e.stopPropagation();
                }
            }, true);
            window.addEventListener('gamepaddisconnected', function(e) {
                e.stopImmediatePropagation();
                e.stopPropagation();
            }, true);
        }

        Object.defineProperty(window, 'onblur', {
            get: () => null,
            set: () => {},
            configurable: true
        });
        Object.defineProperty(document, 'onvisibilitychange', {
            get: () => null,
            set: () => {},
            configurable: true
        });
    } catch (e) {}

    // Notify any pre-existing gamepadconnected listeners attached before script injection once
    if (isVirtualGamepadEnabled) {
        dispatchGamepadConnected();
    }

    const origWindowAddEventListener = window.addEventListener ? window.addEventListener.bind(window) : null;
    const origWindowRemoveEventListener = window.removeEventListener ? window.removeEventListener.bind(window) : null;

    if (origWindowAddEventListener) {
        window.addEventListener = function(type, listener, options) {
            if (type === "blur" || type === "visibilitychange" || type === "webkitvisibilitychange") {
                return;
            }
            if (isVirtualGamepadEnabled && type === "gamepaddisconnected") {
                return;
            }
            const res = origWindowAddEventListener(type, listener, options);
            if (isVirtualGamepadEnabled && type === "gamepadconnected" && listener) {
                if (!notifiedGamepadListeners || !notifiedGamepadListeners.has(listener)) {
                    if (notifiedGamepadListeners) {
                        try { notifiedGamepadListeners.add(listener); } catch (e) {}
                    }
                    setTimeout(() => {
                        try {
                            const ev = createGamepadEvent("gamepadconnected", currentSnapshot);
                            if (typeof listener === "function") {
                                listener.call(window, ev);
                            } else if (typeof listener.handleEvent === "function") {
                                listener.handleEvent(ev);
                            }
                        } catch (e) {}
                    }, 15);
                }
            }
            return res;
        };
    }

    if (origWindowRemoveEventListener) {
        window.removeEventListener = function(type, listener, options) {
            if (isVirtualGamepadEnabled && type === "gamepadconnected" && listener && notifiedGamepadListeners) {
                try { notifiedGamepadListeners.delete(listener); } catch (e) {}
            }
            return origWindowRemoveEventListener(type, listener, options);
        };
    }

    const origDocAddEventListener = document.addEventListener ? document.addEventListener.bind(document) : null;
    if (origDocAddEventListener) {
        document.addEventListener = function(type, listener, options) {
            if (type === "visibilitychange" || type === "webkitvisibilitychange" || type === "blur") {
                return;
            }
            return origDocAddEventListener(type, listener, options);
        };
    }

    function isUserTypingInField() {
        try {
            const active = document.activeElement;
            if (!active) return false;
            const tag = (active.tagName || '').toUpperCase();
            if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return true;
            if (active.isContentEditable) return true;
        } catch (e) {}
        return false;
    }

    function ensureStreamActiveFocus() {
        try {
            if (isUserTypingInField()) {
                return;
            }
            if (typeof window.focus === 'function') {
                window.focus();
            }
            const streamEl = document.querySelector('video') ||
                             document.querySelector('canvas') ||
                             document.querySelector('[data-testid="media-container"]') ||
                             document.querySelector('#game-stream') ||
                             document.body;
            if (streamEl && typeof streamEl.focus === 'function' && document.activeElement !== streamEl) {
                if (!streamEl.hasAttribute('tabindex')) {
                    streamEl.setAttribute('tabindex', '-1');
                }
                streamEl.focus({ preventScroll: true });
            }
            const now = performance.now();
            if (now - lastFocusDispatchTime > 1000) {
                lastFocusDispatchTime = now;
                try {
                    window.dispatchEvent(new FocusEvent('focus'));
                } catch (e) {
                    window.dispatchEvent(new Event('focus'));
                }
            }
        } catch (e) {}
    }

    const ZERO_STATE_JSON = '{"b":[0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0],"a":[0,0,0,0]}';

    function resetVirtualGamepadToZero() {
        for (let i = 0; i < 17; i++) {
            rawButtons[i] = 0.0;
        }
        for (let i = 0; i < 4; i++) {
            rawAxes[i] = 0.0;
        }
        prevRawLeftStickMag = 0.0;
    }

    function updateRawStateFromArrays(buttonsArr, axesArr) {
        const now = performance.now();

        if (buttonsArr && buttonsArr.length >= 17) {
            for (let i = 0; i < 17; i++) {
                const numVal = Number(buttonsArr[i]) || 0.0;
                const prevVal = rawButtons[i];
                if (numVal > 0.1 && prevVal <= 0.1) {
                    if (i >= 12 && i <= 15) {
                        // Start a new D-Pad tap pulse on 0 -> 1 edge
                        dpadState[i] = 1;
                        dpadTouchStartTime[i] = now;
                        dpadPhaseStartTime[i] = now;
                        dpadPolledCount[i] = 0;
                    } else {
                        buttonPendingPress[i] = 1;
                        buttonPressStartTime[i] = now;
                        buttonPolledCount[i] = 0;
                    }
                }
                rawButtons[i] = numVal;
            }
        }

        if (axesArr && axesArr.length >= 4) {
            const ax0 = Number(axesArr[0]) || 0.0;
            const ax1 = Number(axesArr[1]) || 0.0;
            const mag = Math.hypot(ax0, ax1);
            if (mag > 0.35 && prevRawLeftStickMag <= 0.35) {
                leftStickPulseActive = 1;
                leftStickStartTime = now;
                leftStickPolledCount = 0;
                // Quantize latched menu step vector cleanly so diagonal micro-wobble doesn't double-step
                leftStickLatchedX = Math.abs(ax0) >= Math.abs(ax1) ? (ax0 > 0 ? 1.0 : -1.0) : 0.0;
                leftStickLatchedY = Math.abs(ax1) > Math.abs(ax0) ? (ax1 > 0 ? 1.0 : -1.0) : 0.0;
            }
            prevRawLeftStickMag = mag;

            for (let i = 0; i < 4; i++) {
                rawAxes[i] = Number(axesArr[i]) || 0.0;
            }
        }
    }

    function updateRawStateFromPacked(btnMask, lsX, lsY, rsX, rsY) {
        if (isDesktopMode) {
            for (let i = 0; i < 17; i++) {
                rawButtons[i] = (btnMask & (1 << i)) !== 0 ? 1.0 : 0.0;
            }
            rawAxes[0] = lsX;
            rawAxes[1] = lsY;
            rawAxes[2] = rsX;
            rawAxes[3] = rsY;
            return;
        }
        const now = performance.now();
        for (let i = 0; i < 17; i++) {
            const numVal = (btnMask & (1 << i)) !== 0 ? 1.0 : 0.0;
            const prevVal = rawButtons[i];
            if (numVal > 0.1 && prevVal <= 0.1) {
                if (i >= 12 && i <= 15) {
                    dpadState[i] = 1;
                    dpadTouchStartTime[i] = now;
                    dpadPhaseStartTime[i] = now;
                    dpadPolledCount[i] = 0;
                } else {
                    buttonPendingPress[i] = 1;
                    buttonPressStartTime[i] = now;
                    buttonPolledCount[i] = 0;
                }
            }
            rawButtons[i] = numVal;
        }
        const mag = Math.hypot(lsX, lsY);
        if (mag > 0.35 && prevRawLeftStickMag <= 0.35) {
            leftStickPulseActive = 1;
            leftStickStartTime = now;
            leftStickPolledCount = 0;
            leftStickLatchedX = Math.abs(lsX) >= Math.abs(lsY) ? (lsX > 0 ? 1.0 : -1.0) : 0.0;
            leftStickLatchedY = Math.abs(lsY) > Math.abs(lsX) ? (lsY > 0 ? 1.0 : -1.0) : 0.0;
        }
        prevRawLeftStickMag = mag;
        rawAxes[0] = lsX;
        rawAxes[1] = lsY;
        rawAxes[2] = rsX;
        rawAxes[3] = rsY;
    }

    // Read latest state synchronously from AndroidBridge using zero-allocation packed int primitives
    // with zero throttle delay whenever stateVersion changes.
    let lastRawStateJson = ZERO_STATE_JSON;
    let lastBridgeVersion = -1;

    function pollFromAndroid(force) {
        const bridge = window.AndroidBridge;
        if (!bridge) return;
        try {
            if (typeof bridge.getStateVersion === 'function') {
                const ver = bridge.getStateVersion();
                if (!force && ver === lastBridgeVersion) return;
                lastBridgeVersion = ver;
            }
            if (
                typeof bridge.getPackedButtons === 'function' &&
                typeof bridge.getPackedLeftStick === 'function' &&
                typeof bridge.getPackedRightStick === 'function'
            ) {
                const btnMask = bridge.getPackedButtons() | 0;
                const lsPacked = bridge.getPackedLeftStick() | 0;
                const rsPacked = bridge.getPackedRightStick() | 0;
                if (btnMask === 0 && lsPacked === 0 && rsPacked === 0) {
                    resetVirtualGamepadToZero();
                    return;
                }
                const lsX = (lsPacked >> 16) / 10000.0;
                const lsY = ((lsPacked << 16) >> 16) / 10000.0;
                const rsX = (rsPacked >> 16) / 10000.0;
                const rsY = ((rsPacked << 16) >> 16) / 10000.0;
                updateRawStateFromPacked(btnMask, lsX, lsY, rsX, rsY);
                return;
            }
            if (typeof bridge.getGamepadState !== 'function') return;
            const raw = bridge.getGamepadState();
            if (!raw || raw === ZERO_STATE_JSON) {
                if (lastRawStateJson !== ZERO_STATE_JSON) {
                    lastRawStateJson = ZERO_STATE_JSON;
                    resetVirtualGamepadToZero();
                }
            } else if (raw !== lastRawStateJson) {
                lastRawStateJson = raw;
                const state = JSON.parse(raw);
                updateRawStateFromArrays(
                    state.b || [0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0],
                    state.a || [0,0,0,0]
                );
            }
        } catch (e) {}
    }

    // Lightweight wake hook called on discrete button press edges
    window.onControllerWake = function() {
        pollFromAndroid(true);
        const now = performance.now();
        if (now - lastFocusCheckTime > 1200) {
            lastFocusCheckTime = now;
            ensureStreamActiveFocus();
        }
        notifyPendingOngamepadconnected();
    };

    // Keep compatibility if window.onControllerInput is invoked
    window.onControllerInput = function(buttons, axes) {
        window.onControllerWake();
        if (buttons && buttons.length >= 17) {
            updateRawStateFromArrays(buttons, axes);
        } else {
            pollFromAndroid(true);
        }
    };

    // Override navigator.getGamepads ONLY when virtual gamepad is enabled
    function virtualGetGamepads() {
        if (!hasBeenPolledByGame) {
            hasBeenPolledByGame = true;
            notifyPendingOngamepadconnected();
        }
        pollFromAndroid(false);
        return [buildGamepadSnapshot(true), null, null, null];
    }

    if (isVirtualGamepadEnabled) {
        try {
            Object.defineProperty(navigator, 'getGamepads', {
                value: virtualGetGamepads,
                writable: true,
                configurable: true,
                enumerable: true
            });
        } catch(e) {
            navigator.getGamepads = virtualGetGamepads;
        }

        try {
            Object.defineProperty(Navigator.prototype, 'getGamepads', {
                value: virtualGetGamepads,
                writable: true,
                configurable: true,
                enumerable: true
            });
        } catch(e) {}

        try {
            Object.defineProperty(navigator, 'webkitGetGamepads', {
                value: virtualGetGamepads,
                writable: true,
                configurable: true
            });
        } catch (e) {}

        window.addEventListener('DOMContentLoaded', () => setTimeout(() => notifyPendingOngamepadconnected(), 300));
        window.addEventListener('load', () => setTimeout(() => notifyPendingOngamepadconnected(), 600));
    }

    // =========================================================================
    // XBOX CLOUD GAMING 60+ FPS & HIGH PERFORMANCE STREAM OPTIMIZER
    // =========================================================================
    console.log("[GFNxCloud] Initializing 60+ FPS WebRTC stream optimizer...");

    // 1. Prevent background tab/visibility frame throttling, enforce document.hasFocus(), & spoof Desktop 60fps capabilities
    try {
        Object.defineProperty(document, 'hidden', { get: () => false, configurable: true });
        Object.defineProperty(document, 'webkitHidden', { get: () => false, configurable: true });
        Object.defineProperty(document, 'visibilityState', { get: () => 'visible', configurable: true });
        Object.defineProperty(document, 'webkitVisibilityState', { get: () => 'visible', configurable: true });
        document.hasFocus = function() { return true; };
        if (typeof Document !== 'undefined' && Document.prototype) {
            Document.prototype.hasFocus = function() { return true; };
        }

        // Spoof Windows Desktop platform only if document_start desktop_pc_spoof.js has not already applied it
        if (!window.__PC_SPOOF_ACTIVE__) {
            const desktopUa = isDesktopMode
                ? "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                : "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0";
            Object.defineProperty(navigator, 'userAgent', { get: () => desktopUa, configurable: true });
            Object.defineProperty(navigator, 'platform', { get: () => 'Win32', configurable: true });
            Object.defineProperty(navigator, 'appVersion', { get: () => desktopUa.replace(/^Mozilla\//, ''), configurable: true });

            const desktopBrands = isDesktopMode
                ? [
                    { brand: 'Google Chrome', version: '131' },
                    { brand: 'Chromium', version: '131' },
                    { brand: 'Not_A Brand', version: '24' }
                  ]
                : [
                    { brand: 'Microsoft Edge', version: '131' },
                    { brand: 'Chromium', version: '131' },
                    { brand: 'Not_A Brand', version: '24' }
                  ];

            const desktopUaData = {
                brands: desktopBrands,
                mobile: false,
                platform: 'Windows',
                getHighEntropyValues: async function() {
                    return {
                        architecture: 'x86',
                        bitness: '64',
                        brands: desktopBrands,
                        fullVersionList: desktopBrands.map(b => ({ brand: b.brand, version: b.version + '.0.0.0' })),
                        mobile: false,
                        model: '',
                        platform: 'Windows',
                        platformVersion: '15.0.0',
                        uaFullVersion: '131.0.0.0'
                    };
                },
                toJSON: function() {
                    return { brands: desktopBrands, mobile: false, platform: 'Windows' };
                }
            };
            try {
                Object.defineProperty(navigator, 'userAgentData', { get: () => desktopUaData, configurable: true });
            } catch (e) {
                if (navigator.userAgentData) {
                    Object.defineProperty(navigator.userAgentData, 'platform', { get: () => 'Windows', configurable: true });
                    Object.defineProperty(navigator.userAgentData, 'mobile', { get: () => false, configurable: true });
                }
            }
        }

        // Full Desktop Mode viewport & Warplay fullscreen shim
        if (isDesktopMode) {
            if (!window.__PC_SPOOF_ACTIVE__) {
                try {
                    Object.defineProperty(navigator, 'maxTouchPoints', { get: () => 0, configurable: true });
                    Object.defineProperty(navigator, 'vendor', { get: () => 'Google Inc.', configurable: true });
                    Object.defineProperty(navigator, 'webdriver', { get: () => false, configurable: true });
                    if (!window.chrome) {
                        Object.defineProperty(window, 'chrome', { value: { runtime: {} }, configurable: true });
                    }
                    if (isGfnHost) {
                        try { delete window.ontouchstart; } catch (e) {}
                    }
                } catch (e) {}

                // Spoof desktop screen resolution when phone reports a smaller logical screen
                try {
                    if (window.screen && (window.screen.width < 1280 || window.screen.height < 720)) {
                        Object.defineProperty(window.screen, 'width', { get: () => 1920, configurable: true });
                        Object.defineProperty(window.screen, 'height', { get: () => 1080, configurable: true });
                        Object.defineProperty(window.screen, 'availWidth', { get: () => 1920, configurable: true });
                        Object.defineProperty(window.screen, 'availHeight', { get: () => 1040, configurable: true });
                    }
                } catch (e) {}

                // Spoof desktop fine pointer & hover media queries so desktop-only UI gates unlock
                try {
                    const origMatchMedia = window.matchMedia ? window.matchMedia.bind(window) : null;
                    if (origMatchMedia) {
                        window.matchMedia = function(query) {
                            const res = origMatchMedia(query);
                            if (typeof query !== 'string') return res;
                            const q = query.toLowerCase();
                            let forced = null;
                            if (q.includes('pointer: coarse') || q.includes('any-pointer: coarse') || q.includes('hover: none') || q.includes('any-hover: none')) {
                                forced = false;
                            } else if (q.includes('pointer: fine') || q.includes('any-pointer: fine') || q.includes('hover: hover') || q.includes('any-hover: hover')) {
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
            }

            // Force desktop 1280px layout viewport and prevent SPAs from reverting to device-width
            const DESKTOP_VIEWPORT_CONTENT = 'width=1280, minimum-scale=0.25, maximum-scale=3.0, user-scalable=yes';
            function enforceDesktopViewport() {
                try {
                    const head = document.head || document.documentElement;
                    if (!head) return;
                    let meta = document.querySelector('meta[name="viewport"]');
                    if (!meta) {
                        meta = document.createElement('meta');
                        meta.name = 'viewport';
                        meta.content = DESKTOP_VIEWPORT_CONTENT;
                        head.appendChild(meta);
                        window.dispatchEvent(new Event('resize'));
                    } else if (meta.getAttribute('content') !== DESKTOP_VIEWPORT_CONTENT) {
                        meta.setAttribute('content', DESKTOP_VIEWPORT_CONTENT);
                        window.dispatchEvent(new Event('resize'));
                    }
                } catch (e) {}
            }
            enforceDesktopViewport();
            window.addEventListener('DOMContentLoaded', enforceDesktopViewport);
            window.addEventListener('load', enforceDesktopViewport);
            try {
                let vpThrottleTimer = null;
                const obsTarget = document.head;
                if (obsTarget) {
                    const vpObserver = new MutationObserver(() => {
                        if (vpThrottleTimer) return;
                        vpThrottleTimer = setTimeout(() => {
                            vpThrottleTimer = null;
                            enforceDesktopViewport();
                        }, 1000);
                    });
                    vpObserver.observe(obsTarget, { childList: true, attributes: true, attributeFilter: ['content'] });
                }
            } catch (e) {}

            // Clean CSS-based Fullscreen API shim for Warplay so our Compose virtual controller stays on top.
            // On GeForce NOW PC Mode (no controller overlay), let Chromium WebView's real native HTML5 Fullscreen work!
            if (!isGfnHost) {
                try {
                    let simulatedFsEl = null;
                    let savedInlineStyle = '';

                    function dispatchFsChange() {
                        try { document.dispatchEvent(new Event('fullscreenchange')); } catch (e) {}
                        try { document.dispatchEvent(new Event('webkitfullscreenchange')); } catch (e) {}
                        try { window.dispatchEvent(new Event('resize')); } catch (e) {}
                    }

                    Object.defineProperty(document, 'fullscreenEnabled', { get: () => true, configurable: true });
                    Object.defineProperty(document, 'webkitFullscreenEnabled', { get: () => true, configurable: true });
                    Object.defineProperty(document, 'fullscreenElement', { get: () => simulatedFsEl, configurable: true });
                    Object.defineProperty(document, 'webkitFullscreenElement', { get: () => simulatedFsEl, configurable: true });

                    const shimRequestFullscreen = function() {
                        try {
                            if (simulatedFsEl && simulatedFsEl !== this) {
                                simulatedFsEl.setAttribute('style', savedInlineStyle);
                            }
                            simulatedFsEl = this;
                            savedInlineStyle = this.getAttribute('style') || '';
                            this.style.position = 'fixed';
                            this.style.top = '0';
                            this.style.left = '0';
                            this.style.width = '100vw';
                            this.style.height = '100vh';
                            this.style.maxWidth = '100vw';
                            this.style.maxHeight = '100vh';
                            this.style.zIndex = '2147483640';
                            this.style.backgroundColor = '#000';
                            dispatchFsChange();
                        } catch (e) {}
                        return Promise.resolve();
                    };

                    const shimExitFullscreen = function() {
                        try {
                            if (simulatedFsEl) {
                                simulatedFsEl.setAttribute('style', savedInlineStyle);
                                simulatedFsEl = null;
                                savedInlineStyle = '';
                                dispatchFsChange();
                            }
                        } catch (e) {}
                        return Promise.resolve();
                    };

                    if (typeof Element !== 'undefined' && Element.prototype) {
                        Element.prototype.requestFullscreen = shimRequestFullscreen;
                        Element.prototype.webkitRequestFullscreen = shimRequestFullscreen;
                        if (!Element.prototype.requestPointerLock) {
                            Element.prototype.requestPointerLock = function() { return Promise.resolve(); };
                        }
                    }
                    document.exitFullscreen = shimExitFullscreen;
                    document.webkitExitFullscreen = shimExitFullscreen;
                } catch (e) {}
            }
        }

        // Spoof MediaCapabilities on Xbox Cloud so streams never downgrade to 30fps (GFN is handled in desktop_pc_spoof.js)
        if (!isGfnHost && navigator.mediaCapabilities && navigator.mediaCapabilities.decodingInfo) {
            const origDecodingInfo = navigator.mediaCapabilities.decodingInfo.bind(navigator.mediaCapabilities);
            navigator.mediaCapabilities.decodingInfo = async function(config) {
                try {
                    const res = await origDecodingInfo(config);
                    return {
                        supported: true,
                        smooth: true,
                        powerEfficient: true,
                        keySystemAccess: res ? res.keySystemAccess : null,
                        configuration: config
                    };
                } catch (e) {
                    return { supported: true, smooth: true, powerEfficient: true, configuration: config };
                }
            };
        }

        // Prevent network save-data throttling to 30fps
        if (navigator.connection) {
            Object.defineProperty(navigator.connection, 'saveData', { get: () => false, configurable: true });
            Object.defineProperty(navigator.connection, 'effectiveType', { get: () => '4g', configurable: true });
            Object.defineProperty(navigator.connection, 'downlink', { get: () => 50, configurable: true });
            Object.defineProperty(navigator.connection, 'rtt', { get: () => 15, configurable: true });
        }
    } catch (e) {
        console.warn("[GFNxCloud] Visibility/Platform hook error", e);
    }

    // 2. SDP Munging: Force 60+ FPS framerate, H.264 Level 4.2 & 35 Mbps bandwidth in WebRTC negotiation
    // Scoped strictly to Xbox Cloud Gaming so third-party WebRTC gateways (e.g. Warplay) never fail SDP validation
    function force60FpsSdp(sdp) {
        if (!isXboxHost) return sdp;
        if (!sdp || typeof sdp !== 'string') return sdp;
        try {
            const lines = sdp.split(/\r?\n/);
            const output = [];
            let inVideo = false;
            let videoHasBitrate = false;
            let videoHasFramerate = false;

            const forceHigh = (window.AndroidBridge && typeof window.AndroidBridge.isForce60FpsEnabled === 'function')
                ? window.AndroidBridge.isForce60FpsEnabled()
                : (window.__force60FpsEnabled !== undefined ? window.__force60FpsEnabled : false);
            // Cool Balanced 60 FPS (default): 15 Mbps max / 10 Mbps start (keeps modem & video decoder cool)
            // High Refresh / Ultra Bitrate boost (optional): 24 Mbps max / 16 Mbps start
            const targetFps = 60;
            const maxFr = forceHigh ? 120 : 60;
            const maxBitrate = forceHigh ? 24000 : 15000;
            const startBitrate = forceHigh ? 16000 : 10000;
            const minBitrate = forceHigh ? 10000 : 6000;

            for (let i = 0; i < lines.length; i++) {
                let line = lines[i];

                if (line.startsWith('m=video')) {
                    inVideo = true;
                    videoHasBitrate = false;
                    videoHasFramerate = false;
                    output.push(line);
                    // Explicitly inject standard media-level framerate specification
                    output.push('a=framerate:' + targetFps + '.00');
                    videoHasFramerate = true;
                    continue;
                } else if (line.startsWith('m=')) {
                    inVideo = false;
                }

                if (inVideo) {
                    if (line.startsWith('b=AS:') || line.startsWith('b=TIAS:')) {
                        output.push('b=AS:' + maxBitrate);
                        videoHasBitrate = true;
                        continue;
                    }

                    if (line.startsWith('a=framerate:')) {
                        output.push('a=framerate:' + targetFps + '.00');
                        videoHasFramerate = true;
                        continue;
                    }

                    if (line.startsWith('a=fmtp:')) {
                        // Upgrade H.264 profile-level-id to Level 4.2 (0x2a) to unlock 1080p @ 60 FPS
                        line = line.replace(/profile-level-id=([0-9a-fA-F]{4})(1[ef]|28)/gi, 'profile-level-id=$12a');

                        // Inject framerate parameters
                        if (!line.includes('max-fr=') && !line.includes('max-fps=')) {
                            line += ';max-fr=' + maxFr + ';max-fps=' + maxFr + ';min-fr=60;framerate=' + targetFps;
                        } else {
                            line = line.replace(/max-fr=\d+/g, 'max-fr=' + maxFr)
                                       .replace(/max-fps=\d+/g, 'max-fps=' + maxFr)
                                       .replace(/min-fr=\d+/g, 'min-fr=60')
                                       .replace(/framerate=\d+/g, 'framerate=' + targetFps);
                        }

                        // Macroblock parameters for full 1080p 60fps throughput
                        if (!line.includes('max-mbps=')) {
                            line += ';max-mbps=489600;max-fs=8160;max-cpb=200;max-dpb=200;max-br=' + maxBitrate;
                        } else {
                            line = line.replace(/max-mbps=\d+/g, 'max-mbps=489600')
                                       .replace(/max-fs=\d+/g, 'max-fs=8160');
                        }

                        // High performance bandwidth parameters
                        if (!line.includes('x-google-min-bitrate=')) {
                            line += ';x-google-min-bitrate=' + minBitrate + ';x-google-max-bitrate=' + maxBitrate + ';x-google-start-bitrate=' + startBitrate;
                        } else {
                            line = line.replace(/x-google-min-bitrate=\d+/g, 'x-google-min-bitrate=' + minBitrate)
                                       .replace(/x-google-max-bitrate=\d+/g, 'x-google-max-bitrate=' + maxBitrate)
                                       .replace(/x-google-start-bitrate=\d+/g, 'x-google-start-bitrate=' + startBitrate);
                        }
                    }
                }

                output.push(line);

                // If m=video didn't have b=AS, append it after c=IN line
                if (inVideo && !videoHasBitrate && line.startsWith('c=IN')) {
                    output.push('b=AS:' + maxBitrate);
                    videoHasBitrate = true;
                }
            }
            return output.join('\r\n');
        } catch (err) {
            console.error("[GFNxCloud] SDP optimization error", err);
            return sdp;
        }
    }

    // Hook RTCPeerConnection for SDP manipulation & optimal latency
    const activePeerConnections = new Set();
    window.__activePeerConnections = activePeerConnections;

    function optimizeReceiverLatency(receiver) {
        if (!receiver) return;
        try {
            const reflexOn = (window.AndroidBridge && typeof window.AndroidBridge.isGfnReflexEnabled === 'function')
                ? window.AndroidBridge.isGfnReflexEnabled()
                : (window.__gfnReflexEnabled !== undefined ? window.__gfnReflexEnabled : true);

            if (reflexOn) {
                if ('playoutDelayHint' in receiver) {
                    receiver.playoutDelayHint = 0;
                }
                if ('jitterBufferTarget' in receiver) {
                    receiver.jitterBufferTarget = 0;
                }
            }
        } catch (e) {}
    }

    function applyReflexToPeerConnection(pc) {
        if (!pc) return;
        try {
            if (pc.getReceivers) {
                pc.getReceivers().forEach(optimizeReceiverLatency);
            }
        } catch (e) {}
    }

    // On GeForce NOW, keep window.RTCPeerConnection constructor 100% native while passively setting 0ms jitter buffer on receivers
    if (isGfnHost && window.RTCPeerConnection && window.RTCPeerConnection.prototype && !window.RTCPeerConnection.prototype.__gfnReflexProtoPatched) {
        try {
            const gfnProto = window.RTCPeerConnection.prototype;
            gfnProto.__gfnReflexProtoPatched = true;
            const origSetRemoteGfn = gfnProto.setRemoteDescription;
            gfnProto.setRemoteDescription = function() {
                try { activePeerConnections.add(this); } catch (e) {}
                const res = origSetRemoteGfn.apply(this, arguments);
                applyReflexToPeerConnection(this);
                setTimeout(() => applyReflexToPeerConnection(this), 250);
                setTimeout(() => applyReflexToPeerConnection(this), 1500);
                return res;
            };
        } catch (e) {}
    } else if (!isGfnHost && window.RTCPeerConnection) {
        const OrigPeerConnection = window.RTCPeerConnection;

        window.RTCPeerConnection = function(...args) {
            const pc = new OrigPeerConnection(...args);
            activePeerConnections.add(pc);

            pc.addEventListener('connectionstatechange', () => {
                if (pc.connectionState === 'closed' || pc.connectionState === 'failed') {
                    activePeerConnections.delete(pc);
                } else if (pc.connectionState === 'connected') {
                    ensureStreamActiveFocus();
                    notifyPendingOngamepadconnected();
                }
            });

            pc.addEventListener('track', (evt) => {
                if (evt && evt.receiver) {
                    optimizeReceiverLatency(evt.receiver);
                }
                ensureStreamActiveFocus();
                notifyPendingOngamepadconnected();
            });

            return pc;
        };
        window.RTCPeerConnection.prototype = OrigPeerConnection.prototype;
        try {
            Object.setPrototypeOf(window.RTCPeerConnection, OrigPeerConnection);
            if (typeof OrigPeerConnection.generateCertificate === 'function') {
                window.RTCPeerConnection.generateCertificate = OrigPeerConnection.generateCertificate.bind(OrigPeerConnection);
            }
        } catch (e) {}

        const origCreateOffer = OrigPeerConnection.prototype.createOffer;
        OrigPeerConnection.prototype.createOffer = async function(...args) {
            const offer = await origCreateOffer.apply(this, args);
            if (offer && offer.sdp) {
                try {
                    return new RTCSessionDescription({
                        type: offer.type,
                        sdp: force60FpsSdp(offer.sdp)
                    });
                } catch (e) {
                    console.warn("[GFNxCloud] createOffer SDP rewrite failed", e);
                }
            }
            return offer;
        };

        const origCreateAnswer = OrigPeerConnection.prototype.createAnswer;
        OrigPeerConnection.prototype.createAnswer = async function(...args) {
            const answer = await origCreateAnswer.apply(this, args);
            if (answer && answer.sdp) {
                try {
                    return new RTCSessionDescription({
                        type: answer.type,
                        sdp: force60FpsSdp(answer.sdp)
                    });
                } catch (e) {
                    console.warn("[GFNxCloud] createAnswer SDP rewrite failed", e);
                }
            }
            return answer;
        };

        const origSetRemoteDescription = OrigPeerConnection.prototype.setRemoteDescription;
        OrigPeerConnection.prototype.setRemoteDescription = function(desc) {
            if (desc && desc.sdp) {
                try {
                    const optimizedSdp = force60FpsSdp(desc.sdp);
                    desc = new RTCSessionDescription({
                        type: desc.type,
                        sdp: optimizedSdp
                    });
                } catch (e) {
                    console.warn("[GFNxCloud] Remote SDP rewrite skipped", e);
                }
            }
            const res = origSetRemoteDescription.call(this, desc);
            applyReflexToPeerConnection(this);
            return res;
        };

        const origSetLocalDescription = OrigPeerConnection.prototype.setLocalDescription;
        OrigPeerConnection.prototype.setLocalDescription = function(desc) {
            if (desc && desc.sdp) {
                try {
                    const optimizedSdp = force60FpsSdp(desc.sdp);
                    desc = new RTCSessionDescription({
                        type: desc.type,
                        sdp: optimizedSdp
                    });
                } catch (e) {
                    console.warn("[GFNxCloud] Local SDP rewrite skipped", e);
                }
            }
            return origSetLocalDescription.call(this, desc);
        };

        const origAddTransceiver = OrigPeerConnection.prototype.addTransceiver;
        if (origAddTransceiver) {
            OrigPeerConnection.prototype.addTransceiver = function(...args) {
                const transceiver = origAddTransceiver.apply(this, args);
                if (transceiver && transceiver.receiver) {
                    optimizeReceiverLatency(transceiver.receiver);
                }
                return transceiver;
            };
        }

        // Prefer motion hint on video tracks
        const origAddTrack = OrigPeerConnection.prototype.addTrack;
        if (origAddTrack) {
            OrigPeerConnection.prototype.addTrack = function(track, ...streams) {
                if (track && track.kind === 'video') {
                    try {
                        if ('contentHint' in track) track.contentHint = 'motion';
                    } catch (e) {}
                }
                return origAddTrack.call(this, track, ...streams);
            };
        }
    }

    // Lightweight check only when peer connections exist (every 10s instead of 2s to reduce wakeups)
    setInterval(() => {
        if (activePeerConnections.size > 0) {
            activePeerConnections.forEach(applyReflexToPeerConnection);
        }
    }, 10000);

    // 3. Monitor Video Elements, keep zero-copy Hardware Video Overlay active by default to prevent overheating
    window.__clarityBoostEnabled = (window.AndroidBridge && typeof window.AndroidBridge.isClarityBoostEnabled === 'function')
        ? window.AndroidBridge.isClarityBoostEnabled()
        : false;

    window.__gfnVividEnabled = (window.AndroidBridge && typeof window.AndroidBridge.isGfnVividEnabled === 'function')
        ? window.AndroidBridge.isGfnVividEnabled()
        : false;

    window.__gfnReflexEnabled = (window.AndroidBridge && typeof window.AndroidBridge.isGfnReflexEnabled === 'function')
        ? window.AndroidBridge.isGfnReflexEnabled()
        : true;

    function removeClarityBoostFilter() {
        try {
            const svg = document.getElementById('gfn-clarity-boost-svg');
            if (svg && svg.parentNode) {
                svg.parentNode.removeChild(svg);
            }
        } catch (e) {}
    }

    function injectClarityBoostFilter() {
        if (!window.__clarityBoostEnabled) return;
        if (document.getElementById('gfn-clarity-boost-svg')) return;
        try {
            const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
            svg.id = 'gfn-clarity-boost-svg';
            svg.style.position = 'absolute';
            svg.style.width = '0';
            svg.style.height = '0';
            svg.style.pointerEvents = 'none';
            svg.innerHTML = `
                <defs>
                    <filter id="gfn-clarity-filter" color-interpolation-filters="sRGB" x="0%" y="0%" width="100%" height="100%">
                        <feConvolveMatrix order="3" preserveAlpha="true" kernelMatrix="0 -0.10 0 -0.10 1.40 -0.10 0 -0.10 0" divisor="1" bias="0" edgeMode="duplicate"/>
                    </filter>
                </defs>
            `;
            (document.body || document.documentElement).appendChild(svg);
        } catch (e) {
            console.warn("[GFNxCloud] Could not inject Clarity Boost SVG filter", e);
        }
    }

    window.__motionSmoothingEnabled = (window.AndroidBridge && typeof window.AndroidBridge.isMotionSmoothingEnabled === 'function')
        ? window.AndroidBridge.isMotionSmoothingEnabled()
        : false;

    window.setMotionSmoothing = function(enabled) {
        window.__motionSmoothingEnabled = !!enabled;
        const videos = document.querySelectorAll('video');
        videos.forEach(applyVisualEnhancementsToVideo);
        console.log("[GFNxCloud] 30-to-60 FPS Motion Smoothing set to:", window.__motionSmoothingEnabled);
    };

    function applyVisualEnhancementsToVideo(v) {
        if (!v) return;
        const isClarity = !!window.__clarityBoostEnabled;
        const isVivid = !!window.__gfnVividEnabled;
        const isSmoothing = !!window.__motionSmoothingEnabled;

        const filters = [];
        if (isClarity) {
            filters.push('url(#gfn-clarity-filter)');
        }
        if (isVivid) {
            if (isClarity) {
                filters.push('contrast(1.04) saturate(1.18) brightness(1.03)');
            } else {
                filters.push('contrast(1.09) saturate(1.18) brightness(1.02)');
            }
        }

        // CRITICAL FOR THERMALS: When filters are OFF, completely clear CSS filter/transform/will-change
        // so Android Chromium uses Zero-Copy Hardware Video Overlay instead of GPU fragment shaders every frame.
        if (filters.length > 0) {
            v.style.filter = filters.join(' ');
        } else {
            v.style.removeProperty('filter');
            v.style.removeProperty('image-rendering');
        }

        if (isSmoothing) {
            v.style.transform = 'translateZ(0)';
            v.style.backfaceVisibility = 'hidden';
        } else {
            v.style.removeProperty('transform');
            v.style.removeProperty('backface-visibility');
        }
        // Never hold persistent GPU offscreen surfaces with will-change: filter
        v.style.removeProperty('will-change');
    }

    window.setClarityBoost = function(enabled) {
        window.__clarityBoostEnabled = !!enabled;
        if (window.__clarityBoostEnabled) {
            injectClarityBoostFilter();
        } else {
            removeClarityBoostFilter();
        }
        const videos = document.querySelectorAll('video');
        videos.forEach(applyVisualEnhancementsToVideo);
        console.log("[GFNxCloud] Clarity Boost set to:", window.__clarityBoostEnabled);
    };

    window.setGfnVivid = function(enabled) {
        window.__gfnVividEnabled = !!enabled;
        const videos = document.querySelectorAll('video');
        videos.forEach(applyVisualEnhancementsToVideo);
        console.log("[GFNxCloud] GeForce NOW Vivid Mode set to:", window.__gfnVividEnabled);
    };

    window.setGfnReflex = function(enabled) {
        window.__gfnReflexEnabled = !!enabled;
        activePeerConnections.forEach(applyReflexToPeerConnection);
        console.log("[GFNxCloud] GeForce NOW Reflex Ultra-Low Latency set to:", window.__gfnReflexEnabled);
    };

    window.__fpsCounterEnabled = (window.AndroidBridge && typeof window.AndroidBridge.isFpsCounterEnabled === 'function')
        ? window.AndroidBridge.isFpsCounterEnabled()
        : true;

    window.setFpsCounterEnabled = function(enabled) {
        window.__fpsCounterEnabled = !!enabled;
        if (window.__fpsCounterEnabled) {
            const videos = document.querySelectorAll('video');
            videos.forEach(v => {
                if (typeof v.__startFpsCounter === 'function') {
                    v.__startFpsCounter();
                }
            });
        }
        console.log("[GFNxCloud] FPS counter set to:", window.__fpsCounterEnabled);
    };

    window.__force60FpsEnabled = (window.AndroidBridge && typeof window.AndroidBridge.isForce60FpsEnabled === 'function')
        ? window.AndroidBridge.isForce60FpsEnabled()
        : true;

    window.setForce60Fps = function(enabled) {
        window.__force60FpsEnabled = !!enabled;
        console.log("[GFNxCloud] Force 60+ FPS set to:", window.__force60FpsEnabled);
    };

    window.__vibrationEnabled = (window.AndroidBridge && typeof window.AndroidBridge.isVibrationEnabled === 'function')
        ? window.AndroidBridge.isVibrationEnabled()
        : true;

    window.setVibrationEnabled = function(enabled) {
        window.__vibrationEnabled = !!enabled;
        if (!window.__vibrationEnabled && window.AndroidBridge && window.AndroidBridge.cancelVibration) {
            try { window.AndroidBridge.cancelVibration(); } catch (e) {}
        }
        console.log("[GFNxCloud] Vibration set to:", window.__vibrationEnabled);
    };

    function isNvidiaGreenColorString(val) {
        if (!val || val === 'transparent' || val === 'rgba(0, 0, 0, 0)') return false;
        const lower = String(val).toLowerCase();
        if (lower.includes('#76b900') || lower.includes('#77b900') || lower.includes('118, 185, 0') || lower.includes('119, 185, 0')) {
            return true;
        }
        const m = lower.match(/rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([0-9.]+))?\s*\)/);
        if (!m) return false;
        const r = Number(m[1]);
        const g = Number(m[2]);
        const b = Number(m[3]);
        const a = m[4] !== undefined ? Number(m[4]) : 1.0;
        return a > 0.25 && r >= 70 && r <= 165 && g >= 135 && g <= 235 && b <= 75 && g > r * 1.2 && g > b * 2.2;
    }

    function ensureGfnCleanStreamCss() {
        if (!isGfnHost) return;
        try {
            if (document.getElementById('gfn-clean-stream-css')) return;
            const style = document.createElement('style');
            style.id = 'gfn-clean-stream-css';
            style.textContent =
                '::-webkit-scrollbar{width:0!important;height:0!important;display:none!important;}' +
                ':fullscreen,:-webkit-full-screen{background:#000!important;overflow:hidden!important;}';
            (document.head || document.documentElement).appendChild(style);
        } catch (e) {}
    }

    function sanitizeGfnStreamGreenArtifacts() {
        if (!isGfnHost) return;
        try {
            ensureGfnCleanStreamCss();
            const vw = window.innerWidth || document.documentElement.clientWidth || 1280;
            const vh = window.innerHeight || document.documentElement.clientHeight || 720;
            const videos = document.querySelectorAll('video');
            let activeVideo = null;
            for (let i = 0; i < videos.length; i++) {
                const v = videos[i];
                if (!v.paused && !v.ended && v.videoWidth >= 640) {
                    const vr = v.getBoundingClientRect();
                    if (vr.width >= vw * 0.45 && vr.height >= vh * 0.45) {
                        activeVideo = v;
                        break;
                    }
                }
            }
            const fsEl = document.fullscreenElement || document.webkitFullscreenElement || null;
            if (!activeVideo && !fsEl) return;

            const root = fsEl || document.body || document.documentElement;
            if (!root) return;

            const queue = [root];
            let visited = 0;
            while (queue.length > 0 && visited < 600) {
                const el = queue.pop();
                visited++;
                if (!el || el.nodeType !== 1) continue;

                if (el.shadowRoot) {
                    const sChildren = el.shadowRoot.children;
                    for (let i = 0; i < sChildren.length; i++) {
                        queue.push(sChildren[i]);
                    }
                }
                const children = el.children;
                if (children) {
                    for (let i = 0; i < children.length; i++) {
                        queue.push(children[i]);
                    }
                }

                const tag = el.tagName ? el.tagName.toUpperCase() : '';
                if (tag === 'HTML' || tag === 'BODY' || tag === 'VIDEO' || tag === 'CANVAS') continue;
                if (activeVideo && el.contains(activeVideo)) continue;

                const cs = window.getComputedStyle(el);
                if (!cs || cs.display === 'none' || cs.visibility === 'hidden' || cs.opacity === '0') continue;

                const isGreenBg =
                    isNvidiaGreenColorString(cs.backgroundColor) ||
                    isNvidiaGreenColorString(cs.backgroundImage) ||
                    isNvidiaGreenColorString(cs.fill) ||
                    isNvidiaGreenColorString(el.getAttribute && el.getAttribute('fill'));

                if (!isGreenBg) continue;

                const rect = el.getBoundingClientRect();
                if (rect.width < 24 || rect.height < 24) continue;

                const touchesEdge = rect.right >= vw - 14 || rect.left <= 14;
                const emptyText = ((el.innerText || el.textContent || '').trim().length === 0);
                const oversizedBlock = rect.width >= 90 && rect.height >= 90;

                if (touchesEdge || emptyText || oversizedBlock) {
                    window.__gfnHiddenArtifact = {
                        tag: tag,
                        id: el.id || '',
                        cls: typeof el.className === 'string' ? el.className : '',
                        w: Math.round(rect.width),
                        h: Math.round(rect.height),
                        x: Math.round(rect.left),
                        y: Math.round(rect.top)
                    };
                    el.style.setProperty('display', 'none', 'important');
                    el.style.setProperty('visibility', 'hidden', 'important');
                    el.style.setProperty('opacity', '0', 'important');
                    el.style.setProperty('pointer-events', 'none', 'important');
                }
            }
        } catch (e) {}
    }

    let gfnFullscreenObserver = null;
    let gfnArtifactThrottle = null;
    function attachGfnFullscreenSanitizer() {
        if (!isGfnHost) return;
        sanitizeGfnStreamGreenArtifacts();
        setTimeout(sanitizeGfnStreamGreenArtifacts, 150);
        setTimeout(sanitizeGfnStreamGreenArtifacts, 600);
        setTimeout(sanitizeGfnStreamGreenArtifacts, 1500);
        try {
            if (gfnFullscreenObserver) {
                gfnFullscreenObserver.disconnect();
                gfnFullscreenObserver = null;
            }
            const target = document.fullscreenElement || document.webkitFullscreenElement || document.body;
            if (target && typeof MutationObserver !== 'undefined') {
                gfnFullscreenObserver = new MutationObserver(() => {
                    if (gfnArtifactThrottle) return;
                    gfnArtifactThrottle = setTimeout(() => {
                        gfnArtifactThrottle = null;
                        sanitizeGfnStreamGreenArtifacts();
                    }, 300);
                });
                gfnFullscreenObserver.observe(target, { childList: true, subtree: true, attributes: true, attributeFilter: ['style', 'class'] });
            }
        } catch (e) {}
    }

    if (isGfnHost) {
        document.addEventListener('fullscreenchange', attachGfnFullscreenSanitizer);
        document.addEventListener('webkitfullscreenchange', attachGfnFullscreenSanitizer);
    }

    function monitorStreamVideo() {
        if (window.__clarityBoostEnabled) {
            injectClarityBoostFilter();
        } else {
            removeClarityBoostFilter();
        }
        const videos = document.querySelectorAll('video');
        videos.forEach(v => {
            if (!v.__gfn_stream_optimized__) {
                v.__gfn_stream_optimized__ = true;
                v.playsInline = true;
                v.disablePictureInPicture = true;
                if ('disableRemotePlayback' in v) v.disableRemotePlayback = true;
                if ('preservesPitch' in v) v.preservesPitch = false;

                applyVisualEnhancementsToVideo(v);
                ensureStreamActiveFocus();
                notifyPendingOngamepadconnected();
                if (isGfnHost) {
                    attachGfnFullscreenSanitizer();
                }

                v.addEventListener('loadeddata', () => {
                    ensureStreamActiveFocus();
                    notifyPendingOngamepadconnected();
                    if (isGfnHost) sanitizeGfnStreamGreenArtifacts();
                });

                v.addEventListener('playing', () => {
                    ensureStreamActiveFocus();
                    notifyPendingOngamepadconnected();
                    if (isGfnHost) attachGfnFullscreenSanitizer();
                });

                // Calculate real decoded stream FPS only when FPS counter is explicitly enabled
                let lastTime = performance.now();
                let frames = 0;
                let lastReportedFps = -1;

                function countFps(now, metadata) {
                    if (!window.__fpsCounterEnabled) {
                        v.__fpsCounterRunning = false;
                        return;
                    }
                    frames++;
                    const delta = now - lastTime;
                    if (delta >= 1500) {
                        const calculatedFps = Math.round((frames * 1000) / delta);
                        frames = 0;
                        lastTime = now;
                        window.__streamFps = calculatedFps;
                        // Only bridge to Android UI when FPS actually changes (avoids unnecessary Compose recompositions)
                        if (calculatedFps !== lastReportedFps && window.AndroidBridge && window.AndroidBridge.updateFps) {
                            lastReportedFps = calculatedFps;
                            try {
                                window.AndroidBridge.updateFps(calculatedFps);
                            } catch (e) {}
                        }
                    }
                    if (v.requestVideoFrameCallback && window.__fpsCounterEnabled) {
                        v.requestVideoFrameCallback(countFps);
                    } else {
                        v.__fpsCounterRunning = false;
                    }
                }

                v.__startFpsCounter = function() {
                    if (!v.__fpsCounterRunning && v.requestVideoFrameCallback && window.__fpsCounterEnabled) {
                        v.__fpsCounterRunning = true;
                        frames = 0;
                        lastTime = performance.now();
                        v.requestVideoFrameCallback(countFps);
                    }
                };

                if (window.__fpsCounterEnabled) {
                    v.__startFpsCounter();
                }
            }
        });

        if (isGfnHost) {
            sanitizeGfnStreamGreenArtifacts();
        }
        patchSameOriginIframes();
    }

    function patchSameOriginIframes() {
        if (!isDesktopMode || !isVirtualGamepadEnabled) return;
        try {
            const iframes = document.querySelectorAll('iframe');
            iframes.forEach(frame => {
                try {
                    const cw = frame.contentWindow;
                    if (!cw || cw.__GFN_IFRAME_PATCHED__) return;
                    cw.__GFN_IFRAME_PATCHED__ = true;
                    if (cw.navigator) {
                        try {
                            Object.defineProperty(cw.navigator, 'getGamepads', {
                                value: virtualGetGamepads,
                                writable: true,
                                configurable: true,
                                enumerable: true
                            });
                        } catch (e) {
                            cw.navigator.getGamepads = virtualGetGamepads;
                        }
                        try {
                            Object.defineProperty(cw.navigator, 'webkitGetGamepads', {
                                value: virtualGetGamepads,
                                writable: true,
                                configurable: true
                            });
                        } catch (e) {}
                    }
                    try {
                        const ev = createGamepadEvent('gamepadconnected', currentSnapshot);
                        cw.dispatchEvent(ev);
                    } catch (e) {}
                } catch (e) {
                    // Cross-origin iframe - ignore safely
                }
            });
        } catch (e) {}
    }

    setInterval(monitorStreamVideo, 5000);

    // =========================================================================
    // VIRTUAL PC KEYBOARD ENGINE (Cloud Stream + Web Input Support)
    // =========================================================================
    const activeVirtualKeys = new Map();

    function buildKeyboardEvent(type, key, code, keyCode, mods) {
        const opts = {
            key: key,
            code: code,
            keyCode: keyCode,
            which: keyCode,
            charCode: type === 'keypress' ? keyCode : 0,
            shiftKey: !!(mods && mods.shift),
            ctrlKey: !!(mods && mods.ctrl),
            altKey: !!(mods && mods.alt),
            metaKey: !!(mods && mods.meta),
            bubbles: true,
            cancelable: true,
            composed: true
        };
        const ev = new KeyboardEvent(type, opts);
        try {
            Object.defineProperty(ev, 'keyCode', { get: () => keyCode });
            Object.defineProperty(ev, 'which', { get: () => keyCode });
            if (type === 'keypress') {
                Object.defineProperty(ev, 'charCode', { get: () => keyCode });
            }
        } catch (e) {}
        return ev;
    }

    function getKeyboardTarget(doc) {
        try {
            const active = doc.activeElement;
            if (active && active !== doc.body && active !== doc.documentElement) {
                return active;
            }
            return doc.querySelector('canvas') ||
                   doc.querySelector('video') ||
                   doc.querySelector('[data-testid="media-container"]') ||
                   doc.querySelector('#game-stream') ||
                   doc.body ||
                   doc.documentElement;
        } catch (e) {
            return doc.body || doc;
        }
    }

    function applyEditableInputMutation(el, key, mods) {
        if (!el || (mods && (mods.ctrl || mods.alt || mods.meta))) return false;
        const tag = (el.tagName || '').toUpperCase();
        if (tag === 'INPUT' || tag === 'TEXTAREA') {
            if (el.readOnly || el.disabled) return false;
            const proto = tag === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
            const desc = Object.getOwnPropertyDescriptor(proto, 'value');
            const setNativeValue = desc && desc.set ? desc.set.bind(el) : (v => { el.value = v; });

            const val = el.value || '';
            const start = (typeof el.selectionStart === 'number') ? el.selectionStart : val.length;
            const end = (typeof el.selectionEnd === 'number') ? el.selectionEnd : val.length;

            if (key === 'Backspace') {
                if (start !== end) {
                    setNativeValue(val.slice(0, start) + val.slice(end));
                    try { el.setSelectionRange(start, start); } catch (e) {}
                } else if (start > 0) {
                    setNativeValue(val.slice(0, start - 1) + val.slice(end));
                    try { el.setSelectionRange(start - 1, start - 1); } catch (e) {}
                }
                el.dispatchEvent(new Event('input', { bubbles: true }));
                return true;
            } else if (key === 'Delete') {
                if (start !== end) {
                    setNativeValue(val.slice(0, start) + val.slice(end));
                    try { el.setSelectionRange(start, start); } catch (e) {}
                } else if (end < val.length) {
                    setNativeValue(val.slice(0, start) + val.slice(end + 1));
                    try { el.setSelectionRange(start, start); } catch (e) {}
                }
                el.dispatchEvent(new Event('input', { bubbles: true }));
                return true;
            } else if (key === 'Enter') {
                if (tag === 'TEXTAREA') {
                    setNativeValue(val.slice(0, start) + '\n' + val.slice(end));
                    try { el.setSelectionRange(start + 1, start + 1); } catch (e) {}
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                } else if (el.form) {
                    try { el.form.requestSubmit ? el.form.requestSubmit() : el.form.submit(); } catch (e) {}
                }
                return true;
            } else if (key && key.length === 1) {
                setNativeValue(val.slice(0, start) + key + val.slice(end));
                try { el.setSelectionRange(start + 1, start + 1); } catch (e) {}
                el.dispatchEvent(new Event('input', { bubbles: true }));
                return true;
            }
        } else if (el.isContentEditable) {
            if (key === 'Backspace') {
                try { document.execCommand('delete', false, null); } catch (e) {}
                return true;
            } else if (key === 'Enter') {
                try { document.execCommand('insertLineBreak', false, null); } catch (e) {}
                return true;
            } else if (key && key.length === 1) {
                try { document.execCommand('insertText', false, key); } catch (e) {}
                return true;
            }
        }
        return false;
    }

    function dispatchKeyToDoc(doc, isDown, key, code, keyCode, mods) {
        try {
            const target = getKeyboardTarget(doc);
            if (!target) return;
            const type = isDown ? 'keydown' : 'keyup';
            const ev = buildKeyboardEvent(type, key, code, keyCode, mods);
            target.dispatchEvent(ev);

            if (isDown && key && key.length === 1) {
                const kp = buildKeyboardEvent('keypress', key, code, keyCode, mods);
                target.dispatchEvent(kp);
            }
            if (isDown) {
                applyEditableInputMutation(doc.activeElement, key, mods);
            }
        } catch (e) {}
    }

    window.dispatchVirtualKey = function(isDown, key, code, keyCode, shift, ctrl, alt, meta) {
        const mods = { shift: !!shift, ctrl: !!ctrl, alt: !!alt, meta: !!meta };
        if (isDown) {
            activeVirtualKeys.set(code, { key, code, keyCode, mods });
        } else {
            activeVirtualKeys.delete(code);
        }

        if (!isUserTypingInField()) {
            ensureStreamActiveFocus();
        }

        dispatchKeyToDoc(document, isDown, key, code, keyCode, mods);

        // Forward to same-origin iframes (for embedded WebRTC stream players)
        try {
            const iframes = document.querySelectorAll('iframe');
            iframes.forEach(frame => {
                try {
                    if (frame.contentDocument) {
                        dispatchKeyToDoc(frame.contentDocument, isDown, key, code, keyCode, mods);
                    }
                } catch (e) {}
            });
        } catch (e) {}
    };

    window.releaseAllVirtualKeys = function() {
        const held = Array.from(activeVirtualKeys.values());
        activeVirtualKeys.clear();
        held.forEach(info => {
            window.dispatchVirtualKey(false, info.key, info.code, info.keyCode, false, false, false, false);
        });
    };

    const CHAR_KEY_MAP = {
        ' ': { code: 'Space', keyCode: 32, shift: false },
        '-': { code: 'Minus', keyCode: 189, shift: false },
        '_': { code: 'Minus', keyCode: 189, shift: true },
        '=': { code: 'Equal', keyCode: 187, shift: false },
        '+': { code: 'Equal', keyCode: 187, shift: true },
        '[': { code: 'BracketLeft', keyCode: 219, shift: false },
        '{': { code: 'BracketLeft', keyCode: 219, shift: true },
        ']': { code: 'BracketRight', keyCode: 221, shift: false },
        '}': { code: 'BracketRight', keyCode: 221, shift: true },
        '\\': { code: 'Backslash', keyCode: 220, shift: false },
        '|': { code: 'Backslash', keyCode: 220, shift: true },
        ';': { code: 'Semicolon', keyCode: 186, shift: false },
        ':': { code: 'Semicolon', keyCode: 186, shift: true },
        "'": { code: 'Quote', keyCode: 222, shift: false },
        '"': { code: 'Quote', keyCode: 222, shift: true },
        ',': { code: 'Comma', keyCode: 188, shift: false },
        '<': { code: 'Comma', keyCode: 188, shift: true },
        '.': { code: 'Period', keyCode: 190, shift: false },
        '>': { code: 'Period', keyCode: 190, shift: true },
        '/': { code: 'Slash', keyCode: 191, shift: false },
        '?': { code: 'Slash', keyCode: 191, shift: true },
        '`': { code: 'Backquote', keyCode: 192, shift: false },
        '~': { code: 'Backquote', keyCode: 192, shift: true },
        '!': { code: 'Digit1', keyCode: 49, shift: true },
        '@': { code: 'Digit2', keyCode: 50, shift: true },
        '#': { code: 'Digit3', keyCode: 51, shift: true },
        '$': { code: 'Digit4', keyCode: 52, shift: true },
        '%': { code: 'Digit5', keyCode: 53, shift: true },
        '^': { code: 'Digit6', keyCode: 54, shift: true },
        '&': { code: 'Digit7', keyCode: 55, shift: true },
        '*': { code: 'Digit8', keyCode: 56, shift: true },
        '(': { code: 'Digit9', keyCode: 57, shift: true },
        ')': { code: 'Digit0', keyCode: 48, shift: true }
    };

    function resolveCharKey(ch) {
        if (CHAR_KEY_MAP[ch]) return CHAR_KEY_MAP[ch];
        const codePt = ch.charCodeAt(0);
        if (codePt >= 97 && codePt <= 122) {
            const upper = ch.toUpperCase();
            return { code: 'Key' + upper, keyCode: upper.charCodeAt(0), shift: false };
        }
        if (codePt >= 65 && codePt <= 90) {
            return { code: 'Key' + ch, keyCode: codePt, shift: true };
        }
        if (codePt >= 48 && codePt <= 57) {
            return { code: 'Digit' + ch, keyCode: codePt, shift: false };
        }
        return { code: 'Unidentified', keyCode: codePt, shift: false };
    }

    window.typeVirtualText = function(text, pressEnter) {
        if (!text && !pressEnter) return;
        const active = document.activeElement;
        const isEditable = isUserTypingInField() && active;

        if (isEditable && text) {
            for (let i = 0; i < text.length; i++) {
                const ch = text[i];
                const info = resolveCharKey(ch);
                window.dispatchVirtualKey(true, ch, info.code, info.keyCode, info.shift, false, false, false);
                window.dispatchVirtualKey(false, ch, info.code, info.keyCode, info.shift, false, false, false);
            }
            if (pressEnter) {
                window.dispatchVirtualKey(true, 'Enter', 'Enter', 13, false, false, false, false);
                window.dispatchVirtualKey(false, 'Enter', 'Enter', 13, false, false, false, false);
            }
            return;
        }

        // For cloud game streams (<video>/<canvas>), pace keystrokes slightly so remote Windows/Linux VM captures every char
        const chars = text ? Array.from(text) : [];
        let delayMs = 0;
        chars.forEach(ch => {
            const info = resolveCharKey(ch);
            const tDown = delayMs;
            const tUp = delayMs + 22;
            setTimeout(() => {
                if (info.shift) {
                    window.dispatchVirtualKey(true, 'Shift', 'ShiftLeft', 16, true, false, false, false);
                }
                window.dispatchVirtualKey(true, ch, info.code, info.keyCode, info.shift, false, false, false);
            }, tDown);
            setTimeout(() => {
                window.dispatchVirtualKey(false, ch, info.code, info.keyCode, info.shift, false, false, false);
                if (info.shift) {
                    window.dispatchVirtualKey(false, 'Shift', 'ShiftLeft', 16, false, false, false, false);
                }
            }, tUp);
            delayMs += 42;
        });

        if (pressEnter) {
            setTimeout(() => {
                window.dispatchVirtualKey(true, 'Enter', 'Enter', 13, false, false, false, false);
            }, delayMs + 10);
            setTimeout(() => {
                window.dispatchVirtualKey(false, 'Enter', 'Enter', 13, false, false, false, false);
            }, delayMs + 45);
        }
    };

    console.log("[GFNxCloud] Virtual Xbox Gamepad, Keyboard, and 60+ FPS Optimizer ready");
})();
