package dev.ilhamaditya.requiemscene;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class RequiemScene extends JavaPlugin {
    private CrystalManager crystalManager;
    private SceneFrameManager frameManager;
    private CinematicManager cinematicManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("messages.yml", false);
        if (Bukkit.getPluginManager().getPlugin("packetevents") == null) {
            getLogger().severe("PacketEvents is required. Disabling RequiemScene.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        crystalManager = new CrystalManager(this);
        frameManager = new SceneFrameManager(this);
        cinematicManager = new CinematicManager(this);
        getCommand("rc").setExecutor(new EternalCrystalCommand(this));
        getLogger().info("RequiemScene enabled. Use /rc to manage the camera scene.");
    }

    @Override
    public void onDisable() {
        if (cinematicManager != null) cinematicManager.stop();
        if (crystalManager != null) crystalManager.remove();
    }

    public CrystalManager crystal() { return crystalManager; }
    public SceneFrameManager frames() { return frameManager; }
    public CinematicManager cinematic() { return cinematicManager; }

    public String message(String key) {
        String raw = getConfig().getString("messages." + key);
        if (raw == null) {
            var yml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                    new java.io.File(getDataFolder(), "messages.yml"));
            raw = yml.getString(key, key);
        }
        return org.bukkit.ChatColor.translateAlternateColorCodes('&', raw);
    }
}
