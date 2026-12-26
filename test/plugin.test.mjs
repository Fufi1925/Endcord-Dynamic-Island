import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { createHmac, createHash } from "node:crypto";

const code = readFileSync("plugin/index.js", "utf8");
const mac = (k, m) => createHmac("sha256", k).update(m).digest("hex");

function setup(over = {}, opts = {}) {
  const sockets = [];
  const storeListeners = new Map();
  const fluxHandlers = new Map();
  const calls = [];
  const logs = [];
  const errors = [];
  const timers = [];

  const d = {
    channel: "1",
    type: 2,
    name: "Lounge 1",
    guildId: "g1",
    guildName: "TestServer",
    recipients: ["u2"],
    mute: false,
    deaf: false,
    serverMute: false,
    serverDeaf: false,
    ...(opts.state || {})
  };

  function makeStore(name, obj) {
    const set = new Set();
    storeListeners.set(name, set);
    return {
      ...obj,
      addChangeListener: f => set.add(f),
      removeChangeListener: f => set.delete(f)
    };
  }

  const voiceMap = { me: {}, u2: {}, u3: {} };
  const stores = {
    SelectedChannelStore: makeStore("SelectedChannelStore", {
      getVoiceChannelId: () => d.channel
    }),
    ChannelStore: makeStore("ChannelStore", {
      getChannel: id => id ? ({
        id,
        type: d.type,
        name: d.name,
        guild_id: d.type === 1 || d.type === 3 ? null : d.guildId,
        recipients: d.type === 1 || d.type === 3 ? d.recipients : undefined
      }) : null
    }),
    MediaEngineStore: makeStore("MediaEngineStore", {
      isSelfMute: () => d.mute,
      isSelfDeaf: () => d.deaf,
      isVideoEnabled: () => !!d.video,
      isScreenSharing: () => !!d.screenShare
    }),
    VoiceStateStore: makeStore("VoiceStateStore", opts.legacyVoiceStore
      ? {
          getVoiceState: (guildId, userId) => userId === "me" ? ({ mute: d.serverMute, deaf: d.serverDeaf }) : undefined
        }
      : {
          getVoiceStateForUser: userId => userId === "me" ? ({ mute: d.serverMute, deaf: d.serverDeaf }) : undefined,
          getVoiceStatesForChannel: id => id === "1" ? (opts.voiceStates || voiceMap) : ({})
        }),
    UserStore: makeStore("UserStore", {
      getCurrentUser: () => ({ id: "me" }),
      getUser: id => id === "u2"
        ? ({ id: "u2", globalName: "Alice", username: "alice", avatar: "hash2" })
        : id === "u4"
          ? ({ id: "u4", globalName: "Max", username: "max", avatar: "hash4" })
          : null
    }),
    GuildStore: makeStore("GuildStore", {
      getGuild: id => id === "g1" ? ({ id: "g1", name: d.guildName }) : null
    })
  };

  if (opts.missingStore) delete stores[opts.missingStore];

  const FluxDispatcher = {
    subscribe: (event, fn) => {
      if (!fluxHandlers.has(event)) fluxHandlers.set(event, new Set());
      fluxHandlers.get(event).add(fn);
    },
    unsubscribe: (event, fn) => {
      fluxHandlers.get(event)?.delete(fn);
    }
  };

  class WS {
    sent = [];
    closed = false;
    constructor(url) {
      this.url = url;
      sockets.push(this);
    }
    send(x) { this.sent.push(JSON.parse(x)); }
    close() {
      this.closed = true;
      this.onclose?.({ code: 1000, reason: "" });
    }
    push(o) { this.onmessage({ data: JSON.stringify(o) }); }
  }

  const fakeSetTimeout = (fn, ms) => {
    const id = timers.length + 1;
    timers.push({ id, fn, ms, cleared: false });
    return id;
  };
  const fakeClearTimeout = id => {
    const t = timers.find(x => x.id === id);
    if (t) t.cleared = true;
  };

  const storage = { token: "abc", ...over };
  const colorScheme = opts.colorScheme || "dark";
  const vendetta = {
    plugin: { storage },
    logger: {
      log: (...args) => logs.push(args),
      error: (...args) => errors.push(args)
    },
    storage: {
      useProxy: () => {}
    },
    metro: {
      findByStoreName: n => stores[n],
      findByProps: (...p) => {
        if (p[0] === "selectVoiceChannel") {
          return opts.noDisconnect
            ? { selectVoiceChannel: v => { calls.push(["selectVoiceChannel", v]); d.channel = v; } }
            : {
                selectVoiceChannel: v => { calls.push(["selectVoiceChannel", v]); d.channel = v; },
                disconnect: () => { calls.push(["disconnect"]); d.channel = null; }
              };
        }
        return {
          toggleSelfMute: () => { calls.push(["mute"]); d.mute = !d.mute; },
          toggleSelfDeaf: () => { calls.push(["deaf"]); d.deaf = !d.deaf; }
        };
      },
      common: {
        FluxDispatcher: opts.noFlux ? undefined : FluxDispatcher,
        React: {
          createElement: (type, props, ...children) => ({ type, props: props || {}, children }),
          useState: init => [init, () => {}],
          useEffect: fn => fn()
        },
        ReactNative: {
          Appearance: { getColorScheme: () => colorScheme },
          ScrollView: "ScrollView",
          View: "View",
          Text: "Text",
          TextInput: "TextInput",
          Switch: "Switch",
          Pressable: "Pressable"
        }
      }
    }
  };

  const plugin = new Function("vendetta", "WebSocket", "setTimeout", "clearTimeout", "return " + code)(
    vendetta,
    opts.WS || WS,
    fakeSetTimeout,
    fakeClearTimeout
  );

  const changeStore = name => storeListeners.get(name)?.forEach(f => f());
  const dispatch = (event, payload) => fluxHandlers.get(event)?.forEach(f => f(payload));
  const login = (token = "abc") => {
    const s = sockets.at(-1);
    s.push({ t: "challenge", n: "srv" });
    const auth = s.sent[0];
    assert.equal(auth.mac, mac(token, "client:srv:" + auth.n));
    s.push({ t: "ok", mac: mac(token, "server:" + auth.n + ":srv") });
    return s;
  };
  const totalListeners = () => {
    let total = 0;
    for (const s of storeListeners.values()) total += s.size;
    for (const s of fluxHandlers.values()) total += s.size;
    return total;
  };

  return {
    plugin, sockets, storeListeners, fluxHandlers, calls, logs, errors, timers,
    d, changeStore, dispatch, login, storage, totalListeners
  };
}

