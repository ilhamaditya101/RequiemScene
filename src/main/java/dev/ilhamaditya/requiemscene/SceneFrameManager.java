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
    public record Frame(String world, double x, double y, double z, float yaw, float pitch, boolean cut) {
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
        this.itemKey = new NamespacedKey(plugin, "scene_tool");
        load();
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public List<Frame> frames() { return Collections.unmodifiableList(frames); }
    public int size() { return frames.size(); }

    public void load() {
        frames.clear();
        for (Map<?, ?> map : plugin.getConfig().getMapList("scene.frames")) {
            Object worldValue = map.get("world");
            if (worldValue == null) continue;
            String world = String.valueOf(worldValue);
            Object cutValue = map.get("cut");
            boolean cut = cutValue != null && Boolean.parseBoolean(String.valueOf(cutValue));
            frames.add(new Frame(world,
                    number(map.get("x")), number(map.get("y")), number(map.get("z")),
                    (float) number(map.get("yaw")), (float) number(map.get("pitch")), cut));
        }
    }

    private double number(Object value) {
        return value instanceof Number n ? n.doubleValue() : 0.0;
    }

    private void save() {
        List<Map<String, Object>> serialized = new ArrayList<>();
        for (Frame f : frames) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("world", f.world());
            map.put("x", f.x()); map.put("y", f.y()); map.put("z", f.z());
            map.put("yaw", f.yaw()); map.put("pitch", f.pitch()); map.put("cut", f.cut());
            serialized.add(map);
        }
        plugin.getConfig().set("scene.frames", serialized);
        plugin.saveConfig();
    }

    public int add(Location location, boolean cut) {
        if (location.getWorld() == null) throw new IllegalArgumentException("World tidak valid.");
        if (!frames.isEmpty() && !frames.get(0).world().equals(location.getWorld().getName())) {
            throw new IllegalArgumentException("Semua keyframe harus berada di world yang sama.");
        }
        frames.add(new Frame(location.getWorld().getName(), location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch(), cut));
        save();
        return frames.size();
    }

    public boolean remove(int number) {
        if (number < 1 || number > frames.size()) return false;
        frames.remove(number - 1);
        save();
        return true;
    }

    public ItemStack createTool(boolean cut) {
        Material material = cut ? Material.BLAZE_ROD : Material.STICK;
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&',
                cut ? "&6&lCamera Change Tool" : "&d&lScene Camera Tool"));
        meta.setLore(cut
                ? List.of(ChatColor.GRAY + "Klik untuk membuat CUT keyframe.", ChatColor.YELLOW + "Kamera berpindah instan ke titik ini.")
                : List.of(ChatColor.GRAY + "Klik untuk menyimpan keyframe.", ChatColor.LIGHT_PURPLE + "Kamera bergerak smooth menuju titik ini."));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, cut ? "change" : "scene");
        item.setItemMeta(meta);
        return item;
    }

    private String toolType(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action == Action.PHYSICAL) return;
        String type = toolType(event.getItem());
        if (type == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!player.hasPermission("requiemscene.admin")) {
            player.sendMessage(plugin.message("no-permission"));
            return;
        }
        if (plugin.cinematic().running()) {
            player.sendMessage(ChatColor.RED + "Hentikan cutscene sebelum mengedit keyframe.");
            return;
        }
        try {
            int number = add(player.getEyeLocation(), type.equals("change"));
            String label = type.equals("change") ? "CUT / CAMERA CHANGE" : "SMOOTH";
            player.sendMessage(ChatColor.translateAlternateColorCodes('&',
                    "&5&lRequiemScene &8» &aKeyframe #" + number + " disimpan &7(" + label + ")"));
        } catch (IllegalArgumentException ex) {
            player.sendMessage(ChatColor.RED + ex.getMessage());
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (toolType(event.getItemDrop().getItemStack()) != null) event.setCancelled(true);
    }
}
