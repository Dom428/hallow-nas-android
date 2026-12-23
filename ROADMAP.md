# Hallow NAS for Android - roadmap

## Done in 1.0
- Pairing with the agent's one-time code, a Keystore key signing every request; unlock with fingerprint, face or screen lock
- Overview, Containers (with actions asked first), Alerts as notifications, Backups; Hallow Hub status line

## Done in 1.1
- Graphs, Storage trends and the warning threshold, the alerts centre (acknowledge, mute), "can't reach your NAS", live container log

## Done in 1.3
- Faster: baseline profile; the Graphs page worked out once per answer (GraphsPage13.kt); the saved status parsed once per change
  (SpeedTest: a Graphs redraw 2.8 → 0.01 ms)

## Done in 1.2
- "Update ready" popup from Hallow Hub 1.3 (shared HubUpdate.kt): Update / Later, too old, only on the unlocked main tabs
- Settings > Updates > Tell me when an update is ready

## Done in 1.5 (agent 1.0 / 1.1 as they are, no PC change)
- Containers: search and filters (All / Running / Stopped / Needs a look / Updates) with counts; only the actions the agent will take, with
  why; why a container stopped (exit code, out of memory); alerts centre 7 / 30 days; Forget removes this phone from the NAS too
  (core/Containers15.kt, Containers15Test, AgentCrossTest z_forgetRemovesOnlyThisPhone)

## Next
- Check 1.5 on a real phone against the real agent: Forget removing the phone (then gone from the PC app's phone list), real exit codes
- Check on a real phone with Hallow Hub 1.3: the popup, Update opening Hub, Later across a restart
