# Hallow NAS for Android

Your NAS on your phone: its health, its Docker containers and their alerts, from the Hallow NAS agent running on the NAS
(`C:\Users\<you>\HallowNAS\agent`, installed by Hallow NAS 1.1 on the PC). Kotlin / Jetpack Compose, the Hallow modern look,
no Google Play services, no analytics.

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
- `AlertBookTest`, `HubStatusTest`, `HubStatusManifestTest`, `IconsTest`, `RegexSafetyTest`.
- Paparazzi snapshots of every screen, dark and light, phone and small phone, and both at 1.3x text.

Icons: Font Awesome Free 7.3.1 by Fonticons, Inc. (CC BY 4.0) - `FontAwesome-LICENSE.txt`.
