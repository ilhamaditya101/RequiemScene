package dev.ilhamaditya.requiemscene;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;

public final class CinematicManager implements Listener {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private final RequiemScene plugin;
    private final Map<UUID, PlayerState> returns = new HashMap<>();
    private BukkitTask task;
    private ArmorStand camera;
    private Overlay overlay;
    private boolean starting, ending;
    private int segment, segmentTick, ticksPerSegment, lastTitleFrame = -1, blinkTick, fadeTick;
    private List<SceneFrameManager.Frame> playbackFrames = List.of();

    private record PlayerState(Location location, GameMode gameMode, boolean allowFlight,
            boolean flying, float walkSpeed, float flySpeed, PotionEffect blindness) {}

    public CinematicManager(RequiemScene plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public boolean running() { return starting || ending || task != null; }

    public void start(Player initiator) {
        if (running()) return;
        List<SceneFrameManager.Frame> frames = new ArrayList<>(plugin.frames().frames());
        if (frames.size() < 2) throw new IllegalStateException("Minimal buat 2 keyframe.");
        Location first = frames.get(0).location();
        if (first == null) throw new IllegalStateException("World keyframe pertama tidak ditemukan.");
        for (var frame : frames) {
            if (frame.location() == null) throw new IllegalStateException("World keyframe tidak ditemukan: " + frame.world());
            if (!frame.world().equals(first.getWorld().getName()))
                throw new IllegalStateException("Semua keyframe harus berada di world yang sama.");
        }

        Location opening = initiator != null ? initiator.getLocation().clone() :
                (!Bukkit.getOnlinePlayers().isEmpty() ? Bukkit.getOnlinePlayers().iterator().next().getLocation().clone() : first.clone());
        if (!opening.getWorld().equals(first.getWorld())) opening = first.clone();

        playbackFrames = frames;
        starting = true;
        ending = false;
        blinkTick = 0;
        fadeTick = -1;
        segment = segmentTick = 0;
        lastTitleFrame = -1;

        camera = opening.getWorld().spawn(opening.clone(), ArmorStand.class, entity -> {
            entity.setInvisible(true);
            entity.setMarker(true);
            entity.setGravity(false);
            entity.setInvulnerable(true);
            entity.setSilent(true);
            entity.setCollidable(false);
            entity.setPersistent(false);
            entity.setBasePlate(false);
            entity.setArms(false);
            entity.setCanPickupItems(false);
        });

        double fov = plugin.getConfig().getDouble("cutscene.overlay.fov", 70.0);
        double barSize = plugin.getConfig().getDouble("cutscene.overlay.letterbox-size", 0.12);
        overlay = new Overlay(plugin, opening, fov, barSize);
        overlay.update(opening, 0, 0, 0);

        for (Player player : Bukkit.getOnlinePlayers()) {
            returns.put(player.getUniqueId(), new PlayerState(player.getLocation().clone(), player.getGameMode(),
                    player.getAllowFlight(), player.isFlying(), player.getWalkSpeed(), player.getFlySpeed(),
                    player.getPotionEffect(PotionEffectType.BLINDNESS)));
            player.setFlying(false);
            player.setGameMode(GameMode.SPECTATOR);
            player.teleport(opening);
            player.setSpectatorTarget(camera);
            overlay.show(player);
            player.playSound(opening, sound(), 1f, .7f);
        }

        ticksPerSegment = Math.max(1, (int) Math.round(Math.max(.05,
                plugin.getConfig().getDouble("cutscene.seconds-per-frame", 3.0)) * 20));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private double blinkClosure() {
        int duration = Math.max(2, plugin.getConfig().getInt("cutscene.overlay.blink-duration-ticks", 38));
        double t = Math.max(0, Math.min(1, (double) blinkTick / duration));
        // Two gradual eyelid closures during the intro. The rest remains open.
        return Math.max(pulse(t, .02, .16, .31), pulse(t, .52, .68, .84));
    }

    private double pulse(double value, double start, double peak, double end) {
        if (value <= start || value >= end) return 0;
        if (value < peak) {
            double x = (value - start) / (peak - start);
            return x * x * (3 - 2 * x);
        }
        double x = (end - value) / (end - peak);
        return x * x * (3 - 2 * x);
    }

    private void updateOverlay(double closure, double fade) {
        if (overlay != null && camera != null && camera.isValid())
            overlay.update(camera.getLocation(), closure, fade, 0);
    }

    public void previewOverlay(Player player) {
        Location eye = player.getEyeLocation().clone();
        Overlay preview = new Overlay(plugin, eye,
                plugin.getConfig().getDouble("cutscene.overlay.fov", 70.0),
                plugin.getConfig().getDouble("cutscene.overlay.letterbox-size", 0.12));
        preview.show(player);
        preview.update(eye, 0, 0, 0);
        final int[] age = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (!player.isOnline() || ++age[0] >= 100) {
                preview.hide(player);
                preview.remove();
                task.cancel();
                return;
            }
            preview.update(player.getEyeLocation(), 0, 0, 0);
        }, 1L, 1L);
    }

    private void hideOverlay(Player player) {
        if (overlay != null && player != null && player.isOnline()) overlay.hide(player);
    }

