package dev.ilhamaditya.requiemscene;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;
import java.time.Duration;
import java.util.*;

public final class CinematicManager implements Listener {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private final RequiemScene plugin;
    private final Map<UUID, PlayerState> returns = new HashMap<>();
    private BukkitTask task;
    private ArmorStand camera;
    private int segment, segmentTick, ticksPerSegment, lastTitleFrame = -1;
    private List<SceneFrameManager.Frame> playbackFrames = List.of();
    private record PlayerState(Location location, GameMode gameMode, boolean allowFlight, boolean flying, float walkSpeed, float flySpeed) {}

    public CinematicManager(RequiemScene plugin) { this.plugin = plugin; Bukkit.getPluginManager().registerEvents(this, plugin); }
    public boolean running() { return task != null; }

    public void start() {
        if (running()) return;
        playbackFrames = new ArrayList<>(plugin.frames().frames());
        if (playbackFrames.size() < 2) throw new IllegalStateException("Minimal buat 2 keyframe.");
        Location first = playbackFrames.get(0).location();
        if (first == null) throw new IllegalStateException("World keyframe pertama tidak ditemukan.");
        for (var f : playbackFrames) if (f.location() == null) throw new IllegalStateException("World keyframe tidak ditemukan: " + f.world());

        camera = first.getWorld().spawn(first.clone().subtract(0, 1.62, 0), ArmorStand.class, e -> {
            e.setInvisible(true); e.setMarker(true); e.setGravity(false); e.setInvulnerable(true);
            e.setSilent(true); e.setCollidable(false); e.setPersistent(false); e.setBasePlate(false);
            e.setArms(false); e.setCanPickupItems(false);
        });
        returns.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            returns.put(p.getUniqueId(), new PlayerState(p.getLocation().clone(), p.getGameMode(),
                    p.getAllowFlight(), p.isFlying(), p.getWalkSpeed(), p.getFlySpeed()));
            p.setFlying(false); p.setGameMode(GameMode.SPECTATOR); p.teleport(first); p.setSpectatorTarget(camera);
            p.playSound(first, sound(), 1f, .7f);
        }
        segment = 0; segmentTick = 0; lastTitleFrame = -1;
        ticksPerSegment = Math.max(1, (int) Math.round(Math.max(.05,
                plugin.getConfig().getDouble("cutscene.seconds-per-frame", 3.0)) * 20));
        enterFrame(0);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private Sound sound() {
        try { return Sound.valueOf(plugin.getConfig().getString("cutscene.sound", "BLOCK_BEACON_ACTIVATE")); }
        catch (IllegalArgumentException ex) { return Sound.BLOCK_BEACON_ACTIVATE; }
    }

    private void enterFrame(int index) {
        if (index < 0 || index >= playbackFrames.size() || lastTitleFrame == index) return;
        lastTitleFrame = index;
        var frame = playbackFrames.get(index);
        if (frame.text() == null || frame.text().isBlank()) return;
        Component title = LEGACY.deserialize(frame.text());
        Title.Times times = Title.Times.times(Duration.ofMillis(150), Duration.ofSeconds(2), Duration.ofMillis(300));
        for (UUID id : new ArrayList<>(returns.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.showTitle(Title.title(title, Component.empty(), times));
        }
    }

    private void tick() {
        if (camera == null || !camera.isValid()) { stop(); return; }

        // A CUT frame is a teleport, not a timed segment. Advance immediately to the next segment.
        while (segment < playbackFrames.size() - 1 && playbackFrames.get(segment + 1).cut()) {
            SceneFrameManager.Frame cutFrame = playbackFrames.get(segment + 1);
            camera.teleport(cutFrame.location().clone().subtract(0, 1.62, 0));
            segment++;
            segmentTick = 0;
            enterFrame(segment);
        }

        if (segment >= playbackFrames.size() - 1) { stop(); return; }
        Location next = interpolate(segment, Math.min(1.0, (double) segmentTick / ticksPerSegment));
        camera.teleport(next.subtract(0, 1.62, 0));
        if (segmentTick == 0) enterFrame(segment);

        segmentTick++;
        if (segmentTick > ticksPerSegment) {
            segment++;
            segmentTick = 0;
            enterFrame(segment);
            if (segment >= playbackFrames.size() - 1) stop();
        }
    }

    private Location interpolate(int i, double t) {
        var a = playbackFrames.get(i); var b = playbackFrames.get(i + 1);
        var before = i > 0 && !a.cut() ? playbackFrames.get(i - 1) : a;
        var after = i + 2 < playbackFrames.size() && !b.cut() ? playbackFrames.get(i + 2) : b;
        double x = catmull(before.x(), a.x(), b.x(), after.x(), t);
        double y = catmull(before.y(), a.y(), b.y(), after.y(), t);
        double z = catmull(before.z(), a.z(), b.z(), after.z(), t);
        double eased = t * t * (3 - 2 * t);
        float yaw = (float) lerpAngle(a.yaw(), b.yaw(), eased);
        float pitch = (float) (a.pitch() + (b.pitch() - a.pitch()) * eased);
        return new Location(Bukkit.getWorld(a.world()), x, y, z, yaw, pitch);
    }
    private double catmull(double p0, double p1, double p2, double p3, double t) {
        double t2=t*t, t3=t2*t;
        return .5*((2*p1)+(-p0+p2)*t+(2*p0-5*p1+4*p2-p3)*t2+(-p0+3*p1-3*p2+p3)*t3);
    }
    private double lerpAngle(double a, double b, double t) { return a + (((b-a+540)%360)-180)*t; }

    public boolean stop(Player p) {
        PlayerState state = returns.remove(p.getUniqueId());
        if (state == null) return false;
        restore(p, state);
        return true;
    }
    public void stop() {
        if (task != null) task.cancel();
        task = null;
        for (var entry : new HashMap<>(returns).entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null && p.isOnline()) restore(p, entry.getValue());
            returns.remove(entry.getKey());
        }
        if (camera != null && camera.isValid()) camera.remove();
        camera = null; playbackFrames = List.of(); lastTitleFrame = -1;
    }
    @EventHandler public void onJoin(PlayerJoinEvent e) {
        PlayerState state = returns.remove(e.getPlayer().getUniqueId());
        if (state != null) Bukkit.getScheduler().runTask(plugin, () -> restore(e.getPlayer(), state));
    }
    private void restore(Player p, PlayerState state) {
        if (!p.isOnline()) return;
        p.setSpectatorTarget(null); p.setGameMode(state.gameMode()); p.teleport(state.location());
        p.setWalkSpeed(state.walkSpeed()); p.setFlySpeed(state.flySpeed()); p.setAllowFlight(state.allowFlight());
        if (state.flying() && state.allowFlight()) p.setFlying(true);
    }
}