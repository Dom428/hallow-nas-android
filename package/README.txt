HALLOW NAS FOR ANDROID 1.5 - your NAS on your phone, from the Hallow NAS agent on the NAS itself

NEW IN 1.5 (works with the Hallow NAS agent you have - nothing to update on your NAS)
- Find a container: search by name or image, and filters for Running, Stopped, Needs a look and Updates, with how many are in each.
- Only the buttons that will work: for the agent itself, protected containers and a read-only agent the app offers just "Check for
  an update", and the Hallow services are updated from Hallow NAS on your PC - one line says why instead of a "no" after you ask.
- Why a container stopped: it ran out of memory, stopped with an error (and its exit code), or finished normally.
- Alerts: see the last 7 or 30 days.
- Forget this NAS now also removes this phone from your NAS. If your NAS can't be reached, the phone is forgotten anyway and the app
  tells you to remove it in Hallow NAS on your PC.

NEW IN 1.4
- Update notes arrive sooner: when Hallow Hub's list is out of date, the app asks Hub to check your PC and looks again a minute later, so "Hallow NAS 1.4 is ready" shows while the app is still open, not the next time. It also asks Hub again whenever you come back to the app after 15 minutes.

NEW IN 1.3
- Faster: Android prepares the app's code when it installs or updates it, the Graphs page works its numbers and words out once per
  answer from your NAS instead of on every redraw, and the saved status is read once per change.

NEW IN 1.2 (needs Hallow Hub for Android 1.3 on the phone)
- Tells you when an update is ready: a popup on the main tabs with Update (opens Hallow Hub and starts the update) and Later (a day).
  If this version is too old to work with your PC apps it says so. Settings > Updates > "Tell me when an update is ready" turns it off.
  Without Hallow Hub, or with an older Hub, nothing shows.

NEW IN 1.1 (needs the Hallow NAS agent 1.1 - update it from the Hallow NAS PC app, Phone access)
- Graphs: CPU, memory and network, and each container's CPU and memory, over 24 hours or 7 days - with the low, average, high and latest in words.
- Storage: how full each volume and shared folder is, the last 30 days, "Full around ..." and when it reaches the warning threshold - and the threshold itself (50-99%), changed after a confirm and shared with the PC app.
- Alerts centre: open alerts and the last 7 days; acknowledge one or all, mute one alert or a whole kind for 1 hour, 1 day, 1 week or until you unmute it. Muted and acknowledged alerts don't notify.
- "Can't reach your NAS": notified once after 2 failed checks or 30 minutes, cleared when your NAS answers again.
- Live container log: new lines every few seconds while it is open, pause, search, copy (marked sensitive), Restart asked first.
- With agent 1.0 everything from 1.0 still works, and the app tells you an agent update is available.

NEW IN 1.0
- Overview: storage, drives, CPU, memory, temperature, uptime and the Hallow services with their health and version.
- Containers: running or stopped, health and updates; open one for its logs and Restart, Stop, Start, Check for an update, Update or Roll back - each asked first; protected ones are refused by your NAS, with its reason.
- Alerts as "NAS alerts" notifications (checked about every 30 minutes, at once while the app is open) - never a file, folder or container name. Backups: when each was last written and its size.
- Paired once with an 8-digit code; every request signed with a key that never leaves the phone's secure hardware. Unlock with fingerprint, face or the phone's screen lock. Shows its status in Hallow Hub.

NEEDS
- Android 9 or newer, with a screen lock
- The Hallow NAS agent on your NAS (the Hallow NAS PC app installs and updates it; 1.1 for the new 1.1 screens), reachable on your home network (port 8095) and/or
  through your Cloudflare Tunnel (nas.<your domain>)

HOW TO INSTALL
1. Install it from Hallow Hub on the phone (Hallow Remote on your PC publishes it in Hub's app catalog), or copy
   HallowNAS-1.5.apk onto the phone and open it.
2. Open Hallow NAS and unlock it.
3. In Hallow NAS on your PC, open the phone access - it shows an 8-digit pairing code for 10 minutes (or read it in the agent's
   log: docker logs hallow-nas-agent).
4. Type the home address (like 192.168.1.20:8095), the tunnel address (like nas.example.com) or both, a name for the phone and the
   code, then Pair.

PRIVACY
The app talks only to the Hallow NAS agent on your own NAS - no Google services, no analytics. No passwords: the phone's key is
made in its secure hardware and can't be copied off it; your NAS only gets its public half. Notifications and Hallow Hub's status line
never hold a file, folder, container or drive name or an address. Settings > Forget this NAS removes everything from the phone.

Icons: Font Awesome Free 7.3.1 by Fonticons, Inc. (CC BY 4.0).
