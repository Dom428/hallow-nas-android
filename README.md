# Hallow NAS for Android

Your NAS on your phone: its health, its Docker containers and their alerts, from the Hallow NAS agent running on the NAS
(`C:\Users\<you>\HallowNAS\agent`, installed by Hallow NAS 1.1 on the PC). Kotlin / Jetpack Compose, the Hallow modern look,
no Google Play services, no analytics.

## What's new in 1.5
Works with the Hallow NAS agent 1.0 and 1.1 as they are - nothing changes on your NAS or in the PC app.
- **Find a container**: a search box (from 6 containers; name, image or compose project, any case, every word) and quiet filters with
  their counts - All, Running, Stopped, Needs a look (unhealthy, restarting, out of memory or stopped with an error), Updates. A filter
  with nothing in it shows only while it's chosen; "2 of 9 containers" / "No containers match ..." with **Show all**. Kept while the app is open.
- **Only the actions your NAS will take**: the agent itself, its protected list and a read-only agent only offer *Check for an update*;
  the Hallow services don't offer Update / Roll back (they update from Hallow NAS on the PC). One line says why, instead of asking first
  and then being refused. Protected containers have a lock in the list.
- **Why it stopped**: "It ran out of memory and was stopped (exit code 137)", "It stopped with an error (exit code 1)", "It finished
  normally" - from the exit code and out-of-memory flag the agent already sends (`exitCode`, `oomKilled`); the list shows "Exit code 1" /
  "Out of memory" under a container that stopped badly.
- **Alerts: the last 7 or 30 days** (`/api/alerts?days=30`; the agent keeps 30).
- **Forget this NAS also removes this phone from your NAS** (`POST /api/devices/<this phone's id>/revoke`, signed with its own key - a
  phone can only remove itself). If your NAS can't be reached or says no, the phone is forgotten here anyway and the pairing screen says
  to remove it in Hallow NAS on your PC.

## What's new in 1.4
- Update notes arrive sooner: when Hallow Hub's list is out of date, the app asks Hub to check your PC and looks again a minute later, so "Hallow NAS 1.4 is ready" shows while the app is still open, not the next time. It also asks Hub again whenever you come back to the app after 15 minutes. (shared file `com/hallow/hubupdate/HubUpdate.kt`, version 2: asks Hub every 15 minutes at most, asks it to check the PC when its list is over an hour old, then asks again after 1 minute, up to 3 times.)

## What's new in 1.3
- **Faster.** A **baseline profile** (`app/src/main/baseline-prof.txt`, through `androidx.profileinstaller`) lets Android compile the
  app's code when it installs or updates it. The Graphs page works out its scales, words, line runs and the busiest-first order once
  per answer from your NAS (`core/GraphsPage13.kt`) instead of on every redraw (sorting the containers worked each one's average out
  again for every comparison); the saved status is parsed once per change. A made-up NAS with 40 containers over 24 hours
  (`SpeedTest`, JVM): a redraw of the Graphs page 2.8 → 0.01 ms, reading the saved status (60 containers) 0.13-0.2 → 0.00 ms.

## What's new in 1.2
- **Tells you when an update is ready** (with Hallow Hub for Android 1.3): when your PC has a newer Hallow NAS, a calm sheet at the
  bottom of the main tabs says "Hallow NAS 1.3 is ready" with its notes, **Update** (opens Hallow Hub on Hallow NAS and starts the
  update - Android still asks when it needs to) and **Later** (24 hours; a newer version shows again). When this version is too old to
  work with your PC apps it says so, and Later lasts an hour. It shows only on the unlocked Overview, Containers, Alerts and Backups tabs -
  never over the lock screen, pairing, a container, Graphs, Storage, the live log, Settings or a question.
