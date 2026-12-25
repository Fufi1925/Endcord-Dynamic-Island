# Voice Island — verbindliche UI-Design-Spezifikation

Diese Datei ist bei jeder UI-Änderung zu lesen. Ziel: eine kleine, hochwertige native Android-App, kein generisches KI-Dashboard. Die folgenden Regeln gelten für die Companion-App und sinngemäß für die Endcord-Plugin-Einstellungen. Bestehende Funktionen, Kopplung, WebSocket-Protokoll, Berechtigungen und Sicherheitsmechanismen müssen erhalten bleiben.

## 1. Visuelle Richtung: Minimal Liquid Glass

![Eigene UI-Entwürfe: Übersicht, Kopplung und Einstellungen](docs/ui-reference.svg)

Die Abbildung ist ein eigener schematischer Entwurf, kein Screenshot einer implementierten App. M/D/× sind Platzhalter für echte Mikrofon-, Kopfhörer- und Auflegen-Icons. Beispielstatus sind keine echten Gerätedaten.

### Bild- und Videoreferenzen
- [Apple HIG – Materials, mit visuellen Beispielen](https://developer.apple.com/design/human-interface-guidelines/materials): Glas als funktionale Navigationsebene.
- [Meet Liquid Glass – visuelle Bewegungsbeispiele](https://developer.apple.com/videos/play/wwdc2025/219/): Lichtkanten, adaptive Lesbarkeit, organische Bewegung.
- [Get to know the new design system](https://developer.apple.com/videos/play/wwdc2025/356/): Hierarchie, Menüs und Übergänge.
- [Material 3 Navigation Bar](https://m3.material.io/components/navigation-bar/overview): Android-Navigation.
- [Android Compose Accessibility](https://developer.android.com/develop/ui/compose/accessibility): Implementierungsreferenz.
- [Android Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update): Systemgrenzen.

Apple ist Inspiration, keine Android-API. Keine iOS-Oberfläche 1:1 kopieren. Die App muss sich auf HyperOS wie eine eigenständige native Anwendung anfühlen.

## 2. Anti-AI-Slop-Regeln (MUSS)

- Keine zufälligen lila-blauen Farbverläufe, Neon-Glows, dekorativen Orb-Hintergründe, Sterne, Emojis als UI-Icons oder riesigen Hero-Titel.
- Keine Karten um jede einzelne Information. Gruppierte Listen und freie Flächen bevorzugen.
- Keine redundanten Überschriften, Marketingtexte, erfundenen Statistiken, Status-Badges ohne Bedeutung oder Begrüßungen bei jedem Start.
- Eine Hauptaktion pro Ansicht; sekundäre Aktionen als dezente Textbuttons oder Listenzeilen.
- Keine Glasfläche innerhalb einer anderen Glasfläche. Glas primär für Navbar, Toolbar und kurzlebige Menüs; Inhaltsflächen ruhig und überwiegend opak.
- Keine Platzhalter, funktionslosen Schalter oder vorgetäuschten Verbindungen in Produktionsansichten.
- Keine Web-Dashboard-Optik, kein WebView für die Hauptoberfläche.
- Keine dekorativen Animationen, die sich dauerhaft wiederholen.

## 3. Design-Tokens

Alle Werte zentral im Theme definieren, keine verstreuten Hardcodes. Farben sind Ausgangswerte, Kontrast vor Freigabe prüfen.

| Token | Dark | Light |
|---|---|---|
| Background | #101216 | #F5F6F8 |
| Surface | #1C2026 | #FFFFFF |
| Primary text | #F3F4F6 | #17191E |
| Secondary text | #AEB5C0 | #535B68 |
| Accent | #C1C9FF | #4654B8 |
| Success | #69D6A0 | #176B45 |
| Error | #FF909A | #A62939 |
| Divider | #30353F | #DDE1E7 |

Abstände: 4, 8, 12, 16, 20, 24, 32 dp. Seitenrand 20 dp. Listenzeilen mindestens 56 dp. Kartenradius 20 dp, Dialog 24 dp, Navbar 32 dp, Buttons 16 dp. Keine übermäßig runden Inhaltskarten. Typografie: native Android-Schrift, Titel 28 sp semibold, Abschnitt 18 sp medium, Text 16 sp, sekundär 14 sp, Metadaten 12 sp. Zeit mit tabellarischen Ziffern. Einheitliche Outline-Icons 24 dp; ausgewählter Zustand darf gefüllt sein.

## 4. Glas und Navigation

Drei feste Ziele: Übersicht, Kopplung, Einstellungen. Floating Bottom Navbar mit Icon und deutschem Label, 12–16 dp seitlichem Abstand, 64–72 dp Höhe plus System-Inset. Aktiver Tab durch ruhige bewegliche Auswahlfläche; keine übergroßen Badges. Scrollinhalt darf hinter der Navbar sichtbar sein, aber niemals unzugänglich werden. Android-Zurück und Gestennavigation respektieren. Bei breiten Fenstern NavigationRail erwägen.

Glas: getönte Oberfläche, ungefähr 80–92 % Deckkraft als Ausgangspunkt, feine 1-dp Lichtkante, dezenter Schatten, optional lokaler Hintergrundblur. Blur nur implementieren, wenn die tatsächliche Hintergrundebene korrekt erfasst werden kann; RenderEffect allein ist kein Backdrop-Blur. Kein permanentes Screenshot-Capturing. Bei schlechter Performance, hohem Kontrast oder deaktivierter Transparenz opake Variante nutzen. Keine Behauptung, Apples proprietäres Liquid Glass nativ auf Android zu verwenden.

## 5. Ansichten

### Übersicht
- Titel Voice Island; kompakter Verbindungsstatus mit Text und kleinem Punkt.
- Status aus CallService.ServiceSnapshot: Dienst, Plugin-Verbindung, Live-Update-Berechtigung. Keine grünen Zustände ohne Bestätigung.
- Aktiver Call: Kanalname, Dauer, Mikrofon-/Deafen-Status. Bei keinem Call: ruhiger Leerzustand.
- Island-Vorschau ausdrücklich als Vorschau kennzeichnen. Testanruf starten/beenden als kontextabhängige Hauptaktion.
- Bei fehlender Berechtigung gezielter Hinweis mit passender Aktion, nicht alle Einstellungen gleichzeitig anzeigen.

### Kopplung
- Kopplungscode standardmäßig maskieren, Kopieren als primäre Aktion.
- Drei kurze Schritte: Plugin öffnen, Code einfügen, Verbindung prüfen.
- Kopplungsstatus live anzeigen. Kein Account und keine Cloud-Anmeldung erfinden.
- Code neu generieren hinter Bestätigungsdialog; erklärt, dass alte Kopplung ungültig wird.
- Code nie in Logs, Screenshots der App-Dokumentation oder Diagnoseexporten offenlegen.

### Einstellungen
- Gruppierte native Listen: Darstellung (System/Hell/Dunkel, reduzierte Transparenz), Live Updates, Sperrbildschirm, Hintergrunddienst, Diagnose.
- Berechtigungen über vorhandene Android-Einstellungen öffnen.
- Experimentelle Xiaomi-Focus-Extras standardmäßig aus, klar beschriftet.
- Dienst beenden als sekundäre Aktion mit klarer Konsequenz.
- Diagnose separat: SDK, HyperOS-Version, Notification-Promotion, letzter Fehler. Technische Rohwerte nicht auf der Startseite.

### Endcord-Plugin
Native Endcord-Settings-Komponenten nutzen; keine zweite fremde Designbibliothek erzwingen. Einstellungen nach Anzeige, Anrufsteuerung, Verbindung und Diagnose gruppieren. Bestehende Schalter und persistierte Werte beibehalten.

## 6. Microcopy: konkrete Beispiele

| Vermeiden | Verwenden |
|---|---|
| Willkommen in deinem revolutionären Voice Hub | Voice Island |
| System erfolgreich initialisiert | Dienst läuft |
| Plugin-Verbindung: WebSocket disconnected | Nicht verbunden |
| Kein aktives Voice-Event vorhanden | Kein aktiver Anruf |
| Jetzt die Magie erleben | Testanruf starten |
| Error: promotion unavailable | Live Updates sind nicht erlaubt. |
| Authentifizierung fehlgeschlagen | Kopplungscode prüfen |
| Erfolgreich kopiert! | Code kopiert |
| Taub | Audio deaktiviert |

Fehler immer mit Ursache (soweit bekannt) und nächster Aktion. Beispiel: „Endcord ist nicht verbunden. Öffne Endcord und prüfe den Kopplungscode.“ Keine Schuldzuweisungen, keine Ausrufezeichenketten. Deutsche Strings in Ressourcen; englische Übersetzung vorbereiten.

## 7. Motion und Interaktion

| Interaktion | Richtwert |
|---|---|
| Tastendruck | 90–140 ms, leichte Skalierung bis 0,97 |
| Tabwechsel | 180–240 ms, Auswahlfläche gleitet |
| Screenwechsel | 180–260 ms, dezenter Fade/Versatz |
| Sheet öffnen | 240–320 ms, gedämpfte Feder |
| Mute | 140–200 ms, Mikrofonstrich ein-/ausblenden |

Animationen müssen Zustand erklären. Mute erst nach bestätigtem Discord-Zustand endgültig anzeigen; bei ausstehendem Befehl dezentes Feedback, bei Fehler zurücksetzen. Kein endloser Pulseffekt. System-Animationseinstellungen respektieren; reduzierte Bewegung ohne räumliche Übergänge. Haptik sparsam und nur bei sinnvollen Aktionen.

## 8. Accessibility und Android

Mindestens 48×48 dp Touchfläche, Textkontrast als Ziel 4,5:1 (großer Text 3:1), wichtige Nichttext-Elemente 3:1. TalkBack-Labels für Iconbuttons, semantische Schalter und ausgewählte Tabs. Farbe niemals allein als Statusindikator. Schriftvergrößerung bis 200 % prüfen, keine abgeschnittenen Texte. Systemleisten, Display-Cutouts, Tastatur und Edge-to-edge-Inset berücksichtigen. Keine erzwungene Orientierung.

## 9. Implementierung

Aktuelle MainActivity.kt verwendet LinearLayout, TextView und Button. Bevorzugt schrittweise auf Jetpack Compose + Material 3 migrieren; kompatible Gradle/Kotlin-Versionen prüfen. Bestehende CallService-Logik unverändert anbinden, Listener lifecycle-aware registrieren und entfernen. UI-State aus echten Snapshots ableiten. Composables: VoiceIslandTheme, FloatingGlassNav, ConnectionStatus, CallPreview, PairingScreen, SettingsScreen, DiagnosticsScreen. Keine Netzwerk- oder Service-Logik in rein visuellen Komponenten. Keine neuen Berechtigungen nur für Optik.

Native HyperOS-Island bleibt systemgesteuert. App-Vorschau ist kein Ersatz und kein Overlay. Android entscheidet über sichtbare Notification Actions. Bestehenden Fallback und Sperrbildschirm-Authentifizierung erhalten.

## 10. Abnahmecheckliste für die KI

- [ ] Alle drei Tabs vollständig umgesetzt, Android-Zurück funktioniert.
- [ ] Dark/Light/System, reduzierte Transparenz und Schriftvergrößerung getestet.
- [ ] Screenshots für 360 und 412 dp Breite, beide Themes, keine Überlappungen.
- [ ] Verbunden, getrennt, Dienst gestoppt, Berechtigung fehlt, aktiver Call, Testmodus und Fallback geprüft.
- [ ] Keine erfundenen Statuswerte, keine toten Buttons.
- [ ] Kopplung, Mute, Deafen, Auflegen und Cleanup unverändert funktionsfähig.
- [ ] TalkBack, Touchflächen und Kontrast geprüft.
- [ ] Scrollen und Animationen ohne sichtbares Ruckeln auf echtem Gerät geprüft, sofern verfügbar.
- [ ] Gradle assembleDebug und Unit-Tests ausgeführt; Ergebnisse dokumentiert.
- [ ] Screenshots der echten Implementierung unter docs/ ergänzen, nicht mit Mockups verwechseln.
- [ ] Keine Änderungen an WebSocket-Protokoll oder Sicherheitsmechanismen ohne dokumentierten Grund.

Erst nach Prüfung als fertig bezeichnen. Nicht durch zusätzliche Effekte, Abhängigkeiten oder künstliche Funktionen von der Kernaufgabe ablenken. Bei Konflikten haben Lesbarkeit, Funktion, Sicherheit und Performance Vorrang vor Glas-Effekten.

## 11. Verbindliche Nutzerreferenzen (25.12.2026)

Vier vom Nutzer bereitgestellte Bilder konkretisieren die Designrichtung. Bild 1: schwebende dunkle Glas-Navbar mit sichtbarem unscharfem Scrollinhalt, heller Auswahlkapsel und optional separater runder Aktion. Bild 2: native Settings-Sheet-Optik mit klarer Typografie, Griff, Schaltern und ruhigen Akzentfarben. Bild 3: optische Glaskante, abgerundete Navigation und gleitender aktiver Tab; kein dekorativer grüner Glow erforderlich. Bild 4: runde transluzente Anrufsteuerungen, eindeutige Icons und rote Auflegen-Aktion. Nur vorhandene Funktionen übernehmen; keine erfundenen FaceTime-, Hold- oder Keypad-Funktionen. Diese Referenzen haben Vorrang vor dem älteren schematischen SVG hinsichtlich der Materialwirkung. Keine fremden Logos oder UI-Assets übernehmen.

## 12. Offizielle Apple-Referenzen und rechtliche Hinweise

Die KI muss die relevanten Seiten lesen und die Prinzipien auf Android übertragen, nicht Apples Implementierung kopieren.

- [Human Interface Guidelines – Übersicht](https://developer.apple.com/design/human-interface-guidelines/)
- [Design principles](https://developer.apple.com/design/human-interface-guidelines/design-principles)
- [Layout](https://developer.apple.com/design/human-interface-guidelines/layout): Hierarchie, Ausrichtung, adaptive Layouts und sichere Bereiche.
- [Typography](https://developer.apple.com/design/human-interface-guidelines/typography): lesbare Schrift und skalierbare Texte.
- [Writing](https://developer.apple.com/design/human-interface-guidelines/writing): kurze, verständliche UI-Texte.
- [Motion](https://developer.apple.com/design/human-interface-guidelines/motion): Bewegung als Feedback und reduzierte Bewegung.
- [Materials](https://developer.apple.com/design/human-interface-guidelines/materials): Glas als separate funktionale Ebene.
- [Color](https://developer.apple.com/design/human-interface-guidelines/color)
- [Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility)
- [Dark Mode](https://developer.apple.com/design/human-interface-guidelines/dark-mode)
- [Tab bars](https://developer.apple.com/design/human-interface-guidelines/tab-bars)
- [Buttons](https://developer.apple.com/design/human-interface-guidelines/buttons)
- [Sheets](https://developer.apple.com/design/human-interface-guidelines/sheets)
- [Toggles](https://developer.apple.com/design/human-interface-guidelines/toggles)
- [Apple Design Resources](https://developer.apple.com/design/resources/)
- [Apple Copyright and Trademark Guidelines](https://www.apple.com/legal/intellectual-property/guidelinesfor3rdparties.html)
- [Apple Trademark List](https://www.apple.com/legal/intellectual-property/trademark/appletmlist.html)
- [Apple Developer Terms](https://developer.apple.com/support/terms/)
- [App Store Review Guidelines](https://developer.apple.com/app-store/review/guidelines/) (nur bei tatsächlicher Relevanz für Apple-Plattformen).

Keine offizielle Verbindung zu Apple suggerieren. Fremde Referenzbilder nur bei geklärten Nutzungsrechten öffentlich weiterverbreiten; die MIT-Lizenz des Projekts erfasst fremde Bilder nicht automatisch. Keine Apple-Schriftdateien, SF-Symbol-Assets oder proprietären Ressourcen ohne passende Lizenz einbinden. Eigene Android-Icons und Systemschrift verwenden. Die Links sind eine thematische Auswahl, keine vollständige Rechtsprüfung.
