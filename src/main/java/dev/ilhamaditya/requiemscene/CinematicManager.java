package dev.ilhamaditya.requiemscene;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import net.kyori.adventure.title.Title;
import java.util.*;

public final class CinematicManager {
    private final RequiemScene plugin;
    private final Map<UUID, Location> returns = new HashMap<>();
    private BukkitTask task;
    private int ticks;
    public CinematicManager(RequiemScene plugin) { this.plugin = plugin; }

    public boolean running() { return task != null; }

    public void start() {
        if (running()) return;
        returns.clear();
        String worldName = plugin.getConfig().getString("cutscene.staging.world", "world");
        World world = Bukkit.getWorld(worldName);
        if (world == null) throw new IllegalStateException("Cutscene world is not loaded.");
        Location stage = new Location(world,
                plugin.getConfig().getDouble("cutscene.staging.x"),
                plugin.getConfig().getDouble("cutscene.staging.y"),
                plugin.getConfig().getDouble("cutscene.staging.z"),
                (float)plugin.getConfig().getDouble("cutscene.staging.yaw", 180),
                (float)plugin.getConfig().getDouble("cutscene.staging.pitch", 12));
        for (Player player : Bukkit.getOnlinePlayers()) {
            returns.put(player.getUniqueId(), player.getLocation().clone());
            player.teleport(stage);
            player.setWalkSpeed(0f);
            player.setFlySpeed(0f);
            player.showTitle(Title.title(
                    net.kyori.adventure.text.Component.text(ChatColor.stripColor(color(plugin.getConfig().getString("cutscene.title")))),
                    net.kyori.adventure.text.Component.text(ChatColor.stripColor(color(plugin.getConfig().getString("cutscene.subtitle")))),
                    Title.Times.times(java.time.Duration.ofMillis(500), java.time.Duration.ofSeconds(3), java.time.Duration.ofMillis(500))));
            player.playSound(player.getLocation(), Sound.valueOf(plugin.getConfig().getString("cutscene.sound", "BLOCK_BEACON_ACTIVATE")), 1f, 0.7f);
        }
        ticks = 0;
        int duration = Math.max(1, plugin.getConfig().getInt("cutscene.duration-seconds", 18)) * 20;
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            ticks++;
            if (ticks >= duration) stop();
        }, 1L, 1L);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        for (var entry : new HashMap<>(returns).entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && player.isOnline()) {
                player.teleport(entry.getValue());
                player.setWalkSpeed(.2f);
                player.setFlySpeed(.1f);
            }
        }
        returns.clear();
    }
    private String color(String s) { return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s); }
}