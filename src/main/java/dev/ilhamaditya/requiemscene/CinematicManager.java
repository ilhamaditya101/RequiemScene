package dev.ilhamaditya.requiemscene;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.title.Title;
import java.time.Duration;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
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
        for (var f : frames) {
            if (f.location() == null) throw new IllegalStateException("World keyframe tidak ditemukan: " + f.world());
            if (!f.world().equals(first.getWorld().getName()))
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

        camera = opening.getWorld().spawn(opening.clone(), ArmorStand.class, e -> {
            e.setInvisible(true); e.setMarker(true); e.setGravity(false);
            e.setInvulnerable(true); e.setSilent(true); e.setCollidable(false);
            e.setPersistent(false); e.setBasePlate(false); e.setArms(false);
            e.setCanPickupItems(false);
        });

        for (Player p : Bukkit.getOnlinePlayers()) {
            returns.put(p.getUniqueId(), new PlayerState(p.getLocation().clone(), p.getGameMode(),
                    p.getAllowFlight(), p.isFlying(), p.getWalkSpeed(), p.getFlySpeed(),
                    p.getPotionEffect(PotionEffectType.BLINDNESS)));
            p.setFlying(false);
            p.setGameMode(GameMode.SPECTATOR);
            p.teleport(opening);
            p.setSpectatorTarget(camera);
            p.playSound(opening, sound(), 1f, .7f);
        }

        sendOverlay();
        ticksPerSegment = Math.max(1, (int)Math.round(Math.max(.05,
                plugin.getConfig().getDouble("cutscene.seconds-per-frame", 3.0)) * 20));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    // Screen-space overlay: rendered as a custom-font glyph from the companion resource pack.
    private static final Key OVERLAY_FONT = Key.key("requiemscene", "overlay");
    private static final int BLINK_FRAMES = 8;
    private static final int FADE_FRAMES = 8;

    private int overlayGlyph() {
        if (starting) {
            int duration = Math.max(2, plugin.getConfig().getInt("cutscene.overlay.blink-duration-ticks", 38));
            int frame = Math.min(BLINK_FRAMES - 1, (int) Math.floor((double) blinkTick / duration * BLINK_FRAMES));
            return 0xE001 + frame;
        }
        if (ending) {
            int duration = Math.max(1, plugin.getConfig().getInt("cutscene.overlay.fade-duration-ticks", 16));
            int frame = Math.min(FADE_FRAMES - 1, (int) Math.floor((double) fadeTick / duration * FADE_FRAMES));
            return 0xE009 + frame;
        }
        // Reuse the final blink glyph for the persistent letterbox.
        // This tests the known-working blink provider instead of the separate E000 provider.
        return 0xE008;
    }

    private void sendOverlay() {
        Component glyph = Component.text(new String(Character.toChars(overlayGlyph()))).font(OVERLAY_FONT);
        Title title = Title.title(glyph, Component.empty(),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(150), Duration.ZERO));
        for (UUID id : returns.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && player.isOnline()) player.showTitle(title);
        }
    }

    public void previewOverlay(Player player) {
        Component glyph = Component.text(new String(Character.toChars(0xE008))).font(OVERLAY_FONT);
        player.showTitle(Title.title(glyph, Component.empty(),
                Title.Times.times(Duration.ZERO, Duration.ofSeconds(5), Duration.ofMillis(250))));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) player.clearTitle();
        }, 105L);
    }

    private void hideOverlay(Player player) {
        if (player != null && player.isOnline()) player.clearTitle();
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
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendActionBar(LEGACY.deserialize(text));
        }
    }

    private void tick() {
        if (camera == null || !camera.isValid()) { stop(); return; }

        if (ending) {
            fadeTick++;
            sendOverlay();
            if (fadeTick >= Math.max(1, plugin.getConfig().getInt("cutscene.overlay.fade-duration-ticks", 16)))
                cleanupStop();
            return;
        }
        if (starting) {
            blinkTick++;
            sendOverlay();
            if (blinkTick >= Math.max(1, plugin.getConfig().getInt("cutscene.overlay.blink-duration-ticks", 38))) {
                starting = false;
                Location first = playbackFrames.get(0).location();
                camera.teleport(first);
                sendOverlay();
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

        Location next = interpolate(segment, Math.min(1.0, (double)segmentTick / ticksPerSegment));
        camera.teleport(next);
        if (segmentTick == 0) enterFrame(segment);
        sendOverlay();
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
        float yaw = (float)lerpAngle(a.yaw(), b.yaw(), eased);
        float pitch = (float)(a.pitch() + (b.pitch() - a.pitch()) * eased);
        return new Location(Bukkit.getWorld(a.world()), x, y, z, yaw, pitch);
    }

    private double catmull(double p0, double p1, double p2, double p3, double t) {
        double t2=t*t, t3=t2*t;
        return .5*((2*p1)+(-p0+p2)*t+(2*p0-5*p1+4*p2-p3)*t2+(-p0+3*p1-3*p2+p3)*t3);
    }
    private double lerpAngle(double a, double b, double t) { return a + (((b-a+540)%360)-180)*t; }

    public boolean stop(Player p) {
        PlayerState state = returns.get(p.getUniqueId());
        if (state == null) return false;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            returns.remove(p.getUniqueId());
            p.sendActionBar(Component.empty());
            hideOverlay(p);
            restore(p, state);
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
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null && p.isOnline()) {
                returns.remove(entry.getKey());
                p.sendActionBar(Component.empty());
                hideOverlay(p);
                restore(p, entry.getValue());
            }
        }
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

    @EventHandler
    public void onStopSpectating(PlayerStopSpectatingEntityEvent event) {
        if (returns.containsKey(event.getPlayer().getUniqueId()) && event.getSpectatorTarget() == camera)
            event.setCancelled(true);
    }

    private void restore(Player p, PlayerState s) {
        if (!p.isOnline()) { returns.put(p.getUniqueId(), s); return; }
        hideOverlay(p);
        p.setSpectatorTarget(null);
        p.setGameMode(s.gameMode());
        p.teleport(s.location());
        p.setWalkSpeed(s.walkSpeed());
        p.setFlySpeed(s.flySpeed());
        p.setAllowFlight(s.allowFlight());
        if (s.flying() && s.allowFlight()) p.setFlying(true);
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        if (s.blindness() != null) p.addPotionEffect(s.blindness());
    }
}