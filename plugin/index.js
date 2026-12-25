(function () {
  "use strict";
  var PORT = 47615;

  // HMAC-SHA256 (Hermes hat kein WebCrypto)
  var K = [], H0 = [];
  (function () {
    var n = 2, i = 0;
    function frac(x) { return ((x - Math.floor(x)) * 4294967296) | 0; }
    while (i < 64) {
      var p = true;
      for (var d = 2; d * d <= n; d++) if (n % d === 0) { p = false; break; }
      if (p) { if (i < 8) H0[i] = frac(Math.pow(n, 1 / 2)); K[i++] = frac(Math.pow(n, 1 / 3)); }
      n++;
    }
  })();
  function utf8(s) {
    var e = unescape(encodeURIComponent(s)), a = [];
    for (var i = 0; i < e.length; i++) a.push(e.charCodeAt(i));
    return a;
  }
  function rot(x, n) { return (x >>> n) | (x << (32 - n)); }
  function sha256(bytes) {
    var m = bytes.slice(), bits = bytes.length * 8, H = H0.slice(), w = [], i, o;
    m.push(128);
    while (m.length % 64 !== 56) m.push(0);
    for (i = 7; i >= 0; i--) m.push(Math.floor(bits / Math.pow(2, i * 8)) & 255);
    for (o = 0; o < m.length; o += 64) {
      for (i = 0; i < 64; i++) {
        if (i < 16) w[i] = (m[o + 4 * i] << 24) | (m[o + 4 * i + 1] << 16) | (m[o + 4 * i + 2] << 8) | m[o + 4 * i + 3];
        else w[i] = (w[i - 16] + (rot(w[i - 15], 7) ^ rot(w[i - 15], 18) ^ (w[i - 15] >>> 3)) + w[i - 7] + (rot(w[i - 2], 17) ^ rot(w[i - 2], 19) ^ (w[i - 2] >>> 10))) | 0;
      }
      var a = H[0], b = H[1], c = H[2], d = H[3], e = H[4], f = H[5], g = H[6], h = H[7];
      for (i = 0; i < 64; i++) {
        var t1 = (h + (rot(e, 6) ^ rot(e, 11) ^ rot(e, 25)) + ((e & f) ^ (~e & g)) + K[i] + w[i]) | 0;
        var t2 = ((rot(a, 2) ^ rot(a, 13) ^ rot(a, 22)) + ((a & b) ^ (a & c) ^ (b & c))) | 0;
        h = g; g = f; f = e; e = (d + t1) | 0; d = c; c = b; b = a; a = (t1 + t2) | 0;
      }
      [a, b, c, d, e, f, g, h].forEach(function (v, j) { H[j] = (H[j] + v) | 0; });
    }
    var out = [];
    H.forEach(function (v) { out.push((v >>> 24) & 255, (v >>> 16) & 255, (v >>> 8) & 255, v & 255); });
    return out;
  }
  function hmac(key, msg) {
    var k = utf8(key);
    if (k.length > 64) k = sha256(k);
    while (k.length < 64) k.push(0);
    var inner = sha256(k.map(function (b) { return b ^ 0x36; }).concat(utf8(msg)));
    return sha256(k.map(function (b) { return b ^ 0x5c; }).concat(inner))
      .map(function (b) { return (b < 16 ? "0" : "") + b.toString(16); }).join("");
  }

  var DEFAULTS = {
    enabled: true, guild: true, dm: true, group: true, duration: true, channelName: true,
    micStatus: true, mute: true, deafen: true, leave: true, lockscreen: true, fallback: true,
    debug: false, token: ""
  };
  var storage, stores, voiceActions, channelActions, ws, authed, timer, delay, running;
  var channelId = null, startedAt = 0, lastSent = "", clientNonce, serverNonce;
  var status = "Nicht gestartet";

  function log() {
    if (storage && storage.debug) vendetta.logger.log.apply(vendetta.logger, ["[VoiceIsland]"].concat([].slice.call(arguments)));
  }
  function call(fn, fallback) { try { return fn(); } catch (e) { log(String(e)); return fallback; } }

  function snapshot() {
    var id = stores.selected.getVoiceChannelId() || null;
    if (id !== channelId) { channelId = id; startedAt = id ? Date.now() : 0; }
    var channel = id && stores.channel.getChannel(id);
    if (!storage.enabled || !channel) return { t: "state", inCall: false };
    var kind = channel.type === 1 ? "dm" : channel.type === 3 ? "group" : "guild";
    if (!storage[kind]) return { t: "state", inCall: false };
    var me = call(function () { return stores.user.getCurrentUser().id; });
    var server = call(function () { return stores.voice.getVoiceState(channel.guild_id, me); });
    var name = channel.name;
    if (!name && channel.recipients) name = channel.recipients.map(function (r) {
      var u = stores.user.getUser(r); return u && (u.globalName || u.username);
    }).filter(Boolean).join(", ");
    return {
      t: "state", inCall: true, channelId: id,
      title: storage.channelName && name ? name : "Discord-Anruf",
      muted: !!(stores.media.isSelfMute() || (server && server.mute)),
      deafened: !!(stores.media.isSelfDeaf() || (server && server.deaf)),
      startedAt: startedAt,
      duration: storage.duration, micStatus: storage.micStatus, mute: storage.mute,
      deafen: storage.deafen, leave: storage.leave, lockscreen: storage.lockscreen, fallback: storage.fallback
    };
  }

  function close() {
    clearTimeout(timer); timer = null;
    var old = ws; ws = null; authed = false; lastSent = "";
    if (old) call(function () { old.close(); });
  }

  function update() {
    if (!running) return;
    var s = call(snapshot, null);
    if (!s) { status = "Fehler: Discord-Daten nicht lesbar"; return; }
    if (!s.inCall) {
      if (authed) call(function () { ws.send(JSON.stringify(s)); });
      close(); status = "Kein passender Anruf"; return;
    }
    if (!storage.token) { status = "Kopplungscode fehlt"; return; }
    if (!ws) { if (!timer) connect(); return; }
    var text = JSON.stringify(s);
    if (authed && text !== lastSent) { lastSent = text; ws.send(text); }
  }

  function connect() {
    var sock;
    try { sock = new WebSocket("ws://127.0.0.1:" + PORT); }
    catch (e) { status = "Verbindung blockiert: " + e; return; }
    ws = sock; authed = false; status = "Verbinde mit Begleit-App";
    sock.onmessage = function (ev) { if (sock === ws) call(function () { receive(JSON.parse(ev.data)); }); };
    sock.onerror = function (ev) { log("socket", ev && ev.message); };
    sock.onclose = function () {
      if (sock !== ws) return;
      ws = null; authed = false; lastSent = "";
      status = "Begleit-App nicht erreichbar oder Code falsch";
      if (!running || !channelId) return;
      delay = Math.min((delay || 500) * 2, 30000);
      timer = setTimeout(function () { timer = null; update(); }, delay);
    };
  }

  function receive(m) {
    var token = storage.token.trim().toLowerCase();
    if (m.t === "challenge") {
      serverNonce = String(m.n);
      clientNonce = Date.now().toString(36) + Math.random().toString(36).slice(2);
      ws.send(JSON.stringify({ t: "auth", n: clientNonce, mac: hmac(token, "client:" + serverNonce + ":" + clientNonce) }));
    } else if (m.t === "ok") {
      if (m.mac !== hmac(token, "server:" + clientNonce + ":" + serverNonce)) { close(); return; }
      authed = true; delay = 0; status = "Verbunden"; update();
    } else if (m.t === "cmd" && authed) {
      // Nur für den aktuellen Call, und nur wenn sich wirklich etwas ändern soll
      if (!channelId || m.channelId !== channelId) return;
      if (m.action === "mute" && stores.media.isSelfMute() !== !!m.value) voiceActions.toggleSelfMute();
      else if (m.action === "deafen" && stores.media.isSelfDeaf() !== !!m.value) voiceActions.toggleSelfDeaf();
      else if (m.action === "leave") channelActions.selectVoiceChannel(null);
      update();
    }
  }

  function onLoad() {
    storage = vendetta.plugin.storage;
    Object.keys(DEFAULTS).forEach(function (k) { if (storage[k] === undefined) storage[k] = DEFAULTS[k]; });
    try {
      var m = vendetta.metro;
      stores = {
        selected: m.findByStoreName("SelectedChannelStore"), channel: m.findByStoreName("ChannelStore"),
        media: m.findByStoreName("MediaEngineStore"), voice: m.findByStoreName("VoiceStateStore"),
        user: m.findByStoreName("UserStore")
      };
      voiceActions = m.findByProps("toggleSelfMute", "toggleSelfDeaf");
      channelActions = m.findByProps("selectVoiceChannel");
      var missing = Object.keys(stores).filter(function (k) { return !stores[k]; });
      if (!voiceActions) missing.push("voiceActions");
      if (!channelActions) missing.push("channelActions");
      if (missing.length) throw new Error("fehlt: " + missing.join(", "));
      running = true;
      Object.keys(stores).forEach(function (k) { stores[k].addChangeListener(update); });
      update();
    } catch (e) {
      running = false; status = "Nicht kompatibel: " + e.message;
      vendetta.logger.error("[VoiceIsland]", e);
    }
  }

  function onUnload() {
    if (running) Object.keys(stores).forEach(function (k) { call(function () { stores[k].removeChangeListener(update); }); });
    running = false;
    if (authed) call(function () { ws.send(JSON.stringify({ t: "state", inCall: false })); });
    close(); channelId = null; startedAt = 0; delay = 0;
  }

  var LABELS = [
    ["enabled", "Island aktivieren"], ["guild", "Server-Voice-Channels"], ["dm", "Private Anrufe"],
    ["group", "Gruppenanrufe"], ["duration", "Gesprächsdauer"], ["channelName", "Channel-Name"],
    ["micStatus", "Mikrofonstatus"], ["mute", "Mute-Taste"], ["deafen", "Deafen-Taste"],
    ["leave", "Verlassen-Taste"], ["lockscreen", "Auf Sperrbildschirm zeigen"],
    ["fallback", "Normale Benachrichtigung als Fallback"], ["debug", "Debug-Modus"]
  ];

  function Settings() {
    var React = vendetta.metro.common.React, RN = vendetta.metro.common.ReactNative, h = React.createElement;
    vendetta.storage.useProxy(vendetta.plugin.storage);
    var s = vendetta.plugin.storage, white = { color: "#f2f3f5" };
    function set(k, v) { s[k] = v; if (k === "token") close(); update(); }
    var rows = LABELS.map(function (l) {
      return h(RN.View, { key: l[0], style: { flexDirection: "row", alignItems: "center", paddingVertical: 8 } },
        h(RN.Text, { style: [white, { flex: 1 }] }, l[1]),
        h(RN.Switch, { value: !!s[l[0]], onValueChange: function (v) { set(l[0], v); } }));
    });
    return h(RN.ScrollView, { contentContainerStyle: { padding: 16 } },
      h(RN.Text, { style: white }, "Status: " + status),
      h(RN.TextInput, {
        style: [white, { borderWidth: 1, borderColor: "#888", borderRadius: 8, padding: 10, marginVertical: 12 }],
        placeholder: "Kopplungscode aus der Begleit-App", placeholderTextColor: "#888",
        autoCapitalize: "none", autoCorrect: false, value: s.token || "",
        onChangeText: function (v) { set("token", v); }
      }),
      rows);
  }

  return { onLoad: onLoad, onUnload: onUnload, settings: Settings, _hmac: hmac };
})()
