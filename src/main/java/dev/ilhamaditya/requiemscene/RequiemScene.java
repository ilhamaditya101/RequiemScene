package dev.ilhamaditya.requiemscene;

import com.github.retrooper.packetevents.PacketEvents;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class RequiemScene extends JavaPlugin {
    private CrystalManager crystalManager;
    private CinematicManager cinematicManager;

    @Override public void onEnable() {
        saveDefaultConfig();
        saveResource("messages.yml", false);
        if (Bukkit.getPluginManager().getPlugin("packetevents") == null) {
            getLogger().severe("PacketEvents is required. Disabling RequiemScene.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        // PacketEvents is a required protocol dependency; visual entities are currently
        // managed through the stable Paper display-entity API.
        crystalManager = new CrystalManager(this);
        cinematicManager = new CinematicManager(this);
        getCommand("ec").setExecutor(new EternalCrystalCommand(this));
        getLogger().info("RequiemScene enabled.");
    }

    @Override public void onDisable() {
        if (cinematicManager != null) cinematicManager.stop();
        if (crystalManager != null) crystalManager.remove();
    }

    public CrystalManager crystal() { return crystalManager; }
    public CinematicManager cinematic() { return cinematicManager; }
    public String message(String key) {
        String raw = getConfig().getString("messages." + key);
        if (raw == null) {
            var yml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                    new java.io.File(getDataFolder(), "messages.yml"));
            raw = yml.getString(key, key);
            return org.bukkit.ChatColor.translateAlternateColorCodes('&', raw);
        }
        return org.bukkit.ChatColor.translateAlternateColorCodes('&', raw);
    }
}