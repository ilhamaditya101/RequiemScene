# RequiemScene

Synchronized Eternal Crystal cinematic for Paper 1.21.11 / Java 21.

## Dependencies
- Paper 1.21.11
- PacketEvents 2.11.0 (installed as a server plugin; not bundled)

## Build
`mvn clean package`

The plugin JAR is generated in `target/RequiemScene-1.0.0.jar`.

## Install
1. Install PacketEvents 2.11.0 in the server's `plugins` folder.
2. Put RequiemScene in the same folder.
3. Restart the server.
4. Configure the crystal world and coordinates in `plugins/RequiemScene/config.yml`.

## Commands
- `/ec set` — save crystal location at your position
- `/ec spawn` — spawn the animated vanilla BlockDisplay crystal
- `/ec remove` — remove the visual crystal
- `/ec preview` or `/ec start` — start the synchronized cinematic camera
- `/ec stop` — stop the cinematic and restore players
- `/ec reload` — reload config and respawn the crystal

## Cinematic camera
All online players share one synchronized spectator camera. It makes a wide orbit around the configured crystal, moves closer, then rises for the final reveal. The camera is an invisible vanilla ArmorStand used as a spectator target; no resource pack or custom model is needed. Players' original locations, game modes, flight permissions and movement speeds are restored when the sequence ends. A player who disconnects during the sequence is restored on rejoin.

The crystal itself is a vanilla BlockDisplay and does not replace or modify world blocks.
