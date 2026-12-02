HALLOW NAS FOR ANDROID 1.0 - your NAS on your phone, from the Hallow NAS agent on the NAS itself

NEW IN 1.0
- Overview: storage, drives, CPU, memory, temperature, uptime and the Hallow services with their health and version.
- Containers: running or stopped, health and updates; open one for its logs and Restart, Stop, Start, Check for an update, Update or Roll back - each asked first; protected ones are refused by your NAS, with its reason.
- Alerts as "NAS alerts" notifications (checked about every 30 minutes, at once while the app is open) - never a file, folder or container name. Backups: when each was last written and its size.
- Paired once with an 8-digit code; every request signed with a key that never leaves the phone's secure hardware. Unlock with fingerprint, face or the phone's screen lock. Shows its status in Hallow Hub.

NEEDS
- Android 9 or newer, with a screen lock
- The Hallow NAS agent 1.0 on your NAS (Hallow NAS 1.1 on your PC installs it), reachable on your home network (port 8095) and/or
  through your Cloudflare Tunnel (nas.<your domain>)

HOW TO INSTALL
1. Install it from Hallow Hub on the phone (Hallow Remote on your PC publishes it in Hub's app catalog), or copy
   HallowNAS-1.0.apk onto the phone and open it.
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
