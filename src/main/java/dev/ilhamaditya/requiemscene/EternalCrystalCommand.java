package dev.ilhamaditya.requiemscene;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class EternalCrystalCommand implements CommandExecutor {
    private final RequiemScene plugin;
    public EternalCrystalCommand(RequiemScene plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) { sender.sendMessage(plugin.message("usage")); return true; }
        String sub = args[0].toLowerCase();
        if (sub.equals("stop") && args.length >= 2 && args[1].equalsIgnoreCase("me")) {
            if (!(sender instanceof Player p)) { sender.sendMessage("Command ini hanya untuk player."); return true; }
            if (!p.hasPermission("requiemscene.stop.me")) { p.sendMessage(plugin.message("no-permission")); return true; }
            if (plugin.cinematic().stop(p)) p.sendMessage(plugin.message("event-stopped"));
            else p.sendMessage(ChatColor.YELLOW + "Kamu tidak sedang mengikuti cutscene.");
            return true;
        }
        if (!sender.hasPermission("requiemscene.admin")) { sender.sendMessage(plugin.message("no-permission")); return true; }
        try {
            switch (sub) {
                case "set" -> {
                    if (!(sender instanceof Player p)) return true;
                    Location l = p.getLocation(); var c = plugin.getConfig();
                    c.set("crystal.world", l.getWorld().getName()); c.set("crystal.x", l.getX());
                    c.set("crystal.y", l.getY()); c.set("crystal.z", l.getZ()); plugin.saveConfig();
                    sender.sendMessage(plugin.message("crystal-set"));
                }
                case "spawn" -> {
                    if (args.length >= 2) {
                        Material m = Material.matchMaterial(args[1].toUpperCase());
                        if (m == null || !m.isBlock()) { sender.sendMessage(ChatColor.RED + "Material block tidak valid."); return true; }
                        plugin.getConfig().set("crystal.material", m.name()); plugin.saveConfig();
                    }
                    plugin.crystal().spawn(); sender.sendMessage(plugin.message("crystal-spawned"));
                }
                case "remove" -> {
                    if (args.length >= 2 && args[1].equalsIgnoreCase("frame")) {
                        if (args.length < 3) { sender.sendMessage(ChatColor.RED + "Gunakan: /rc remove frame <angka>"); return true; }
                        int n = Integer.parseInt(args[2]);
                        sender.sendMessage(plugin.frames().remove(n) ? ChatColor.GREEN + "Keyframe #" + n + " berhasil dihapus." : ChatColor.RED + "Keyframe #" + n + " tidak ditemukan.");
                    } else { plugin.crystal().remove(); sender.sendMessage(plugin.message("crystal-removed")); }
                }
                case "reset" -> {
                    sender.sendMessage(plugin.frames().reset() ? ChatColor.GREEN + "Semua keyframe berhasil dihapus." : ChatColor.YELLOW + "Tidak ada keyframe untuk dihapus.");
                }
                case "frame" -> {
                    if (args.length < 4 || !args[2].equalsIgnoreCase("text")) { sender.sendMessage(ChatColor.RED + "Gunakan: /rc frame <angka> text <text>"); return true; }
                    int n = Integer.parseInt(args[1]);
                    String value = String.join(" ", java.util.Arrays.copyOfRange(args, 3, args.length));
                    sender.sendMessage(plugin.frames().setText(n, value) ? ChatColor.GREEN + "Title untuk keyframe #" + n + " disimpan." : ChatColor.RED + "Keyframe #" + n + " tidak ditemukan.");
                }
                case "item" -> {
                    if (!(sender instanceof Player p)) return true;
                    if (args.length < 2) { p.sendMessage(ChatColor.RED + "Gunakan: /rc item <scene|change>"); return true; }
                    boolean cut;
                    if (args[1].equalsIgnoreCase("scene")) cut = false;
                    else if (args[1].equalsIgnoreCase("change")) cut = true;
                    else { p.sendMessage(ChatColor.RED + "Pilihan item: scene atau change."); return true; }
                    var leftover = p.getInventory().addItem(plugin.frames().createTool(cut));
                    leftover.values().forEach(i -> p.getWorld().dropItemNaturally(p.getLocation(), i));
                    p.sendMessage(ChatColor.GREEN + (cut ? "Camera Change Tool diberikan." : "Scene Camera Tool diberikan."));
                }
                case "frames" -> {
                    if (plugin.frames().size() == 0) { sender.sendMessage(ChatColor.YELLOW + "Belum ada keyframe."); return true; }
                    sender.sendMessage(ChatColor.LIGHT_PURPLE + "Camera keyframes: " + plugin.frames().size());
                    for (int i=0;i<plugin.frames().frames().size();i++) {
                        var f=plugin.frames().frames().get(i);
                        sender.sendMessage(ChatColor.GRAY + "#" + (i+1) + " " + (f.cut()?ChatColor.GOLD+"CUT":ChatColor.GREEN+"SMOOTH") +
                                ChatColor.GRAY + " - " + String.format("%.1f %.1f %.1f",f.x(),f.y(),f.z()) +
                                (f.text().isEmpty()?"":ChatColor.WHITE+" | Title: "+f.text()));
                    }
                }
                case "overlay" -> {
                    if (!(sender instanceof Player p)) { sender.sendMessage("Command ini hanya untuk player."); return true; }
                    plugin.cinematic().previewOverlay(p);
                    p.sendMessage(ChatColor.GREEN + "Preview overlay dikirim. Pastikan resource pack RequiemScene aktif.");
                }
                case "preview", "start" -> { plugin.cinematic().start(sender instanceof Player p ? p : null); sender.sendMessage(plugin.message("event-started")); }
                case "stop" -> { plugin.cinematic().stop(); sender.sendMessage(plugin.message("event-stopped")); }
                case "reload" -> { plugin.reloadConfig(); plugin.frames().load(); plugin.crystal().spawn(); sender.sendMessage(plugin.message("reloaded")); }
                default -> sender.sendMessage(plugin.message("usage"));
            }
        } catch (NumberFormatException ex) { sender.sendMessage(ChatColor.RED + "Nomor frame harus berupa angka."); }
        catch (Exception ex) { sender.sendMessage(ChatColor.RED + "Gagal: " + ex.getMessage()); plugin.getLogger().warning("Command error: " + ex.getMessage()); }
        return true;
    }
}