/*
 * Kuzey GPT engine: runs the tiny GPT right inside the browser (no server, no internet after loading).
 * It is the same math as train/train.py, written in plain JavaScript.
 *
 *   const gpt = await KuzeyGPT.load('kuzey-gpt.bin');
 *   gpt.reset(); gpt.feed('You: hi\nKuzey GPT:');
 *   const probs = gpt.next();          // chance of every letter coming next
 *   gpt.feed(letter);                  // add the chosen letter, then ask again
 */
(function (root) {
  'use strict';

  function KuzeyGPT(buf) {
    const dv = new DataView(buf);
    if (String.fromCharCode(dv.getUint8(0), dv.getUint8(1), dv.getUint8(2), dv.getUint8(3)) !== 'KGPT') throw new Error('not a Kuzey GPT file');
    const hlen = dv.getUint32(4, true);
    const head = JSON.parse(new TextDecoder().decode(new Uint8Array(buf, 8, hlen)));
    const base = 8 + hlen;
    this.config = head.config; this.chars = head.chars; this.log = head.log;
    this.stoi = {}; for (let i = 0; i < this.chars.length; i++) this.stoi[this.chars[i]] = i;
    // unpack every table of dials back into normal numbers
    const W = {};
    for (const t of head.tensors) {
      const n = t.shape.reduce((a, b) => a * b, 1), out = new Float32Array(n);
      if (t.f !== undefined) out.set(new Float32Array(buf, base + t.f, n));
      else {
        const q = new Int8Array(buf, base + t.q, n), s = new Float32Array(buf, base + t.s, t.shape[0]), cols = t.shape[1];
        for (let r = 0; r < t.shape[0]; r++) for (let c = 0; c < cols; c++) out[r * cols + c] = q[r * cols + c] * s[r];
      }
      W[t.name] = out;
    }
    this.W = W;
    const C = this.config.embd, L = this.config.layers, T = this.config.context;
    this.kc = []; this.vc = [];  // memory of the keys and values of earlier letters (so we don't redo old work)
    for (let l = 0; l < L; l++) { this.kc.push(new Float32Array(T * C)); this.vc.push(new Float32Array(T * C)); }
    this.x = new Float32Array(C); this.h = new Float32Array(C); this.qkv = new Float32Array(3 * C);
    this.att = new Float32Array(T); this.y = new Float32Array(C); this.f = new Float32Array(4 * C);
    this.logits = new Float32Array(this.chars.length);
    this.reset();
  }

  KuzeyGPT.load = async function (url, onProgress) {
    const res = await fetch(url);
    if (!res.ok) throw new Error('could not load ' + url);
    const total = +res.headers.get('content-length') || 0;
    if (!res.body || !total || !onProgress) return new KuzeyGPT(await res.arrayBuffer());
    const reader = res.body.getReader(), parts = []; let got = 0;
    for (;;) { const { done, value } = await reader.read(); if (done) break; parts.push(value); got += value.length; onProgress(got / total); }
    const all = new Uint8Array(got); let o = 0; for (const p of parts) { all.set(p, o); o += p.length; }
    return new KuzeyGPT(all.buffer);
  };

  const P = KuzeyGPT.prototype;

  P.reset = function () { this.ids = []; this.pos = 0; };

  // out = W * v + b   (W has `rows` rows of `cols` numbers)
  function matvec(out, W, b, v, rows, cols) {
    for (let r = 0; r < rows; r++) {
      let s = b ? b[r] : 0; const o = r * cols;
      for (let c = 0; c < cols; c++) s += W[o + c] * v[c];
      out[r] = s;
    }
  }
  function layerNorm(out, x, g, b) {
    const n = x.length; let m = 0, v = 0;
    for (let i = 0; i < n; i++) m += x[i]; m /= n;
    for (let i = 0; i < n; i++) { const d = x[i] - m; v += d * d; } v /= n;
    const k = 1 / Math.sqrt(v + 1e-5);
    for (let i = 0; i < n; i++) out[i] = (x[i] - m) * k * g[i] + b[i];
  }
  const gelu = x => 0.5 * x * (1 + Math.tanh(0.7978845608028654 * (x + 0.044715 * x * x * x)));

  // push one letter through the whole network; afterwards this.logits holds the scores for the NEXT letter
  P.step = function (id) {
    const W = this.W, C = this.config.embd, H = this.config.heads, D = C / H, L = this.config.layers, t = this.pos;
    const x = this.x, h = this.h, qkv = this.qkv, att = this.att, y = this.y, f = this.f;
    for (let i = 0; i < C; i++) x[i] = W['tok.weight'][id * C + i] + W['pos.weight'][t * C + i];
    for (let l = 0; l < L; l++) {
      const p = 'blocks.' + l + '.';
      // 1. attention: look back at the letters before
      layerNorm(h, x, W[p + 'ln1.weight'], W[p + 'ln1.bias']);
      matvec(qkv, W[p + 'attn.qkv.weight'], W[p + 'attn.qkv.bias'], h, 3 * C, C);
      const K = this.kc[l], V = this.vc[l];
      for (let i = 0; i < C; i++) { K[t * C + i] = qkv[C + i]; V[t * C + i] = qkv[2 * C + i]; }
      const scale = 1 / Math.sqrt(D);
      for (let hd = 0; hd < H; hd++) {
        const o = hd * D; let mx = -1e30;
        for (let s = 0; s <= t; s++) {
          let d = 0; for (let i = 0; i < D; i++) d += qkv[o + i] * K[s * C + o + i];
          att[s] = d * scale; if (att[s] > mx) mx = att[s];
        }
        let sum = 0; for (let s = 0; s <= t; s++) { att[s] = Math.exp(att[s] - mx); sum += att[s]; }
        for (let i = 0; i < D; i++) {
          let a = 0; for (let s = 0; s <= t; s++) a += att[s] * V[s * C + o + i];
          y[o + i] = a / sum;
        }
      }
      matvec(h, W[p + 'attn.proj.weight'], W[p + 'attn.proj.bias'], y, C, C);
      for (let i = 0; i < C; i++) x[i] += h[i];
      // 2. MLP: a little thinking step
      layerNorm(h, x, W[p + 'ln2.weight'], W[p + 'ln2.bias']);
      matvec(f, W[p + 'fc.weight'], W[p + 'fc.bias'], h, 4 * C, C);
      for (let i = 0; i < 4 * C; i++) f[i] = gelu(f[i]);
      matvec(h, W[p + 'out.weight'], W[p + 'out.bias'], f, C, 4 * C);
      for (let i = 0; i < C; i++) x[i] += h[i];
    }
    layerNorm(h, x, W['ln.weight'], W['ln.bias']);
    matvec(this.logits, W['head.weight'], W['head.bias'], h, this.chars.length, C);
    this.pos++;
  };

  // add text to what the model has read
  P.feed = function (text) {
    for (const ch of text) {
      const id = this.stoi[ch]; if (id === undefined) continue;
      if (this.pos >= this.config.context) {  // memory is full: keep only the newest letters and read them again
        const keep = this.ids.slice(-Math.floor(this.config.context * 0.6));
        this.reset(); for (const k of keep) { this.ids.push(k); this.step(k); }
      }
      this.ids.push(id); this.step(id);
    }
  };

  // the chance (0..1) of each letter coming next. temperature < 1 = careful, > 1 = wild
  P.next = function (temperature) {
    const T = temperature || 1, n = this.logits.length, p = new Float32Array(n);
    let mx = -1e30; for (let i = 0; i < n; i++) if (this.logits[i] > mx) mx = this.logits[i];
    let s = 0; for (let i = 0; i < n; i++) { p[i] = Math.exp((this.logits[i] - mx) / T); s += p[i]; }
    for (let i = 0; i < n; i++) p[i] /= s;
    return p;
  };

  // pick a letter: only from the most likely ones (topK), by chance
  P.sample = function (p, topK) {
    const idx = Array.from(p.keys()).sort((a, b) => p[b] - p[a]).slice(0, topK || 12);
    let s = 0; for (const i of idx) s += p[i];
    let r = Math.random() * s;
    for (const i of idx) { r -= p[i]; if (r <= 0) return i; }
    return idx[0];
  };

  // clean what the user types so it only has letters the model knows
  P.clean = function (text) {
    const map = { '\u2018': "'", '\u2019': "'", '\u201c': '"', '\u201d': '"', '\u2014': '-', '\u2013': '-', '\u2026': '...',
      'ç': 'c', 'ğ': 'g', 'ı': 'i', 'İ': 'I', 'ö': 'o', 'ş': 's', 'ü': 'u', 'Ç': 'C', 'Ğ': 'G', 'Ö': 'O', 'Ş': 'S', 'Ü': 'U', '&': 'and' };
    let out = '';
    for (const ch of text) { const c = map[ch] !== undefined ? map[ch] : ch; for (const k of c) if (this.stoi[k] !== undefined && k !== '\n') out += k; }
    return out.replace(/ {2,}/g, ' ').trim();
  };

  root.KuzeyGPT = KuzeyGPT;
  if (typeof module !== 'undefined') module.exports = KuzeyGPT;
})(typeof window !== 'undefined' ? window : globalThis);
