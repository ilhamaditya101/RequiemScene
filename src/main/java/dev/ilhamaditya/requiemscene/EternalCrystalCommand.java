package dev.ilhamaditya.requiemscene;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class EternalCrystalCommand implements CommandExecutor {
    private final RequiemScene plugin;

    public EternalCrystalCommand(RequiemScene plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("requiemscene.admin")) {
            sender.sendMessage(plugin.message("no-permission"));
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage(plugin.message("usage"));
            return true;
        }

        try {
            switch (args[0].toLowerCase()) {
                case "set" -> {
                    if (!(sender instanceof Player p)) return true;
                    Location l = p.getLocation();
                    var c = plugin.getConfig();
                    c.set("crystal.world", l.getWorld().getName());
                    c.set("crystal.x", l.getX()); c.set("crystal.y", l.getY()); c.set("crystal.z", l.getZ());
                    plugin.saveConfig();
                    sender.sendMessage(plugin.message("crystal-set"));
                }
                case "spawn" -> {
                    plugin.crystal().spawn();
                    sender.sendMessage(plugin.message("crystal-spawned"));
                }
                case "remove" -> {
                    if (args.length >= 2 && args[1].equalsIgnoreCase("frame")) {
                        if (args.length < 3) {
                            sender.sendMessage(ChatColor.RED + "Gunakan: /rc remove frame <angka>");
                            return true;
                        }
                        int number = Integer.parseInt(args[2]);
                        if (plugin.frames().remove(number)) {
                            sender.sendMessage(ChatColor.GREEN + "Keyframe #" + number + " berhasil dihapus.");
                        } else {
                            sender.sendMessage(ChatColor.RED + "Keyframe #" + number + " tidak ditemukan.");
                        }
                    } else {
                        plugin.crystal().remove();
                        sender.sendMessage(plugin.message("crystal-removed"));
                    }
                }
                case "item" -> {
                    if (!(sender instanceof Player p)) return true;
                    if (args.length < 2) {
                        sender.sendMessage(ChatColor.RED + "Gunakan: /rc item <scene|change>");
                        return true;
                    }
                    boolean cut;
                    if (args[1].equalsIgnoreCase("scene")) cut = false;
                    else if (args[1].equalsIgnoreCase("change")) cut = true;
                    else {
                        sender.sendMessage(ChatColor.RED + "Pilihan item: scene atau change.");
                        return true;
                    }
                    ItemStack tool = plugin.frames().createTool(cut);
                    var leftover = p.getInventory().addItem(tool);
                    leftover.values().forEach(item -> p.getWorld().dropItemNaturally(p.getLocation(), item));
                    p.sendMessage(ChatColor.GREEN + (cut
                            ? "Camera Change Tool (Blaze Rod) diberikan."
                            : "Scene Camera Tool (Stick) diberikan."));
                }
                case "frames" -> {
                    if (plugin.frames().size() == 0) {
                        sender.sendMessage(ChatColor.YELLOW + "Belum ada keyframe. Gunakan /rc item scene.");
                        return true;
                    }
                    sender.sendMessage(ChatColor.LIGHT_PURPLE + "Camera keyframes: " + plugin.frames().size());
                    for (int i = 0; i < plugin.frames().frames().size(); i++) {
                        SceneFrameManager.Frame frame = plugin.frames().frames().get(i);
                        sender.sendMessage(ChatColor.GRAY + "#" + (i + 1) + " " +
                                (frame.cut() ? ChatColor.GOLD + "CUT" : ChatColor.GREEN + "SMOOTH") +
                                ChatColor.GRAY + " - " + String.format("%.1f %.1f %.1f", frame.x(), frame.y(), frame.z()));
                    }
                }
                case "preview", "start" -> {
                    plugin.cinematic().start();
                    sender.sendMessage(plugin.message("event-started"));
                }
                case "stop" -> {
                    plugin.cinematic().stop();
                    sender.sendMessage(plugin.message("event-stopped"));
                }
                case "reload" -> {
                    plugin.reloadConfig();
                    plugin.frames().load();
                    plugin.crystal().spawn();
                    sender.sendMessage(plugin.message("reloaded"));
                }
                default -> sender.sendMessage(plugin.message("usage"));
            }
        } catch (NumberFormatException ex) {
            sender.sendMessage(ChatColor.RED + "Nomor frame harus berupa angka.");
        } catch (Exception ex) {
            sender.sendMessage(ChatColor.RED + "Gagal: " + ex.getMessage());
            plugin.getLogger().warning("Command error: " + ex.getMessage());
        }
        return true;
    }
}
