package dev.ilhamaditya.requiemscene;

import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.*;

public final class CinematicManager implements Listener {
    private final RequiemScene plugin;
    private final Map<UUID, PlayerState> returns = new HashMap<>();
    private BukkitTask task;
    private ArmorStand camera;
    private int segment;
    private int segmentTick;
    private int ticksPerSegment;
    private List<SceneFrameManager.Frame> playbackFrames = List.of();

    private record PlayerState(Location location, GameMode gameMode, boolean allowFlight,
                               boolean flying, float walkSpeed, float flySpeed) {}

    public CinematicManager(RequiemScene plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public boolean running() { return task != null; }

    public void start() {
        if (running()) return;
        playbackFrames = new ArrayList<>(plugin.frames().frames());
        if (playbackFrames.size() < 2) {
            throw new IllegalStateException("Minimal buat 2 keyframe dengan item Scene Camera Tool.");
        }

        Location first = playbackFrames.get(0).location();
        if (first == null) throw new IllegalStateException("World keyframe pertama tidak ditemukan.");
        for (SceneFrameManager.Frame frame : playbackFrames) {
            if (frame.location() == null) throw new IllegalStateException("World keyframe tidak ditemukan: " + frame.world());
        }

        camera = first.getWorld().spawn(first.clone().subtract(0, 1.62, 0), ArmorStand.class, stand -> {
            stand.setInvisible(true);
            stand.setMarker(true);
            stand.setGravity(false);
            stand.setInvulnerable(true);
            stand.setSilent(true);
            stand.setCollidable(false);
            stand.setPersistent(false);
            stand.setBasePlate(false);
            stand.setArms(false);
            stand.setCanPickupItems(false);
        });

        returns.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            returns.put(player.getUniqueId(), new PlayerState(
                    player.getLocation().clone(), player.getGameMode(), player.getAllowFlight(),
                    player.isFlying(), player.getWalkSpeed(), player.getFlySpeed()));
            player.setFlying(false);
            player.setGameMode(GameMode.SPECTATOR);
            player.teleport(first);
            player.setSpectatorTarget(camera);
            player.showTitle(Title.title(
                    net.kyori.adventure.text.Component.text(strip(color(plugin.getConfig().getString("cutscene.title", "&5&lETERNAL CRYSTAL")))),
                    net.kyori.adventure.text.Component.text(strip(color(plugin.getConfig().getString("cutscene.subtitle", "&dThe ancient power awakens...")))),
                    Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(3), Duration.ofMillis(500))));
            try {
                player.playSound(first, Sound.valueOf(plugin.getConfig().getString("cutscene.sound", "BLOCK_BEACON_ACTIVATE")), 1f, .7f);
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("Unknown cutscene sound in config.yml.");
            }
        }

        double seconds = Math.max(.25, plugin.getConfig().getDouble("cutscene.seconds-per-frame", 3.0));
        ticksPerSegment = Math.max(1, (int) Math.round(seconds * 20.0));
        segment = 0;
        segmentTick = 0;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void tick() {
        if (camera == null || !camera.isValid()) {
            stop();
            return;
        }
        if (segment >= playbackFrames.size() - 1) {
            stop();
            return;
        }

        SceneFrameManager.Frame from = playbackFrames.get(segment);
        SceneFrameManager.Frame to = playbackFrames.get(segment + 1);

        if (to.cut()) {
            if (segmentTick == 0) {
                Location cut = to.location();
                camera.teleport(cut.clone().subtract(0, 1.62, 0));
            }
        } else {
            double t = Math.min(1.0, (double) segmentTick / ticksPerSegment);
            Location next = interpolate(segment, t);
            camera.teleport(next.clone().subtract(0, 1.62, 0));
        }

        segmentTick++;
        if (segmentTick > ticksPerSegment) {
            segment++;
            segmentTick = 0;
            if (segment >= playbackFrames.size() - 1) stop();
        }
    }

    private Location interpolate(int index, double t) {
        SceneFrameManager.Frame a = playbackFrames.get(index);
        SceneFrameManager.Frame b = playbackFrames.get(index + 1);
        SceneFrameManager.Frame before = index > 0 && !a.cut() ? playbackFrames.get(index - 1) : a;
        SceneFrameManager.Frame after = index + 2 < playbackFrames.size() && !b.cut()
                ? playbackFrames.get(index + 2) : b;

        double x = catmull(before.x(), a.x(), b.x(), after.x(), t);
        double y = catmull(before.y(), a.y(), b.y(), after.y(), t);
        double z = catmull(before.z(), a.z(), b.z(), after.z(), t);
        double eased = t * t * (3.0 - 2.0 * t);
        float yaw = (float) lerpAngle(a.yaw(), b.yaw(), eased);
        float pitch = (float) (a.pitch() + (b.pitch() - a.pitch()) * eased);
        return new Location(Bukkit.getWorld(a.world()), x, y, z, yaw, pitch);
    }

    private double catmull(double p0, double p1, double p2, double p3, double t) {
        double t2 = t * t;
        double t3 = t2 * t;
        return 0.5 * ((2 * p1) + (-p0 + p2) * t +
                (2*p0 - 5*p1 + 4*p2 - p3) * t2 +
                (-p0 + 3*p1 - 3*p2 + p3) * t3);
    }

    private double lerpAngle(double from, double to, double t) {
        double difference = ((to - from + 540.0) % 360.0) - 180.0;
        return from + difference * t;
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        for (var entry : new HashMap<>(returns).entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) continue;
            restore(player, entry.getValue());
            returns.remove(entry.getKey());
        }
        if (camera != null && camera.isValid()) camera.remove();
        camera = null;
        playbackFrames = List.of();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        PlayerState state = returns.remove(event.getPlayer().getUniqueId());
        if (state == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> restore(event.getPlayer(), state));
    }

    private void restore(Player player, PlayerState state) {
        if (!player.isOnline()) return;
        player.setSpectatorTarget(null);
        player.setGameMode(state.gameMode());
        player.teleport(state.location());
        player.setWalkSpeed(state.walkSpeed());
        player.setFlySpeed(state.flySpeed());
        player.setAllowFlight(state.allowFlight());
        if (state.flying() && state.allowFlight()) player.setFlying(true);
    }

    private String color(String value) {
        return ChatColor.translateAlternateColorCodes('&', value == null ? "" : value);
    }

    private String strip(String value) {
        return ChatColor.stripColor(value == null ? "" : value);
    }
}
