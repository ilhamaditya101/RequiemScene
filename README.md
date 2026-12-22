# RequiemScene

Replay-style editable cinematic camera for Paper 1.21.11 / Java 21.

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
4. Set the crystal location with `/rc set`, then use `/rc spawn`.

## Camera editing
The camera path is saved automatically in `plugins/RequiemScene/config.yml` under `scene.frames`.

- `/rc item scene` — gives a special Stick. Hold it and click to save a smooth camera keyframe at your exact eye position and viewing direction.
- `/rc item change` — gives a special Blaze Rod. Hold it and click to save a CUT keyframe. During playback, the camera instantly jumps to this point and direction instead of moving smoothly.
- `/rc frames` — lists saved keyframes and their type.
- `/rc remove frame <number>` — removes a keyframe. The remaining frames are automatically renumbered.
- `/rc preview` — plays the camera path for everyone online.
- `/rc stop` — stops playback and restores players.
- `/rc reload` — reloads configuration and saved keyframes.

### Suggested workflow
1. Fly or move to the first camera position and aim where the camera should look.
2. Use `/rc item scene`, then click once to save frame 1.
3. Move to the next position and click again to save the next smooth frame.
4. If you want a hard camera cut, move to the new camera position and aim it, then click with the Blaze Rod from `/rc item change`.
5. Continue adding as many frames as needed, then use `/rc frames` to inspect the sequence.
6. Play it with `/rc preview`.

The Stick and Blaze Rod store the player's precise eye location, yaw and pitch. Camera direction is interpolated smoothly between normal keyframes, including pitch changes such as looking down or up. CUT keyframes teleport instantly. The number of keyframes is not fixed. The time between frames is controlled by `cutscene.seconds-per-frame` (default 3 seconds).

The camera is a hidden vanilla spectator target; no resource pack is needed. The crystal visual is a vanilla BlockDisplay.
