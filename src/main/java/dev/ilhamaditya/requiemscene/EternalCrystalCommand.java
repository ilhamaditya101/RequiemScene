package dev.ilhamaditya.requiemscene;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class EternalCrystalCommand implements CommandExecutor {
    private final RequiemScene plugin;
    public EternalCrystalCommand(RequiemScene plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("requiemscene.admin")) { sender.sendMessage(plugin.message("no-permission")); return true; }
        if (args.length == 0) { sender.sendMessage(plugin.message("usage")); return true; }
        try {
            switch (args[0].toLowerCase()) {
                case "set" -> {
                    if (!(sender instanceof Player p)) return true;
                    Location l = p.getLocation();
                    var c = plugin.getConfig();
                    c.set("crystal.world", l.getWorld().getName()); c.set("crystal.x", l.getX());
                    c.set("crystal.y", l.getY()); c.set("crystal.z", l.getZ()); plugin.saveConfig();
                    sender.sendMessage(plugin.message("crystal-set"));
                }
                case "spawn" -> { plugin.crystal().spawn(); sender.sendMessage(plugin.message("crystal-spawned")); }
                case "remove" -> { plugin.crystal().remove(); sender.sendMessage(plugin.message("crystal-removed")); }
                case "preview", "start" -> { plugin.cinematic().start(); sender.sendMessage(plugin.message("event-started")); }
                case "stop" -> { plugin.cinematic().stop(); sender.sendMessage(plugin.message("event-stopped")); }
                case "reload" -> {
                    plugin.reloadConfig();
                    plugin.crystal().spawn();
                    sender.sendMessage(plugin.message("reloaded"));
                }
                default -> sender.sendMessage(plugin.message("usage"));
            }
        } catch (Exception ex) {
            sender.sendMessage(ChatColor.RED + "Gagal: " + ex.getMessage());
            plugin.getLogger().warning("Command error: " + ex.getMessage());
        }
        return true;
    }
}