test("HMAC-SHA256 entspricht Node crypto inkl. UTF-8 und langen Schlüsseln", () => {
  const { plugin } = setup();
  for (const [k, m] of [["abc", ""], ["k", "äöü €"], ["x".repeat(100), "y".repeat(200)]]) {
    assert.equal(plugin._hmac(k, m), mac(k, m));
  }
  assert.equal(plugin._safeEqual("abcd", "abcd"), true);
  assert.equal(plugin._safeEqual("abcd", "abce"), false);
  assert.equal(plugin._safeEqual("abc", "abcd"), false);
});

test("Manifest ist vollständig und Hash stimmt überein", () => {
  const m = JSON.parse(readFileSync("plugin/manifest.json", "utf8"));
  assert.equal(m.main, "index.js");
  assert.ok(m.name && m.description && m.authors?.length >= 1);
  assert.match(m.version, /^\d+\.\d+\.\d+$/);
  assert.equal(m.hash, createHash("sha256").update(code).digest("hex"));
});

test("Plugin nutzt ausschließlich 127.0.0.1 und enthält keine pluginScan-Risiken", () => {
  assert.ok(code.includes('ws://127.0.0.1:" + PORT'));
  assert.doesNotMatch(code, /\bgetToken\b/);
  assert.doesNotMatch(code, /\b(?:NativeFileModule|RTNFileManager|DCDFileManager)\b/);
  assert.doesNotMatch(code, /\b(?:nativeModuleProxy|__turboModuleProxy)\b/);
  assert.doesNotMatch(code, /\beval\s*\(/);
});

test("Call erkannt, Status mit Servername gesendet, Channel-Wechsel setzt Timer zurück", async () => {
  const t = setup();
  t.plugin.onLoad();
  const s = t.login();
  const first = s.sent.at(-1);
  assert.equal(first.inCall, true);
  assert.equal(first.title, "Lounge 1 · TestServer");
  assert.equal(first.kind, "guild");
  assert.equal(first.muted, false);
  assert.equal(first.deafened, false);
  assert.ok(first.startedAt > 0);

  await new Promise(r => setTimeout(r, 10));
  t.d.channel = "2";
  t.d.name = "Gaming";
  t.dispatch("VOICE_CHANNEL_SELECT", { channelId: "2" });
  const second = s.sent.at(-1);
  assert.equal(second.channelId, "2");
  assert.equal(second.title, "Gaming · TestServer");
  assert.ok(second.startedAt >= first.startedAt);
});

test("Event-Listener lauschen nicht unnötig auf UserStore/ChannelStore/VoiceStateStore", () => {
  const t = setup();
  t.plugin.onLoad();
  assert.equal(t.storeListeners.get("SelectedChannelStore").size, 1);
  assert.equal(t.storeListeners.get("MediaEngineStore").size, 1);
  assert.equal(t.storeListeners.get("UserStore").size, 0);
  assert.equal(t.storeListeners.get("ChannelStore").size, 0);
  assert.equal(t.storeListeners.get("VoiceStateStore").size, 0);
  assert.ok(t.fluxHandlers.get("VOICE_CHANNEL_SELECT").size === 1);
  assert.ok(t.fluxHandlers.get("VOICE_STATE_UPDATES").size === 1);
});

test("Ignoriert fremde VOICE_STATE_UPDATES und reagiert auf eigene Server-Mute-Änderung", () => {
  const t = setup();
  t.plugin.onLoad();
  const s = t.login();
  const countBefore = s.sent.length;

  t.dispatch("VOICE_STATE_UPDATES", { voiceStates: [{ userId: "someone-else", channelId: "other" }] });
  assert.equal(s.sent.length, countBefore);

  t.d.serverMute = true;
  t.dispatch("VOICE_STATE_UPDATES", { voiceStates: [{ userId: "me", channelId: "1" }] });
  assert.equal(s.sent.at(-1).muted, true);
  assert.equal(s.sent.at(-1).serverMuted, true);
  assert.equal(s.sent.at(-1).selfMuted, false);
});

test("Unterstützt älteres VoiceStateStore.getVoiceState als Fallback", () => {
  const t = setup({}, { legacyVoiceStore: true, state: { serverMute: true } });
  t.plugin.onLoad();
  const s = t.login();
  assert.equal(s.sent.at(-1).serverMuted, true);
  assert.equal(s.sent.at(-1).muted, true);
});

test("Kein doppeltes Senden bei unverändertem Status", () => {
  const t = setup();
  t.plugin.onLoad();
  const s = t.login();
  const n = s.sent.length;
  t.changeStore("MediaEngineStore");
  t.changeStore("SelectedChannelStore");
  assert.equal(s.sent.length, n);
  assert.equal(t.sockets.length, 1);
});

test("Befehle sind idempotent, kanalgebunden und nutzen disconnect()", () => {
  const t = setup();
  t.plugin.onLoad();
  const s = t.login();
  s.push({ t: "cmd", action: "mute", value: true, channelId: "1" });
  s.push({ t: "cmd", action: "mute", value: true, channelId: "1" });
  s.push({ t: "cmd", action: "mute", value: false, channelId: "alt" });
  s.push({ t: "cmd", action: "deafen", value: true, channelId: "1" });
  s.push({ t: "cmd", action: "unknown", value: true, channelId: "1" });
  assert.deepEqual(t.calls, [["mute"], ["deaf"]]);

  s.push({ t: "cmd", action: "leave", channelId: "1" });
  assert.deepEqual(t.calls.at(-1), ["disconnect"]);
  assert.equal(s.sent.at(-1).inCall, false);
  assert.equal(s.closed, true);
});

test("Fallback auf selectVoiceChannel(null), wenn disconnect() fehlt", () => {
  const t = setup({}, { noDisconnect: true });
  t.plugin.onLoad();
  const s = t.login();
  s.push({ t: "cmd", action: "leave", channelId: "1" });
  assert.deepEqual(t.calls.at(-1), ["selectVoiceChannel", null]);
  assert.equal(s.closed, true);
});

test("Falscher Server-Beweis: Verbindung geschlossen, keine Befehle ausgeführt", () => {
  const t = setup();
  t.plugin.onLoad();
  const s = t.sockets[0];
  s.push({ t: "challenge", n: "srv" });
  s.push({ t: "ok", mac: "falsch" });
  s.push({ t: "cmd", action: "leave", channelId: "1" });
  assert.deepEqual(t.calls, []);
  assert.equal(s.closed, true);
  assert.match(t.plugin._getStatus(), /stimmt nicht überein/);
  assert.equal(t.timers.at(-1).ms, 500);
  t.timers.at(-1).fn();
  assert.equal(t.sockets.length, 2);
});

test("Teilnehmerwechsel über die Anzeigegrenze erzeugen keine falschen Ereignisse", () => {
  const voiceMap = { me: {} };
  for (let i = 0; i < 13; i++) voiceMap[`u${i}`] = {};
  const t = setup({}, { voiceStates: voiceMap });
  t.plugin.onLoad();
  const s = t.login();
  assert.equal(s.sent.at(-1).members.length, 12);
  t.dispatch("SPEAKING", { userId: "u12", speakingFlags: 1 });
  assert.equal(s.sent.at(-1).event, null);
  delete voiceMap.u12;
  t.dispatch("VOICE_STATE_UPDATES", { voiceStates: [{ userId: "u12", channelId: null }] });
  assert.equal(s.sent.at(-1).event.type, "leave");
});

test("Sprechereignisse anderer Kanäle werden ignoriert", () => {
  const t = setup();
  t.plugin.onLoad();
  const s = t.login();
  const count = s.sent.length;
  t.dispatch("SPEAKING", { userId: "u2", channelId: "other", speakingFlags: 1 });
  assert.equal(s.sent.length, count);
});

test("Filter für Server-Voice, DM-Anruf, Gruppenanruf und channelName", () => {
  const dmOff = setup({ dm: false }, { state: { type: 1, name: "" } });
  dmOff.plugin.onLoad();
  assert.equal(dmOff.sockets.length, 0);

  const dmOn = setup({ dm: true }, { state: { type: 1, name: "" } });
  dmOn.plugin.onLoad();
  const sDm = dmOn.login();
  assert.equal(sDm.sent.at(-1).kind, "dm");
  assert.equal(sDm.sent.at(-1).title, "Alice");

  const grpAnon = setup({ group: true, channelName: false }, { state: { type: 3, name: "Crew" } });
  grpAnon.plugin.onLoad();
  const sGrp = grpAnon.login();
  assert.equal(sGrp.sent.at(-1).kind, "group");
  assert.equal(sGrp.sent.at(-1).title, "Gruppenanruf");

  const guildOff = setup({ guild: false }, { state: { type: 13, name: "Stage" } });
  guildOff.plugin.onLoad();
  assert.equal(guildOff.sockets.length, 0);
});

test("Exponentieller Reconnect-Backoff bei Verbindungsabbruch", () => {
  const t = setup();
  t.plugin.onLoad();
  assert.equal(t.sockets.length, 1);
  t.sockets[0].close();
  assert.equal(t.timers.at(-1).ms, 500);
  t.timers.at(-1).fn();
  assert.equal(t.sockets.length, 2);
  t.sockets[1].close();
  assert.equal(t.timers.at(-1).ms, 1000);
});

test("Ohne Kopplungscode wird keine Verbindung geöffnet", () => {
  const t = setup({ token: "   " });
  t.plugin.onLoad();
  assert.equal(t.sockets.length, 0);
  assert.equal(t.plugin._getStatus(), "Kopplungscode fehlt");
});

test("Fehlerhafte Umgebung (fehlendes Modul) stürzt nicht ab", () => {
  const t = setup({}, { missingStore: "MediaEngineStore" });
  t.plugin.onLoad();
  assert.match(t.plugin._getStatus(), /Nicht kompatibel: fehlt: media/);
  assert.equal(t.errors.length, 1);
  assert.equal(t.totalListeners(), 0);
});

test("Debug-Modus loggt nur wenn aktiviert", () => {
  const quiet = setup({ debug: false });
  quiet.plugin.onLoad();
  assert.equal(quiet.logs.length, 0);

  const loud = setup({ debug: true });
  loud.plugin.onLoad();
  assert.ok(loud.logs.length > 0);
});

test("Settings-Komponente rendert vor und nach onLoad im Dark- und Light-Mode", () => {
  for (const scheme of ["dark", "light"]) {
    const t = setup({}, { colorScheme: scheme });
    const treeBefore = t.plugin.settings();
    assert.equal(treeBefore.type, "ScrollView");
    t.plugin.onLoad();
    const treeAfter = t.plugin.settings();
    assert.equal(treeAfter.type, "ScrollView");
    // Alle 15 erwarteten Einstellungen sind als Default definiert (+ token)
    assert.equal(Object.keys(t.plugin._defaults).length, 16);
  }
});

test("SPEAKING-Events, Teilnehmerzahl, Video & Screenshare werden übertragen", () => {
  const t = setup({}, { state: { video: true, screenShare: true } });
  t.plugin.onLoad();
  const s = t.login();
  const initial = s.sent.at(-1);
  assert.equal(initial.memberCount, 3);
  assert.equal(initial.guildName, "TestServer");
  assert.equal(initial.video, true);
  assert.equal(initial.screenShare, true);
  assert.equal(initial.speaking, false);
  assert.equal(Array.isArray(initial.members), true);
  assert.equal(initial.members.length, 3);
  assert.equal(initial.members[0].isMe, true);
  assert.equal(initial.members[0].name, "Du");

  t.dispatch("SPEAKING", { userId: "u2", speakingFlags: 1 });
  const talking = s.sent.at(-1);
  assert.equal(talking.speaking, true);
  assert.equal(talking.selfSpeaking, false);
  assert.deepEqual(talking.speakingNames, ["Alice"]);
  assert.equal(talking.members.find(m => m.id === "u2").speaking, true);

  t.dispatch("SPEAKING", { userId: "me", speakingFlags: 1 });
  const both = s.sent.at(-1);
  assert.equal(both.selfSpeaking, true);
  assert.deepEqual(both.speakingNames, ["Du", "Alice"]);

  t.dispatch("VOICE_STATE_UPDATES", { voiceStates: [{ userId: "u2", channelId: null }] });
  const afterLeave = s.sent.at(-1);
  assert.deepEqual(afterLeave.speakingNames, ["Du"]);

  t.dispatch("SPEAKING", { userId: "me", speakingFlags: 0 });
  assert.equal(s.sent.at(-1).speaking, false);
});

test("Avatar-URLs und Join-/Leave-Events werden zuverlässig erkannt", () => {
  const voiceMap = { me: {}, u2: {} };
  const t = setup({}, { voiceStates: voiceMap });
  t.plugin.onLoad();
  const s = t.login();
  const first = s.sent.at(-1);
  assert.equal(first.event, null);
  assert.equal(first.members.find(m => m.id === "u2").avatarUrl, "https://cdn.discordapp.com/avatars/u2/hash2.png?size=128");

  voiceMap.u4 = {};
  t.dispatch("VOICE_STATE_UPDATES", { voiceStates: [{ userId: "u4", channelId: "1" }] });
  const joined = s.sent.at(-1);
  assert.equal(joined.event.type, "join");
  assert.equal(joined.event.name, "Max");

  delete voiceMap.u2;
  t.dispatch("VOICE_STATE_UPDATES", { voiceStates: [{ userId: "u2", channelId: null }] });
  const left = s.sent.at(-1);
  assert.equal(left.event.type, "leave");
  assert.equal(left.event.name, "Alice");
});

test("Entladen räumt sämtliche Listener, Timer und Socket sauber auf", () => {
  const t = setup();
  t.plugin.onLoad();
  const s = t.login();
  t.plugin.onUnload();
  assert.equal(t.totalListeners(), 0);
  assert.equal(s.closed, true);
  assert.equal(s.sent.at(-1).inCall, false);
  assert.equal(t.plugin._getStatus(), "Beendet");
});

test("Lokales Full Mute beendet die Sprechaktivität und aktualisiert das Profil", () => {
  const t = setup();
  t.plugin.onLoad();
  const socket = t.login();
  t.dispatch("LOCAL_SPEAKING_STATE_CHANGED", { isSpeaking: true });
  assert.equal(socket.sent.at(-1).selfSpeaking, true);
  t.d.deaf = true;
  t.changeStore("MediaEngineStore");
  const state = socket.sent.at(-1);
  assert.equal(state.speaking, false);
  assert.equal(state.members[0].deafened, true);
  assert.equal(state.members[0].speaking, false);
});

test("Soundboard markiert nur den Absender im aktiven Kanal und läuft ab", () => {
  const t = setup();
  t.plugin.onLoad();
  const s = t.login();
  const effect = payload => t.dispatch("VOICE_CHANNEL_EFFECT_SEND", payload);
  const active = () => s.sent.at(-1).members.filter(m => m.soundboard).map(m => m.id);
  effect({channelId:"2", userId:"u2", soundId:"99"});
  effect({channelId:"1", userId:"u2", emoji:{}});
  assert.deepEqual(active(), []);
  effect({channel_id:"1", user_id:"u2", sound_id:"99"});
  assert.deepEqual(active(), ["u2"]);
  const first = t.timers.at(-1);
  effect({channelId:"1", userId:"u2", soundId:"88"});
  assert.ok(first.cleared);
  t.timers.at(-1).fn();
  assert.deepEqual(active(), []);
  effect({channelId:"1", userId:"u2", soundId:"88"});
  t.plugin.onUnload();
  assert.ok(t.timers.at(-1).cleared);
});
