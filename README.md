# RequiemScene

Initial implementation for Eternal Crystal on Paper 1.21.11 / Java 21.

## Dependencies
- Paper 1.21.11
- PacketEvents 2.11.0 (installed as a server plugin; not bundled)

## Build
`mvn clean package`

## Commands
- `/ec set` — save crystal location at your position
- `/ec spawn` — spawn the animated vanilla BlockDisplay crystal
- `/ec remove` — remove the visual crystal
- `/ec preview` or `/ec start` — run the synchronized player staging/title sequence
- `/ec stop` — end the sequence and return online players
- `/ec reload` — reload config and respawn the crystal

## Notes
This is the first committed foundation. The current cinematic stage is a synchronized staging/title sequence, not yet a true free-moving camera path. PacketEvents is declared as a required dependency for the next packet-camera implementation. The crystal is a vanilla BlockDisplay entity and does not modify world blocks.
