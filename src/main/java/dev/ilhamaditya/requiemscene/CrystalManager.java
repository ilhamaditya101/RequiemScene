package dev.ilhamaditya.requiemscene;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

public final class CrystalManager {
    private final RequiemScene plugin;
    private BlockDisplay display;
    private TextDisplay nameTag;
    private BukkitTask animation;
    public CrystalManager(RequiemScene plugin) { this.plugin=plugin; }
    public Location location() {
        var c=plugin.getConfig(); World w=Bukkit.getWorld(c.getString("crystal.world","world"));
        return w==null?null:new Location(w,c.getDouble("crystal.x"),c.getDouble("crystal.y"),c.getDouble("crystal.z"));
    }
    public void spawn() {
        remove(); Location loc=location();
        if(loc==null) throw new IllegalStateException("Configured crystal world is not loaded.");
        Material m=Material.matchMaterial(plugin.getConfig().getString("crystal.material","AMETHYST_BLOCK"));
        final Material material=m==null||!m.isBlock()?Material.AMETHYST_BLOCK:m;
        display=loc.getWorld().spawn(loc,BlockDisplay.class,e->{
            e.setBlock(material.createBlockData()); e.setBillboard(Display.Billboard.FIXED); e.setPersistent(true); e.setInvulnerable(true);
        });
        String tag=plugin.getConfig().getString("crystal.name-tag","&5&lETERNAL CRYSTAL");
        if(tag!=null&&!tag.isBlank()) nameTag=loc.getWorld().spawn(loc.clone().add(.5,1.45,.5),TextDisplay.class,e->{
            e.text(Component.text(ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&',tag))));
            e.setBillboard(Display.Billboard.CENTER); e.setSeeThrough(false); e.setShadowed(true);
            e.setDefaultBackground(false); e.setPersistent(true);
        });
        long start=System.currentTimeMillis();
        animation=Bukkit.getScheduler().runTaskTimer(plugin,()->{
            if(display==null||!display.isValid()) return;
            double t=(System.currentTimeMillis()-start)/1000.0;
            float bob=(float)(Math.sin(t*plugin.getConfig().getDouble("crystal.bob-speed",.8))*plugin.getConfig().getDouble("crystal.bob-height",.18));
            float angle=(float)Math.toRadians(t*plugin.getConfig().getDouble("crystal.rotation-speed",2.0)*20);
            display.setTransformation(new Transformation(new Vector3f(-.5f,bob,-.5f),new AxisAngle4f(angle,0,1,0),new Vector3f(1.8f,1.8f,1.8f),new AxisAngle4f(0,0,1,0)));
            if(nameTag!=null&&nameTag.isValid()) nameTag.teleport(display.getLocation().add(.5,1.45+bob,.5));
            Location p=display.getLocation().add(0,.7,0);
            p.getWorld().spawnParticle(Particle.PORTAL,p,5,.35,.45,.35,.02);
        },1L,1L);
    }
    public void remove() {
        if(animation!=null) animation.cancel(); animation=null;
        if(display!=null&&display.isValid()) display.remove(); display=null;
        if(nameTag!=null&&nameTag.isValid()) nameTag.remove(); nameTag=null;
    }
}