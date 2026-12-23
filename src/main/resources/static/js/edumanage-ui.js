(function (win, doc) {
    'use strict';

    let audioCtx = null;

    function getAudioContext() {
        const Ctx = win.AudioContext || win.webkitAudioContext;
        if (!Ctx) return null;
        if (!audioCtx || audioCtx.state === 'closed') {
            audioCtx = new Ctx();
        }
        if (audioCtx.state === 'suspended') {
            audioCtx.resume().catch(() => {});
        }
        return audioCtx;
    }

    function unlockAudio() {
        const ctx = getAudioContext();
        if (ctx && ctx.state === 'suspended') {
            ctx.resume().catch(() => {});
        }
    }

    ['pointerdown', 'keydown', 'touchstart'].forEach(evt => {
        doc.addEventListener(evt, unlockAudio, { capture: true, passive: true });
    });

    function isSoundEnabled() {
        try {
            const pref = localStorage.getItem('edumanage.sound');
            const legacy = localStorage.getItem('sound');
            if (pref === 'false' || pref === 'off' || legacy === 'false' || legacy === 'off') {
                return false;
            }
        } catch (e) {}
        return !(typeof win.soundEnabled !== 'undefined' && win.soundEnabled === false)
            && !(typeof win.soundOn !== 'undefined' && win.soundOn === false);
    }

    function syncSoundIcons(on) {
        doc.querySelectorAll('#soundIcon, #soundToggleBtn i').forEach(ic => {
            ic.className = on ? 'bi bi-volume-up-fill' : 'bi bi-volume-mute';
        });
        const btn = doc.getElementById('soundToggleBtn');
        if (btn) {
            btn.title = on ? 'Sound effects ON (click to mute)' : 'Sound effects muted (click to turn on)';
            btn.classList.toggle('is-muted', !on);
        }
        const topSwitch = doc.getElementById('topbarSoundSwitch');
        const fullSwitch = doc.getElementById('fullNotificationSoundEnabled');
        if (topSwitch) topSwitch.checked = on;
        if (fullSwitch) fullSwitch.checked = on;
    }

    function setSoundEnabled(on, playCue = true) {
        const enabled = !!on;
        try {
            localStorage.setItem('edumanage.sound', enabled ? 'true' : 'false');
            localStorage.setItem('sound', enabled ? 'on' : 'off');
        } catch (e) {}
        win.soundEnabled = enabled;
        win.soundOn = enabled;
        syncSoundIcons(enabled);
        if (enabled && playCue) {
            playToggleSound(true, true);
        }
    }

    function playNotes(notes, type = 'sine', volume = 0.09) {
        const ctx = getAudioContext();
        if (!ctx) return;
        const startAt = ctx.currentTime + 0.005;
        notes.forEach(([freq, offset, dur, endFreq]) => {
            try {
                const osc = ctx.createOscillator();
                const gain = ctx.createGain();
                osc.type = type;
                const t0 = startAt + offset;
                osc.frequency.setValueAtTime(freq, t0);
                if (endFreq) {
                    osc.frequency.exponentialRampToValueAtTime(endFreq, t0 + dur);
                }
                gain.gain.setValueAtTime(0.001, t0);
                gain.gain.exponentialRampToValueAtTime(volume, t0 + 0.015);
                gain.gain.exponentialRampToValueAtTime(0.0008, t0 + dur);
                osc.connect(gain);
                gain.connect(ctx.destination);
                osc.start(t0);
                osc.stop(t0 + dur + 0.02);
            } catch (e) {}
        });
    }

    function playToggleSound(isOn = true, force = false) {
        if (!force && !isSoundEnabled()) return;
        if (isOn) {
            playNotes([[520, 0, 0.08, 780]], 'triangle', 0.08);
        } else {
            playNotes([[440, 0, 0.08, 280]], 'triangle', 0.065);
        }
    }

    function playMessageSound(kind = 'message') {
        if (!isSoundEnabled()) return;
        if (kind === 'error' || kind === 'warn') {
            playNotes([[300, 0, 0.12, 230], [230, 0.13, 0.15, 185]], 'sawtooth', 0.055);
        } else if (kind === 'success') {
            playNotes([[587.33, 0, 0.11, null], [880, 0.09, 0.18, null]], 'sine', 0.085);
        } else {
            // Warm notification / incoming message bell chime
            playNotes([[659.25, 0, 0.11, null], [880, 0.09, 0.13, null], [1174.66, 0.18, 0.22, null]], 'sine', 0.09);
        }
    }

    // Automatically chime subtly when any modern switch control flips
    doc.addEventListener('change', function (e) {
        const t = e.target;
        if (!t || t.type !== 'checkbox') return;
        if (t.matches('.edu-switch input, .form-switch .form-check-input, [data-edu-toggle]')) {
            if (t.id === 'topbarSoundSwitch' || t.id === 'fullNotificationSoundEnabled') {
                setSoundEnabled(t.checked, true);
                return;
            }
            playToggleSound(t.checked);
        }
    });

    doc.addEventListener('DOMContentLoaded', function () {
        syncSoundIcons(isSoundEnabled());
    });

    function getCsrfHeaders(extraHeaders) {
        const headers = Object.assign({}, extraHeaders || {});
        const token = doc.querySelector('meta[name="_csrf"]')?.content
            || doc.querySelector('[data-csrf-token]')?.getAttribute('data-csrf-token')
            || doc.querySelector('input[name="_csrf"]')?.value;
        const headerName = doc.querySelector('meta[name="_csrf_header"]')?.content
            || doc.querySelector('[data-csrf-header]')?.getAttribute('data-csrf-header')
            || 'X-CSRF-TOKEN';
        if (token && headerName && !headers[headerName]) {
            headers[headerName] = token;
        }
        return headers;
    }

    // Automatically attach Spring Security CSRF headers to same-origin mutating fetch() calls
    if (typeof win.fetch === 'function' && !win.__eduFetchPatched) {
        const origFetch = win.fetch.bind(win);
        win.fetch = function (resource, init) {
            const opts = init ? Object.assign({}, init) : {};
            const reqMethod = String(opts.method || (resource && resource.method) || 'GET').toUpperCase();
            const urlStr = typeof resource === 'string' ? resource : (resource && resource.url ? resource.url : '');
            const isSameOrigin = !/^https?:/i.test(urlStr) || urlStr.startsWith(win.location.origin);
            if (isSameOrigin && reqMethod !== 'GET' && reqMethod !== 'HEAD' && reqMethod !== 'OPTIONS') {
                if (!opts.credentials) opts.credentials = 'same-origin';
                if (opts.headers instanceof Headers) {
                    const hdrs = getCsrfHeaders();
                    Object.keys(hdrs).forEach(k => {
                        if (!opts.headers.has(k)) opts.headers.set(k, hdrs[k]);
                    });
                } else {
                    opts.headers = getCsrfHeaders(opts.headers);
                }
            }
            return origFetch(resource, opts);
        };
        win.__eduFetchPatched = true;
    }

    win.EduUI = {
        isSoundEnabled,
        setSoundEnabled,
        toggleSound: function () {
            setSoundEnabled(!isSoundEnabled(), true);
            return isSoundEnabled();
        },
        playToggleSound,
        playMessageSound,
        playToastSound: playMessageSound,
        syncSoundIcons,
        getCsrfHeaders
    };
})(window, document);
