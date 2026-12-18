# Datenvolumen-Widget (Android)

Ein Android-Widget für den Startbildschirm. Es zeigt dein mobiles Datenvolumen bei congstar
(oder anderen Tarifen im Telekom-Netz). Du musst dich dafür nicht in der congstar-App anmelden.

```
┌───────────────────────────────┐
│ congstar Allnet Flat M        │
│ 6,80 GB übrig                 │
│ ███████░░░░░░░░░░░░░░░░░░     │
│ 3,20 GB von 10,0 GB verbraucht│
│ Noch 12 Tage                  │
│ Stand 14:32                   │
└───────────────────────────────┘
```

Es gibt außerdem ein **kleines Widget (2×1)**. Es zeigt das übrige Volumen, das Gesamtvolumen,
einen Balken und die Uhrzeit des letzten Stands:

```
┌──────────────────────────┐
│ 6,80 GB / 10,0 GB  14:32 │
│ ███████░░░░░░░░░░░░░░░   │
└──────────────────────────┘
```

Ein `!` vor der Uhrzeit heißt: Die letzte Aktualisierung ist fehlgeschlagen, angezeigt wird der
letzte Stand.

## Wie es funktioniert

congstar läuft im Telekom-Netz. Das Telekom-Datenportal (`pass.telekom.de` / `datapass.de`)
erkennt deinen Anschluss an der SIM-Verbindung und braucht deshalb kein Login. Diese Seite liest
die App aus.

- Die Abfrage läuft **immer über die mobilen Daten**, auch wenn das Handy im WLAN ist. Die App
  fordert dafür gezielt die Mobilfunkverbindung an. Mobile Daten müssen eingeschaltet sein.
- Das Widget aktualisiert sich etwa alle 30 Minuten von selbst. Wenn du darauf tippst,
  aktualisiert es sofort.
- Klappt eine Abfrage nicht (z. B. im Ausland oder bei ausgeschalteten mobilen Daten), bleibt
  der letzte Stand mit Uhrzeit stehen.
- Es werden keine Daten an Dritte geschickt. Die App spricht nur mit dem Telekom-Datenportal.

## Installieren

1. Öffne auf dem Handy diese Seite und lade `Datenvolumen.apk` herunter:
   https://github.com/schmidthorsten89-beep/Claudebase/releases/tag/datenvolumen-latest
2. Öffne die Datei. Android fragt einmal, ob dein Browser bzw. Dateimanager Apps installieren
   darf. Erlaube das.
3. Öffne die App **Datenvolumen**. Sie fragt sofort ab und zeigt den Stand an.
4. Tippe auf **„Großes Widget (3×2) hinzufügen“** oder **„Kleines Widget (2×1) hinzufügen“**.
   Du kannst auch lange auf den Startbildschirm tippen und dann *Widgets → Datenvolumen* wählen.

Google Play Protect warnt eventuell, weil die App nicht aus dem Play Store kommt. Wähle dann
„Trotzdem installieren“.

## Neue Version bauen

Bei jedem Push, der etwas in `datenvolumen-widget/` ändert, baut GitHub Actions
(`.github/workflows/datenvolumen-widget.yml`) die APK neu, lässt die Tests laufen und ersetzt den
Download unter dem Release `datenvolumen-latest`.

Signiert wird mit einem Schlüssel, den der Workflow beim ersten Lauf selbst erzeugt und im
GitHub-Cache hält (nicht im Repo). Wird der Workflow länger als 7 Tage nicht ausgeführt, verfällt
dieser Cache und der nächste Build hat einen neuen Schlüssel. Dann musst du die alte App einmal
deinstallieren, bevor du die neue installierst. Wenn du das vermeiden willst, lege einen eigenen
Schlüssel als Repo-Secrets an:
`SIGNING_KEYSTORE_B64` (Keystore als Base64), `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`,
`SIGNING_KEY_PASSWORD`.

## Aufbau

| Datei | Aufgabe |
|---|---|
| `Usage.kt` | Datenmodell und Auslesen der Portal-Antwort (JSON-API und HTML-Seite) |
| `Fetcher.kt` | Fordert die Mobilfunkverbindung an und fragt das Portal ab |
| `RefreshWorker.kt` | Aktualisiert im Hintergrund (WorkManager, alle 30 Minuten) |
| `UsageWidget.kt` | Die beiden Widgets (groß 3×2 und klein 2×1) |
| `MainActivity.kt` | Kleine Startseite mit Stand, Abfrage-Knopf und „Widget hinzufügen“ |

Das Datenportal ist keine offizielle, dokumentierte Schnittstelle. Wenn die Telekom die Seite
ändert, muss eventuell `Usage.kt` angepasst werden.
