// Yazak! server: tiny MQTT 3.1.1-over-WebSocket broker in one Durable Object.
// Retained messages and offline sessions are kept in Durable Object storage (persistent).
export default {
  async fetch(req, env) {
    const u = new URL(req.url);
    if (req.headers.get("Upgrade") !== "websocket") return new Response("Yazak! server OK\n", { headers: { "content-type": "text/plain" } });
    const id = env.BROKER.idFromName("main");
    return env.BROKER.get(id).fetch(req);
  }
};

const enc = new TextEncoder(), dec = new TextDecoder();
function match(filter, topic) {
  if (filter === topic) return true;
  const f = filter.split("/"), t = topic.split("/");
  for (let i = 0; i < f.length; i++) {
    if (f[i] === "#") return true;
    if (i >= t.length) return false;
    if (f[i] !== "+" && f[i] !== t[i]) return false;
  }
  return f.length === t.length;
}
function remLen(n) { const o = []; do { let b = n % 128; n = Math.floor(n / 128); if (n > 0) b |= 128; o.push(b); } while (n > 0); return o; }
function pkt(h, body) { const r = remLen(body.length); const o = new Uint8Array(1 + r.length + body.length); o[0] = h; o.set(r, 1); o.set(body, 1 + r.length); return o; }
function str(s) { const b = enc.encode(s); const o = new Uint8Array(2 + b.length); o[0] = b.length >> 8; o[1] = b.length & 255; o.set(b, 2); return o; }
function cat(...a) { let n = 0; for (const x of a) n += x.length; const o = new Uint8Array(n); let p = 0; for (const x of a) { o.set(x, p); p += x.length; } return o; }
function pubPkt(topic, payload, qos, retain, pid) {
  const t = str(topic); const id = qos > 0 ? new Uint8Array([pid >> 8, pid & 255]) : new Uint8Array(0);
  return pkt(0x30 | (qos > 0 ? 2 : 0) | (retain ? 1 : 0), cat(t, id, payload));
}
const b64 = u8 => { let s = ""; for (let i = 0; i < u8.length; i += 8192) s += String.fromCharCode.apply(null, u8.subarray(i, i + 8192)); return btoa(s); };
const unb64 = s => Uint8Array.from(atob(s), c => c.charCodeAt(0));

