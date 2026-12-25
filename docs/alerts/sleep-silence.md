# Sleep silence / Schlafmodus still

## English

**Option**

- Phone app: **Settings → Alerts → Sleep silence**
- Wear app: **Alerts → Sleep silence**

The summary below the switch says: “Alarms will not warn while Do Not Disturb or
sleep mode is on.” On the watch the shorter line says: “Alarms will not warn.”

**What it does**

When the option is on for that device and Android reports Do Not Disturb or
sleep mode, all alarm output is suppressed: no alert notification, no
full-screen alarm window, no sound, no vibration, no flash and no alarm speech.
The per-alert “Override silent mode” setting does not bypass this option. The
normal ongoing glucose status notification keeps updating. The phone and watch
store their choices separately in the `tk.glucodata.alerts` preferences file
under `sleep_silence_enabled`; changing one device does not change the other.

**How the state is read**

The app reads `NotificationManager.getCurrentInterruptionFilter()` at the
moment an alarm would deliver. Any filter other than `ALL` or `UNKNOWN` counts
as Do Not Disturb. This includes Android Do Not Disturb and system bedtime or
sleep modes, which use the same interruption filter. Reading the filter needs
no extra permission. `ACCESS_NOTIFICATION_POLICY` remains only for the existing
explicit “Override silent mode” path.

**Watch to phone: left out**

There is no public Android API that lets a watch reliably put the phone into
bedtime or sleep mode. Setting Do Not Disturb on the phone would require
notification policy access, which is an extra permission, so that part is not
implemented. The option is deliberately device-local and has no phone–watch
sync.

**What to check on the watch**

1. Enable **Sleep silence** on the watch.
2. Turn on Do Not Disturb or bedtime on the watch.
3. Run a test alert (or wait for an alarm). The watch must stay silent: no
   sound, vibration or alarm display. The summary text is visible under the
   option.
4. Turn Do Not Disturb off. The next test alert must warn normally again.
5. Turn the option off during Do Not Disturb. The watch must warn normally
   again.
6. Check the phone separately: its switch and its Do Not Disturb state do not
   affect the watch setting.

## Deutsch

**Option**

- Handy-App: **Einstellungen → Alarme → Schlafmodus still**
- Wear-App: **Alarme → Schlafmodus still**

Unter dem Schalter steht der Hinweis: „Alarme warnen dann nicht, solange Do Not
Disturb oder der Schlafmodus an ist.“ Auf der Uhr steht die kürzere Zeile:
„Alarme warnen dann nicht.“

**Was die Option macht**

Ist die Option auf dem jeweiligen Gerät an und meldet Android Do Not Disturb
oder Schlafmodus, wird jede Alarmausgabe unterdrückt: keine Alarm-
Benachrichtigung, kein Vollbild-Alarm, kein Ton, keine Vibration, kein Blitz und
keine Ansage. Die Einstellung „Lautlos-Modus übergehen“ je Alarm umgeht diese
Option nicht. Die normale Glukose-Statusbenachrichtigung wird weiter
aktualisiert. Handy und Uhr speichern ihre Auswahl getrennt in der Datei
`tk.glucodata.alerts` unter `sleep_silence_enabled`; eine Änderung auf einem
Gerät ändert das andere nicht.

**Wie der Zustand gelesen wird**

Die App liest `NotificationManager.getCurrentInterruptionFilter()` in dem
Moment, in dem ein Alarm ausgelöst würde. Jeder Filter außer `ALL` oder
`UNKNOWN` gilt als Do Not Disturb. Dazu gehören Android Do Not Disturb und
System-Schlafmodi, die denselben Unterbrechungsfilter verwenden. Das Lesen des
Filters braucht keine zusätzliche Berechtigung. `ACCESS_NOTIFICATION_POLICY`
bleibt nur für den bestehenden ausdrücklichen Weg „Lautlos-Modus übergehen“.

**Uhr zu Handy: weggelassen**

Es gibt keine öffentliche Android-API, mit der eine Uhr das Handy zuverlässig
in den Schlafmodus versetzen kann. Do Not Disturb auf dem Handy zu setzen
würde Zugriff auf die Benachrichtigungsrichtlinie verlangen, also eine
zusätzliche Berechtigung. Deshalb ist dieser Teil nicht eingebaut. Die Option
ist bewusst gerätelokal und wird nicht zwischen Handy und Uhr synchronisiert.

**Was auf der Uhr zu prüfen ist**

1. **Schlafmodus still** auf der Uhr einschalten.
2. Do Not Disturb bzw. Schlafmodus auf der Uhr einschalten.
3. Einen Testalarm auslösen (oder auf einen Alarm warten). Die Uhr muss still
   bleiben: kein Ton, keine Vibration, keine Alarmanzeige. Der Hinweis unter der
   Option ist sichtbar.
4. Do Not Disturb ausschalten. Der nächste Testalarm muss wieder normal warnen.
5. Die Option während Do Not Disturb ausschalten. Die Uhr muss wieder normal
   warnen.
6. Das Handy getrennt prüfen: Schalter und Do-Not-Disturb-Zustand des Handys
   beeinflussen die Uhr-Einstellung nicht.
