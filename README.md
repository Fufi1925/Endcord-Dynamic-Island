# Endcord Voice Island (App 0.8.0, Plugin 0.7.0)

Zeigt Discord-Voice-Channels und Anrufe aus **Endcord Mobile Next** als natives **Android 16/17 Live Update** (Promoted Ongoing Notification) an — auf Xiaomi/POCO mit HyperOS 3.1+/4 nach Systemrichtlinien für die native **Dynamic Island / Super Island**.

> **Transparenz-Hinweis:** Ein echtes Endcord-JS-Plugin kann auf Android keine eigene `POST_PROMOTED_NOTIFICATIONS`-Berechtigung deklarieren. Ob HyperOS 4 die promovierte Benachrichtigung tatsächlich als Island rendert und welche Tasten sichtbar sind, muss auf einem echten HyperOS-Gerät getestet werden. Der Fallback ist ausdrücklich eine normale interaktive Android-Anrufbenachrichtigung und **keine** Dynamic Island.

---

## Warum zwei Komponenten nötig sind (Recherche in `Endcord/endcord-mobile`)

Die Analyse des echten Quellcodes von [`Endcord/endcord-mobile`](https://github.com/Endcord/endcord-mobile) (Branch `next`) ergibt:

1. **JS-Plugins (`bundle/src/core/vendetta/plugins.ts` & `api.tsx`)**: Externe Plugins nutzen das Vendetta-Polymanifest-Format (`manifest.json` + `index.js` mit SHA-256-`hash`). `window.vendetta` stellt **keine** native Android-Benachrichtigungs- oder `RevengeBridge`-API für JS-Plugins bereit (`bundle/src/lib/api/native/` enthält nur `fs` und `loader`).
2. **EndcordXposed (`android/loader`) & Manifest (`ManifestPatcher.kt`)**: Native DEX-Plugins laufen im `com.discord`-Prozess, dessen `AndroidManifest.xml` **nicht** um `android.permission.POST_PROMOTED_NOTIFICATIONS` erweitert wird. Ohne Root oder neu signiertes Discord-APK kann ein Plugin diese Berechtigung nicht hinzufügen.
3. **Folge**: Für offizielle Android-Live-Updates **ohne Root** und **ohne Discord-Token** ist eine schlanke Begleit-APK (`companion/`) zwingend erforderlich. Beide Teile kommunizieren ausschließlich lokal über `ws://127.0.0.1:47615` mit gegenseitiger **HMAC-SHA256**-Authentifizierung (Constant-Time-Vergleich).

Die frühere Einzeldatei `native/VoiceLiveNotification.kt` (aus Commit `7545bee`) wurde geprüft, korrigiert (u. a. Kanal-Wichtigkeit `IMPORTANCE_DEFAULT` statt `IMPORTANCE_LOW`, `CallStyle`/`BigTextStyle`, `android.shortCriticalText`, `hasPromotableCharacteristics()`, `FLAG_PROMOTED_ONGOING`, `setDeleteIntent`) und direkt in `companion/app/src/main/java/dev/fufi/voiceisland/VoiceLiveNotification.kt` integriert.

---

## Zielumgebung & Kompatibilität

| Komponente | Geprüfter / anvisierter Stand |
| --- | --- |
| Endcord Mobile | Next-Branch (`7115d86-next`, Vendetta-Plugin-API) |
| Discord Android | 353.11 (`SelectedChannelStore`, `ChannelStore`, `MediaEngineStore`, `VoiceStateStore.getVoiceStateForUser`, `UserStore`, `GuildStore`, `toggleSelfMute`, `toggleSelfDeaf`, `selectVoiceChannel`, `disconnect`) |
| React Native | 0.86.0 / Hermes (reines JS-HMAC-SHA256 ohne WebCrypto) |
| Loader | EndcordXposed 1.0.0 |
| Android | 16 / 17 (SDK 36/37 für Live Updates; Begleit-App ab Android 12 / minSdk 31 als Fallback) |
| OEM / UI | Xiaomi / POCO HyperOS 4 (native Android Live Updates, Anzeige je nach Gerät und Systemversion) |

---

## Plugin-Installationslink

In Endcord Mobile unter **Einstellungen → Plugins → „+“ (Plugin hinzufügen)** folgende Adresse einfügen:

```text
https://raw.githubusercontent.com/Fufi1925/Endcord-Dynamic-Island/main/plugin/
```

*(Optional, falls GitHub Pages in den Repository-Einstellungen unter Settings → Pages → Source: „GitHub Actions“ aktiviert wird: `https://fufi1925.github.io/Endcord-Dynamic-Island/`)*

---

## Installation (Schritt für Schritt)

1. **Begleit-App installieren:** Aus dem neuesten [GitHub Release](https://github.com/Fufi1925/Endcord-Dynamic-Island/releases) (oder dem letzten grünen Lauf unter **Actions → Build → Artefakt `voice-island-apk`**) `app-debug.apk` herunterladen und installieren.
2. **Berechtigungen & Dienst starten:** App **Voice Island** öffnen → Benachrichtigungen erlauben → **„Dienst starten“**.
3. **Live Updates prüfen:** Unter **„Live-Update-Einstellungen“** sicherstellen, dass promovierte Benachrichtigungen für Voice Island erlaubt sind. In **„Akku- & App-Einstellungen (HyperOS)“** Akku auf **„Keine Einschränkungen“** setzen und bei Bedarf Autostart erlauben.
4. **Insel testen:** **„Testanruf starten“** antippen. Im Testmodus schalten **Mute**/**Deafen** den Zustand live um; **Auflegen** beendet den Test. Der Diagnosetext zeigt an, ob Android `FLAG_PROMOTED_ONGOING` gesetzt hat.
5. **Kopplungscode kopieren:** **„Code kopieren“** (auf Android 13+ als sensibel markiert).
6. **Endcord-Plugin installieren:** In Endcord den obigen Plugin-Link hinzufügen, **Voice Island** aktivieren und den Kopplungscode in den Plugin-Einstellungen einfügen.

---

## Nur die eingebaute Systemanzeige

Anrufe außerhalb der App erscheinen ausschließlich als native Android-Benachrichtigung. Ab Android 16 fordert Voice Island ein Live Update an, wenn das System dies erlaubt. Ohne Freigabe greift der konfigurierbare Benachrichtigungs-Fallback. Die App zeichnet keine eigene Island und benötigt keine Berechtigung zum Einblenden über anderen Apps.

- Unter dem Kanalnamen steht in der nativen Textzeile zum Beispiel „Alex, Mia +2“. Beitritt und Verlassen haben 4,5 Sekunden Vorrang. Beim Sprechen zeigt ein Punkt die aktiven Namen an. Mute, Full Mute und Soundboard werden ebenfalls berücksichtigt.
- Die sechs Balken sind ein Android-Animationssymbol mit 25 ms pro Bild. Sprechereignisse starten und stoppen die Bewegung. SystemUI kann die Animation abspielen oder nur ein Standbild zeigen. Sie ist keine Pegelmessung und es gibt keine garantierte Bildrate.
- Android bestimmt die Platzierung der Symbole und die endgültigen Tastenfarben. Die App gibt Blau als Akzent und Rot für Auflegen vor. Durch Antippen der Benachrichtigung gelangst du zu den Anrufdetails mit bis zu acht Profilbildern, Status und Überlaufzähler.
- [Android Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update) erlauben keine eigenen RemoteViews. Xiaomi verweist für Sprach- und Videoanrufe in den [Super-Island-Zulassungsregeln, Abschnitt 5](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2140) auf [CallKit](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2245). Die Begleit-App verwaltet selbst keine VoIP-Verbindung und meldet keinen zweiten Anruf an.

## Funktionen

- Automatische Erkennung von **Server-Voice-Channels** (inkl. Stage-Channels), **privaten Anrufen (DM)** und **Gruppenanrufen**.
- **Eventbasiert & sparsam:** Nutzt `FluxDispatcher` (`VOICE_CHANNEL_SELECT`, gefilterte `VOICE_STATE_UPDATES`, `CHANNEL_UPDATES`, `CALL_CREATE`/`CALL_UPDATE`/`CALL_DELETE`, `RTC_CONNECTION_STATE`) sowie ausschließlich Change-Listener auf `SelectedChannelStore` und `MediaEngineStore` (kein Polling, kein Lauschen auf `UserStore`/`ChannelStore`/`VoiceStateStore`).
- **Echtes Mute / Deafen:** Ruft Discord-eigene Aktionen `toggleSelfMute()` / `toggleSelfDeaf()` auf — **kein FakeMute**. Unterscheidet lokalen Self-Status und Server-Mute/-Deafen.
- **Call verlassen:** Nutzt `disconnect()` mit Fallback auf `selectVoiceChannel(null)`.
- **Kanalgebundene, idempotente Befehle:** Verhindert doppeltes Umschalten und verwirft veraltete Befehle nach einem Channel-Wechsel.
- **Gesprächsdauer & Channel-Name:** Chronometer ab Erkennung des Calls (wird beim Channel-Wechsel zurückgesetzt), Anzeige von Server-/Channel-Namen oder Gesprächspartnern.
- **Anrufdetails in der App:** Material-3-Navigation mit Übersicht, Kopplung und Optionen. Das Raster zeigt Sprecher grün, Soundboard blau, Stumm und Full Mute mit eigenen Symbolen. Die optionale FFT wertet nur bei geöffneter Anrufansicht während fremder Sprechaktivität den Geräteausgabemix aus.
- **Testanruf:** Mit „Sprechen testen“ die Systemanzeige prüfen. „Beitritt / Verlassen testen“ wechselt zwischen acht und neun Personen.
- **Hintergrund & Sperrbildschirm:** Foreground Service (`specialUse`), `VISIBILITY_PUBLIC`/`VISIBILITY_SECRET` umschaltbar; Mikrofon- und Headset-Aktionen verlangen ab Android 12 (`setAuthenticationRequired(true)`) das Entsperren.
- **Respektiert manuelles Wegwischen:** `setDeleteIntent` verhindert sofortiges Wiederaufpoppen für denselben Channel.
- **Sauberes Cleanup:** Beim Deaktivieren/Entladen des Plugins werden alle Flux-Abos, Store-Listener, Timer und der WebSocket sauber entfernt und `inCall: false` gemeldet.

### Plugin-Einstellungen (dauerhaft gespeichert via Endcord MMKV Storage)

- Dynamic Island aktivieren/deaktivieren
- Server-Voice-Channels
- Private Anrufe
- Gruppenanrufe
- Gesprächsdauer anzeigen
- Channel-Namen anzeigen
- Mikrofonstatus anzeigen
- Mute-Schaltfläche anzeigen
- Deafen-Schaltfläche anzeigen
- Call-verlassen-Schaltfläche anzeigen
- Sperrbildschirm-Unterstützung
- Benachrichtigungs-Fallback
- Debug-Modus
- Kopplungscode (maskierbar) + **„Jetzt neu verbinden“** + **„Standardeinstellungen wiederherstellen“**

---

## Sicherheit & Datenschutz

- **Keine** Discord-Tokens (bestätigt durch automatisierten Check analog zu Endcords `core/pluginScan.ts` — 0 `SERIOUS`-Funde).
- **Keine** Tracking-Dienste. Profilbilder kommen vom Discord-CDN.
- Anrufsteuerung nur lokal auf `127.0.0.1:47615` mit **gegenseitigem HMAC-SHA256-Challenge-Response** (Constant-Time-Vergleich).
- Keine Root-Rechte, keine Overlays, keine versteckte Mikrofonaktivierung.
- Alle PendingIntents sind unveränderlich. Stumm und Full Mute verlangen auf dem Sperrbildschirm eine Authentifizierung. Die Auflegen-Aktion stellt Android bereit.
- Berechtigungen: `INTERNET`, `POST_NOTIFICATIONS`, `POST_PROMOTED_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECORD_AUDIO` und `MODIFY_AUDIO_SETTINGS` für die optionale FFT.

---

## Fehlerbehebung

| Problem | Ursache / Lösung |
| --- | --- |
| **„Begleit-App nicht erreichbar oder Kopplungscode falsch“** | Begleit-App öffnen, „Dienst starten“ prüfen, Kopplungscode neu einfügen. In HyperOS Akku „Keine Einschränkungen“ & Autostart setzen. |
| **„Verbindung blockiert (lokaler WebSocket nicht erlaubt)“** | Laut `ManifestPatcher.kt` kann Discord unverschlüsselte lokale Verbindungen (`ws://127.0.0.1`) blockieren, sofern der Build ohne `usesCleartextTraffic` erstellt wurde. In diesem Fall muss der Transportweg angepasst werden (z. B. lokaler EndcordXposed-Bridge-Pfad in einem eigenen APK). |
| **Keine Dynamic Island trotz aktivem Anruf** | In der Begleit-App „Live Updates“ und „Vom System promoviert“ (`FLAG_PROMOTED_ONGOING`) prüfen. Auf Android < 16 oder ohne Promotion-Freigabe wird nur der Benachrichtigungs-Fallback angezeigt. |
| **Mute schaltet nicht hörbar stumm** | Prüfen, ob in Endcord „FakeMute“ aktiv ist oder ob ein Server-Mute vorliegt (wird in der Benachrichtigung als „Vom Server stummgeschaltet“ angezeigt). |
| **„Nicht kompatibel: fehlt …“** | Ein Discord-Modul wurde nach einem Discord-Update umbenannt. Den angezeigten Namen im Issue melden. |
| **APK-Update schlägt fehl** | CI-Debug-Builds besitzen wechselnde Signaturen. Alte Begleit-App deinstallieren, neue installieren und den neuen Kopplungscode in Endcord übernehmen. |

---

## Bekannte Grenzen & Verifikationsstatus

- **Automatisierte Tests (CI & lokal):** JavaScript-Manifest-Check, `pluginScan.ts`-Sicherheitsscan, Node-Tests für das Plugin und die Overlay-Regel, Kotlin-Unit-Tests (`ProtocolTest.kt`, `VoiceLiveNotificationTest.kt`) und Android-Debug-Build (`assembleDebug`).
- **Nur auf echtem HyperOS-4-Gerät prüfbar:** Ob HyperOS 4 die `CallStyle`/`BigTextStyle`-Notification mit `FLAG_PROMOTED_ONGOING` tatsächlich als Super Island rendert, welche Buttons in der eingeklappten/erweiterten Island erscheinen und ob Discord 353.11 im konkreten Endcord-Build `ws://127.0.0.1:47615` zulässt.
- **Gesprächsdauer:** Zählt ab dem Zeitpunkt, zu dem das Plugin den aktuellen Call erkennt (Discord gibt den exakten Beitrittszeitpunkt in den Stores nicht zuverlässig frei).
- **Ohne Verlassen-Taste:** Android erlaubt `CallStyle.forOngoingCall` nur mit Auflegen-Intent; wird die Taste ausgeblendet, wechselt die App auf `BigTextStyle` (ebenfalls Live-Update-förderfähig).

---

## Entwicklung & Build

```bash
# Plugin-Manifest aktualisieren / prüfen
node scripts/manifest.mjs
node scripts/manifest.mjs --check

# Manifest-, Syntax- und Endcord-pluginScan-Prüfung
node scripts/validate.mjs

# Plugin-Unit-Tests
node --test test/*.test.mjs

# Android-Begleit-App (JDK 17, Gradle 8.11.1, Android SDK 36)
gradle -p companion testDebugUnitTest assembleDebug
```

## Lizenz

MIT — siehe [`LICENSE`](LICENSE).
