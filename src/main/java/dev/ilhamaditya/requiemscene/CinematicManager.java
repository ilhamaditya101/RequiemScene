package dev.ilhamaditya.requiemscene;

import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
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
    private int ticks;
    private Location focus;

    private record PlayerState(Location location, GameMode gameMode, boolean allowFlight,
                               boolean flying, float walkSpeed, float flySpeed) {}

    public CinematicManager(RequiemScene plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public boolean running() { return task != null; }

    public void start() {
        if (running()) return;
        focus = plugin.crystal().location();
        if (focus == null) throw new IllegalStateException("Crystal world is not loaded. Set the crystal location first.");

        Location firstCamera = cameraPosition(0);
        World world = focus.getWorld();
        camera = world.spawn(firstCamera.clone().subtract(0, 1.62, 0), ArmorStand.class, stand -> {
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
            player.teleport(firstCamera);
            player.setSpectatorTarget(camera);
            player.showTitle(Title.title(
                    net.kyori.adventure.text.Component.text(strip(color(plugin.getConfig().getString("cutscene.title", "&5&lETERNAL CRYSTAL")))),
                    net.kyori.adventure.text.Component.text(strip(color(plugin.getConfig().getString("cutscene.subtitle", "&dThe ancient power awakens...")))),
                    Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(3), Duration.ofMillis(500))));
            try {
                player.playSound(firstCamera, Sound.valueOf(plugin.getConfig().getString("cutscene.sound", "BLOCK_BEACON_ACTIVATE")), 1f, .7f);
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("Unknown cutscene sound in config.yml.");
            }
        }

        ticks = 0;
        int duration = Math.max(5, plugin.getConfig().getInt("cutscene.duration-seconds", 18)) * 20;
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (camera == null || !camera.isValid()) {
                stop();
                return;
            }
            ticks++;
            double progress = Math.min(1.0, (double) ticks / duration);
            Location next = cameraPosition(progress);
            camera.teleport(next.subtract(0, 1.62, 0));
            if (ticks >= duration) stop();
        }, 1L, 1L);
    }

    // A single shared camera path: wide orbit, close approach, then a rising reveal.
    private Location cameraPosition(double progress) {
        double orbitEnd = .72;
        double angle;
        double radius;
        double height;
        if (progress <= orbitEnd) {
            double p = smooth(progress / orbitEnd);
            angle = Math.toRadians(-45 + 300 * p);
            radius = lerp(9.0, 5.5, p);
            height = lerp(4.2, 3.2, p);
        } else {
            double p = smooth((progress - orbitEnd) / (1.0 - orbitEnd));
            angle = Math.toRadians(255 + 55 * p);
            radius = lerp(5.5, 2.8, p);
            height = lerp(3.2, 9.0, p);
        }
        double x = focus.getX() + Math.cos(angle) * radius;
        double z = focus.getZ() + Math.sin(angle) * radius;
        Location result = new Location(focus.getWorld(), x, focus.getY() + height, z);
        Location target = focus.clone().add(0, .7, 0);
        result.setDirection(target.toVector().subtract(result.toVector()));
        return result;
    }

    private double smooth(double value) {
        double t = Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }

    private double lerp(double a, double b, double t) { return a + (b - a) * t; }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        for (var entry : new HashMap<>(returns).entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) continue;
            PlayerState state = entry.getValue();
            player.setSpectatorTarget(null);
            player.setGameMode(state.gameMode());
            player.teleport(state.location());
            player.setWalkSpeed(state.walkSpeed());
            player.setFlySpeed(state.flySpeed());
            player.setAllowFlight(state.allowFlight());
            if (state.flying() && state.allowFlight()) player.setFlying(true);
        }
        returns.clear();
        if (camera != null && camera.isValid()) camera.remove();
        camera = null;
        focus = null;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        // Keep the saved return state so a player who disconnects mid-cutscene
        // is restored when they rejoin.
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
