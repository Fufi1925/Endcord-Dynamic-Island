import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { createHmac, createHash } from "node:crypto";

const code = readFileSync("plugin/index.js", "utf8");
const mac = (k, m) => createHmac("sha256", k).update(m).digest("hex");

function setup(over = {}) {
  const sockets = [], listeners = new Set(), calls = [];
  const d = { channel: "1", type: 2, mute: false, deaf: false };
  const store = o => ({ ...o, addChangeListener: f => listeners.add(f), removeChangeListener: f => listeners.delete(f) });
  const stores = {
    SelectedChannelStore: store({ getVoiceChannelId: () => d.channel }),
    ChannelStore: store({ getChannel: id => ({ id, type: d.type, name: "Lounge " + id }) }),
    MediaEngineStore: store({ isSelfMute: () => d.mute, isSelfDeaf: () => d.deaf }),
    VoiceStateStore: store({ getVoiceState: () => undefined }),
    UserStore: store({ getCurrentUser: () => ({ id: "me" }), getUser: () => null })
  };
  class WS {
    sent = []; closed = false;
    constructor(url) { this.url = url; sockets.push(this); }
    send(x) { this.sent.push(JSON.parse(x)); }
    close() { this.closed = true; }
    push(o) { this.onmessage({ data: JSON.stringify(o) }); }
  }
  const storage = { token: "abc", ...over };
  const vendetta = {
    plugin: { storage }, logger: { log() {}, error() {} },
    metro: {
      findByStoreName: n => stores[n],
      findByProps: (...p) => p[0] === "selectVoiceChannel"
        ? { selectVoiceChannel: v => { calls.push("leave"); d.channel = v; } }
        : { toggleSelfMute: () => { calls.push("mute"); d.mute = !d.mute; }, toggleSelfDeaf: () => { calls.push("deaf"); d.deaf = !d.deaf; } }
    }
  };
  const plugin = new Function("vendetta", "WebSocket", "return " + code)(vendetta, WS);
  const change = () => listeners.forEach(f => f());
  const login = () => {
    const s = sockets.at(-1);
    s.push({ t: "challenge", n: "srv" });
    const auth = s.sent[0];
    assert.equal(auth.mac, mac("abc", "client:srv:" + auth.n));
    s.push({ t: "ok", mac: mac("abc", "server:" + auth.n + ":srv") });
    return s;
  };
  return { plugin, sockets, listeners, calls, d, change, login, storage };
}

test("HMAC entspricht Node", () => {
  const { plugin } = setup();
  for (const [k, m] of [["abc", ""], ["k", "äöü €"], ["x".repeat(100), "y".repeat(200)]])
    assert.equal(plugin._hmac(k, m), mac(k, m));
});
test("Manifest-Hash passt", () => {
  const m = JSON.parse(readFileSync("plugin/manifest.json"));
  assert.equal(m.hash, createHash("sha256").update(code).digest("hex"));
});
test("Call erkannt, Status gesendet, Channel-Wechsel", () => {
  const t = setup(); t.plugin.onLoad(); const s = t.login();
  assert.equal(s.sent.at(-1).title, "Lounge 1");
  t.d.channel = "2"; t.change();
  assert.equal(s.sent.at(-1).channelId, "2");
});
test("Kein doppeltes Senden", () => {
  const t = setup(); t.plugin.onLoad(); const s = t.login();
  const n = s.sent.length; t.change(); t.change();
  assert.equal(s.sent.length, n); assert.equal(t.sockets.length, 1);
});
test("Befehle sind idempotent und an den Channel gebunden", () => {
  const t = setup(); t.plugin.onLoad(); const s = t.login();
  s.push({ t: "cmd", action: "mute", value: true, channelId: "1" });
  s.push({ t: "cmd", action: "mute", value: true, channelId: "1" });
  s.push({ t: "cmd", action: "mute", value: false, channelId: "alt" });
  s.push({ t: "cmd", action: "deafen", value: true, channelId: "1" });
  assert.deepEqual(t.calls, ["mute", "deaf"]);
  s.push({ t: "cmd", action: "leave", channelId: "1" });
  assert.equal(s.sent.at(-1).inCall, false); assert.equal(s.closed, true);
});
test("Falscher Server-Beweis: keine Befehle", () => {
  const t = setup(); t.plugin.onLoad(); const s = t.sockets[0];
  s.push({ t: "challenge", n: "srv" }); s.push({ t: "ok", mac: "falsch" });
  s.push({ t: "cmd", action: "leave", channelId: "1" });
  assert.deepEqual(t.calls, []); assert.equal(s.closed, true);
});
test("Filter für private Anrufe", () => {
  const t = setup({ dm: false }); t.d.type = 1; t.plugin.onLoad();
  assert.equal(t.sockets.length, 0);
});
test("Entladen räumt auf", () => {
  const t = setup(); t.plugin.onLoad(); const s = t.login();
  t.plugin.onUnload();
  assert.equal(t.listeners.size, 0); assert.equal(s.closed, true); assert.equal(s.sent.at(-1).inCall, false);
});
