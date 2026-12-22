# RequiemScene

Replay-style editable cinematic camera for Paper 1.21.11 / Java 21.

## Dependencies
- Paper 1.21.11
- Java 21

No PacketEvents dependency and no resource pack are required.

## Build
`mvn clean package`

The plugin JAR is generated in `target/RequiemScene-1.0.0.jar`.

## Install
1. Put RequiemScene in the server's `plugins` folder.
2. Restart the server.
3. Set the crystal location with `/rc set`, then use `/rc spawn`.

## Camera editing
The camera path is saved automatically in `plugins/RequiemScene/config.yml` under `scene.frames`.

- `/rc item scene` — gives a special Stick. Hold it and click to save a smooth camera keyframe at your exact eye position and viewing direction.
- `/rc item change` — gives a special Blaze Rod. Hold it and click to save a CUT keyframe.
- `/rc frames` — lists saved keyframes and their type.
- `/rc remove frame <number>` — removes a keyframe.
- `/rc preview` — plays the camera path for everyone online.
- `/rc stop` — stops playback and restores players.
- `/rc reload` — reloads configuration and saved keyframes.

The camera is a hidden vanilla spectator target. Letterbox, intro blink, and ending fade are drawn with camera-following TextDisplay panels. No client resource pack or packet library is used. The crystal visual is a vanilla BlockDisplay.
