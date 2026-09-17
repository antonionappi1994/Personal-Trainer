/* ==========================================================================
   MOSQUITO INVASION — browser game mobile in stile "survivors"
   Nessuna dipendenza: canvas 2D + DOM per l'interfaccia.
   ========================================================================== */
'use strict';
(() => {
  // ------------------------------------------------------------------ utils
  const TAU = Math.PI * 2;
  const rand = (a = 1, b) => (b === undefined ? Math.random() * a : a + Math.random() * (b - a));
  const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
  const lerp = (a, b, t) => a + (b - a) * t;
  const dist2 = (ax, ay, bx, by) => { const dx = ax - bx, dy = ay - by; return dx * dx + dy * dy; };
  const pick = (arr) => arr[(Math.random() * arr.length) | 0];
  const angleDiff = (a, b) => { let d = (a - b) % TAU; if (d > Math.PI) d -= TAU; if (d < -Math.PI) d += TAU; return d; };
  const pad2 = (n) => (n < 10 ? '0' + n : '' + n);
  const fmtTime = (s) => { s = Math.floor(s); return pad2(Math.floor(s / 60)) + ':' + pad2(s % 60); };
  const $ = (id) => document.getElementById(id);
  const shuffle = (a) => { for (let i = a.length - 1; i > 0; i--) { const j = (Math.random() * (i + 1)) | 0; [a[i], a[j]] = [a[j], a[i]]; } return a; };
  function roundRect(g, x, y, w, h, r) {
    g.beginPath(); g.moveTo(x + r, y); g.lineTo(x + w - r, y); g.quadraticCurveTo(x + w, y, x + w, y + r);
    g.lineTo(x + w, y + h - r); g.quadraticCurveTo(x + w, y + h, x + w - r, y + h); g.lineTo(x + r, y + h);
    g.quadraticCurveTo(x, y + h, x, y + h - r); g.lineTo(x, y + r); g.quadraticCurveTo(x, y, x + r, y); g.closePath();
  }

  const STORE_KEY = 'mosquito-invasion';
  const store = (() => { try { return JSON.parse(localStorage.getItem(STORE_KEY)) || {}; } catch { return {}; } })();
  const saveStore = () => { try { localStorage.setItem(STORE_KEY, JSON.stringify(store)); } catch { /* storage non disponibile */ } };

  // ------------------------------------------------------------------ audio
  const Sfx = (() => {
    let ctx = null, master = null, buzzGain = null, lastHit = 0;
    let muted = !!store.muted;
    function init() {
      if (ctx) { if (ctx.state === 'suspended') ctx.resume(); return; }
      const AC = window.AudioContext || window.webkitAudioContext;
      if (!AC) return;
      ctx = new AC();
      master = ctx.createGain(); master.gain.value = muted ? 0 : 1; master.connect(ctx.destination);
      // ronzio di sottofondo: cresce con il numero di zanzare
      buzzGain = ctx.createGain(); buzzGain.gain.value = 0; buzzGain.connect(master);
      const buzz = ctx.createOscillator(); buzz.type = 'sawtooth'; buzz.frequency.value = 430;
      const lfo = ctx.createOscillator(); lfo.frequency.value = 6.5;
      const lfoGain = ctx.createGain(); lfoGain.gain.value = 28;
      lfo.connect(lfoGain); lfoGain.connect(buzz.frequency); lfo.start();
      const filt = ctx.createBiquadFilter(); filt.type = 'lowpass'; filt.frequency.value = 1100;
      buzz.connect(filt); filt.connect(buzzGain); buzz.start();
    }
    function tone(freq, dur, type = 'square', vol = 0.15, slideTo = 0, delay = 0) {
      if (!ctx || muted) return;
      const t0 = ctx.currentTime + delay;
      const o = ctx.createOscillator(), g = ctx.createGain();
      o.type = type; o.frequency.setValueAtTime(freq, t0);
      if (slideTo) o.frequency.exponentialRampToValueAtTime(slideTo, t0 + dur);
      g.gain.setValueAtTime(vol, t0); g.gain.exponentialRampToValueAtTime(0.001, t0 + dur);
      o.connect(g); g.connect(master); o.start(t0); o.stop(t0 + dur + 0.02);
    }
    return {
      init,
      get muted() { return muted; },
      toggle() { muted = !muted; store.muted = muted; saveStore(); if (master) master.gain.value = muted ? 0 : 1; return muted; },
      setBuzz(level) { if (buzzGain) buzzGain.gain.setTargetAtTime(muted ? 0 : level, ctx.currentTime, 0.4); },
      hit() { const n = performance.now(); if (n - lastHit < 60) return; lastHit = n; tone(200, 0.05, 'square', 0.05, 90); },
      splat() { tone(95, 0.12, 'sawtooth', 0.07, 40); },
      pickup() { tone(880, 0.07, 'sine', 0.05, 1400); },
      heal() { [660, 880, 1100].forEach((f, i) => tone(f, 0.12, 'sine', 0.08, 0, i * 0.07)); },
      hurt() { tone(150, 0.25, 'sawtooth', 0.18, 55); if (navigator.vibrate) navigator.vibrate(40); },
      zap() { tone(1400, 0.12, 'sawtooth', 0.07, 250); },
      pulse() { tone(260, 0.45, 'sine', 0.12, 1300); },
      swat() { tone(420, 0.05, 'triangle', 0.07, 180); },
      spray() { tone(2200, 0.3, 'sawtooth', 0.02, 900); },
      throwc() { tone(500, 0.15, 'triangle', 0.05, 900); },
      levelup() { [523, 659, 784, 1047].forEach((f, i) => tone(f, 0.18, 'square', 0.09, 0, i * 0.09)); },
      boss() { [110, 98, 110, 82].forEach((f, i) => tone(f, 0.4, 'sawtooth', 0.14, 0, i * 0.3)); },
      wave() { [330, 440].forEach((f, i) => tone(f, 0.2, 'square', 0.08, 0, i * 0.15)); },
      gameover() { [392, 349, 311, 262].forEach((f, i) => tone(f, 0.45, 'triangle', 0.14, 0, i * 0.35)); },
    };
  })();

  // ------------------------------------------------------------------ canvas
  const canvas = $('game');
  const ctx = canvas.getContext('2d', { alpha: false });
  const view = { w: 0, h: 0, scale: 1, dpr: 1 };
  function resize() {
    view.w = window.innerWidth; view.h = window.innerHeight;
    view.dpr = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.round(view.w * view.dpr); canvas.height = Math.round(view.h * view.dpr);
    canvas.style.width = view.w + 'px'; canvas.style.height = view.h + 'px';
    // il lato corto dello schermo mostra sempre ~480 unità di mondo
    view.scale = clamp(Math.min(view.w, view.h) / 460, 0.8, 1.8);
  }
  window.addEventListener('resize', resize);
  if (window.visualViewport) window.visualViewport.addEventListener('resize', resize);
  resize();

  // ------------------------------------------------------------------ input
  const Input = (() => {
    const keys = new Set();
    const stick = { active: false, id: null, ox: 0, oy: 0, x: 0, y: 0, R: 56 };
    let dx = 0, dy = 0;
    window.addEventListener('keydown', (e) => {
      if (e.code === 'Escape' || e.code === 'KeyP') { Game.togglePause(); return; }
      keys.add(e.code);
      if (e.code.startsWith('Arrow') || e.code === 'Space') e.preventDefault();
    });
    window.addEventListener('keyup', (e) => keys.delete(e.code));
    window.addEventListener('blur', () => keys.clear());
    canvas.addEventListener('pointerdown', (e) => {
      if (stick.active) return;
      stick.active = true; stick.id = e.pointerId;
      stick.ox = stick.x = e.clientX; stick.oy = stick.y = e.clientY;
      try { canvas.setPointerCapture(e.pointerId); } catch { /* non supportato */ }
      e.preventDefault();
    });
    canvas.addEventListener('pointermove', (e) => {
      if (!stick.active || e.pointerId !== stick.id) return;
      stick.x = e.clientX; stick.y = e.clientY;
    });
    const end = (e) => { if (e.pointerId === stick.id) { stick.active = false; stick.id = null; } };
    canvas.addEventListener('pointerup', end);
    canvas.addEventListener('pointercancel', end);
    canvas.addEventListener('contextmenu', (e) => e.preventDefault());
    document.addEventListener('touchmove', (e) => { if (e.target === canvas) e.preventDefault(); }, { passive: false });
    function update() {
      let x = 0, y = 0;
      if (keys.has('KeyD') || keys.has('ArrowRight')) x += 1;
      if (keys.has('KeyA') || keys.has('ArrowLeft')) x -= 1;
      if (keys.has('KeyS') || keys.has('ArrowDown')) y += 1;
      if (keys.has('KeyW') || keys.has('ArrowUp')) y -= 1;
      if (x || y) { const l = Math.hypot(x, y); x /= l; y /= l; }
      else if (stick.active) {
        const vx = stick.x - stick.ox, vy = stick.y - stick.oy;
        const l = Math.hypot(vx, vy);
        if (l > 6) { const m = Math.min(l, stick.R) / stick.R; x = (vx / l) * m; y = (vy / l) * m; }
      }
      dx = x; dy = y;
    }
    return { update, stick, get dx() { return dx; }, get dy() { return dy; }, reset() { keys.clear(); stick.active = false; stick.id = null; dx = dy = 0; } };
  })();

  // ------------------------------------------------------------------ sprite procedurali
  const Sprites = (() => {
    const cache = new Map();
    function make(w, h, draw) {
      const c = document.createElement('canvas');
      const s = 2; c.width = w * s; c.height = h * s;
      const g = c.getContext('2d'); g.scale(s, s); draw(g);
      c.w = w; c.h = h; return c;
    }
    function mosquito(def, frame) {
      const key = def.id + frame;
      if (cache.has(key)) return cache.get(key);
      const R = def.r, size = R * 3.4;
      const c = make(size, size, (g) => {
        g.translate(size / 2, size / 2); g.scale(R / 10, R / 10);
        g.lineCap = 'round';
        // zampe
        g.strokeStyle = '#151515'; g.lineWidth = 0.8;
        [[3, -9, 2], [-1, -10, -2], [-5, -8, -4], [3, 9, 2], [-1, 10, -2], [-5, 8, -4]].forEach(([ex, ey, mx]) => {
          g.beginPath(); g.moveTo(0, 0); g.quadraticCurveTo(mx, ey * 0.5, ex, ey); g.stroke();
        });
        // addome
        g.fillStyle = def.color; g.beginPath(); g.ellipse(-5.5, 0, 6.5, 2.7, 0, 0, TAU); g.fill();
        if (def.stripes) { g.fillStyle = 'rgba(255,255,255,0.75)'; for (let i = 0; i < 3; i++) g.fillRect(-9.5 + i * 3, -2.3, 1.1, 4.6); }
        // torace e testa
        g.fillStyle = def.color2 || def.color;
        g.beginPath(); g.arc(0, 0, 3.2, 0, TAU); g.fill();
        g.beginPath(); g.arc(4.6, 0, 2.4, 0, TAU); g.fill();
        g.fillStyle = '#ff2d2d'; g.beginPath(); g.arc(5.3, -1.2, 0.85, 0, TAU); g.arc(5.3, 1.2, 0.85, 0, TAU); g.fill();
        // proboscide
        g.strokeStyle = '#151515'; g.lineWidth = 0.9; g.beginPath(); g.moveTo(6.6, 0); g.lineTo(12.5, 0); g.stroke();
        // ali (2 frame di battito)
        const a = frame === 0 ? 0.5 : 1.05;
        g.fillStyle = 'rgba(220,235,255,0.38)'; g.strokeStyle = 'rgba(255,255,255,0.6)'; g.lineWidth = 0.5;
        for (const s of [-1, 1]) {
          g.save(); g.rotate(Math.PI + s * a);
          g.beginPath(); g.ellipse(5.5, 0, 6.5, 2.2, 0, 0, TAU); g.fill(); g.stroke();
          g.restore();
        }
        if (def.crown) {
          g.fillStyle = '#ffd60a';
          g.beginPath(); g.moveTo(2.6, -2.8); g.lineTo(3.4, -6); g.lineTo(4.6, -3.6); g.lineTo(5.8, -6); g.lineTo(6.6, -2.8); g.closePath(); g.fill();
        }
      });
      cache.set(key, c); return c;
    }
    function player() {
      if (cache.has('player')) return cache.get('player');
      const w = 36, h = 44;
      const c = make(w, h, (g) => {
        g.translate(w / 2, h / 2);
        g.fillStyle = '#2b2d42'; g.fillRect(-7, 8, 5, 10); g.fillRect(2, 8, 5, 10);           // gambe
        g.fillStyle = '#111'; g.fillRect(-8, 16, 7, 4); g.fillRect(1, 16, 7, 4);              // scarpe
        g.fillStyle = '#2ec4b6'; roundRect(g, -9, -6, 18, 16, 4); g.fill();                  // maglietta
        g.fillStyle = '#f1c27d'; g.fillRect(-13, -4, 4, 10); g.fillRect(9, -4, 4, 10);       // braccia
        g.beginPath(); g.arc(0, -13, 8, 0, TAU); g.fill();                                   // testa
        g.fillStyle = '#4a2c2a'; g.beginPath(); g.arc(0, -14, 8.2, Math.PI, TAU); g.fill(); g.fillRect(-8.2, -14, 16.4, 2.5); // capelli
        g.fillStyle = '#111'; g.fillRect(2, -13, 2, 3); g.fillRect(-4, -13, 2, 3);           // occhi
        g.fillStyle = '#c0392b'; g.fillRect(-2, -8, 4, 1.4);                                  // bocca
      });
      cache.set('player', c); return c;
    }
    function gem(color) {
      const key = 'gem' + color;
      if (cache.has(key)) return cache.get(key);
      const w = 14, h = 18;
      const c = make(w, h, (g) => {
        g.translate(w / 2, h / 2);
        g.fillStyle = color; g.beginPath(); g.moveTo(0, -8); g.lineTo(6, 0); g.lineTo(0, 8); g.lineTo(-6, 0); g.closePath(); g.fill();
        g.fillStyle = 'rgba(255,255,255,0.55)'; g.beginPath(); g.moveTo(0, -8); g.lineTo(6, 0); g.lineTo(0, 0); g.closePath(); g.fill();
        g.strokeStyle = 'rgba(0,0,0,0.35)'; g.lineWidth = 1; g.beginPath(); g.moveTo(0, -8); g.lineTo(6, 0); g.lineTo(0, 8); g.lineTo(-6, 0); g.closePath(); g.stroke();
      });
      cache.set(key, c); return c;
    }
    function grassPattern() {
      if (cache.has('grass')) return cache.get('grass');
      const S = 512;
      const c = document.createElement('canvas'); c.width = S; c.height = S;
      const g = c.getContext('2d');
      g.fillStyle = '#12301b'; g.fillRect(0, 0, S, S);
      // chiazze d'erba disegnate anche oltre i bordi (con offset) così il tile è senza cuciture
      const wrap = (fn) => { for (const ox of [-S, 0, S]) for (const oy of [-S, 0, S]) { g.save(); g.translate(ox, oy); fn(); g.restore(); } };
      for (let i = 0; i < 40; i++) {
        const x = rand(S), y = rand(S), rx = rand(14, 48), ry = rand(8, 30), rot = rand(TAU);
        g.fillStyle = `rgba(${(rand(8, 36)) | 0},${(rand(55, 95)) | 0},${(rand(18, 45)) | 0},0.22)`;
        wrap(() => { g.beginPath(); g.ellipse(x, y, rx, ry, rot, 0, TAU); g.fill(); });
      }
      g.strokeStyle = 'rgba(95,165,85,0.32)'; g.lineWidth = 1.2; g.lineCap = 'round';
      for (let i = 0; i < 1100; i++) {
        const x = rand(S), y = rand(S), h = rand(4, 10), t = rand(-3, 3);
        g.beginPath(); g.moveTo(x, y); g.quadraticCurveTo(x + t, y - h / 2, x + t * 1.5, y - h); g.stroke();
      }
      for (let i = 0; i < 14; i++) {
        const x = rand(20, S - 20), y = rand(20, S - 20);
        g.fillStyle = pick(['#e9c46a', '#f4a261', '#e76f51', '#e0aaff', '#ffffff']);
        for (let k = 0; k < 5; k++) { g.beginPath(); g.arc(x + Math.cos(k / 5 * TAU) * 2.4, y + Math.sin(k / 5 * TAU) * 2.4, 1.5, 0, TAU); g.fill(); }
        g.fillStyle = '#fff3b0'; g.beginPath(); g.arc(x, y, 1.2, 0, TAU); g.fill();
      }
      // qualche sasso
      for (let i = 0; i < 5; i++) {
        const x = rand(20, S - 20), y = rand(20, S - 20);
        g.fillStyle = 'rgba(120,130,120,0.35)'; g.beginPath(); g.ellipse(x, y, rand(3, 6), rand(2, 4), rand(TAU), 0, TAU); g.fill();
      }
      const p = ctx.createPattern(c, 'repeat');
      cache.set('grass', p); return p;
    }
    return { mosquito, player, gem, grassPattern };
  })();

  // ------------------------------------------------------------------ definizioni nemici
  const ENEMIES = {
    comune:    { id: 'comune',    name: 'Zanzara comune', r: 11, hp: 10,  speed: 62,  dmg: 3,  xp: 1,  color: '#5b5f6b', color2: '#3f424b', minT: 0,   w: 10 },
    tigre:     { id: 'tigre',     name: 'Zanzara tigre',  r: 10, hp: 8,   speed: 118, dmg: 4,  xp: 2,  color: '#202020', color2: '#0f0f0f', stripes: true, minT: 55, w: 6 },
    sciame:    { id: 'sciame',    name: 'Sciame',         r: 8,  hp: 4,   speed: 135, dmg: 3,  xp: 1,  color: '#8d99ae', color2: '#6c757d', minT: 95,  w: 3, group: 6 },
    zanzarone: { id: 'zanzarone', name: 'Zanzarone',      r: 17, hp: 55,  speed: 42,  dmg: 10, xp: 5,  color: '#6d3b1f', color2: '#4a2812', minT: 150, w: 3, knockRes: 0.5 },
    anofele:   { id: 'anofele',   name: 'Anofele',        r: 13, hp: 130, speed: 72,  dmg: 14, xp: 12, color: '#7b2cbf', color2: '#5a189a', minT: 300, w: 2, knockRes: 0.6 },
    regina:    { id: 'regina',    name: 'Zanzara Regina', r: 38, hp: 900, speed: 52,  dmg: 25, xp: 0,  color: '#9d0208', color2: '#6a040f', crown: true, boss: true, knockRes: 0.95, minT: 0, w: 0 },
  };

  // ------------------------------------------------------------------ armi
  const WEAPONS = {
    paletta: {
      id: 'paletta', name: 'Paletta', icon: '🏓', color: '#f4b942',
      desc: 'Schiaccia le zanzare davanti a te',
      base: { dmg: 12, cd: 1.1, range: 85, arc: 1.9, knock: 170, back: false },
      upgrades: [
        { text: '<b>+5</b> danno', apply: (s) => { s.dmg += 5; } },
        { text: 'Colpisce <b>anche alle spalle</b>', apply: (s) => { s.back = true; } },
        { text: '<b>+25%</b> area', apply: (s) => { s.range *= 1.25; s.arc *= 1.1; } },
        { text: '<b>-20%</b> ricarica', apply: (s) => { s.cd *= 0.8; } },
        { text: '<b>+8</b> danno, <b>+20%</b> area', apply: (s) => { s.dmg += 8; s.range *= 1.2; } },
      ],
    },
    spray: {
      id: 'spray', name: 'Spray insetticida', icon: '🧴', color: '#80ed99',
      desc: 'Nube tossica a cono che rallenta le zanzare',
      base: { dps: 16, cd: 3.2, dur: 1.2, range: 150, arc: 0.9 },
      upgrades: [
        { text: '<b>+6</b> danno al secondo', apply: (s) => { s.dps += 6; } },
        { text: '<b>+30%</b> portata', apply: (s) => { s.range *= 1.3; } },
        { text: '<b>+0.6s</b> durata', apply: (s) => { s.dur += 0.6; } },
        { text: '<b>-25%</b> ricarica', apply: (s) => { s.cd *= 0.75; } },
        { text: '<b>+12</b> danno/s, <b>+25%</b> ampiezza', apply: (s) => { s.dps += 12; s.arc *= 1.25; } },
      ],
    },
    zampirone: {
      id: 'zampirone', name: 'Zampirone', icon: '🌀', color: '#b5e48c',
      desc: 'Aura di fumo che danneggia chi si avvicina',
      base: { dmg: 4, tick: 0.5, range: 72 },
      upgrades: [
        { text: '<b>+2</b> danno', apply: (s) => { s.dmg += 2; } },
        { text: '<b>+20%</b> raggio', apply: (s) => { s.range *= 1.2; } },
        { text: '<b>+3</b> danno', apply: (s) => { s.dmg += 3; } },
        { text: 'Brucia <b>più velocemente</b>', apply: (s) => { s.tick *= 0.7; } },
        { text: '<b>+5</b> danno, <b>+25%</b> raggio', apply: (s) => { s.dmg += 5; s.range *= 1.25; } },
      ],
    },
    racchetta: {
      id: 'racchetta', name: 'Racchetta elettrica', icon: '⚡', color: '#9ef0ff',
      desc: 'Fulmina la zanzara più vicina, a catena',
      base: { dmg: 18, cd: 1.6, range: 220, chains: 2, chainRange: 110 },
      upgrades: [
        { text: '<b>+1</b> rimbalzo', apply: (s) => { s.chains += 1; } },
        { text: '<b>+8</b> danno', apply: (s) => { s.dmg += 8; } },
        { text: '<b>-25%</b> ricarica', apply: (s) => { s.cd *= 0.75; } },
        { text: '<b>+2</b> rimbalzi', apply: (s) => { s.chains += 2; } },
        { text: '<b>+15</b> danno, <b>+30%</b> portata', apply: (s) => { s.dmg += 15; s.range *= 1.3; s.chainRange *= 1.3; } },
      ],
    },
    citronella: {
      id: 'citronella', name: 'Candela alla citronella', icon: '🕯️', color: '#ffb703',
      desc: 'Lancia candele che bruciano una zona',
      base: { dps: 14, cd: 2.8, count: 1, radius: 55, dur: 3 },
      upgrades: [
        { text: '<b>+1</b> candela', apply: (s) => { s.count += 1; } },
        { text: '<b>+30%</b> raggio', apply: (s) => { s.radius *= 1.3; } },
        { text: '<b>+8</b> danno al secondo', apply: (s) => { s.dps += 8; } },
        { text: '<b>+1</b> candela', apply: (s) => { s.count += 1; } },
        { text: '<b>+1.5s</b> durata, <b>+10</b> danno/s', apply: (s) => { s.dur += 1.5; s.dps += 10; } },
      ],
    },
    zanzariera: {
      id: 'zanzariera', name: 'Zanzariera', icon: '🕸️', color: '#ffffff',
      desc: 'Reti che orbitano intorno a te',
      base: { dmg: 10, count: 2, orbit: 62, speed: 2.4, r: 15 },
      upgrades: [
        { text: '<b>+1</b> rete', apply: (s) => { s.count += 1; } },
        { text: '<b>+5</b> danno', apply: (s) => { s.dmg += 5; } },
        { text: '<b>+1</b> rete, orbita <b>più larga</b>', apply: (s) => { s.count += 1; s.orbit *= 1.2; } },
        { text: '<b>+6</b> danno, <b>+30%</b> velocità', apply: (s) => { s.dmg += 6; s.speed *= 1.3; } },
        { text: '<b>+2</b> reti, <b>+8</b> danno', apply: (s) => { s.count += 2; s.dmg += 8; } },
      ],
    },
    ultrasuoni: {
      id: 'ultrasuoni', name: 'Repellente a ultrasuoni', icon: '📡', color: '#a0dcff',
      desc: 'Onda che respinge tutte le zanzare vicine',
      base: { dmg: 15, cd: 4, range: 140, knock: 450 },
      upgrades: [
        { text: '<b>+10</b> danno', apply: (s) => { s.dmg += 10; } },
        { text: '<b>+25%</b> raggio', apply: (s) => { s.range *= 1.25; } },
        { text: '<b>-25%</b> ricarica', apply: (s) => { s.cd *= 0.75; } },
        { text: '<b>+15</b> danno', apply: (s) => { s.dmg += 15; } },
        { text: '<b>+40%</b> raggio, <b>+20</b> danno', apply: (s) => { s.range *= 1.4; s.dmg += 20; } },
      ],
    },
  };

  const PASSIVES = {
    scarpe:      { id: 'scarpe',      name: 'Scarpe da corsa',   icon: '👟', desc: '<b>+12%</b> velocità',            max: 5, apply: (p) => { p.speedMult += 0.12; } },
    vitamine:    { id: 'vitamine',    name: 'Vitamine',          icon: '💊', desc: '<b>+20</b> HP massimi (e cura)',  max: 5, apply: (p) => { p.maxHp += 20; p.hp += 20; } },
    crema:       { id: 'crema',       name: 'Crema repellente',  icon: '🧪', desc: '<b>+1</b> armatura',              max: 5, apply: (p) => { p.armor += 1; } },
    calamita:    { id: 'calamita',    name: 'Calamita',          icon: '🧲', desc: '<b>+35%</b> raggio raccolta',     max: 5, apply: (p) => { p.magnet *= 1.35; } },
    caffe:       { id: 'caffe',       name: 'Caffè',             icon: '☕', desc: '<b>-8%</b> ricarica armi',        max: 5, apply: (p) => { p.cdMult *= 0.92; } },
    proteine:    { id: 'proteine',    name: 'Barretta proteica', icon: '🍫', desc: '<b>+12%</b> danno',               max: 5, apply: (p) => { p.dmgMult += 0.12; } },
    cerotto:     { id: 'cerotto',     name: 'Kit pronto soccorso', icon: '🩹', desc: '<b>+0.6</b> HP/s rigenerazione', max: 5, apply: (p) => { p.regen += 0.6; } },
    ventilatore: { id: 'ventilatore', name: 'Ventilatore',       icon: '🌬️', desc: '<b>+10%</b> area delle armi',     max: 5, apply: (p) => { p.areaMult += 0.1; } },
  };
  const MAX_WEAPONS = 5, MAX_PASSIVES = 5;
  const MAX_ENEMIES = 320;

  // ------------------------------------------------------------------ griglia spaziale
  class Grid {
    constructor(cell) { this.cell = cell; this.map = new Map(); }
    clear() { this.map.clear(); }
    insert(e) {
      const k = Math.floor(e.x / this.cell) * 65536 + Math.floor(e.y / this.cell);
      let a = this.map.get(k); if (!a) { a = []; this.map.set(k, a); } a.push(e);
    }
    /** chiama cb per ogni entità nelle celle che coprono il cerchio; cb può restituire true per interrompere */
    query(x, y, r, cb) {
      const c = this.cell;
      const x0 = Math.floor((x - r) / c), x1 = Math.floor((x + r) / c);
      const y0 = Math.floor((y - r) / c), y1 = Math.floor((y + r) / c);
      for (let cx = x0; cx <= x1; cx++) for (let cy = y0; cy <= y1; cy++) {
        const a = this.map.get(cx * 65536 + cy); if (!a) continue;
        for (let i = 0; i < a.length; i++) if (cb(a[i]) === true) return;
      }
    }
  }

  // ------------------------------------------------------------------ stato di gioco
  let state = 'menu';
  let time = 0, player, enemies, gems, pickups, particles, floaters, effects, zones, projectiles;
  const grid = new Grid(80), cam = { x: 0, y: 0 };
  let director, pendingLevels = 0, ambient = [];

  function resetWorld() {
    time = 0; pendingLevels = 0;
    player = {
      x: 0, y: 0, r: 13, hp: 100, maxHp: 100, baseSpeed: 150, speedMult: 1,
      armor: 0, magnet: 60, cdMult: 1, dmgMult: 1, areaMult: 1, regen: 0,
      level: 1, xp: 0, xpNext: xpFor(1), kills: 0, facing: 0, moving: false, anim: 0,
      hitFlash: 0, invuln: 0, weapons: [], passives: {},
    };
    enemies = []; gems = []; pickups = []; particles = []; floaters = []; effects = []; zones = []; projectiles = [];
    cam.x = 0; cam.y = 0;
    director = { spawnTimer: 1.5, waveTimer: 60, waveNo: 0, bossTimer: 180, bossNo: 0 };
    addWeapon('paletta');
  }
  const xpFor = (level) => Math.floor(8 + level * 6 + level * level * 0.9);

  function addWeapon(id) {
    const w = { id, def: WEAPONS[id], level: 1, stats: null, cd: 0.4, tick: 0, active: 0, spin: rand(TAU), angle: 0 };
    recompute(w); player.weapons.push(w); return w;
  }
  function recompute(w) {
    const s = Object.assign({}, w.def.base);
    for (let i = 0; i < w.level - 1; i++) w.def.upgrades[i].apply(s);
    w.stats = s;
  }

  // ------------------------------------------------------------------ helpers di combattimento
  function nearestEnemy(x, y, range, filter) {
    let best = null, bd = range * range;
    grid.query(x, y, range, (e) => {
      if (e.dead || (filter && !filter(e))) return;
      const d = dist2(x, y, e.x, e.y); if (d < bd) { bd = d; best = e; }
    });
    return best;
  }
  function randomEnemyNear(x, y, range) {
    const c = [];
    grid.query(x, y, range, (e) => { if (!e.dead && dist2(x, y, e.x, e.y) < range * range) c.push(e); return c.length >= 40; });
    return c.length ? pick(c) : null;
  }
  function aimAngle(range) {
    const e = nearestEnemy(player.x, player.y, range);
    return e ? Math.atan2(e.y - player.y, e.x - player.x) : player.facing;
  }
  function damageEnemy(e, dmg, kx = 0, ky = 0, def = null, quiet = false) {
    if (e.dead) return;
    dmg = Math.max(1, Math.round(dmg * player.dmgMult * (0.9 + Math.random() * 0.2)));
    e.hp -= dmg; e.flash = 0.12;
    const res = 1 - (e.def.knockRes || 0); e.kx += kx * res; e.ky += ky * res;
    if (!quiet && floaters.length < 50) floaters.push({ x: e.x + rand(-6, 6), y: e.y - e.r, text: dmg, t: 0.6, color: def ? def.color : '#fff', size: 12 });
    if (!quiet) Sfx.hit();
    if (e.hp <= 0) killEnemy(e);
  }
  function killEnemy(e) {
    e.dead = true; player.kills++;
    if (e.def.boss) {
      gems.push({ x: e.x, y: e.y, value: Math.max(player.xpNext - player.xp, 40), big: true, vx: 0, vy: 0 });
      pickups.push({ x: e.x + 40, y: e.y, type: 'heart' });
      pickups.push({ x: e.x - 40, y: e.y, type: 'heart' });
      showWave('REGINA SCONFITTA!');
    } else {
      addGem(e.x, e.y, e.xp);
      if (Math.random() < 0.015) pickups.push({ x: e.x, y: e.y, type: 'heart' });
    }
    const n = e.def.boss ? 40 : 4;
    for (let i = 0; i < n; i++) particles.push({ x: e.x, y: e.y, vx: rand(-100, 100), vy: rand(-100, 100), t: rand(0.25, 0.55), r: rand(1.5, 3.5), color: '#7a1f1f', drag: 4 });
    Sfx.splat();
  }
  function addGem(x, y, value) {
    if (gems.length >= 300) { const g = gems[(Math.random() * gems.length) | 0]; g.value += value; return; }
    gems.push({ x: x + rand(-6, 6), y: y + rand(-6, 6), value, vx: 0, vy: 0 });
  }
  function hurtPlayer(dmg) {
    if (player.invuln > 0) return;
    dmg = Math.max(1, Math.round(dmg - player.armor));
    player.hp -= dmg; player.invuln = 0.25; player.hitFlash = 0.3;
    floaters.push({ x: player.x, y: player.y - 24, text: '-' + dmg, t: 0.7, color: '#ff4d6d', size: 14 });
    Sfx.hurt();
    if (player.hp <= 0) { player.hp = 0; Game.gameOver(); }
  }
  function healPlayer(v) {
    player.hp = Math.min(player.maxHp, player.hp + v);
    floaters.push({ x: player.x, y: player.y - 24, text: '+' + Math.round(v), t: 0.8, color: '#80ed99', size: 14 });
    Sfx.heal();
  }

  // ------------------------------------------------------------------ logica delle armi
  const WeaponLogic = {
    paletta: {
      update(w, dt) {
        w.cd -= dt; if (w.cd > 0) return;
        const s = w.stats; w.cd = s.cd * player.cdMult;
        const range = s.range * player.areaMult;
        const a = aimAngle(range * 1.4);
        swing(a); if (s.back) swing(a + Math.PI);
        Sfx.swat();
        function swing(angle) {
          grid.query(player.x, player.y, range, (e) => {
            if (e.dead) return;
            const dx = e.x - player.x, dy = e.y - player.y, d = Math.hypot(dx, dy) || 1;
            if (d > range + e.r) return;
            if (Math.abs(angleDiff(Math.atan2(dy, dx), angle)) > s.arc / 2 + e.r / d) return;
            damageEnemy(e, s.dmg, (dx / d) * s.knock, (dy / d) * s.knock, w.def);
          });
          effects.push({
            t: 0.22, ttl: 0.22,
            draw(g) {
              const p = 1 - this.t / this.ttl;
              g.save(); g.translate(player.x, player.y); g.rotate(angle); g.globalAlpha = 1 - p * p;
              g.fillStyle = 'rgba(244,185,66,0.28)';
              g.beginPath(); g.moveTo(0, 0); g.arc(0, 0, range, -s.arc / 2, s.arc / 2); g.closePath(); g.fill();
              g.rotate(-s.arc / 2 + s.arc * p);
              g.strokeStyle = '#8d5a2b'; g.lineWidth = 4; g.lineCap = 'round';
              g.beginPath(); g.moveTo(8, 0); g.lineTo(range * 0.55, 0); g.stroke();
              g.fillStyle = '#f4b942'; roundRect(g, range * 0.55, -13, range * 0.42, 26, 6); g.fill();
              g.strokeStyle = 'rgba(0,0,0,0.3)'; g.lineWidth = 1;
              for (let i = 1; i < 4; i++) { const x = range * 0.55 + range * 0.42 * i / 4; g.beginPath(); g.moveTo(x, -13); g.lineTo(x, 13); g.stroke(); }
              g.restore();
            },
          });
        }
      },
    },
    spray: {
      update(w, dt) {
        const s = w.stats;
        const range = s.range * player.areaMult, arc = s.arc * (1 + (player.areaMult - 1) * 0.5);
        if (w.active > 0) {
          w.active -= dt;
          const target = nearestEnemy(player.x, player.y, range * 1.2);
          if (target) w.angle = Math.atan2(target.y - player.y, target.x - player.x);
          else if (player.moving) w.angle = player.facing;
          for (let i = 0; i < 3; i++) {
            const a = w.angle + rand(-arc / 2, arc / 2), sp = rand(range * 1.3, range * 1.9);
            particles.push({ x: player.x + Math.cos(w.angle) * 12, y: player.y + Math.sin(w.angle) * 12 - 4, vx: Math.cos(a) * sp, vy: Math.sin(a) * sp, t: 0.55, r: rand(3, 6), color: 'rgba(128,237,153,0.35)', grow: 9, drag: 3.5 });
          }
          w.tick -= dt;
          if (w.tick <= 0) {
            w.tick = 0.15;
            grid.query(player.x, player.y, range, (e) => {
              if (e.dead) return;
              const dx = e.x - player.x, dy = e.y - player.y, d = Math.hypot(dx, dy) || 1;
              if (d > range + e.r) return;
              if (Math.abs(angleDiff(Math.atan2(dy, dx), w.angle)) > arc / 2 + e.r / d) return;
              damageEnemy(e, s.dps * 0.15, 0, 0, w.def, true); e.slow = 0.5;
            });
          }
          return;
        }
        w.cd -= dt; if (w.cd > 0) return;
        w.cd = s.cd * player.cdMult; w.active = s.dur; w.tick = 0; w.angle = aimAngle(range * 1.2);
        Sfx.spray();
      },
    },
    zampirone: {
      layer: 'under',
      update(w, dt) {
        const s = w.stats; w.spin += dt; w.tick -= dt;
        if (w.tick > 0) return;
        w.tick = s.tick * player.cdMult;
        const range = s.range * player.areaMult;
        grid.query(player.x, player.y, range, (e) => {
          if (!e.dead && dist2(player.x, player.y, e.x, e.y) < (range + e.r) * (range + e.r)) damageEnemy(e, s.dmg, 0, 0, w.def, true);
        });
      },
      draw(w, g) {
        const range = w.stats.range * player.areaMult;
        g.save(); g.translate(player.x, player.y);
        const grad = g.createRadialGradient(0, 0, range * 0.2, 0, 0, range);
        grad.addColorStop(0, 'rgba(120,210,90,0.02)'); grad.addColorStop(1, 'rgba(120,210,90,0.28)');
        g.fillStyle = grad; g.beginPath(); g.arc(0, 0, range, 0, TAU); g.fill();
        g.rotate(w.spin * 0.9); g.strokeStyle = 'rgba(190,255,170,0.35)'; g.lineWidth = 2;
        g.beginPath();
        for (let a = 0; a < TAU * 3; a += 0.25) { const rr = range * 0.12 + (a / (TAU * 3)) * range * 0.86; g.lineTo(Math.cos(a) * rr, Math.sin(a) * rr); }
        g.stroke();
        g.restore();
      },
    },
    racchetta: {
      update(w, dt) {
        w.cd -= dt; if (w.cd > 0) return;
        const s = w.stats, range = s.range * player.areaMult;
        let cur = nearestEnemy(player.x, player.y, range);
        if (!cur) { w.cd = 0.2; return; }
        w.cd = s.cd * player.cdMult;
        const pts = [{ x: player.x, y: player.y }], hit = new Set();
        for (let i = 0; i <= s.chains && cur; i++) {
          hit.add(cur); pts.push({ x: cur.x, y: cur.y });
          damageEnemy(cur, s.dmg, 0, 0, w.def);
          const from = cur;
          cur = nearestEnemy(from.x, from.y, s.chainRange, (e) => !hit.has(e));
        }
        effects.push({
          t: 0.2, ttl: 0.2,
          draw(g) {
            g.save(); g.globalAlpha = this.t / this.ttl; g.lineJoin = 'round'; g.lineCap = 'round';
            const path = () => {
              g.beginPath(); g.moveTo(pts[0].x, pts[0].y);
              for (let i = 1; i < pts.length; i++) {
                const a = pts[i - 1], b = pts[i];
                for (let k = 1; k <= 4; k++) { const t = k / 4, j = k < 4 ? 7 : 0; g.lineTo(a.x + (b.x - a.x) * t + rand(-j, j), a.y + (b.y - a.y) * t + rand(-j, j)); }
              }
            };
            g.strokeStyle = 'rgba(76,201,240,0.55)'; g.lineWidth = 7; path(); g.stroke();
            g.strokeStyle = '#ffffff'; g.lineWidth = 2; path(); g.stroke();
            g.restore();
          },
        });
        Sfx.zap();
      },
    },
    citronella: {
      update(w, dt) {
        w.cd -= dt; if (w.cd > 0) return;
        const s = w.stats; w.cd = s.cd * player.cdMult;
        for (let i = 0; i < s.count; i++) {
          const target = randomEnemyNear(player.x, player.y, 280);
          const tx = target ? target.x + rand(-20, 20) : player.x + rand(-160, 160);
          const ty = target ? target.y + rand(-20, 20) : player.y + rand(-160, 160);
          projectiles.push({
            x: player.x, y: player.y, sx: player.x, sy: player.y, tx, ty, t: 0, dur: 0.55 + i * 0.1,
            onLand: () => zones.push({ x: tx, y: ty, r: s.radius * player.areaMult, t: s.dur, ttl: s.dur, dps: s.dps, tick: 0, def: w.def }),
          });
        }
        Sfx.throwc();
      },
    },
    zanzariera: {
      update(w, dt) {
        const s = w.stats; w.spin += dt * s.speed;
        const orbit = s.orbit * player.areaMult;
        for (let i = 0; i < s.count; i++) {
          const a = w.spin + (i / s.count) * TAU;
          const ox = player.x + Math.cos(a) * orbit, oy = player.y + Math.sin(a) * orbit;
          grid.query(ox, oy, s.r + 20, (e) => {
            if (e.dead || e.netCd > 0) return;
            const rr = s.r + e.r;
            if (dist2(ox, oy, e.x, e.y) < rr * rr) {
              e.netCd = 0.5;
              const dx = e.x - ox, dy = e.y - oy, l = Math.hypot(dx, dy) || 1;
              damageEnemy(e, s.dmg, (dx / l) * 150, (dy / l) * 150, w.def);
            }
          });
        }
      },
      draw(w, g) {
        const s = w.stats, orbit = s.orbit * player.areaMult;
        for (let i = 0; i < s.count; i++) {
          const a = w.spin + (i / s.count) * TAU;
          g.save(); g.translate(player.x + Math.cos(a) * orbit, player.y + Math.sin(a) * orbit);
          g.beginPath(); g.arc(0, 0, s.r, 0, TAU);
          g.fillStyle = 'rgba(255,255,255,0.16)'; g.fill();
          g.strokeStyle = 'rgba(255,255,255,0.8)'; g.lineWidth = 1.5; g.stroke();
          g.clip(); g.strokeStyle = 'rgba(255,255,255,0.35)'; g.lineWidth = 1; g.beginPath();
          for (let k = -s.r; k <= s.r; k += 5) { g.moveTo(k, -s.r); g.lineTo(k, s.r); g.moveTo(-s.r, k); g.lineTo(s.r, k); }
          g.stroke(); g.restore();
        }
      },
    },
    ultrasuoni: {
      update(w, dt) {
        w.cd -= dt; if (w.cd > 0) return;
        const s = w.stats; w.cd = s.cd * player.cdMult;
        const range = s.range * player.areaMult, px = player.x, py = player.y;
        grid.query(px, py, range, (e) => {
          if (e.dead) return;
          const dx = e.x - px, dy = e.y - py, d = Math.hypot(dx, dy) || 1;
          if (d > range + e.r) return;
          damageEnemy(e, s.dmg, (dx / d) * s.knock, (dy / d) * s.knock, w.def); e.slow = 1;
        });
        effects.push({
          t: 0.55, ttl: 0.55,
          draw(g) {
            const p = 1 - this.t / this.ttl;
            g.save(); g.translate(px, py);
            for (let k = 0; k < 3; k++) {
              const rr = (range * Math.max(0, p - k * 0.15)) / 0.85; if (rr <= 0) continue;
              g.strokeStyle = `rgba(160,220,255,${(1 - p) * (1 - k * 0.25)})`; g.lineWidth = 3 - k * 0.7;
              g.beginPath(); g.arc(0, 0, rr, 0, TAU); g.stroke();
            }
            g.restore();
          },
        });
        Sfx.pulse();
      },
    },
  };

  // ------------------------------------------------------------------ spawn / regia
  function spawnPos(angle) {
    const rad = Math.max(view.w, view.h) / view.scale / 2 + 70;
    const a = angle === undefined ? rand(TAU) : angle;
    return { x: player.x + Math.cos(a) * rad, y: player.y + Math.sin(a) * rad };
  }
  function makeEnemy(def, x, y) {
    const t = time;
    const hpMul = 1 + (t / 60) * 0.22 + director.waveNo * 0.04;
    const dmgMul = 1 + (t / 60) * 0.06;
    const spdMul = 1 + Math.min(0.3, Math.floor(t / 120) * 0.05);
    return {
      def, x, y, r: def.r, hp: def.hp * hpMul, maxHp: def.hp * hpMul, speed: def.speed * spdMul * rand(0.9, 1.1),
      dmg: def.dmg * dmgMul, xp: def.xp, kx: 0, ky: 0, angle: 0, t: rand(10), seed: rand(TAU),
      hitCd: rand(0.3), flash: 0, slow: 0, netCd: 0, dead: false,
    };
  }
  function spawnEnemy(def, pos) {
    if (enemies.length >= MAX_ENEMIES && !def.boss) return;
    const p = pos || spawnPos();
    if (def.group) { for (let i = 0; i < def.group; i++) enemies.push(makeEnemy(def, p.x + rand(-30, 30), p.y + rand(-30, 30))); }
    else enemies.push(makeEnemy(def, p.x, p.y));
  }
  function pickType() {
    const avail = Object.values(ENEMIES).filter((d) => d.w > 0 && time >= d.minT);
    let tot = 0; for (const d of avail) tot += d.w;
    let r = Math.random() * tot;
    for (const d of avail) { r -= d.w; if (r <= 0) return d; }
    return avail[0];
  }
  function spawnWave() {
    const n = director.waveNo;
    const candidates = Object.values(ENEMIES).filter((d) => !d.boss && time >= d.minT);
    const def = candidates[n % candidates.length];
    const count = Math.min(70, 14 + n * 5);
    const base = rand(TAU);
    for (let i = 0; i < count; i++) {
      if (enemies.length >= MAX_ENEMIES + 60) break;
      const p = spawnPos(base + rand(-0.7, 0.7));
      enemies.push(makeEnemy(def, p.x + rand(-40, 40), p.y + rand(-40, 40)));
    }
    showWave('ONDATA ' + n); Sfx.wave();
  }
  function spawnBoss() {
    const n = director.bossNo, p = spawnPos();
    const e = makeEnemy(ENEMIES.regina, p.x, p.y);
    e.hp = e.maxHp = 900 * (1 + n * 0.9) * (1 + (time / 60) * 0.15);
    e.dmg = ENEMIES.regina.dmg * (1 + n * 0.2);
    enemies.push(e);
    showWave('👑 ZANZARA REGINA'); Sfx.boss();
  }
  function directorUpdate(dt) {
    director.spawnTimer -= dt;
    if (director.spawnTimer <= 0) {
      director.spawnTimer = Math.max(0.16, 1.15 - (time / 600) * 0.95);
      const n = 1 + Math.floor(time / 80);
      for (let i = 0; i < n; i++) spawnEnemy(pickType());
    }
    director.waveTimer -= dt;
    if (director.waveTimer <= 0) { director.waveTimer = 60; director.waveNo++; spawnWave(); }
    director.bossTimer -= dt;
    if (director.bossTimer <= 0) { director.bossTimer = 180; director.bossNo++; spawnBoss(); }
  }

  // ------------------------------------------------------------------ update
  function update(dt) {
    time += dt;
    Input.update();

    // --- giocatore
    const dx = Input.dx, dy = Input.dy;
    player.moving = !!(dx || dy);
    if (player.moving) {
      const spd = player.baseSpeed * player.speedMult;
      player.x += dx * spd * dt; player.y += dy * spd * dt;
      player.anim += dt * 12; player.facing = Math.atan2(dy, dx);
    }
    if (player.regen > 0 && player.hp < player.maxHp) player.hp = Math.min(player.maxHp, player.hp + player.regen * dt);
    if (player.invuln > 0) player.invuln -= dt;
    if (player.hitFlash > 0) player.hitFlash -= dt;
    cam.x += (player.x - cam.x) * Math.min(1, dt * 10);
    cam.y += (player.y - cam.y) * Math.min(1, dt * 10);

    directorUpdate(dt);

    // --- griglia
    grid.clear();
    for (let i = 0; i < enemies.length; i++) grid.insert(enemies[i]);

    // --- nemici
    const farLimit = (Math.max(view.w, view.h) / view.scale) * 1.6;
    for (let i = 0; i < enemies.length; i++) {
      const e = enemies[i]; if (e.dead) continue;
      e.t += dt;
      const ddx = player.x - e.x, ddy = player.y - e.y, d = Math.hypot(ddx, ddy) || 1;
      if (d > farLimit && !e.def.boss) { const p = spawnPos(); e.x = p.x; e.y = p.y; continue; }
      const spd = e.speed * (e.slow > 0 ? 0.5 : 1);
      const wob = Math.sin(e.t * 6 + e.seed) * 0.35;
      const mx = ddx / d, my = ddy / d;
      let vx = (mx - my * wob) * spd, vy = (my + mx * wob) * spd;
      // separazione (limitata per prestazioni)
      let checks = 0;
      grid.query(e.x, e.y, e.r + 12, (o) => {
        if (o === e || o.dead) return;
        const ox = e.x - o.x, oy = e.y - o.y, dd = ox * ox + oy * oy, min = e.r + o.r;
        if (dd < min * min && dd > 0.01) { const l = Math.sqrt(dd), push = (min - l) / min; vx += (ox / l) * push * 70; vy += (oy / l) * push * 70; }
        return ++checks > 10;
      });
      e.x += (vx + e.kx) * dt; e.y += (vy + e.ky) * dt;
      const fr = Math.max(0, 1 - dt * 7); e.kx *= fr; e.ky *= fr;
      e.angle = Math.atan2(vy, vx);
      if (e.slow > 0) e.slow -= dt;
      if (e.flash > 0) e.flash -= dt;
      if (e.hitCd > 0) e.hitCd -= dt;
      if (e.netCd > 0) e.netCd -= dt;
      if (d < e.r + player.r && e.hitCd <= 0) { e.hitCd = 0.6; hurtPlayer(e.dmg); if (state !== 'playing') return; }
    }

    // --- armi
    for (const w of player.weapons) WeaponLogic[w.id].update(w, dt);

    // --- proiettili (candele in volo)
    for (let i = projectiles.length - 1; i >= 0; i--) {
      const p = projectiles[i]; p.t += dt;
      const k = Math.min(1, p.t / p.dur);
      p.x = lerp(p.sx, p.tx, k); p.y = lerp(p.sy, p.ty, k) - Math.sin(k * Math.PI) * 70;
      if (k >= 1) { p.onLand(); projectiles[i] = projectiles[projectiles.length - 1]; projectiles.pop(); }
    }
    // --- zone di fuoco
    for (let i = zones.length - 1; i >= 0; i--) {
      const z = zones[i]; z.t -= dt; z.tick -= dt;
      if (z.tick <= 0) {
        z.tick = 0.25;
        grid.query(z.x, z.y, z.r, (e) => { if (!e.dead && dist2(z.x, z.y, e.x, e.y) < (z.r + e.r) * (z.r + e.r)) damageEnemy(e, z.dps * 0.25, 0, 0, z.def, true); });
        if (particles.length < 260) particles.push({ x: z.x + rand(-z.r, z.r) * 0.7, y: z.y + rand(-z.r, z.r) * 0.7, vx: rand(-10, 10), vy: rand(-50, -25), t: 0.6, r: rand(2, 4), color: 'rgba(255,160,40,0.5)', grow: 4 });
      }
      if (z.t <= 0) { zones[i] = zones[zones.length - 1]; zones.pop(); }
    }

    // --- gemme e oggetti
    const magnet = player.magnet, magnet2 = magnet * magnet, pickR2 = (player.r + 6) * (player.r + 6);
    let collected = 0;
    for (let i = gems.length - 1; i >= 0; i--) {
      const g = gems[i];
      const d2 = dist2(g.x, g.y, player.x, player.y);
      if (d2 < pickR2) {
        player.xp += g.value; collected++;
        gems[i] = gems[gems.length - 1]; gems.pop(); continue;
      }
      if (d2 < magnet2 || g.pulled) {
        g.pulled = true;
        const d = Math.sqrt(d2) || 1;
        const sp = 260 + (magnet - Math.min(d, magnet)) * 4 + (g.big ? 200 : 0);
        g.x += ((player.x - g.x) / d) * sp * dt; g.y += ((player.y - g.y) / d) * sp * dt;
      }
    }
    if (collected) Sfx.pickup();
    for (let i = pickups.length - 1; i >= 0; i--) {
      const p = pickups[i];
      const d2 = dist2(p.x, p.y, player.x, player.y);
      if (d2 < magnet2 * 2) { const d = Math.sqrt(d2) || 1; p.x += ((player.x - p.x) / d) * 220 * dt; p.y += ((player.y - p.y) / d) * 220 * dt; }
      if (d2 < pickR2) { healPlayer(player.maxHp * 0.25); pickups[i] = pickups[pickups.length - 1]; pickups.pop(); }
    }

    // --- particelle, testi, effetti
    for (let i = particles.length - 1; i >= 0; i--) {
      const p = particles[i]; p.t -= dt;
      if (p.t <= 0) { particles[i] = particles[particles.length - 1]; particles.pop(); continue; }
      p.x += p.vx * dt; p.y += p.vy * dt;
      if (p.drag) { const f = Math.max(0, 1 - dt * p.drag); p.vx *= f; p.vy *= f; }
      if (p.grow) p.r += p.grow * dt;
    }
    for (let i = floaters.length - 1; i >= 0; i--) {
      const f = floaters[i]; f.t -= dt; f.y -= 40 * dt;
      if (f.t <= 0) { floaters[i] = floaters[floaters.length - 1]; floaters.pop(); }
    }
    for (let i = effects.length - 1; i >= 0; i--) {
      const f = effects[i]; f.t -= dt;
      if (f.t <= 0) { effects[i] = effects[effects.length - 1]; effects.pop(); }
    }

    // --- rimozione morti
    let j = 0;
    for (let i = 0; i < enemies.length; i++) if (!enemies[i].dead) enemies[j++] = enemies[i];
    enemies.length = j;

    // --- livelli
    while (player.xp >= player.xpNext) { player.xp -= player.xpNext; player.level++; player.xpNext = xpFor(player.level); pendingLevels++; }
    if (pendingLevels > 0) UI.openLevelUp();

    Sfx.setBuzz(Math.min(1, enemies.length / 160) * 0.05);
    UI.updateHud();
  }

  // ------------------------------------------------------------------ render
  function render(dt) {
    const W = view.w, H = view.h, dpr = view.dpr;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.fillStyle = '#0b1a10'; ctx.fillRect(0, 0, W, H);
    ctx.translate(W / 2, H / 2); ctx.scale(view.scale, view.scale); ctx.translate(-cam.x, -cam.y);
    const vw = W / view.scale, vh = H / view.scale, left = cam.x - vw / 2, top = cam.y - vh / 2;
    ctx.fillStyle = Sprites.grassPattern(); ctx.fillRect(left, top, vw, vh);

    if (state === 'menu') { renderAmbient(dt, left, top, vw, vh); ctx.setTransform(dpr, 0, 0, dpr, 0, 0); return; }

    const cullX = vw / 2 + 80, cullY = vh / 2 + 80;
    const visible = (x, y) => Math.abs(x - cam.x) < cullX && Math.abs(y - cam.y) < cullY;

    // zone di fuoco
    for (const z of zones) {
      const p = z.t / z.ttl, fl = 1 + Math.sin(time * 20 + z.x) * 0.06;
      ctx.save(); ctx.translate(z.x, z.y); ctx.globalAlpha = Math.min(1, p * 3);
      const grad = ctx.createRadialGradient(0, 0, 4, 0, 0, z.r * fl);
      grad.addColorStop(0, 'rgba(255,200,80,0.55)'); grad.addColorStop(0.7, 'rgba(255,120,30,0.3)'); grad.addColorStop(1, 'rgba(255,90,20,0)');
      ctx.fillStyle = grad; ctx.beginPath(); ctx.arc(0, 0, z.r * fl, 0, TAU); ctx.fill();
      drawCandle(ctx, 0, 0, 1.2);
      ctx.restore();
    }
    // armi "sotto"
    for (const w of player.weapons) { const L = WeaponLogic[w.id]; if (L.draw && L.layer === 'under') L.draw(w, ctx); }
    // gemme
    for (const g of gems) {
      if (!visible(g.x, g.y)) continue;
      if (g.big) {
        ctx.save(); ctx.translate(g.x, g.y); const s = 1.6 + Math.sin(time * 6) * 0.15; ctx.scale(s, s);
        ctx.shadowColor = '#ffd60a'; ctx.shadowBlur = 12;
        const spr = Sprites.gem('#ffd60a'); ctx.drawImage(spr, -spr.w / 2, -spr.h / 2, spr.w, spr.h); ctx.restore();
      } else {
        const spr = Sprites.gem(g.value >= 10 ? '#ef233c' : g.value >= 4 ? '#8ac926' : '#4cc9f0');
        ctx.drawImage(spr, g.x - spr.w / 2, g.y - spr.h / 2, spr.w, spr.h);
      }
    }
    for (const p of pickups) {
      if (!visible(p.x, p.y)) continue;
      ctx.save(); ctx.translate(p.x, p.y + Math.sin(time * 5) * 2); ctx.font = '18px system-ui, sans-serif'; ctx.textAlign = 'center'; ctx.textBaseline = 'middle'; ctx.fillText('❤️', 0, 0); ctx.restore();
    }
    // nemici
    for (const e of enemies) {
      if (!visible(e.x, e.y)) continue;
      const frame = ((e.t * 28) | 0) & 1;
      const spr = Sprites.mosquito(e.def, frame);
      if (e.r >= 13) { ctx.fillStyle = 'rgba(0,0,0,0.25)'; ctx.beginPath(); ctx.ellipse(e.x, e.y + e.r * 0.9, e.r * 0.9, e.r * 0.4, 0, 0, TAU); ctx.fill(); }
      ctx.save(); ctx.translate(e.x, e.y); ctx.rotate(e.angle);
      ctx.drawImage(spr, -spr.w / 2, -spr.h / 2, spr.w, spr.h);
      if (e.flash > 0) { ctx.globalAlpha = e.flash * 6; ctx.fillStyle = '#fff'; ctx.beginPath(); ctx.arc(0, 0, e.r * 1.1, 0, TAU); ctx.fill(); }
      ctx.restore();
      if (e.def.boss) {
        const bw = 90, bh = 7, bx = e.x - bw / 2, by = e.y - e.r - 24;
        ctx.fillStyle = 'rgba(0,0,0,0.6)'; ctx.fillRect(bx - 1, by - 1, bw + 2, bh + 2);
        ctx.fillStyle = '#ef233c'; ctx.fillRect(bx, by, bw * clamp(e.hp / e.maxHp, 0, 1), bh);
        ctx.fillStyle = '#ffd60a'; ctx.font = 'bold 10px system-ui, sans-serif'; ctx.textAlign = 'center'; ctx.textBaseline = 'bottom'; ctx.fillText('👑 REGINA', e.x, by - 2);
      }
    }
    // candele in volo
    for (const p of projectiles) { ctx.save(); ctx.translate(p.x, p.y); ctx.rotate(p.t * 12); drawCandle(ctx, 0, 0, 1); ctx.restore(); }
    // giocatore
    {
      const spr = Sprites.player();
      const bob = player.moving ? Math.abs(Math.sin(player.anim)) * 3 : 0;
      ctx.fillStyle = 'rgba(0,0,0,0.3)'; ctx.beginPath(); ctx.ellipse(player.x, player.y + 20, 13, 5, 0, 0, TAU); ctx.fill();
      const blink = player.invuln > 0 && ((time * 30) | 0) % 2 === 0;
      ctx.globalAlpha = blink ? 0.45 : 1;
      ctx.drawImage(spr, player.x - spr.w / 2, player.y - spr.h / 2 - bob, spr.w, spr.h);
      ctx.globalAlpha = 1;
    }
    // armi "sopra" ed effetti
    for (const w of player.weapons) { const L = WeaponLogic[w.id]; if (L.draw && L.layer !== 'under') L.draw(w, ctx); }
    for (const f of effects) f.draw(ctx);
    // particelle
    for (const p of particles) {
      if (!visible(p.x, p.y)) continue;
      ctx.fillStyle = p.color; ctx.beginPath(); ctx.arc(p.x, p.y, p.r, 0, TAU); ctx.fill();
    }
    // numeri fluttuanti
    ctx.textAlign = 'center'; ctx.textBaseline = 'middle'; ctx.lineWidth = 3; ctx.strokeStyle = 'rgba(0,0,0,0.8)';
    for (const f of floaters) {
      ctx.font = `900 ${f.size}px system-ui, sans-serif`; ctx.globalAlpha = Math.min(1, f.t * 2.5);
      ctx.strokeText(f.text, f.x, f.y); ctx.fillStyle = f.color; ctx.fillText(f.text, f.x, f.y);
    }
    ctx.globalAlpha = 1;

    // --- spazio schermo
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    if (player.hitFlash > 0) {
      const grad = ctx.createRadialGradient(W / 2, H / 2, Math.min(W, H) * 0.35, W / 2, H / 2, Math.max(W, H) * 0.7);
      grad.addColorStop(0, 'rgba(220,0,40,0)'); grad.addColorStop(1, `rgba(220,0,40,${player.hitFlash * 1.8})`);
      ctx.fillStyle = grad; ctx.fillRect(0, 0, W, H);
    }
    const st = Input.stick;
    if (st.active) {
      const vx = st.x - st.ox, vy = st.y - st.oy, l = Math.hypot(vx, vy), m = Math.min(l, st.R);
      const kx = st.ox + (l ? (vx / l) * m : 0), ky = st.oy + (l ? (vy / l) * m : 0);
      ctx.fillStyle = 'rgba(255,255,255,0.12)'; ctx.strokeStyle = 'rgba(255,255,255,0.35)'; ctx.lineWidth = 2;
      ctx.beginPath(); ctx.arc(st.ox, st.oy, st.R, 0, TAU); ctx.fill(); ctx.stroke();
      ctx.fillStyle = 'rgba(158,240,26,0.55)'; ctx.beginPath(); ctx.arc(kx, ky, 26, 0, TAU); ctx.fill();
    }
  }
  function drawCandle(g, x, y, s) {
    g.save(); g.translate(x, y); g.scale(s, s);
    g.fillStyle = '#fff3b0'; roundRect(g, -4, -6, 8, 12, 2); g.fill();
    g.fillStyle = '#e9c46a'; g.fillRect(-4, 2, 8, 4);
    const fl = 1 + Math.sin(time * 25 + x) * 0.25;
    g.fillStyle = '#ff9f1c'; g.beginPath(); g.ellipse(0, -9, 2.6, 4 * fl, 0, 0, TAU); g.fill();
    g.fillStyle = '#ffe66d'; g.beginPath(); g.ellipse(0, -8.5, 1.3, 2.2 * fl, 0, 0, TAU); g.fill();
    g.restore();
  }
  // zanzare "decorative" nel menu
  function renderAmbient(dt, left, top, vw, vh) {
    if (ambient.length === 0) for (let i = 0; i < 14; i++) ambient.push({ x: rand(left, left + vw), y: rand(top, top + vh), a: rand(TAU), t: rand(10), def: pick([ENEMIES.comune, ENEMIES.tigre, ENEMIES.comune]) });
    for (const m of ambient) {
      m.t += dt; m.a += Math.sin(m.t * 2.3) * dt * 2.5;
      m.x += Math.cos(m.a) * 70 * dt; m.y += Math.sin(m.a) * 70 * dt;
      if (m.x < left - 40) m.x = left + vw + 40; if (m.x > left + vw + 40) m.x = left - 40;
      if (m.y < top - 40) m.y = top + vh + 40; if (m.y > top + vh + 40) m.y = top - 40;
      const spr = Sprites.mosquito(m.def, ((m.t * 28) | 0) & 1);
      ctx.save(); ctx.translate(m.x, m.y); ctx.rotate(m.a); ctx.globalAlpha = 0.6; ctx.drawImage(spr, -spr.w / 2, -spr.h / 2, spr.w, spr.h); ctx.restore();
    }
  }

  // ------------------------------------------------------------------ UI (DOM)
  function showWave(text) {
    const el = $('wave'); el.textContent = text; el.classList.remove('hidden');
    el.style.animation = 'none'; void el.offsetWidth; el.style.animation = '';
  }
  function slotHtml(icon, level, max, passive) {
    return `<div class="slot${passive ? ' passive' : ''}${level >= max ? ' max' : ''}" title="">${icon}<i>${level >= max ? 'MAX' : level}</i></div>`;
  }
  function inventoryHtml() {
    let h = '';
    for (const w of player.weapons) h += slotHtml(w.def.icon, w.level, w.def.upgrades.length + 1, false);
    for (const id in player.passives) h += slotHtml(PASSIVES[id].icon, player.passives[id], PASSIVES[id].max, true);
    return h;
  }
  const UI = (() => {
    const hpFill = $('hpFill'), hpText = $('hpText'), xpFill = $('xpFill'), lvlText = $('lvlText'), killsEl = $('kills'), timerEl = $('timer'), slotsEl = $('slots'), hpBar = hpFill.parentElement;
    let lastSig = '', lastHp = -1, lastXp = -1, lastKills = -1, lastTime = -1;
    function updateHud() {
      const hp = Math.ceil(player.hp);
      if (hp !== lastHp) { lastHp = hp; hpFill.style.width = clamp(player.hp / player.maxHp * 100, 0, 100) + '%'; hpText.textContent = hp + ' / ' + player.maxHp; hpBar.classList.toggle('low', player.hp / player.maxHp < 0.3); }
      const xpk = Math.round(player.xp / player.xpNext * 200);
      if (xpk !== lastXp) { lastXp = xpk; xpFill.style.width = clamp(player.xp / player.xpNext * 100, 0, 100) + '%'; lvlText.textContent = 'LIV ' + player.level; }
      if (player.kills !== lastKills) { lastKills = player.kills; killsEl.textContent = '🦟 ' + player.kills; }
      const t = Math.floor(time);
      if (t !== lastTime) { lastTime = t; timerEl.textContent = fmtTime(t); }
      const sig = player.weapons.map((w) => w.id + w.level).join() + '|' + Object.entries(player.passives).join();
      if (sig !== lastSig) { lastSig = sig; slotsEl.innerHTML = inventoryHtml(); }
    }
    function buildChoices() {
      const pool = [];
      for (const w of player.weapons) if (w.level <= w.def.upgrades.length) pool.push({ kind: 'weapon', id: w.id, level: w.level + 1 });
      if (player.weapons.length < MAX_WEAPONS) for (const id in WEAPONS) if (!player.weapons.some((w) => w.id === id)) pool.push({ kind: 'weapon', id, level: 1 });
      const nPass = Object.keys(player.passives).length;
      for (const id in PASSIVES) {
        const lv = player.passives[id] || 0;
        if (lv >= PASSIVES[id].max) continue;
        if (lv === 0 && nPass >= MAX_PASSIVES) continue;
        pool.push({ kind: 'passive', id, level: lv + 1 });
      }
      shuffle(pool);
      const out = pool.slice(0, 3);
      if (out.length < 3) out.push({ kind: 'heal' });
      if (out.length < 3) out.push({ kind: 'bonus' });
      return out;
    }
    function cardHtml(c) {
      if (c.kind === 'heal') return `<button class="card" data-i="${c.i}"><div class="icon">🍯</div><div class="info"><div class="name">Miele curativo</div><div class="desc">Recupera <b>50%</b> degli HP massimi</div></div></button>`;
      if (c.kind === 'bonus') return `<button class="card" data-i="${c.i}"><div class="icon">🪙</div><div class="info"><div class="name">Zanzare in fuga</div><div class="desc">Respinge tutte le zanzare vicine e <b>+5%</b> danno</div></div></button>`;
      const def = c.kind === 'weapon' ? WEAPONS[c.id] : PASSIVES[c.id];
      const isNew = c.level === 1;
      const max = c.kind === 'weapon' ? def.upgrades.length + 1 : def.max;
      const badge = isNew ? '<span class="badge new">NUOVO</span>' : c.level >= max ? '<span class="badge max">MAX</span>' : `<span class="badge">LIV ${c.level}</span>`;
      const desc = c.kind === 'weapon' ? (isNew ? def.desc : def.upgrades[c.level - 2].text) : (isNew ? def.desc : `${def.desc} (livello ${c.level})`);
      return `<button class="card" data-i="${c.i}"><div class="icon">${def.icon}</div><div class="info"><div class="name">${def.name}${badge}</div><div class="desc">${desc}</div></div></button>`;
    }
    let choices = [];
    function openLevelUp() {
      state = 'levelup'; Input.reset();
      choices = buildChoices(); choices.forEach((c, i) => (c.i = i));
      $('luLevel').textContent = player.level - pendingLevels + 1;
      $('cards').innerHTML = choices.map(cardHtml).join('');
      $('levelup').classList.remove('hidden');
      Sfx.levelup();
    }
    function applyChoice(c) {
      if (c.kind === 'weapon') {
        const w = player.weapons.find((x) => x.id === c.id);
        if (w) { w.level++; recompute(w); } else addWeapon(c.id);
      } else if (c.kind === 'passive') {
        player.passives[c.id] = (player.passives[c.id] || 0) + 1; PASSIVES[c.id].apply(player);
      } else if (c.kind === 'heal') {
        healPlayer(player.maxHp * 0.5);
      } else if (c.kind === 'bonus') {
        player.dmgMult += 0.05;
        for (const e of enemies) { const dx = e.x - player.x, dy = e.y - player.y, d = Math.hypot(dx, dy) || 1; if (d < 300) { e.kx += (dx / d) * 600; e.ky += (dy / d) * 600; } }
      }
    }
    $('cards').addEventListener('click', (ev) => {
      const btn = ev.target.closest('.card'); if (!btn || state !== 'levelup') return;
      applyChoice(choices[+btn.dataset.i]);
      pendingLevels--;
      if (pendingLevels > 0) { openLevelUp(); return; }
      $('levelup').classList.add('hidden'); state = 'playing';
    });
    function renderMenuRecord() {
      const el = $('menuRecord');
      el.textContent = store.bestTime ? `🏆 Record: ${fmtTime(store.bestTime)} · ${store.bestKills || 0} zanzare · liv. ${store.bestLevel || 1}` : 'Nessun record ancora. Buona fortuna!';
    }
    function renderLegend() {
      $('legend').innerHTML = Object.values(WEAPONS).map((w) => `<li><span class="ic">${w.icon}</span><div><b>${w.name}</b>${w.desc}</div></li>`).join('') +
        `<li><span class="ic">👑</span><div><b>Zanzara Regina</b>Ogni 3 minuti arriva il boss: sconfiggilo per un grosso bonus.</div></li>`;
    }
    function updateMuteButtons() { const t = Sfx.muted ? '🔇' : '🔊'; $('btnMute').textContent = t; $('btnMute2').textContent = t + ' Audio ' + (Sfx.muted ? 'off' : 'on'); }
    return { updateHud, openLevelUp, renderMenuRecord, renderLegend, updateMuteButtons };
  })();

  // ------------------------------------------------------------------ macchina a stati
  const Game = {
    start() {
      Sfx.init(); resetWorld(); Input.reset(); ambient = [];
      ['menu', 'pause', 'gameover', 'levelup'].forEach((id) => $(id).classList.add('hidden'));
      $('hud').classList.remove('hidden'); $('wave').classList.add('hidden');
      state = 'playing';
      UI.updateHud();
    },
    togglePause() {
      if (state === 'playing') {
        state = 'paused'; Input.reset();
        $('pauseInventory').innerHTML = inventoryHtml();
        $('pause').classList.remove('hidden'); Sfx.setBuzz(0);
      } else if (state === 'paused') {
        $('pause').classList.add('hidden'); state = 'playing'; Sfx.init();
      }
    },
    quit() {
      state = 'menu'; Input.reset(); resetWorld();
      $('pause').classList.add('hidden'); $('hud').classList.add('hidden'); $('menu').classList.remove('hidden');
      Sfx.setBuzz(0); UI.renderMenuRecord();
    },
    gameOver() {
      state = 'gameover'; Input.reset(); Sfx.setBuzz(0); Sfx.gameover();
      let isRecord = false;
      if (!store.bestTime || time > store.bestTime) { store.bestTime = time; isRecord = true; }
      if (!store.bestKills || player.kills > store.bestKills) store.bestKills = player.kills;
      if (!store.bestLevel || player.level > store.bestLevel) store.bestLevel = player.level;
      store.games = (store.games || 0) + 1; saveStore();
      $('goTime').textContent = fmtTime(time); $('goKills').textContent = player.kills; $('goLevel').textContent = player.level;
      const rec = $('goRecord'); rec.classList.toggle('new', isRecord);
      rec.textContent = isRecord ? '🏆 NUOVO RECORD!' : `Record: ${fmtTime(store.bestTime)}`;
      $('goFlavor').textContent = pick([
        'Le zanzare hanno vinto... per stavolta.', 'Ti hanno prosciugato fino all\'ultima goccia.', 'Domani metti la zanzariera.',
        'Nessuno sente il tuo ronzio nello spazio.', 'Hai dato tutto. Letteralmente: il sangue.',
      ]);
      $('hud').classList.add('hidden'); $('gameover').classList.remove('hidden');
    },
  };

  $('btnPlay').addEventListener('click', Game.start);
  $('btnRetry').addEventListener('click', Game.start);
  $('btnMenu').addEventListener('click', () => { $('gameover').classList.add('hidden'); Game.quit(); });
  $('btnPause').addEventListener('click', Game.togglePause);
  $('btnResume').addEventListener('click', Game.togglePause);
  $('btnQuit').addEventListener('click', Game.quit);
  $('btnMute').addEventListener('click', () => { Sfx.init(); Sfx.toggle(); UI.updateMuteButtons(); });
  $('btnMute2').addEventListener('click', () => { Sfx.toggle(); UI.updateMuteButtons(); });
  document.addEventListener('visibilitychange', () => { if (document.hidden && state === 'playing') Game.togglePause(); });

  // ------------------------------------------------------------------ loop
  resetWorld();
  UI.renderMenuRecord(); UI.renderLegend(); UI.updateMuteButtons();
  let last = performance.now();
  function frame(now) {
    requestAnimationFrame(frame);
    let dt = (now - last) / 1000; last = now;
    if (dt > 0.1) dt = 0.1;
    if (state === 'playing') update(dt);
    render(dt);
  }
  requestAnimationFrame(frame);

  // stato in sola lettura, utile per test automatici e debug dalla console
  window.MosquitoInvasion = { get state() { return state; }, get time() { return time; }, get enemies() { return enemies.length; }, get enemyList() { return enemies; }, get player() { return player; }, get director() { return director; } };
})();
