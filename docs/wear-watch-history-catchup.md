# Watch history catch-up / Werte-Nachforderung von der Uhr

## English

**Problem**

The watch keeps its own readings while the phone is off or away, but the phone
did not ask for them afterwards. The time without the phone stayed missing in
the phone's Room database.

**Trigger**

When the phone discovers a watch peer again (newly reachable node in
`MessageSender.setnodes`), it starts one bounded catch-up request on the
existing `/sync2/req` path. The request is independent of the watch's normal
phone request and does not change ordinary live or tail sync. If the peer is
lost, the phone clears the pending request.

**Request and reply**

- The phone asks for each sensor it knows (at most 4 sensors), from the latest
  Room value of that sensor minus a 15-minute overlap, but never older than the
  current 14-day backfill horizon. If the phone has no value for a sensor, the
  start is the 14-day floor.
- The watch reads its local history (Room plus native) for those sensors,
  keeps plausible values inside the requested time range, one value per wire
  second, and sends them oldest first in 360-reading chunks.
- Every catch-up chunk carries a dedicated catch-up flag and a random ticket in
  a trailing trailer. The watch sends a zero-count completion chunk after all
  sensors. Older watches ignore the request and older chunk readers ignore the
  trailing trailer.

**Local owner guard**

Normal chunks keep the existing local-owner guard unchanged. Only a chunk with
the catch-up flag is allowed past it, and only when the phone has a pending
request for that exact node, ticket, sensor and time window. The phone stores
these values only in vacant Room minutes; it does not touch native storage, the
current live reading, sensor selection or the Nightscout upload wake path.

**Duplicates**

The phone writes catch-up chunks through
`HistoryRepository.storeMissingHistoryBatchWithRawBlocking`
(`preserveExistingBuckets = true`). Existing minute buckets, including deleted
minutes, are preserved, so an overlapping or repeated request never writes an
already present value twice. The raw lane of newly inserted values is kept.

**Limits and interrupted connections**

- Time window: at most 14 days back to the request time, at most 4 sensors.
- Volume: 360 readings per chunk, roughly at most 56 chunks per sensor for the
  full 14-day horizon.
- If the watch cannot send a chunk, it stops and sends no completion marker.
- The phone accepts catch-up data only while the pending request matches. It
  cancels the pending request when the peer disappears or after 10 minutes.
- If chunks stop arriving for 60 seconds while the peer is still reachable, the
  phone retries from the newly computed latest Room value, up to 3 attempts.
  Inserted minutes from earlier chunks are kept and missing-only storage skips
  them on the resume. After 3 attempts, or if the peer is gone, it waits for the
  next reconnect.
- Values older than 14 days are not recovered by this request. A watch that is
  several days offline is covered; a gap longer than 14 days keeps its older
  part missing.

**What to check on a device**

1. Turn the phone off or remove it from the watch for several hours.
2. Let the watch store readings during that time.
3. Bring the phone back and open the app. After discovery, the phone must fill
   the missing minutes in its history/chart.
4. Run the reconnect again without deleting data: the same values must not
   appear twice.
5. Interrupt the connection in the middle of a catch-up, then reconnect: the
   transfer must resume from the last stored minute without duplicates.
6. Leave the watch offline for more than 14 days if testable: only the last
   14 days are requested; older minutes stay missing.

## Deutsch

**Problem**

Die Uhr speichert eigene Werte, während das Handy aus oder weg ist. Das Handy
hat sie danach aber nicht angefordert. Die Zeit ohne Handy blieb in der
Room-Datenbank des Handys lückenhaft.

**Auslösung**

Erkennt das Handy wieder einen Uhr-Peer (neu erreichbarer Knoten in
`MessageSender.setnodes`), startet es eine begrenzte Nachforderung über den
vorhandenen Pfad `/sync2/req`. Sie läuft unabhängig von der normalen Anfrage
der Uhr an das Handy und ändert die normale Live- und Tail-Synchronisierung
nicht. Geht der Peer verloren, löscht das Handy die offene Anfrage.

**Anfrage und Antwort**