export class Broker {
  constructor(state, env) {
    this.state = state; this.retained = null; this.pid = 1;
  }
  async loadRetained() {
    if (this.retained) return;
    this.retained = new Map();
    const m = await this.state.storage.list({ prefix: "r:" });
    for (const [k, v] of m) this.retained.set(k.slice(2), unb64(v));
  }
  att(ws) { return ws.deserializeAttachment() || {}; }
  async fetch(req) {
    const pair = new WebSocketPair();
    this.state.acceptWebSocket(pair[1]);
    pair[1].serializeAttachment({ c: null, subs: {}, buf: "" });
    const h = {}; if ((req.headers.get("Sec-WebSocket-Protocol") || "").includes("mqtt")) h["Sec-WebSocket-Protocol"] = "mqtt";
    return new Response(null, { status: 101, webSocket: pair[0], headers: h });
  }
  async webSocketMessage(ws, msg) {
    await this.loadRetained();
    let a = this.att(ws);
    let data = typeof msg === "string" ? enc.encode(msg) : new Uint8Array(msg);
    if (a.buf) { data = cat(unb64(a.buf), data); a.buf = ""; }
    let p = 0;
    while (p < data.length) {
      let mul = 1, len = 0, i = p + 1, b;
      do { if (i >= data.length) { a.buf = b64(data.subarray(p)); ws.serializeAttachment(a); return; } b = data[i++]; len += (b & 127) * mul; mul *= 128; } while (b & 128);
      if (i + len > data.length) { a.buf = b64(data.subarray(p)); ws.serializeAttachment(a); return; }
      const type = data[p] >> 4, flags = data[p] & 15, body = data.subarray(i, i + len);
      p = i + len;
      a = await this.handle(ws, a, type, flags, body);
      if (!a) return;
    }
    ws.serializeAttachment(a);
  }
  async handle(ws, a, type, flags, body) {
    const rd = (o) => { const n = (body[o] << 8) | body[o + 1]; return [dec.decode(body.subarray(o + 2, o + 2 + n)), o + 2 + n]; };
    const rdb = (o) => { const n = (body[o] << 8) | body[o + 1]; return [body.subarray(o + 2, o + 2 + n), o + 2 + n]; };
    if (type === 1) { // CONNECT
      let [, o] = rd(0); o += 1; const cf = body[o]; o += 3;
      let cid; [cid, o] = rd(o);
      a.c = cid || ("anon" + Math.random()); a.clean = !!(cf & 2);
      if (cf & 4) { let wt, wm; [wt, o] = rd(o); [wm, o] = rdb(o); a.will = { t: wt, m: b64(wm), r: !!(cf & 0x20) }; } else a.will = null;
      // kick an older socket with the same client id
      for (const o2 of this.state.getWebSockets()) if (o2 !== ws) { const x = this.att(o2); if (x.c === a.c) { x.will = null; x.c = null; o2.serializeAttachment(x); try { o2.close(1000, "takeover"); } catch (e) { } } }
      let present = 0;
      if (a.clean) { await this.state.storage.delete(["s:" + a.c, "q:" + a.c]); a.subs = {}; }
      else {
        const s = await this.state.storage.get("s:" + a.c);
        if (s) { a.subs = s; present = 1; }
      }
      ws.send(pkt(0x20, new Uint8Array([present, 0])));
      if (!a.clean) {
        const q = await this.state.storage.get("q:" + a.c);
        if (q && q.length) { for (const m of q) ws.send(pubPkt(m.t, unb64(m.p), 1, false, this.nextId())); await this.state.storage.delete("q:" + a.c); }
      }
      return a;
    }
    if (type === 3) { // PUBLISH
      const qos = (flags >> 1) & 3, retain = flags & 1;
      let [topic, o] = rd(0); let pid = 0;
      if (qos > 0) { pid = (body[o] << 8) | body[o + 1]; o += 2; }
      const payload = body.slice(o);
      if (qos === 1) ws.send(pkt(0x40, new Uint8Array([pid >> 8, pid & 255])));
      await this.publish(topic, payload, retain, ws);
      return a;
    }
    if (type === 8) { // SUBSCRIBE
      const pid = (body[0] << 8) | body[1]; let o = 2; const codes = []; const fl = [];
      while (o < body.length) { let f; [f, o] = rd(o); const q = Math.min(body[o++], 1); a.subs[f] = q; codes.push(q); fl.push([f, q]); }
      ws.send(pkt(0x90, cat(new Uint8Array([pid >> 8, pid & 255]), new Uint8Array(codes))));
      if (!a.clean) await this.state.storage.put("s:" + a.c, a.subs);
      for (const [f, q] of fl) for (const [t, pl] of this.retained) if (match(f, t)) ws.send(pubPkt(t, pl, 0, true, 0));
      return a;
    }
    if (type === 10) { // UNSUBSCRIBE
      const pid = (body[0] << 8) | body[1]; let o = 2;
      while (o < body.length) { let f; [f, o] = rd(o); delete a.subs[f]; }
      ws.send(pkt(0xB0, new Uint8Array([pid >> 8, pid & 255])));
      if (!a.clean) await this.state.storage.put("s:" + a.c, a.subs);
      return a;
    }
    if (type === 12) { ws.send(new Uint8Array([0xD0, 0])); return a; }
    if (type === 14) { a.will = null; ws.serializeAttachment(a); try { ws.close(1000, "bye"); } catch (e) { } return null; }
    return a; // PUBACK etc.
  }
  nextId() { this.pid = this.pid % 65000 + 1; return this.pid; }
  async publish(topic, payload, retain, from) {
    if (retain) {
      if (payload.length === 0) { this.retained.delete(topic); await this.state.storage.delete("r:" + topic); }
      else { this.retained.set(topic, payload); await this.state.storage.put("r:" + topic, b64(payload)); }
    }
    const online = new Set();
    for (const ws of this.state.getWebSockets()) {
      const a = this.att(ws); if (!a.c) continue; online.add(a.c);
      let q = -1; for (const f in a.subs) if (match(f, topic)) q = Math.max(q, a.subs[f]);
      if (q >= 0) try { ws.send(pubPkt(topic, payload, 0, false, 0)); } catch (e) { }
    }
    // offline persistent sessions: queue (only for qos1 subscriptions)
    const sess = await this.state.storage.list({ prefix: "s:" });
    for (const [k, subs] of sess) {
      const c = k.slice(2); if (online.has(c)) continue;
      let hit = false; for (const f in subs) if (subs[f] >= 1 && match(f, topic)) hit = true;
      if (!hit) continue;
      const q = (await this.state.storage.get("q:" + c)) || [];
      q.push({ t: topic, p: b64(payload) }); while (q.length > 100) q.shift();
      await this.state.storage.put("q:" + c, q);
    }
  }
  async gone(ws) {
    await this.loadRetained();
    const a = this.att(ws);
    if (a && a.will && a.c) { const w = a.will; a.will = null; await this.publish(w.t, unb64(w.m), w.r, ws); }
  }
  async webSocketClose(ws) { await this.gone(ws); }
  async webSocketError(ws) { await this.gone(ws); }
}
