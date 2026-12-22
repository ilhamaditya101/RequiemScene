package dev.ilhamaditya.requiemscene;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import java.util.*;

public final class SceneFrameManager implements Listener {
    public record Frame(String world, double x, double y, double z, float yaw, float pitch, boolean cut, String text) {
        public Location location() {
            World w = Bukkit.getWorld(world);
            return w == null ? null : new Location(w, x, y, z, yaw, pitch);
        }
    }
    private final RequiemScene plugin;
    private final NamespacedKey itemKey;
    private final List<Frame> frames = new ArrayList<>();

    public SceneFrameManager(RequiemScene plugin) {
        this.plugin = plugin;
        itemKey = new NamespacedKey(plugin, "scene_tool");
        load();
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }
    public List<Frame> frames() { return Collections.unmodifiableList(frames); }
    public int size() { return frames.size(); }
    public void load() {
        frames.clear();
        for (Map<?, ?> map : plugin.getConfig().getMapList("scene.frames")) {
            Object w = map.get("world");
            if (w == null) continue;
            Object c = map.get("cut");
            frames.add(new Frame(String.valueOf(w), number(map.get("x")), number(map.get("y")),
                    number(map.get("z")), (float)number(map.get("yaw")), (float)number(map.get("pitch")),
                    c != null && Boolean.parseBoolean(String.valueOf(c)),
                    map.get("text") == null ? "" : String.valueOf(map.get("text"))));
        }
    }
    private double number(Object value) { return value instanceof Number n ? n.doubleValue() : 0.0; }
    private void save() {
        List<Map<String,Object>> serialized = new ArrayList<>();
        for (Frame f : frames) {
            Map<String,Object> m = new LinkedHashMap<>();
            m.put("world", f.world()); m.put("x", f.x()); m.put("y", f.y()); m.put("z", f.z());
            m.put("yaw", f.yaw()); m.put("pitch", f.pitch()); m.put("cut", f.cut()); m.put("text", f.text());
            serialized.add(m);
        }
        plugin.getConfig().set("scene.frames", serialized);
        plugin.saveConfig();
    }
    public int add(Location l, boolean cut) {
        if (l.getWorld() == null) throw new IllegalArgumentException("World tidak valid.");
        if (!frames.isEmpty() && !frames.get(0).world().equals(l.getWorld().getName()))
            throw new IllegalArgumentException("Semua keyframe harus berada di world yang sama.");
        frames.add(new Frame(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch(), cut, ""));
        save(); return frames.size();
    }
    public boolean remove(int n) {
        if (n < 1 || n > frames.size()) return false;
        frames.remove(n - 1); save(); return true;
    }
    public boolean reset() { if (frames.isEmpty()) return false; frames.clear(); save(); return true; }
    public boolean setText(int n, String text) {
        if (n < 1 || n > frames.size()) return false;
        Frame f = frames.get(n - 1);
        frames.set(n - 1, new Frame(f.world(), f.x(), f.y(), f.z(), f.yaw(), f.pitch(), f.cut(), text));
        save(); return true;
    }
    public ItemStack createTool(boolean cut) {
        ItemStack item = new ItemStack(cut ? Material.BLAZE_ROD : Material.STICK);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', cut ? "&6&lCamera Change Tool" : "&d&lScene Camera Tool"));
        meta.setLore(cut ? List.of(ChatColor.GRAY + "Klik untuk membuat CUT keyframe.", ChatColor.YELLOW + "Kamera berpindah instan ke titik ini.")
                : List.of(ChatColor.GRAY + "Klik untuk menyimpan keyframe.", ChatColor.LIGHT_PURPLE + "Kamera bergerak smooth menuju titik ini."));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, cut ? "change" : "scene");
        item.setItemMeta(meta); return item;
    }
    private String toolType(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
    }
    @EventHandler public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND || e.getAction() == Action.PHYSICAL) return;
        String type = toolType(e.getItem()); if (type == null) return;
        e.setCancelled(true); Player p = e.getPlayer();
        if (!p.hasPermission("requiemscene.admin")) { p.sendMessage(plugin.message("no-permission")); return; }
        if (plugin.cinematic().running()) { p.sendMessage(ChatColor.RED + "Hentikan cutscene sebelum mengedit keyframe."); return; }
        try {
            int n = add(p.getEyeLocation(), type.equals("change"));
            p.sendMessage(ChatColor.translateAlternateColorCodes('&', "&5&lRequiemScene &8» &aKeyframe #" + n + " disimpan &7(" + (type.equals("change") ? "CUT" : "SMOOTH") + ")"));
        } catch (IllegalArgumentException ex) { p.sendMessage(ChatColor.RED + ex.getMessage()); }
    }
    @EventHandler public void onDrop(PlayerDropItemEvent e) {
        if (toolType(e.getItemDrop().getItemStack()) != null) e.setCancelled(true);
    }
}