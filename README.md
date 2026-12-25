# Endcord Voice Island (Testversion 0.1.0)

Zeigt Discord-Anrufe aus Endcord als Android Live Update. Ob HyperOS daraus eine Island macht, ist noch nicht auf einem Gerät geprüft.

Zwei Teile: ein Endcord-Plugin (`plugin/`) und eine Begleit-App (`companion/`). Die App ist nötig, weil ein JavaScript-Plugin keine eigene Android-Berechtigung ins Manifest eintragen kann. Beide sprechen nur über `127.0.0.1:47615`, gesichert durch einen Kopplungscode (HMAC, beide Richtungen). Kein Root, keine Discord-Tokens, kein externer Server.

## Installation
1. GitHub → Actions → letzter grüner Lauf „Build“ → Artefakt `voice-island-apk` herunterladen, entpacken, APK installieren (Android 12+).
2. App öffnen, Benachrichtigungen erlauben, „Dienst starten“, dann „Island testen“. Erscheint keine Island, unter „Live-Update-Einstellungen“ prüfen.
3. „Kopplungscode kopieren“.
4. In Endcord ein Plugin mit dieser Adresse hinzufügen (Repo muss öffentlich sein):
   `https://raw.githubusercontent.com/Fufi1925/Endcord-Dynamic-Island/main/plugin/`
5. Plugin aktivieren, Code in den Plugin-Einstellungen einfügen.

## Fehlerbehebung
- **„Begleit-App nicht erreichbar“:** Dienst starten, Code prüfen. In HyperOS für Voice Island Akku „Keine Einschränkungen“ und Autostart setzen. Nach Neustart des Handys den Dienst neu starten.
- **„Nicht kompatibel: fehlt …“:** Ein Discord-Modul wurde nicht gefunden. Meldung notieren.
- **Verbindung klappt nie:** Discord könnte unverschlüsselte lokale Verbindungen blockieren. Dann muss der Transportweg geändert werden.
- **Update der APK schlägt fehl:** Debug-Builds der CI haben wechselnde Signaturen. Alte App zuerst deinstallieren (neuer Kopplungscode).
- **Mute wirkt nicht:** FakeMute in Endcord ausschalten.

## Grenzen
- Die Gesprächsdauer zählt ab dem Zeitpunkt, an dem das Plugin den Call erkennt.
- Mute und Deafen verlangen auf dem Sperrbildschirm das Entsperren.
- Ohne Verlassen-Taste wird die Standardvorlage statt der Anrufvorlage verwendet.
- Der Fallback ist eine normale Benachrichtigung, keine Dynamic Island.
- Welche Tasten HyperOS in der Island zeigt, ist ungeprüft.

## Entwicklung
`node scripts/manifest.mjs` nach Änderungen an `plugin/index.js`, dann `node --test test/*.test.mjs`. APK: `gradle -p companion testDebugUnitTest assembleDebug` (JDK 17, Android SDK 36, Gradle 8.11.1).
Release: Tag `v0.1.0` pushen.