- Settings > Updates > **Tell me when an update is ready** (on). Kept in its own small preferences file, so 1.1's settings load as before.
- The app asks only Hallow Hub (`com.hallow.hub` signed with Hub's certificate, whose provider belongs to it) - through the shared
  `com/hallow/hubupdate/HubUpdate.kt`, the same file in every Hallow phone app. No new permission. Without Hub, or with Hub 1.2 or
  older, nothing shows. If Hub is gone when you tap Update, the sheet says to get it from the Hallow folder in your OneDrive.

## What's new in 1.1
The new screens need the Hallow NAS agent 1.1 (update it from the Hallow NAS PC app, *Phone access*). With agent 1.0 everything
from 1.0 keeps working, and the app says the agent can be updated (an info alert on the phone, notified once only when info
notifications are on).
- **Graphs** (`/api/history`): CPU, memory and network in/out, and each container's CPU and memory, over 24 hours or 7 days. Drawn
  with Compose Canvas in the theme's colours; a gap is a time the agent saw nothing; the second line is dashed (not colour only);
  each graph says its low, average, high and latest value in words, under it and for TalkBack.
- **Storage** (`/api/storage`): each volume and shared folder - used of total, a bar, the last 30 days, "Full around 12 Mar" /
  "Not filling up" / "Not enough history yet", and "Warning at 90% around ...". The warning threshold (50-99%, whole numbers) is
  changed with - / + and saved after a confirm (`PUT /api/settings`); the PC app and other phones share it.
- **Alerts centre** (`/api/alerts?days=7`): what is open now (new / acknowledged / muted) and the last 7 days. Tap one to acknowledge
  it, mute it or all alerts of its kind for 1 hour / 1 day / 1 week / until unmuted, or unmute; Acknowledge all asks first. Muted and
  acknowledged alerts are never notified, on any phone. Still no FCM: the WorkManager check and the long-poll as in 1.0.
- **"Can't reach your NAS"**: a local alert after 2 failed checks in a row or 30 minutes, notified once, cleared (and its
  notification removed) when the agent answers again; the last 30 days of outages are kept on the phone and shown under Alerts.
- **Live container log**: new lines every 4 seconds while the screen is open (`tail=200&timestamps=1&since=`), deduplicated and
  capped at 2000 lines, follows the newest unless paused, search with a match count (any case), Copy marked sensitive on Android 13+,
  Restart still asked first.
- **Hallow Hub status**: "1 new alert" when the agent says so, and "Full around 12 Mar" when a volume will fill within 90 days.
- The words in notifications and the Hub line still come only from an alert's kind (now also storage, backup, service updates and
  the phone's own "agent" alerts).

## What's new in 1.0
- **Pairing** with the agent's one-time 8-digit code. The phone makes an ECDSA P-256 key in the Android Keystore (StrongBox when
  there is one; never exportable) and sends only its public half. Every later request is signed:
  `X-Sig = ECDSA-P256-SHA256("METHOD\nPATH\nX-Time\nsha256hex(body)")` with `X-Device` and `X-Time` (the agent's contract).
- **Unlock first**: nothing is shown until fingerprint / face / the phone's screen lock (BiometricPrompt, device credential allowed);
  locks again after a minute in the background; FLAG_SECURE keeps it out of screenshots and the recent-apps preview.
- **Overview**: storage bars, drives and their health, CPU / memory / temperature / uptime, the Hallow services' health and version.
- **Containers**: state, health and update available; a container's details with its last 200 log lines (masked by the agent) and
  Restart / Stop / Start / Check for an update / Update / Roll back - each confirmed; the agent refuses protected ones and read-only
  setups and the app shows its reason.
- **Alerts**: the list, and notifications on the "NAS alerts" channel - a WorkManager check every 30 minutes (flex 15, only with a
  network and battery not low) and a long-poll on `/api/events` while the app is open. Each alert is notified once (again only after it
  cleared); info alerts (image updates) only when that switch is on; at most 3 at a time. The words come from the alert's kind only -
  never a container, file, folder, path, drive name or address.
- **Backups**: when each configured backup folder was last written, and its size.
- **Settings**: the home and tunnel addresses (the one that answered last is tried first), pair again (a new key; the old one is
  deleted only once the new pairing worked), forget this NAS, the notification switches.
- **Hallow Hub status** (`content://com.hallow.nas.hubstatus/status`, HUB-CONTRACT v1): "Healthy", "2 alerts", "Can't reach your NAS",
  "Pair this phone again", "Not paired yet" - readable only by Hallow Hub's certificate (knownSigner, Android 12+).

## Building
JDK, SDK and Gradle from `C:\Users\<you>\Android`; offline:

    set JAVA_HOME=%USERPROFILE%\Android\jdk
    %USERPROFILE%\Android\gradle\bin\gradle --offline :app:recordPaparazziDebug :app:assembleRelease

Release signing reads the git-ignored `signing.properties` (storeFile, storePasswordFile, keyAlias) - the keystore and its password
stay in `%USERPROFILE%\Android\keys`, never in the repo. Copy `app\build\outputs\apk\release\app-release.apk` to
`package\HallowNAS-<version>.apk`; Hallow Remote's `tools\publish-phone-apps.ps1` puts it in Hallow Hub's catalog.

## Tests
- `SigningTest` - the exact signed string, headers, the path the agent sees, and a Node cross check with the agent's own
  `verifySig` (`lib/auth.js`; a reference verifier written to the contract when the agent folder isn't there).
- `PairingTest` - pairing and signed requests against a made-up agent over real HTTP on 127.0.0.1.
- `AgentCrossTest` - the REAL agent (`server.js`) run with Node and the agent's own stand-ins (made-up /proc, /sys and Docker):
  pairing, status, logs, actions, a protected refusal, events, replay / clock / unknown-device refusals. Skipped without Node or the
  agent. `HALLOW_NAS_TEST_AGENT` / `HALLOW_NAS_TEST_NODE` point elsewhere.
  Since 1.1 it also checks the agent's 1.1 API: history, storage and the threshold (a fraction refused), the alerts centre
  (acknowledge, mute a kind, a muted alert raised while muted, acknowledge all, unmute, bad targets refused) and the log's `since`.
- `AlertBookTest`, `HubStatusTest`, `HubStatusManifestTest`, `IconsTest`, `RegexSafetyTest`.
- 1.1: `History11Test`, `Storage11Test`, `Alerts11Test`, `Reach11Test`, `Logs11Test`, `HubStatus11Test`.
- 1.5: `Containers15Test` (search, filters, allowed actions, why it stopped, 7 / 30 days, Forget against a made-up agent), `AgentCrossTest` (the
  real agent: exit codes in the status; a second phone can't remove the first, removes itself, then isn't known) and `Screens15SnapshotTest`.
- Paparazzi snapshots of every screen, dark and light, phone and small phone, and both at 1.3x text (`Screens11SnapshotTest` and
  `Tall11SnapshotTest` for the 1.1 screens).

Icons: Font Awesome Free 7.3.1 by Fonticons, Inc. (CC BY 4.0) - `FontAwesome-LICENSE.txt`.
