package dev.ilhamaditya.requiemscene;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class CrystalManager {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private final RequiemScene plugin;
    private BlockDisplay display;
    private TextDisplay nameTag;
    private BukkitTask animation;

    public CrystalManager(RequiemScene plugin) { this.plugin = plugin; }

    public Location location() {
        var c = plugin.getConfig();
        World w = Bukkit.getWorld(c.getString("crystal.world", "world"));
        return w == null ? null : new Location(w, c.getDouble("crystal.x"), c.getDouble("crystal.y"), c.getDouble("crystal.z"));
    }

    public void spawn() {
        remove();
        Location loc = location();
        if (loc == null) throw new IllegalStateException("Configured crystal world is not loaded.");

        Material material = Material.matchMaterial(plugin.getConfig().getString("crystal.material", "AMETHYST_BLOCK"));
        if (material == null || !material.isBlock() || material.isAir()) material = Material.AMETHYST_BLOCK;
        final Material blockMaterial = material;

        display = loc.getWorld().spawn(loc, BlockDisplay.class, e -> {
            e.setBlock(blockMaterial.createBlockData());
            e.setBillboard(Display.Billboard.FIXED);
            e.setPersistent(true);
            e.setInvulnerable(true);
            e.setTeleportDuration(1);
            e.setInterpolationDuration(1);
        });

        String tag = plugin.getConfig().getString("crystal.name-tag", "&5&lETERNAL CRYSTAL");
        double tagHeight = plugin.getConfig().getDouble("crystal.name-tag-height", 1.8);
        float tagScale = (float) plugin.getConfig().getDouble("crystal.name-tag-scale", 1.0);
        if (tag != null && !tag.isBlank()) {
            nameTag = loc.getWorld().spawn(loc.clone().add(0.5, tagHeight, 0.5), TextDisplay.class, e -> {
                e.text(LEGACY.deserialize(tag));
                e.setBillboard(Display.Billboard.CENTER);
                e.setSeeThrough(false);
                e.setShadowed(true);
                e.setDefaultBackground(false);
                e.setPersistent(true);
                e.setTransformation(new Transformation(new Vector3f(0, 0, 0), new AxisAngle4f(0, 0, 1, 0),
                        new Vector3f(tagScale, tagScale, tagScale), new AxisAngle4f(0, 0, 1, 0)));
            });
        }

        long start = System.currentTimeMillis();
        animation = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (display == null || !display.isValid()) return;
            double elapsed = (System.currentTimeMillis() - start) / 1000.0;
            double bobHeight = plugin.getConfig().getDouble("crystal.bob-height", 0.18);
            double bobSpeed = plugin.getConfig().getDouble("crystal.bob-speed", 0.8);
            float bob = (float) (Math.sin(elapsed * bobSpeed) * bobHeight);
            float scale = (float) plugin.getConfig().getDouble("crystal.block-scale", 1.8);
            float degreesPerSecond = (float) plugin.getConfig().getDouble("crystal.rotation-speed", 20.0);
            float angle = (float) Math.toRadians(elapsed * degreesPerSecond);

            // Rotate and scale around the block's geometric center, not its corner.
            Quaternionf rotation = new Quaternionf().rotateY(angle);
            Vector3f centerOffset = new Vector3f(0.5f * scale, 0.5f * scale, 0.5f * scale);
            rotation.transform(centerOffset);
            Vector3f translation = new Vector3f(0.5f, 0.5f, 0.5f).sub(centerOffset);
            display.setTransformation(new Transformation(translation, rotation,
                    new Vector3f(scale, scale, scale), new AxisAngle4f(0, 0, 1, 0)));

            if (nameTag != null && nameTag.isValid()) {
                nameTag.teleport(loc.clone().add(0.5, tagHeight + bob, 0.5));
            }
            String particleName = plugin.getConfig().getString("crystal.particle", "PORTAL");
            try {
                Particle particle = Particle.valueOf(particleName.toUpperCase());
                Location particleLoc = loc.clone().add(0.5, 0.7 + bob, 0.5);
                loc.getWorld().spawnParticle(particle, particleLoc, 5, 0.35, 0.45, 0.35, 0.02);
            } catch (IllegalArgumentException ignored) { }
        }, 1L, 1L);
    }

    public void remove() {
        if (animation != null) animation.cancel();
        animation = null;
        if (display != null && display.isValid()) display.remove();
        display = null;
        if (nameTag != null && nameTag.isValid()) nameTag.remove();
        nameTag = null;
    }
}