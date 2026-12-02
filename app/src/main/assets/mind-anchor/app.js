// Pure helpers & breathing schedules (testable in Node & WebView)
const BREATH_PATTERNS = {
    box: [
        { label: 'Breathe In...', seconds: 4, scale: 1.55 },
        { label: 'Hold gently...', seconds: 4, scale: 1.55 },
        { label: 'Breathe Out...', seconds: 4, scale: 1.0 },
        { label: 'Hold...', seconds: 4, scale: 1.0 }
    ],
    '478': [
        { label: 'Breathe In...', seconds: 4, scale: 1.6 },
        { label: 'Hold...', seconds: 7, scale: 1.6 },
        { label: 'Slow Exhale...', seconds: 8, scale: 1.0 }
    ]
};

function formatTimeLeft(seconds) {
    const safe = Math.max(0, Math.floor(seconds));
    const m = Math.floor(safe / 60).toString().padStart(2, '0');
    const s = (safe % 60).toString().padStart(2, '0');
    return `${m}:${s}`;
}

function escapeHtml(str) {
    return String(str || '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;');
}

function createWorryEntry(list, text, nowMs, displayDate) {
    const clean = (text || '').trim();
    if (!clean) return list;
    const next = Array.isArray(list) ? list.slice() : [];
    next.unshift({ id: nowMs, text: clean, date: displayDate });
    return next.slice(0, 50);
}

function removeWorryEntry(list, id) {
    return (Array.isArray(list) ? list : []).filter(w => w.id !== id);
}