    private Sound sound() {
        try { return Sound.valueOf(plugin.getConfig().getString("cutscene.sound", "BLOCK_BEACON_ACTIVATE")); }
        catch (IllegalArgumentException ex) { return Sound.BLOCK_BEACON_ACTIVATE; }
    }

    private void enterFrame(int index) {
        if (index < 0 || index >= playbackFrames.size() || lastTitleFrame == index) return;
        lastTitleFrame = index;
        String text = playbackFrames.get(index).text();
        if (text == null || text.isBlank()) return;
        for (UUID id : returns.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) player.sendActionBar(LEGACY.deserialize(text));
        }
    }

    private void tick() {
        if (camera == null || !camera.isValid()) { stop(); return; }

        if (ending) {
            fadeTick++;
            int duration = Math.max(1, plugin.getConfig().getInt("cutscene.overlay.fade-duration-ticks", 16));
            updateOverlay(0, Math.min(1, (double) fadeTick / duration));
            if (fadeTick >= duration) cleanupStop();
            return;
        }

        if (starting) {
            blinkTick++;
            updateOverlay(blinkClosure(), 0);
            if (blinkTick >= Math.max(2, plugin.getConfig().getInt("cutscene.overlay.blink-duration-ticks", 38))) {
                starting = false;
                camera.teleport(playbackFrames.get(0).location());
                updateOverlay(0, 0);
                enterFrame(0);
            }
            return;
        }

        while (segment < playbackFrames.size() - 1 && playbackFrames.get(segment + 1).cut()) {
            camera.teleport(playbackFrames.get(segment + 1).location());
            segment++;
            segmentTick = 0;
            enterFrame(segment);
        }
        if (segment >= playbackFrames.size() - 1) { stop(); return; }

        Location next = interpolate(segment, Math.min(1.0, (double) segmentTick / ticksPerSegment));
        camera.teleport(next);
        updateOverlay(0, 0);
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
        var a = playbackFrames.get(i);
        var b = playbackFrames.get(i + 1);
        var before = i > 0 && !a.cut() ? playbackFrames.get(i - 1) : a;
        var after = i + 2 < playbackFrames.size() && !playbackFrames.get(i + 2).cut()
                ? playbackFrames.get(i + 2) : b;
        double x = catmull(before.x(), a.x(), b.x(), after.x(), t);
        double y = catmull(before.y(), a.y(), b.y(), after.y(), t);
        double z = catmull(before.z(), a.z(), b.z(), after.z(), t);
        double eased = t * t * (3 - 2 * t);
        float yaw = (float) lerpAngle(a.yaw(), b.yaw(), eased);
        float pitch = (float) (a.pitch() + (b.pitch() - a.pitch()) * eased);
        return new Location(Bukkit.getWorld(a.world()), x, y, z, yaw, pitch);
    }

    private double catmull(double p0, double p1, double p2, double p3, double t) {
        double t2 = t * t, t3 = t2 * t;
        return .5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2
                + (-p0 + 3 * p1 - 3 * p2 + p3) * t3);
    }

    private double lerpAngle(double a, double b, double t) {
        return a + (((b - a + 540) % 360) - 180) * t;
    }

    public boolean stop(Player player) {
        PlayerState state = returns.get(player.getUniqueId());
        if (state == null) return false;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            returns.remove(player.getUniqueId());
            player.sendActionBar(Component.empty());
            hideOverlay(player);
            player.hideEntity(plugin, camera);
            restore(player, state);
        }, Math.max(1, plugin.getConfig().getInt("cutscene.overlay.fade-duration-ticks", 16)));
        return true;
    }

    public void stop() {
        if (!running() || ending) return;
        starting = false;
        ending = true;
        fadeTick = 0;
        if (!plugin.isEnabled()) cleanupStop();
    }

    private void cleanupStop() {
        if (task != null) task.cancel();
        task = null;
        for (var entry : new HashMap<>(returns).entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && player.isOnline()) {
                returns.remove(entry.getKey());
                player.sendActionBar(Component.empty());
                hideOverlay(player);
                restore(player, entry.getValue());
            }
        }
        if (overlay != null) overlay.remove();
        overlay = null;
        if (camera != null && camera.isValid()) camera.remove();
        camera = null;
        playbackFrames = List.of();
        lastTitleFrame = -1;
        starting = ending = false;
        fadeTick = -1;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        PlayerState state = returns.remove(event.getPlayer().getUniqueId());
        if (state != null) Bukkit.getScheduler().runTask(plugin, () -> restore(event.getPlayer(), state));
    }

    private void restore(Player player, PlayerState state) {
        if (!player.isOnline()) { returns.put(player.getUniqueId(), state); return; }
        hideOverlay(player);
        player.setSpectatorTarget(null);
        player.setGameMode(state.gameMode());
        player.teleport(state.location());
        player.setWalkSpeed(state.walkSpeed());
        player.setFlySpeed(state.flySpeed());
        player.setAllowFlight(state.allowFlight());
        if (state.flying() && state.allowFlight()) player.setFlying(true);
        player.removePotionEffect(PotionEffectType.BLINDNESS);
        if (state.blindness() != null) player.addPotionEffect(state.blindness());
    }
}
