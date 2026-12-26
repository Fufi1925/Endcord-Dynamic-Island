(function () {
  "use strict";

  var PORT = 47615;
  var WS_URL = "ws://127.0.0.1:" + PORT;
  var MAX_BACKOFF_MS = 30000;
  var INITIAL_BACKOFF_MS = 500;
  var PROTOCOL_VERSION = 1;

  // HMAC-SHA256 (pure JS so it runs reliably in Hermes without WebCrypto)
  var K = [];
  var H0 = [];
  (function initSha256() {
    var n = 2;
    var i = 0;
    function frac(x) { return ((x - Math.floor(x)) * 4294967296) | 0; }
    while (i < 64) {
      var prime = true;
      for (var d = 2; d * d <= n; d++) {
        if (n % d === 0) { prime = false; break; }
      }
      if (prime) {
        if (i < 8) H0[i] = frac(Math.pow(n, 1 / 2));
        K[i++] = frac(Math.pow(n, 1 / 3));
      }
      n++;
    }
  })();

  function utf8Bytes(str) {
    var encoded = unescape(encodeURIComponent(String(str)));
    var out = [];
    for (var i = 0; i < encoded.length; i++) out.push(encoded.charCodeAt(i));
    return out;
  }

  function rotr(x, n) {
    return (x >>> n) | (x << (32 - n));
  }

  function sha256(bytes) {
    var m = bytes.slice();
    var bits = bytes.length * 8;
    var H = H0.slice();
    var w = [];
    var i;
    var offset;
    m.push(128);
    while (m.length % 64 !== 56) m.push(0);
    for (i = 7; i >= 0; i--) m.push(Math.floor(bits / Math.pow(2, i * 8)) & 255);
    for (offset = 0; offset < m.length; offset += 64) {
      for (i = 0; i < 64; i++) {
        if (i < 16) {
          w[i] = (m[offset + 4 * i] << 24) |
            (m[offset + 4 * i + 1] << 16) |
            (m[offset + 4 * i + 2] << 8) |
            m[offset + 4 * i + 3];
        } else {
          var s0 = rotr(w[i - 15], 7) ^ rotr(w[i - 15], 18) ^ (w[i - 15] >>> 3);
          var s1 = rotr(w[i - 2], 17) ^ rotr(w[i - 2], 19) ^ (w[i - 2] >>> 10);
          w[i] = (w[i - 16] + s0 + w[i - 7] + s1) | 0;
        }
      }
      var a = H[0], b = H[1], c = H[2], d = H[3], e = H[4], f = H[5], g = H[6], h = H[7];
      for (i = 0; i < 64; i++) {
        var S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
        var ch = (e & f) ^ (~e & g);
        var t1 = (h + S1 + ch + K[i] + w[i]) | 0;
        var S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
        var maj = (a & b) ^ (a & c) ^ (b & c);
        var t2 = (S0 + maj) | 0;
        h = g; g = f; f = e; e = (d + t1) | 0; d = c; c = b; b = a; a = (t1 + t2) | 0;
      }
      H[0] = (H[0] + a) | 0;
      H[1] = (H[1] + b) | 0;
      H[2] = (H[2] + c) | 0;
      H[3] = (H[3] + d) | 0;
      H[4] = (H[4] + e) | 0;
      H[5] = (H[5] + f) | 0;
      H[6] = (H[6] + g) | 0;
      H[7] = (H[7] + h) | 0;
    }
    var out = [];
    for (i = 0; i < 8; i++) {
      out.push((H[i] >>> 24) & 255, (H[i] >>> 16) & 255, (H[i] >>> 8) & 255, H[i] & 255);
    }
    return out;
  }

  function hmac(key, msg) {
    var k = utf8Bytes(key);
    if (k.length > 64) k = sha256(k);
    while (k.length < 64) k.push(0);
    var ipad = [];
    var opad = [];
    for (var i = 0; i < 64; i++) {
      ipad.push(k[i] ^ 0x36);
      opad.push(k[i] ^ 0x5c);
    }
    var inner = sha256(ipad.concat(utf8Bytes(msg)));
    var digest = sha256(opad.concat(inner));
    var hex = "";
    for (var j = 0; j < digest.length; j++) {
      hex += (digest[j] < 16 ? "0" : "") + digest[j].toString(16);
    }
    return hex;
  }

  function safeEqual(a, b) {
    if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
    var diff = 0;
    for (var i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
    return diff === 0;
  }

  var DEFAULTS = {
    enabled: true,
    guild: true,
    dm: true,
    group: true,
    duration: true,
    channelName: true,
    micStatus: true,
    speakingIndicator: true,
    showMembers: true,
    mute: true,
    deafen: true,
    leave: true,
    lockscreen: true,
    fallback: true,
    debug: false,
    token: ""
  };

  var FLUX_EVENTS = [
    "VOICE_CHANNEL_SELECT",
    "VOICE_STATE_UPDATES",
    "VOICE_CHANNEL_EFFECT_SEND",
    "SPEAKING",
    "LOCAL_SPEAKING_STATE_CHANGED",
    "CHANNEL_UPDATES",
    "CALL_CREATE",
    "CALL_UPDATE",
    "CALL_DELETE",
    "RTC_CONNECTION_STATE"
  ];

  var storage = null;
  var stores = null;
  var voiceActions = null;
  var channelActions = null;
  var dispatcher = null;
  var fluxHandlers = [];
  var storeListeners = [];
  var statusListeners = [];
  var ws = null;
  var authed = false;
  var reconnectTimer = null;
  var reconnectDelay = 0;
  var running = false;
  var channelId = null;
  var startedAt = 0;
  var lastSent = "";
  var soundTimers = Object.create(null);
  function clearSounds() {
    Object.keys(soundTimers).forEach(function (id) { clearTimeout(soundTimers[id]); });
    soundTimers = Object.create(null);
  }
  var speakingUsers = {};
  var knownMembers = {};
  var hasMemberBaseline = false;
  var lastCallEvent = null;
  var clientNonce = "";
  var serverNonce = "";
  var statusText = "Nicht gestartet";
  var lastError = "";
  var lastConnectedAt = 0;

  function ensureDefaults(target) {
    if (!target) return;
    var keys = Object.keys(DEFAULTS);
    for (var i = 0; i < keys.length; i++) {
      var k = keys[i];
      if (target[k] === undefined) target[k] = DEFAULTS[k];
    }
  }

  function setStatus(nextStatus, err) {
    statusText = nextStatus;
    if (err !== undefined) lastError = err ? String(err) : "";
    for (var i = 0; i < statusListeners.length; i++) {
      safeCall(statusListeners[i]);
    }
  }

  function log() {
    if (storage && storage.debug && vendetta && vendetta.logger && typeof vendetta.logger.log === "function") {
      vendetta.logger.log.apply(vendetta.logger, ["[VoiceIsland]"].concat([].slice.call(arguments)));
    }
  }

  function logError() {
    if (vendetta && vendetta.logger && typeof vendetta.logger.error === "function") {
      vendetta.logger.error.apply(vendetta.logger, ["[VoiceIsland]"].concat([].slice.call(arguments)));
    }
  }

  function safeCall(fn, fallback) {
    try { return fn(); }
    catch (e) { log("error:", String(e)); return fallback; }
  }

  function normalizedToken() {
    var raw = storage && typeof storage.token === "string" ? storage.token : "";
    return raw.trim().toLowerCase();
  }

  function isValidTokenFormat(tok) {
    return typeof tok === "string" && tok.length > 0 && tok.length <= 256;
  }

  function getCurrentUserId() {
    if (!stores || !stores.user || typeof stores.user.getCurrentUser !== "function") return null;
    var me = safeCall(function () { return stores.user.getCurrentUser(); }, null);
    return me && me.id ? String(me.id) : null;
  }

  function getOwnVoiceState(guildId, meId) {
    if (!stores || !stores.voice || !meId) return null;
    return safeCall(function () {
      // Endcord Mobile Next / Discord 353.11 uses getVoiceStateForUser(userId)
      if (typeof stores.voice.getVoiceStateForUser === "function") {
        var byUser = stores.voice.getVoiceStateForUser(meId);
        if (byUser) return byUser;
      }
      if (typeof stores.voice.getVoiceState === "function") {
        return stores.voice.getVoiceState(guildId || null, meId) || null;
      }
      return null;
    }, null);
  }

  function classifyChannel(channel) {
    if (!channel) return "guild";
    if (channel.type === 1) return "dm";
    if (channel.type === 3) return "group";
    // Guild voice (2) and stage channels (13)
    return "guild";
  }

  function resolveChannelName(channel, kind) {
    if (!channel) return "";
    if (channel.name) {
      if (kind === "guild" && stores && stores.guild && channel.guild_id) {
        var guild = safeCall(function () { return stores.guild.getGuild(channel.guild_id); }, null);
        if (guild && guild.name) return channel.name + " · " + guild.name;
      }
      return String(channel.name);
    }
    if (channel.recipients && channel.recipients.length && stores && stores.user) {
      var names = [];
      for (var i = 0; i < channel.recipients.length; i++) {
        var rid = channel.recipients[i];
        var u = safeCall(function () { return stores.user.getUser(rid); }, null);
        var label = u && (u.globalName || u.username);
        if (label) names.push(String(label));
      }
      if (names.length) return names.join(", ");
    }
    return kind === "dm" ? "Privater Anruf" : kind === "group" ? "Gruppenanruf" : "Discord-Voice";
  }

  function defaultTitleForKind(kind) {
    if (kind === "dm") return "Privater Anruf";
    if (kind === "group") return "Gruppenanruf";
    return "Discord-Anruf";
  }

  function getGuildName(channel, kind) {
    if (kind !== "guild" || !channel || !stores || !stores.guild || !channel.guild_id) return "";
    var guild = safeCall(function () { return stores.guild.getGuild(channel.guild_id); }, null);
    return guild && guild.name ? String(guild.name) : "";
  }

  function getMemberCount(chId) {
    if (!chId || !stores || !stores.voice || typeof stores.voice.getVoiceStatesForChannel !== "function") return 0;
    var map = safeCall(function () { return stores.voice.getVoiceStatesForChannel(chId); }, null);
    if (!map || typeof map !== "object") return 0;
    return Object.keys(map).length;
  }

  function getUserAvatarUrl(userId) {
    if (!userId || !stores || !stores.user || typeof stores.user.getUser !== "function") return "";
    var u = safeCall(function () { return stores.user.getUser(userId); }, null);
    if (!u) return "";
    if (typeof u.getAvatarURL === "function") {
      var fromMethod = safeCall(function () { return u.getAvatarURL(false, 128); }, "");
      if (typeof fromMethod === "string" && fromMethod.indexOf("https://") === 0) return fromMethod;
    }
    if (u.avatar && typeof u.avatar === "string" && u.id) {
      return "https://cdn.discordapp.com/avatars/" + String(u.id) + "/" + u.avatar + ".png?size=128";
    }
    return "";
  }

  function getMembers(chId, meId) {
    if (!chId || !stores || !stores.voice || typeof stores.voice.getVoiceStatesForChannel !== "function") return [];
    var map = safeCall(function () { return stores.voice.getVoiceStatesForChannel(chId); }, null);
    if (!map || typeof map !== "object") return [];
    var keys = Object.keys(map);
    var out = [];
    for (var i = 0; i < keys.length; i++) {
      var uid = String(keys[i]);
      var vs = map[uid] || {};
      var isMe = !!(meId && uid === meId);
      var displayName = isMe ? "Du" : (getUserDisplayName(uid) || "Nutzer");
      var mMuted = !!(vs.selfMute || vs.mute || vs.suppress);
      var mDeaf = !!(vs.selfDeaf || vs.deaf);
      out.push({
        id: uid,
        name: displayName,
        avatarUrl: getUserAvatarUrl(uid),
        muted: mMuted,
        deafened: mDeaf,
        speaking: !!(storage.speakingIndicator && speakingUsers[uid] && !mMuted && !mDeaf),
        soundboard: soundTimers[uid] !== undefined,
        video: !!vs.selfVideo,
        screenShare: !!vs.selfStream,
        isMe: isMe
      });
    }
    out.sort(function (a, b) {
      if (a.isMe !== b.isMe) return a.isMe ? -1 : 1;
      if (keys.length > 8 && a.soundboard !== b.soundboard) return a.soundboard ? -1 : 1;
      if (keys.length > 8 && a.speaking !== b.speaking) return a.speaking ? -1 : 1;
      return a.name.localeCompare(b.name);
    });
    return out;
  }

  function getUserDisplayName(userId) {
    if (!userId || !stores || !stores.user || typeof stores.user.getUser !== "function") return "";
    var u = safeCall(function () { return stores.user.getUser(userId); }, null);
    return u && (u.globalName || u.username) ? String(u.globalName || u.username) : "";
  }

  function getSpeakingSummary(meId) {
    var ids = Object.keys(speakingUsers);
    var names = [];
    var selfSpeaking = false;
    for (var i = 0; i < ids.length; i++) {
      var id = ids[i];
      if (!speakingUsers[id]) continue;
      if (meId && id === meId) {
        selfSpeaking = true;
        names.unshift("Du");
      } else {
        var display = getUserDisplayName(id);
        if (display) names.push(display);
      }
    }
    return {
      speaking: ids.length > 0,
      selfSpeaking: selfSpeaking,
      names: names.slice(0, 3)
    };
  }

  function snapshot() {
    var nextId = stores && stores.selected && typeof stores.selected.getVoiceChannelId === "function"
      ? (stores.selected.getVoiceChannelId() || null)
      : null;

    if (nextId !== channelId) {
      log("channel changed:", channelId, "->", nextId);
      channelId = nextId;
      startedAt = nextId ? Date.now() : 0;
      clearSounds();
      speakingUsers = {};
      knownMembers = {};
      hasMemberBaseline = false;
      lastCallEvent = null;
      lastSent = "";
    }

    if (!storage || !storage.enabled || !nextId) {
      return { t: "state", v: PROTOCOL_VERSION, inCall: false };
    }

    var channel = stores && stores.channel && typeof stores.channel.getChannel === "function"
      ? stores.channel.getChannel(nextId)
      : null;

    if (!channel) {
      return { t: "state", v: PROTOCOL_VERSION, inCall: false };
    }

    var kind = classifyChannel(channel);
    if (!storage[kind]) {
      return { t: "state", v: PROTOCOL_VERSION, inCall: false };
    }

    var meId = getCurrentUserId();
    var serverState = getOwnVoiceState(channel.guild_id, meId);
    var selfMuted = !!(stores.media && typeof stores.media.isSelfMute === "function" && stores.media.isSelfMute());
    var selfDeafened = !!(stores.media && typeof stores.media.isSelfDeaf === "function" && stores.media.isSelfDeaf());
    var serverMuted = !!(serverState && serverState.mute);
    var serverDeafened = !!(serverState && serverState.deaf);
    var video = !!(stores.media && typeof stores.media.isVideoEnabled === "function" && stores.media.isVideoEnabled());
    var screenShare = !!(stores.media && typeof stores.media.isScreenSharing === "function" && stores.media.isScreenSharing());
    var name = resolveChannelName(channel, kind);
    var guildName = getGuildName(channel, kind);
    var memberCount = storage.showMembers ? getMemberCount(nextId) : 0;
    var members = storage.showMembers ? getMembers(nextId, meId) : [];

    for (var i = 0; i < members.length; i++) {
      if (!members[i].isMe) continue;
      members[i].deafened = selfDeafened || serverDeafened;
      members[i].muted = selfMuted || serverMuted || members[i].deafened || members[i].muted;
      if (members[i].muted) members[i].speaking = false;
      break;
    }
    if (selfMuted || selfDeafened || serverMuted || serverDeafened) delete speakingUsers[meId];

    // Join-/Leave-Erkennung (erst ab zweitem Snapshot, niemals beim eigenen Beitritt)
    if (storage.showMembers) {
      var nextMap = {};
      for (var mi = 0; mi < members.length; mi++) nextMap[members[mi].id] = members[mi].name;
      if (hasMemberBaseline) {
        var addedId = null;
        var nextKeys = Object.keys(nextMap);
        for (var ai = 0; ai < nextKeys.length; ai++) {
          var ak = nextKeys[ai];
          if (!knownMembers[ak] && ak !== meId) { addedId = ak; break; }
        }
        var removedId = null;
        var prevKeys = Object.keys(knownMembers);
        for (var ri = 0; ri < prevKeys.length; ri++) {
          var rk = prevKeys[ri];
          if (!nextMap[rk] && rk !== meId) { removedId = rk; break; }
        }
        if (addedId) {
          lastCallEvent = { type: "join", name: nextMap[addedId], at: Date.now() };
        } else if (removedId) {
          lastCallEvent = { type: "leave", name: knownMembers[removedId], at: Date.now() };
        }
      } else {
        hasMemberBaseline = true;
      }
      knownMembers = nextMap;
    } else {
      clearSounds();
      knownMembers = {};
      hasMemberBaseline = false;
      lastCallEvent = null;
    }

    var sp = storage.speakingIndicator ? getSpeakingSummary(meId) : { speaking: false, selfSpeaking: false, names: [] };

    return {
      t: "state",
      v: PROTOCOL_VERSION,
      inCall: true,
      channelId: String(nextId),
      kind: kind,
      title: storage.channelName && name ? name : defaultTitleForKind(kind),
      guildName: storage.channelName ? guildName : "",
      muted: !!(selfMuted || serverMuted),
      deafened: !!(selfDeafened || serverDeafened),
      selfMuted: selfMuted,
      selfDeafened: selfDeafened,
      serverMuted: serverMuted,
      serverDeafened: serverDeafened,
      speaking: sp.speaking,
      selfSpeaking: sp.selfSpeaking,
      speakingNames: storage.showMembers ? sp.names : [],
      memberCount: memberCount,
      members: members.slice(0, 12),
      event: lastCallEvent,
      video: video,
      screenShare: screenShare,
      startedAt: startedAt,
      duration: !!storage.duration,
      micStatus: !!storage.micStatus,
      speakingIndicator: !!storage.speakingIndicator,
      mute: !!storage.mute,
      deafen: !!storage.deafen,
      leave: !!storage.leave,
      lockscreen: !!storage.lockscreen,
      fallback: !!storage.fallback
    };
  }

  function clearReconnectTimer() {
    if (reconnectTimer !== null) {
      clearTimeout(reconnectTimer);
      reconnectTimer = null;
    }
  }

  function sendJson(obj) {
    if (!ws) return false;
    try {
      ws.send(JSON.stringify(obj));
      return true;
    } catch (e) {
      log("send failed:", String(e));
      return false;
    }
  }

  function closeSocket() {
    clearReconnectTimer();
    var old = ws;
    ws = null;
    authed = false;
    lastSent = "";
    if (old) {
      safeCall(function () { old.close(); });
    }
  }

  function sendInactiveAndClose() {
    if (authed) {
      sendJson({ t: "state", v: PROTOCOL_VERSION, inCall: false });
    }
    closeSocket();
  }

  function update() {
    if (!running) return;
    var snap = safeCall(snapshot, null);
    if (!snap) {
      setStatus("Fehler: Discord-Daten nicht lesbar", "snapshot failed");
      return;
    }
    if (!snap.inCall) {
      sendInactiveAndClose();
      reconnectDelay = 0;
      if (!storage.enabled) setStatus("Deaktiviert", "");
      else setStatus("Bereit (kein aktiver Anruf)", "");
      return;
    }
    var tok = normalizedToken();
    if (!isValidTokenFormat(tok)) {
      sendInactiveAndClose();
      setStatus("Kopplungscode fehlt", "");
      return;
    }
    if (!ws) {
      if (reconnectTimer === null) connect();
      return;
    }
    if (!authed) return;
    var payload = JSON.stringify(snap);
    if (payload !== lastSent) {
      if (sendJson(snap)) {
        lastSent = payload;
        log("state sent:", snap.kind, snap.channelId, "muted=" + snap.muted, "deaf=" + snap.deafened);
      }
    }
  }

  function scheduleReconnect() {
    if (!running || !channelId || reconnectTimer !== null) return;
    if (!storage || !storage.enabled || !isValidTokenFormat(normalizedToken())) return;
    reconnectDelay = reconnectDelay
      ? Math.min(reconnectDelay * 2, MAX_BACKOFF_MS)
      : INITIAL_BACKOFF_MS;
    log("reconnect in", reconnectDelay, "ms");
    reconnectTimer = setTimeout(function () {
      reconnectTimer = null;
      update();
    }, reconnectDelay);
  }

  function connect() {
    var sock;
    try {
      sock = new WebSocket(WS_URL);
    } catch (e) {
      setStatus("Verbindung blockiert (lokaler WebSocket nicht erlaubt)", e && e.message ? e.message : String(e));
      scheduleReconnect();
      return;
    }
    ws = sock;
    authed = false;
    lastSent = "";
    setStatus("Verbinde mit Begleit-App…", "");

    sock.onopen = function () {
      if (sock !== ws) return;
      log("socket opened");
    };

    sock.onmessage = function (ev) {
      if (sock !== ws) return;
      safeCall(function () {
        var data = ev && typeof ev.data === "string" ? JSON.parse(ev.data) : null;
        if (data && typeof data === "object") receive(data);
      });
    };

    sock.onerror = function (ev) {
      if (sock !== ws) return;
      var msg = ev && ev.message ? String(ev.message) : "Verbindungsfehler";
      log("socket error:", msg);
      lastError = msg;
    };

    sock.onclose = function (ev) {
      if (sock !== ws) return;
      var reason = ev && ev.reason ? String(ev.reason) : "";
      log("socket closed", ev && ev.code, reason);
      ws = null;
      authed = false;
      lastSent = "";
      if (!running || !channelId) {
        setStatus("Bereit (kein aktiver Anruf)", "");
        return;
      }
      setStatus("Begleit-App nicht erreichbar oder Kopplungscode falsch", reason || lastError);
      scheduleReconnect();
    };
  }

  function makeNonce() {
    return Date.now().toString(36) + "-" + Math.random().toString(36).slice(2) + "-" + Math.random().toString(36).slice(2);
  }

  function handleCommand(m) {
    if (!channelId || String(m.channelId || "") !== String(channelId)) {
      log("ignoring command for stale/different channel:", m.channelId, "active:", channelId);
      return;
    }
    if (m.action === "mute") {
      var wantMuted = !!m.value;
      var curMuted = !!(stores.media && typeof stores.media.isSelfMute === "function" && stores.media.isSelfMute());
      if (curMuted !== wantMuted && typeof voiceActions.toggleSelfMute === "function") {
        log("cmd toggleSelfMute ->", wantMuted);
        voiceActions.toggleSelfMute();
      }
    } else if (m.action === "deafen") {
      var wantDeaf = !!m.value;
      var curDeaf = !!(stores.media && typeof stores.media.isSelfDeaf === "function" && stores.media.isSelfDeaf());
      if (curDeaf !== wantDeaf && typeof voiceActions.toggleSelfDeaf === "function") {
        log("cmd toggleSelfDeaf ->", wantDeaf);
        voiceActions.toggleSelfDeaf();
      }
    } else if (m.action === "leave") {
      log("cmd leave channel", channelId);
      if (typeof channelActions.disconnect === "function") {
        channelActions.disconnect();
      } else if (typeof channelActions.selectVoiceChannel === "function") {
        channelActions.selectVoiceChannel(null);
      }
    } else {
      log("unknown command ignored:", m.action);
      return;
    }
    update();
  }

  function receive(m) {
    var tok = normalizedToken();
    if (!isValidTokenFormat(tok)) {
      closeSocket();
      setStatus("Kopplungscode fehlt", "");
      return;
    }

    if (m.t === "challenge" && typeof m.n === "string" && m.n.length > 0) {
      serverNonce = m.n;
      clientNonce = makeNonce();
      sendJson({
        t: "auth",
        n: clientNonce,
        mac: hmac(tok, "client:" + serverNonce + ":" + clientNonce)
      });
      return;
    }

    if (m.t === "ok") {
      var expected = hmac(tok, "server:" + clientNonce + ":" + serverNonce);
      if (!safeEqual(String(m.mac || ""), expected)) {
        log("server HMAC mismatch, closing socket");
        closeSocket();
        setStatus("Kopplungscode stimmt nicht überein", "HMAC mismatch");
        scheduleReconnect();
        return;
      }
      authed = true;
      reconnectDelay = 0;
      lastConnectedAt = Date.now();
      setStatus("Verbunden", "");
      update();
      return;
    }

    if (m.t === "cmd" && authed) {
      handleCommand(m);
    }
  }

  function registerListeners() {
    unregisterListeners();

    // Lightweight store listeners only for direct voice channel & local mic/deaf changes
    var listenedStores = ["selected", "media"];
    for (var i = 0; i < listenedStores.length; i++) {
      var s = stores[listenedStores[i]];
      if (s && typeof s.addChangeListener === "function") {
        s.addChangeListener(update);
        storeListeners.push({ store: s, fn: update });
      }
    }

    // Targeted Flux events avoid waking up on every message/typing/presence update
    if (dispatcher && typeof dispatcher.subscribe === "function") {
      function makeHandler(eventName) {
        return function (payload) {
          if (!running) return;
          if (eventName === "VOICE_CHANNEL_EFFECT_SEND") {
            if (!channelId || !payload || !storage.showMembers) return;
            var effect = payload.effect || payload;
            var source = String(effect.userId || effect.user_id || payload.userId || "");
            var room = effect.channelId || effect.channel_id || payload.channelId;
            if (String(room) !== String(channelId) || !knownMembers[source]) return;
            if (effect.soundId == null && effect.sound_id == null) return;
            if (soundTimers[source] !== undefined) clearTimeout(soundTimers[source]);
            soundTimers[source] = setTimeout(function () {
              delete soundTimers[source];
              update();
            }, 1800);
            update();
            return;
          }
          if (eventName === "SPEAKING" || eventName === "LOCAL_SPEAKING_STATE_CHANGED") {
            if (!channelId || !payload) return;
            if (payload.channelId && String(payload.channelId) !== String(channelId)) return;
            var meUid = getCurrentUserId();
            var uid = payload.userId ? String(payload.userId) : (eventName === "LOCAL_SPEAKING_STATE_CHANGED" ? meUid : null);
            if (!uid) return;
            var isTalking = !!(payload.speakingFlags || payload.isSpeaking);
            var wasTalking = !!speakingUsers[uid];
            if (isTalking === wasTalking) return;
            if (isTalking) speakingUsers[uid] = true;
            else delete speakingUsers[uid];
            update();
            return;
          } else if (eventName === "VOICE_STATE_UPDATES") {
            var states = payload && payload.voiceStates;
            if (!states || !states.length) return;
            var me = getCurrentUserId();
            var relevant = false;
            for (var j = 0; j < states.length; j++) {
              var st = states[j];
              if (st && st.userId && st.channelId !== channelId) {
                if (speakingUsers[st.userId]) delete speakingUsers[st.userId];
                if (knownMembers[st.userId]) relevant = true;
              }
              if (st && ((me && st.userId === me) || (channelId && st.channelId === channelId))) {
                relevant = true;
              }
            }
            if (!relevant) return;
          } else if (eventName === "CHANNEL_UPDATES") {
            var channels = payload && payload.channels;
            if (!channelId || !channels || !channels.length) return;
            var matches = false;
            for (var k = 0; k < channels.length; k++) {
              if (channels[k] && channels[k].id === channelId) {
                matches = true;
                break;
              }
            }
            if (!matches) return;
          } else if (eventName === "CALL_CREATE" || eventName === "CALL_UPDATE" || eventName === "CALL_DELETE") {
            if (payload && payload.channelId && channelId && payload.channelId !== channelId) return;
          }
          update();
        };
      }

      for (var e = 0; e < FLUX_EVENTS.length; e++) {
        var evt = FLUX_EVENTS[e];
        var handler = makeHandler(evt);
        dispatcher.subscribe(evt, handler);
        fluxHandlers.push({ event: evt, fn: handler });
      }
    } else if (stores.voice && typeof stores.voice.addChangeListener === "function") {
      // Fallback if FluxDispatcher is unavailable
      stores.voice.addChangeListener(update);
      storeListeners.push({ store: stores.voice, fn: update });
    }
  }

  function unregisterListeners() {
    for (var i = 0; i < fluxHandlers.length; i++) {
      var entry = fluxHandlers[i];
      if (dispatcher && typeof dispatcher.unsubscribe === "function") {
        safeCall(function () { dispatcher.unsubscribe(entry.event, entry.fn); });
      }
    }
    fluxHandlers = [];

    for (var j = 0; j < storeListeners.length; j++) {
      var sl = storeListeners[j];
      if (sl.store && typeof sl.store.removeChangeListener === "function") {
        safeCall(function () { sl.store.removeChangeListener(sl.fn); });
      }
    }
    storeListeners = [];
  }

  function reconnectNow() {
    if (!running) return;
    closeSocket();
    reconnectDelay = 0;
    update();
  }

  function onLoad() {
    storage = vendetta.plugin.storage;
    ensureDefaults(storage);
    try {
      var metro = vendetta.metro;
      stores = {
        selected: metro.findByStoreName("SelectedChannelStore"),
        channel: metro.findByStoreName("ChannelStore"),
        media: metro.findByStoreName("MediaEngineStore"),
        voice: metro.findByStoreName("VoiceStateStore"),
        user: metro.findByStoreName("UserStore"),
        guild: metro.findByStoreName("GuildStore")
      };
      dispatcher = metro.common && metro.common.FluxDispatcher ? metro.common.FluxDispatcher : null;
      voiceActions = metro.findByProps("toggleSelfMute", "toggleSelfDeaf");
      channelActions = metro.findByProps("selectVoiceChannel", "disconnect") || metro.findByProps("selectVoiceChannel");

      var missing = [];
      var requiredStores = ["selected", "channel", "media", "voice", "user"];
      for (var i = 0; i < requiredStores.length; i++) {
        if (!stores[requiredStores[i]]) missing.push(requiredStores[i]);
      }
      if (!voiceActions) missing.push("voiceActions");
      if (!channelActions) missing.push("channelActions");
      if (missing.length) throw new Error("fehlt: " + missing.join(", "));

      running = true;
      registerListeners();
      setStatus("Initialisiert", "");
      update();
    } catch (e) {
      running = false;
      unregisterListeners();
      setStatus("Nicht kompatibel: " + (e && e.message ? e.message : String(e)), e);
      logError("onLoad failed:", e);
    }
  }

  function onUnload() {
    unregisterListeners();
    running = false;
    clearSounds();
    sendInactiveAndClose();
    channelId = null;
    startedAt = 0;
    speakingUsers = {};
    knownMembers = {};
    hasMemberBaseline = false;
    lastCallEvent = null;
    reconnectDelay = 0;
    clientNonce = "";
    serverNonce = "";
    setStatus("Beendet", "");
  }

  var SETTING_GROUPS = [
    {
      title: "Anzeige",
      items: [
        ["enabled", "Voice Island aktivieren", "Zeigt laufende Voice-Anrufe als Live Update an."],
        ["guild", "Server-Voice-Channels", "Voice- und Stage-Channels auf Servern."],
        ["dm", "Private Anrufe", "Direktanrufe (DM-Calls)."],
        ["group", "Gruppenanrufe", "Anrufe in Gruppen-DMs."],
        ["duration", "Gesprächsdauer", "Zählt ab Erkennung des Anrufs."],
        ["channelName", "Channel-Name", "Zeigt den Namen des Channels oder Gesprächspartners."],
        ["micStatus", "Mikrofonstatus", "Zeigt Stumm, Full-Mute oder Mikrofon an."],
        ["speakingIndicator", "Sprechlinie (Waveform)", "Weiße Linie bei Stille, animierte grüne Welle beim Sprechen."],
        ["showMembers", "Teilnehmerliste", "Zeigt an, wer im Call ist (inkl. Stumm/Full-Mute/Video)."]
      ]
    },
    {
      title: "Anrufsteuerung",
      items: [
        ["mute", "Stumm-Taste", "Echtes Stummschalten."],
        ["deafen", "Full-Mute-Taste", "Audio und Mikrofon komplett stummschalten."],
        ["leave", "Verlassen-Taste", "Verlässt den aktuellen Voice-Channel (nutzt CallStyle)."],
        ["lockscreen", "Sperrbildschirm", "Aktionen erfordern ab Android 12 eine Entsperrung."]
      ]
    },
    {
      title: "Diagnose",
      items: [
        ["fallback", "Benachrichtigungs-Fallback", "Normale Benachrichtigung, falls Live Updates blockiert sind."],
        ["debug", "Debug-Modus", "Schreibt Ereignisse ins Endcord-Log (ohne Kopplungscode)."]
      ]
    }
  ];

  function resolveThemeColors(RN) {
    var dark = true;
    if (RN && RN.Appearance && typeof RN.Appearance.getColorScheme === "function") {
      dark = RN.Appearance.getColorScheme() !== "light";
    }
    return {
      dark: dark,
      bg: dark ? "#101216" : "#F5F6F8",
      surface: dark ? "#1C2026" : "#FFFFFF",
      text: dark ? "#F3F4F6" : "#17191E",
      secondary: dark ? "#AEB5C0" : "#535B68",
      accent: dark ? "#C1C9FF" : "#4654B8",
      onAccent: dark ? "#191D33" : "#FFFFFF",
      ok: dark ? "#69D6A0" : "#176B45",
      warn: dark ? "#E7C27D" : "#8C5B00",
      danger: dark ? "#FF909A" : "#A62939",
      divider: dark ? "#30353F" : "#DDE1E7",
      input: dark ? "#101216" : "#F5F6F8"
    };
  }

  function statusDotColor(c) {
    if (statusText === "Verbunden") return c.ok;
    if (statusText.indexOf("Fehler") === 0 || statusText.indexOf("Nicht kompatibel") === 0 || statusText.indexOf("blockiert") >= 0) return c.danger;
    if (statusText.indexOf("fehlt") >= 0 || statusText.indexOf("nicht überein") >= 0 || statusText.indexOf("nicht erreichbar") >= 0 || statusText.indexOf("Verbinde") === 0) return c.warn;
    return c.secondary;
  }

  function Settings() {
    var React = vendetta.metro.common.React;
    var RN = vendetta.metro.common.ReactNative;
    var h = React.createElement;
    vendetta.storage.useProxy(vendetta.plugin.storage);
    var s = vendetta.plugin.storage;
    ensureDefaults(s);

    var tickState = React.useState(0);
    var setTick = tickState[1];
    var showTokenState = React.useState(false);
    var showToken = showTokenState[0];
    var setShowToken = showTokenState[1];

    React.useEffect(function () {
      var listener = function () { setTick(function (n) { return n + 1; }); };
      statusListeners.push(listener);
      return function () {
        var idx = statusListeners.indexOf(listener);
        if (idx >= 0) statusListeners.splice(idx, 1);
      };
    }, []);

    var c = resolveThemeColors(RN);
    var dot = statusDotColor(c);

    function setSetting(key, value) {
      s[key] = value;
      if (key === "token") {
        reconnectNow();
      } else {
        update();
      }
    }

    function resetDefaults() {
      var keys = Object.keys(DEFAULTS);
      for (var i = 0; i < keys.length; i++) {
        if (keys[i] === "token") continue;
        s[keys[i]] = DEFAULTS[keys[i]];
      }
      update();
    }

    function renderButton(label, onPress, bg, textColor, borderColor) {
      return h(
        RN.Pressable || RN.TouchableOpacity,
        {
          onPress: onPress,
          accessibilityRole: "button",
          style: {
            minHeight: 48,
            backgroundColor: bg || c.accent,
            borderColor: borderColor || "transparent",
            borderWidth: borderColor ? 1 : 0,
            borderRadius: 16,
            paddingVertical: 12,
            paddingHorizontal: 16,
            alignItems: "center",
            justifyContent: "center",
            marginTop: 12
          }
        },
        h(RN.Text, { style: { color: textColor || c.onAccent, fontWeight: "600", fontSize: 15 } }, label)
      );
    }

    function sectionHeader(text) {
      return h(RN.Text, {
        style: {
          color: c.secondary,
          fontWeight: "600",
          fontSize: 12,
          marginBottom: 8,
          marginLeft: 4,
          textTransform: "uppercase"
        }
      }, text);
    }

    var children = [
      h(RN.Text, {
        key: "title",
        style: { color: c.text, fontWeight: "600", fontSize: 28, marginBottom: 16 }
      }, "Voice Island"),
      sectionHeader("Verbindung"),
      h(
        RN.View,
        {
          key: "connection",
          style: {
            backgroundColor: c.surface,
            borderRadius: 20,
            padding: 16,
            marginBottom: 24
          }
        },
        h(
          RN.View,
          { style: { flexDirection: "row", alignItems: "center", marginBottom: 12 } },
          h(RN.View, { style: { width: 10, height: 10, borderRadius: 5, backgroundColor: dot, marginRight: 10 } }),
          h(RN.Text, { style: { color: c.text, fontSize: 16, fontWeight: "500", flex: 1 } }, statusText)
        ),
        lastError
          ? h(RN.Text, { style: { color: c.danger, fontSize: 13, marginBottom: 8 } }, lastError)
          : null,
        lastConnectedAt
          ? h(RN.Text, { style: { color: c.secondary, fontSize: 12, marginBottom: 10 } }, "Zuletzt verbunden: " + new Date(lastConnectedAt).toLocaleTimeString())
          : null,
        h(RN.Text, { style: { color: c.secondary, fontSize: 12, marginBottom: 6 } }, "Kopplungscode (nur lokal · 127.0.0.1:" + PORT + ")"),
        h(RN.TextInput, {
          style: {
            color: c.text,
            backgroundColor: c.input,
            borderWidth: 1,
            borderColor: c.divider,
            borderRadius: 12,
            paddingVertical: 11,
            paddingHorizontal: 14,
            minHeight: 48
          },
          placeholder: "Code aus der Begleit-App",
          placeholderTextColor: c.secondary,
          autoCapitalize: "none",
          autoCorrect: false,
          secureTextEntry: !showToken,
          value: s.token || "",
          onChangeText: function (v) { setSetting("token", v); }
        }),
        renderButton("Jetzt verbinden", reconnectNow, c.accent, c.onAccent),
        renderButton(showToken ? "Code verbergen" : "Code anzeigen", function () { setShowToken(!showToken); }, "transparent", c.text, c.divider)
      )
    ];

    for (var g = 0; g < SETTING_GROUPS.length; g++) {
      var group = SETTING_GROUPS[g];
      children.push(h(RN.View, { key: "hdr-" + g }, sectionHeader(group.title)));
      var rows = [];
      for (var r = 0; r < group.items.length; r++) {
        (function (item, idx) {
          rows.push(
            h(
              RN.View,
              {
                key: item[0],
                style: {
                  flexDirection: "row",
                  alignItems: "center",
                  minHeight: 56,
                  paddingVertical: 10,
                  borderTopWidth: idx === 0 ? 0 : 1,
                  borderTopColor: c.divider
                }
              },
              h(
                RN.View,
                { style: { flex: 1, paddingRight: 12 } },
                h(RN.Text, { style: { color: c.text, fontSize: 16 } }, item[1]),
                h(RN.Text, { style: { color: c.secondary, fontSize: 13, marginTop: 2 } }, item[2])
              ),
              h(RN.Switch, {
                value: !!s[item[0]],
                onValueChange: function (v) { setSetting(item[0], v); }
              })
            )
          );
        })(group.items[r], r);
      }
      children.push(
        h(
          RN.View,
          {
            key: "grp-" + g,
            style: {
              backgroundColor: c.surface,
              borderRadius: 20,
              paddingHorizontal: 16,
              paddingVertical: 4,
              marginBottom: 24
            }
          },
          rows
        )
      );
    }

    children.push(
      renderButton("Standardwerte wiederherstellen", resetDefaults, "transparent", c.danger, c.divider)
    );

    return h(
      RN.ScrollView,
      {
        style: { backgroundColor: c.bg },
        contentContainerStyle: { padding: 20, paddingBottom: 32 }
      },
      children
    );
  }

  return {
    onLoad: onLoad,
    onUnload: onUnload,
    settings: Settings,
    _hmac: hmac,
    _safeEqual: safeEqual,
    _getStatus: function () { return statusText; },
    _defaults: DEFAULTS,
    _reconnect: reconnectNow
  };
})()