// Browser / Android WebView runtime
if (typeof document !== 'undefined') {
    const timerDisplay = document.getElementById('timer-display');
    const timerToggleBtn = document.getElementById('timer-toggle-btn');
    const timerResetBtn = document.getElementById('timer-reset-btn');
    const timerMinutesInput = document.getElementById('timer-minutes-input');
    const soundChips = document.querySelectorAll('.sound-chip');

    const moodBtns = document.querySelectorAll('.mood-btn');
    const moodSelectedLabel = document.getElementById('mood-selected-label');

    const worryInput = document.getElementById('worry-input');
    const worrySaveBtn = document.getElementById('worry-save-btn');
    const worryListEl = document.getElementById('worry-list');

    const logInput = document.getElementById('log-input');
    const logSubmitBtn = document.getElementById('log-submit-btn');
    const anchorTimeline = document.getElementById('anchor-timeline');

    const journalText = document.getElementById('journal-text');
    const journalSaveBtn = document.getElementById('journal-save-btn');
    const journalTimeline = document.getElementById('journal-timeline');

    const groundingBtn = document.getElementById('grounding-btn');
    const groundingModal = document.getElementById('grounding-modal');
    const closeModalBtn = document.getElementById('close-modal-btn');
    const groundingText = document.getElementById('grounding-text');
    const breathingCircle = document.getElementById('breathing-circle');
    const breathingCountdown = document.getElementById('breathing-countdown');
    const breathModeBtns = document.querySelectorAll('.breath-mode-btn');

    let timerInterval = null;
    let isTimerRunning = false;
    let timeLeft = 25 * 60;

    // --- Android Bridge Helpers ---
    function readPref(key, fallback) {
        try {
            if (window.Android && typeof window.Android.getPreference === 'function') {
                const val = window.Android.getPreference(key, '');
                if (val && val.length > 0) return val;
            }
        } catch (e) {}
        return localStorage.getItem(key) || fallback;
    }

    function writePref(key, value) {
        try {
            localStorage.setItem(key, value);
            if (window.Android && typeof window.Android.savePreference === 'function') {
                window.Android.savePreference(key, value);
            }
        } catch (e) {}
    }

    function triggerHaptic() {
        try {
            if (window.Android && typeof window.Android.vibrateTick === 'function') {
                window.Android.vibrateTick();
            }
        } catch (e) {}
    }

    // --- Offline Web Audio Soundscapes ---
    let audioCtx = null;
    let activeAudioNodes = [];

    window.stopAmbientSound = function stopAmbientSound() {
        activeAudioNodes.forEach(node => {
            try {
                if (typeof node.stop === 'function') node.stop();
                node.disconnect();
            } catch (e) {}
        });
        activeAudioNodes = [];
    };

    function startAmbientSound(mode) {
        window.stopAmbientSound();
        if (mode === 'off') return;

        try {
            const AudioCtx = window.AudioContext || window.webkitAudioContext;
            if (!AudioCtx) return;
            if (!audioCtx) audioCtx = new AudioCtx();
            if (audioCtx.state === 'suspended') audioCtx.resume();

            const masterGain = audioCtx.createGain();
            masterGain.gain.value = 0.18;
            masterGain.connect(audioCtx.destination);
            activeAudioNodes.push(masterGain);

            if (mode === 'calm') {
                // Soft warm harmonic drone (A3 + E4 sine waves)
                [220, 329.63].forEach(freq => {
                    const osc = audioCtx.createOscillator();
                    const g = audioCtx.createGain();
                    osc.type = 'sine';
                    osc.frequency.value = freq;
                    g.gain.value = 0.25;
                    osc.connect(g);
                    g.connect(masterGain);
                    osc.start();
                    activeAudioNodes.push(osc, g);
                });
                return;
            }

            // Synthesize seamless 3-second noise buffer for Rain or Brown Noise
            const bufferSize = audioCtx.sampleRate * 3;
            const buffer = audioCtx.createBuffer(1, bufferSize, audioCtx.sampleRate);
            const data = buffer.getChannelData(0);
            let lastOut = 0.0;
            for (let i = 0; i < bufferSize; i++) {
                const white = Math.random() * 2 - 1;
                if (mode === 'brown') {
                    data[i] = (lastOut + (0.02 * white)) / 1.02;
                    lastOut = data[i];
                    data[i] *= 3.2;
                } else {
                    data[i] = white * 0.45;
                }
            }

            const noise = audioCtx.createBufferSource();
            noise.buffer = buffer;
            noise.loop = true;

            const filter = audioCtx.createBiquadFilter();
            filter.type = mode === 'brown' ? 'lowpass' : 'bandpass';
            filter.frequency.value = mode === 'brown' ? 320 : 900;

            noise.connect(filter);
            filter.connect(masterGain);
            noise.start();
            activeAudioNodes.push(noise, filter);
        } catch (e) {}
    }

    soundChips.forEach(chip => {
        chip.addEventListener('click', () => {
            soundChips.forEach(c => c.classList.remove('active'));
            chip.classList.add('active');
            startAmbientSound(chip.getAttribute('data-sound'));
        });
    });

    // --- Forgiving Focus Timer ---
    function getCustomMinutes() {
        const val = parseInt(timerMinutesInput.value, 10);
        return (isNaN(val) || val < 1) ? 25 : Math.min(val, 120);
    }

    function updateTimerDisplay() {
        timerDisplay.textContent = formatTimeLeft(timeLeft);
    }

    function toggleTimer() {
        if (isTimerRunning) {
            clearInterval(timerInterval);
            isTimerRunning = false;
            timerToggleBtn.textContent = 'Resume Session';
            timerToggleBtn.classList.replace('primary-btn', 'secondary-btn');
        } else {
            if (timerToggleBtn.textContent === 'Start Session') {
                timeLeft = getCustomMinutes() * 60;
                updateTimerDisplay();
            }
            isTimerRunning = true;
            timerToggleBtn.textContent = 'Pause Session';
            timerToggleBtn.classList.replace('secondary-btn', 'primary-btn');
            timerMinutesInput.disabled = true;
            timerInterval = setInterval(() => {
                if (timeLeft > 0) {
                    timeLeft--;
                    updateTimerDisplay();
                } else {
                    clearInterval(timerInterval);
                    isTimerRunning = false;
                    timerToggleBtn.textContent = 'Start Session';
                    timerToggleBtn.classList.replace('secondary-btn', 'primary-btn');
                    timerMinutesInput.disabled = false;
                    addLogEntry(`Completed a ${getCustomMinutes()}-minute focus session! 🎉`);
                }
            }, 1000);
        }
    }

    function resetTimer() {
        clearInterval(timerInterval);
        isTimerRunning = false;
        timeLeft = getCustomMinutes() * 60;
        updateTimerDisplay();
        timerToggleBtn.textContent = 'Start Session';
        timerToggleBtn.classList.replace('secondary-btn', 'primary-btn');
        timerMinutesInput.disabled = false;
    }

    timerMinutesInput.addEventListener('input', () => {
        if (!isTimerRunning) {
            timeLeft = getCustomMinutes() * 60;
            updateTimerDisplay();
        }
    });
    timerToggleBtn.addEventListener('click', toggleTimer);
    timerResetBtn.addEventListener('click', resetTimer);

    // --- Worry Box ---
    function loadWorries() {
        let worries = [];
        try {
            worries = JSON.parse(readPref('worry_box_list', '[]'));
        } catch (e) { worries = []; }
        worryListEl.innerHTML = '';
        if (!worries.length) {
            worryListEl.innerHTML = '<p style="font-size:0.85rem;color:#64748B;">Box is empty. Park anything stressing you right now.</p>';
            return;
        }
        worries.forEach(w => {
            const item = document.createElement('div');
            item.className = 'worry-item';
            item.innerHTML = `
                <div class="worry-body">
                    <div class="worry-text">${escapeHtml(w.text)}</div>
                    <div class="worry-date">Parked · ${escapeHtml(w.date)}</div>
                </div>
                <button class="release-btn" data-id="${w.id}">Release</button>
            `;
            item.querySelector('.release-btn').addEventListener('click', () => {
                const updated = removeWorryEntry(worries, w.id);
                writePref('worry_box_list', JSON.stringify(updated));
                loadWorries();
            });
            worryListEl.appendChild(item);
        });
    }

    function saveWorry() {
        const txt = worryInput.value.trim();
        if (!txt) return;
        let worries = [];
        try {
            worries = JSON.parse(readPref('worry_box_list', '[]'));
        } catch (e) { worries = []; }
        const dateStr = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
        const updated = createWorryEntry(worries, txt, Date.now(), dateStr);
        writePref('worry_box_list', JSON.stringify(updated));
        worryInput.value = '';
        loadWorries();
    }

    worrySaveBtn.addEventListener('click', saveWorry);
    worryInput.addEventListener('keypress', e => { if (e.key === 'Enter') saveWorry(); });

    // --- Anchor Log ---
    function loadLogs() {
        const logs = JSON.parse(localStorage.getItem('mindAnchorLogs') || '[]');
        anchorTimeline.innerHTML = '';
        logs.forEach(log => renderLogEntry(log));
    }

    function addLogEntry(text) {
        const trimmed = text.trim();
        if (!trimmed) return;
        const logs = JSON.parse(localStorage.getItem('mindAnchorLogs') || '[]');
        const newLog = {
            id: Date.now(),
            text: trimmed,
            timestamp: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
        };
        logs.unshift(newLog);
        if (logs.length > 50) logs.pop();
        localStorage.setItem('mindAnchorLogs', JSON.stringify(logs));
        renderLogEntry(newLog, true);
        logInput.value = '';
    }

    function deleteLogEntry(id) {
        let logs = JSON.parse(localStorage.getItem('mindAnchorLogs') || '[]');
        logs = logs.filter(log => log.id !== id);
        localStorage.setItem('mindAnchorLogs', JSON.stringify(logs));
        const el = document.getElementById(`log-${id}`);
        if (el) el.remove();
    }

    function renderLogEntry(log, isNew = false) {
        const div = document.createElement('div');
        div.className = 'log-item';
        div.id = `log-${log.id}`;
        div.innerHTML = `
            <div class="log-header">
                <div class="log-time">${escapeHtml(log.timestamp)}</div>
                <button class="log-delete-btn">🗑️</button>
            </div>
            <div class="log-text">${escapeHtml(log.text)}</div>
        `;
        div.querySelector('.log-delete-btn').addEventListener('click', () => deleteLogEntry(log.id));
        if (isNew) anchorTimeline.prepend(div);
        else anchorTimeline.appendChild(div);
    }

    logSubmitBtn.addEventListener('click', () => addLogEntry(logInput.value));
    logInput.addEventListener('keypress', e => { if (e.key === 'Enter') addLogEntry(logInput.value); });

    // --- Mood Check-in (Synced with Native Mood History) ---
    function loadMood() {
        const savedMood = readPref('mood', '');
        const savedLabel = readPref('mood_label', '');
        if (savedMood && savedMood !== '--') {
            moodBtns.forEach(btn => {
                if (btn.getAttribute('data-mood') === savedMood) btn.classList.add('selected');
            });
            if (savedLabel) {
                moodSelectedLabel.textContent = `You're feeling: ${savedMood} ${savedLabel}`;
                moodSelectedLabel.style.display = 'block';
            }
        }
    }

    moodBtns.forEach(btn => {
        btn.addEventListener('click', () => {
            const moodEmoji = btn.getAttribute('data-mood');
            const moodLabel = btn.getAttribute('data-label');

            moodBtns.forEach(b => b.classList.remove('selected'));
            btn.classList.add('selected');
            moodSelectedLabel.textContent = `You're feeling: ${moodEmoji} ${moodLabel}`;
            moodSelectedLabel.style.display = 'block';
            writePref('mood', moodEmoji);
            writePref('mood_label', moodLabel);
            try {
                if (window.Android && typeof window.Android.logMood === 'function') {
                    window.Android.logMood(moodEmoji, moodLabel);
                }
            } catch (e) {}
        });
    });

    // --- Thought Journal (Synced with Native saved_thoughts_list) ---
    function loadThoughts() {
        let thoughts = [];
        try {
            thoughts = JSON.parse(readPref('saved_thoughts_list', '[]'));
        } catch (e) { thoughts = []; }
        journalTimeline.innerHTML = '';
        thoughts.forEach(thought => renderThoughtEntry(thought));
    }

    function saveThought() {
        const text = journalText.value.trim();
        if (!text) return;
        let thoughts = [];
        try {
            thoughts = JSON.parse(readPref('saved_thoughts_list', '[]'));
        } catch (e) { thoughts = []; }
        const newThought = {
            id: Date.now(),
            text: text,
            type: 'thought',
            date: new Date().toLocaleString([], { dateStyle: 'short', timeStyle: 'short' })
        };
        thoughts.unshift(newThought);
        writePref('saved_thoughts_list', JSON.stringify(thoughts.slice(0, 100)));
        renderThoughtEntry(newThought, true);
        journalText.value = '';
    }

    function deleteThoughtEntry(id) {
        let thoughts = [];
        try {
            thoughts = JSON.parse(readPref('saved_thoughts_list', '[]'));
        } catch (e) { thoughts = []; }
        thoughts = thoughts.filter(t => t.id !== id);
        writePref('saved_thoughts_list', JSON.stringify(thoughts));
        const el = document.getElementById(`thought-${id}`);
        if (el) el.remove();
    }

    function renderThoughtEntry(thought, isNew = false) {
        const div = document.createElement('div');
        div.className = 'thought-card';
        div.id = `thought-${thought.id}`;
        const dateStr = thought.date || thought.timestamp || '';
        div.innerHTML = `
            <div class="thought-header">
                <span>${escapeHtml(dateStr)}</span>
                <button class="log-delete-btn">🗑️</button>
            </div>
            <div class="log-text">${escapeHtml(thought.text).replace(/\n/g, '<br>')}</div>
        `;
        div.querySelector('.log-delete-btn').addEventListener('click', () => deleteThoughtEntry(thought.id));
        if (isNew) journalTimeline.prepend(div);
        else journalTimeline.appendChild(div);
    }

    journalSaveBtn.addEventListener('click', saveThought);

    // --- Animated Guided Breathing Pacer ---
    let currentPatternKey = 'box';
    let breathingTimer = null;

    function runBreathingCycle(stepIdx = 0) {
        clearInterval(breathingTimer);
        const steps = BREATH_PATTERNS[currentPatternKey] || BREATH_PATTERNS.box;
        const step = steps[stepIdx % steps.length];
        let remaining = step.seconds;

        groundingText.textContent = step.label;
        breathingCountdown.textContent = String(remaining);
        breathingCircle.style.transitionDuration = `${step.seconds}s`;
        breathingCircle.style.transform = `scale(${step.scale})`;
        triggerHaptic();

        breathingTimer = setInterval(() => {
            remaining--;
            if (remaining <= 0) {
                runBreathingCycle((stepIdx + 1) % steps.length);
            } else {
                breathingCountdown.textContent = String(remaining);
            }
        }, 1000);
    }

    window.openGrounding = function openGrounding() {
        if (isTimerRunning) toggleTimer();
        groundingModal.classList.remove('hidden');
        // Small tick so initial transform transition triggers smoothly
        breathingCircle.style.transitionDuration = '0.1s';
        breathingCircle.style.transform = 'scale(1)';
        setTimeout(() => runBreathingCycle(0), 60);
    };

    function closeGrounding() {
        clearInterval(breathingTimer);
        groundingModal.classList.add('hidden');
    }

    breathModeBtns.forEach(btn => {
        btn.addEventListener('click', () => {
            breathModeBtns.forEach(b => b.classList.remove('active'));
            btn.classList.add('active');
            currentPatternKey = btn.getAttribute('data-pattern');
            runBreathingCycle(0);
        });
    });

    groundingBtn.addEventListener('click', window.openGrounding);
    closeModalBtn.addEventListener('click', closeGrounding);

    // Initialize
    updateTimerDisplay();
    loadWorries();
    loadLogs();
    loadThoughts();
    loadMood();
}

if (typeof module !== 'undefined' && module.exports) {
    module.exports = {
        BREATH_PATTERNS,
        formatTimeLeft,
        escapeHtml,
        createWorryEntry,
        removeWorryEntry
    };
}