- Das Handy fragt für jeden ihm bekannten Sensor (höchstens 4 Sensoren) ab dem
  letzten Room-Wert dieses Sensors minus 15 Minuten Überlappung an, aber nie
  älter als der bisherige 14-Tage-Horizont. Hat das Handy für einen Sensor
  keinen Wert, beginnt die Anfrage am 14-Tage-Rand.
- Die Uhr liest ihre lokale Historie (Room und Native) für diese Sensoren,
  behält plausible Werte im angefragten Zeitfenster, einen Wert je Funk-
  Sekunde, und sendet sie von alt nach neu in Blöcken zu 360 Werten.
- Jeder Nachforder-Block trägt eine eigene Kennzeichnung und eine zufällige
  Ticket-Nummer in einem angehängten Trailer. Nach allen Sensoren sendet die
  Uhr einen Abschlussblock mit null Werten. Ältere Uhren ignorieren die
  Anfrage, ältere Empfänger ignorieren den angehängten Trailer.

**Lokale Besitzer-Sperre**

Normale Blöcke nutzen die bestehende Besitzer-Sperre unverändert. Nur ein Block
mit der Nachforder-Kennzeichnung darf sie passieren, und nur wenn das Handy
eine offene Anfrage für genau diesen Knoten, dieses Ticket, diesen Sensor und
dieses Zeitfenster hat. Das Handy schreibt diese Werte ausschließlich in freie
Room-Minuten; Native-Speicher, aktueller Live-Wert, Sensorauswahl und der
Nightscout-Upload-Weckpfad bleiben unberührt.

**Doppelungen**

Das Handy schreibt Nachforder-Blöcke über
`HistoryRepository.storeMissingHistoryBatchWithRawBlocking`
(`preserveExistingBuckets = true`). Vorhandene Minuten-Buckets, auch gelöschte
Minuten, bleiben erhalten. Eine überlappende oder wiederholte Anfrage schreibt
einen bereits vorhandenen Wert deshalb nicht zweimal. Bei neu eingefügten
Werten bleibt die Raw-Spur erhalten.

**Grenzen und Verbindungsabbruch**

- Zeitfenster: höchstens 14 Tage bis zum Anfragezeitpunkt, höchstens 4 Sensoren.
- Menge: 360 Werte pro Block, für den vollen 14-Tage-Horizont grob höchstens
  56 Blöcke je Sensor.
- Kann die Uhr einen Block nicht senden, bricht sie ab und sendet kein
  Abschlusszeichen.
- Das Handy nimmt Nachforder-Daten nur mit passender offener Anfrage an. Geht
  der Peer verloren oder sind 10 Minuten vergangen, löscht es die Anfrage.
- Kommen 60 Sekunden keine Blöcke mehr, obwohl der Peer erreichbar ist, fragt
  das Handy ab dem neu berechneten letzten Room-Wert erneut an, höchstens
  3 Versuche. Schon eingefügte Minuten bleiben erhalten und werden beim
  Fortsetzen übersprungen. Nach 3 Versuchen oder ohne Peer wartet es auf die
  nächste Wiederverbindung.
- Werte, die älter als 14 Tage sind, holt diese Anfrage nicht. Eine Uhr, die
  mehrere Tage offline war, ist abgedeckt; bei einer Lücke über 14 Tage bleibt
  der ältere Teil offen.

**Was auf einem Gerät zu prüfen ist**

1. Das Handy für mehrere Stunden ausschalten oder von der Uhr entfernen.
2. Die Uhr in dieser Zeit Werte speichern lassen.
3. Das Handy wieder einschalten und die App öffnen. Nach der Erkennung muss das
   Handy die fehlenden Minuten in Verlauf und Diagramm füllen.
4. Die Wiederverbindung ohne Löschen der Daten wiederholen: dieselben Werte
   dürfen nicht doppelt erscheinen.
5. Die Verbindung mitten in einer Nachforderung trennen und wieder verbinden:
   Der Transfer muss ab der zuletzt gespeicherten Minute ohne Doppelungen
   weiterlaufen.
6. Die Uhr, falls testbar, länger als 14 Tage offline lassen: Nur die letzten
   14 Tage werden angefragt; ältere Minuten bleiben offen.
