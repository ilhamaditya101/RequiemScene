package dev.ilhamaditya.requiemscene;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerStopSpectatingEntityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

public final class CinematicManager implements Listener {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final String PANEL_TEXT = " ".repeat(180);
    private final RequiemScene plugin;
    private final Map<UUID, PlayerState> returns = new HashMap<>();
    private final List<TextDisplay> panels = new ArrayList<>();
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

    public void start() {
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

        playbackFrames = frames;
        starting = true;
        ending = false;
        blinkTick = 0;
        fadeTick = -1;
        segment = segmentTick = 0;
        lastTitleFrame = -1;

        camera = first.getWorld().spawn(first.clone(), ArmorStand.class, e -> {
            e.setInvisible(true); e.setMarker(true); e.setGravity(false);
            e.setInvulnerable(true); e.setSilent(true); e.setCollidable(false);
            e.setPersistent(false); e.setBasePlate(false); e.setArms(false);
            e.setCanPickupItems(false);
        });

        returns.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            returns.put(p.getUniqueId(), new PlayerState(p.getLocation().clone(), p.getGameMode(),
                    p.getAllowFlight(), p.isFlying(), p.getWalkSpeed(), p.getFlySpeed(),
                    p.getPotionEffect(PotionEffectType.BLINDNESS)));
            p.setFlying(false);
            p.setGameMode(GameMode.SPECTATOR);
            p.teleport(first);
            p.setSpectatorTarget(camera);
            p.playSound(first, sound(), 1f, .7f);
        }

        spawnPanels(first);
        ticksPerSegment = Math.max(1, (int)Math.round(Math.max(.05,
                plugin.getConfig().getDouble("cutscene.seconds-per-frame", 3.0)) * 20));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void spawnPanels(Location at) {
        removePanels();
        for (int i = 0; i < 5; i++) {
            TextDisplay d = at.getWorld().spawn(at, TextDisplay.class, e -> {
                e.text(Component.text(PANEL_TEXT));
                e.setBillboard(Display.Billboard.FIXED);
                e.setAlignment(TextDisplay.TextAlignment.CENTER);
                e.setLineWidth(2000);
                e.setDefaultBackground(false);
                e.setBackgroundColor(Color.fromARGB(255, 0, 0, 0));
                e.setShadowed(false);
                e.setSeeThrough(true);
                e.setPersistent(false);
                e.setTeleportDuration(1);
                e.setInterpolationDuration(1);
            });
            panels.add(d);
        }
        updatePanels(at);
    }

    private void updatePanels(Location view) {
        if (panels.size() != 5) return;
        Vector forward = view.getDirection().normalize();
        Vector right = new Vector(0, 1, 0).crossProduct(forward).normalize();
        if (right.lengthSquared() < .0001) right = new Vector(1, 0, 0);
        Vector up = forward.clone().crossProduct(right).normalize();
        Location base = view.clone().add(forward.multiply(.38));

        panel(panels.get(0), base.clone().add(up.clone().multiply(.36)), view, .055f, .24f, 255);
        panel(panels.get(1), base.clone().subtract(up.clone().multiply(.36)), view, .055f, .24f, 255);

        int duration = Math.max(1, plugin.getConfig().getInt("cutscene.overlay.blink-duration-ticks", 38));
        double phase = Math.min(1.0, (double)blinkTick / duration);
        double local = (phase * 2) % 1;
        double closed = phase >= 1 ? 0 : local < .34 ? smooth(local / .34)
                : local < .46 ? 1 : 1 - smooth((local - .46) / .54);
        double offset = .72 * (1 - closed);
        panel(panels.get(2), base.clone().add(up.clone().multiply(offset)), view, .055f, 1.25f, 255);
        panel(panels.get(3), base.clone().subtract(up.clone().multiply(offset)), view, .055f, 1.25f, 255);

        int fadeDuration = Math.max(1, plugin.getConfig().getInt("cutscene.overlay.fade-duration-ticks", 16));
        int alpha = fadeTick < 0 ? 0 : Math.min(255, fadeTick * 255 / fadeDuration);
        panel(panels.get(4), base, view, .11f, 2.5f, alpha);
    }

    private double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    private void panel(TextDisplay d, Location loc, Location view, float sx, float sy, int alpha) {
        if (!d.isValid()) return;
        d.teleport(loc);
        d.setRotation(view.getYaw(), view.getPitch());
        d.setBackgroundColor(Color.fromARGB(alpha, 0, 0, 0));
        d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                new Vector3f(sx, sy, .01f), new Quaternionf()));
    }

    private void removePanels() {
        for (TextDisplay d : panels) if (d.isValid()) d.remove();
        panels.clear();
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
            updatePanels(camera.getLocation());
            if (fadeTick >= Math.max(1, plugin.getConfig().getInt("cutscene.overlay.fade-duration-ticks", 16)))
                cleanupStop();
            return;
        }
        if (starting) {
            blinkTick++;
            updatePanels(camera.getLocation());
            if (blinkTick >= Math.max(1, plugin.getConfig().getInt("cutscene.overlay.blink-duration-ticks", 38))) {
                starting = false;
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
        updatePanels(next);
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
                restore(p, entry.getValue());
            }
        }
        removePanels();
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