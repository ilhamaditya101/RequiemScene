package dev.ilhamaditya.requiemscene;

import net.kyori.adventure.title.Title;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;
import java.time.Duration;
import java.util.*;

public final class CinematicManager implements Listener {
    private final RequiemScene plugin;
    private final Map<UUID, PlayerState> returns = new HashMap<>();
    private BukkitTask task;
    private ArmorStand camera;
    private int segment, segmentTick, ticksPerSegment;
    private List<SceneFrameManager.Frame> playbackFrames = List.of();
    private record PlayerState(Location location, GameMode gameMode, boolean allowFlight, boolean flying, float walkSpeed, float flySpeed) {}

    public CinematicManager(RequiemScene plugin) { this.plugin = plugin; Bukkit.getPluginManager().registerEvents(this, plugin); }
    public boolean running() { return task != null; }

    public void start() {
        if (running()) return;
        playbackFrames = new ArrayList<>(plugin.frames().frames());
        if (playbackFrames.size() < 2) throw new IllegalStateException("Minimal buat 2 keyframe.");
        Location first = playbackFrames.get(0).location();
        if (first == null) throw new IllegalStateException("World keyframe pertama tidak ditemukan.");
        for (var f : playbackFrames) if (f.location() == null) throw new IllegalStateException("World keyframe tidak ditemukan: " + f.world());
        camera = first.getWorld().spawn(first.clone().subtract(0,1.62,0), ArmorStand.class, stand -> {
            stand.setInvisible(true); stand.setMarker(true); stand.setGravity(false); stand.setInvulnerable(true);
            stand.setSilent(true); stand.setCollidable(false); stand.setPersistent(false); stand.setBasePlate(false);
            stand.setArms(false); stand.setCanPickupItems(false);
        });
        returns.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            returns.put(p.getUniqueId(), new PlayerState(p.getLocation().clone(),p.getGameMode(),p.getAllowFlight(),p.isFlying(),p.getWalkSpeed(),p.getFlySpeed()));
            p.setFlying(false); p.setGameMode(GameMode.SPECTATOR); p.teleport(first); p.setSpectatorTarget(camera);
            p.playSound(first, sound(), 1f, .7f);
            showFrameTitle(p, playbackFrames.get(0));
        }
        ticksPerSegment = Math.max(1,(int)Math.round(Math.max(.25,plugin.getConfig().getDouble("cutscene.seconds-per-frame",3.0))*20));
        segment=0; segmentTick=0;
        task=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,1L,1L);
    }
    private Sound sound() {
        try { return Sound.valueOf(plugin.getConfig().getString("cutscene.sound","BLOCK_BEACON_ACTIVATE")); }
        catch (IllegalArgumentException ex) { return Sound.BLOCK_BEACON_ACTIVATE; }
    }
    private void showFrameTitle(Player p, SceneFrameManager.Frame f) {
        if (f.text()==null || f.text().isBlank()) return;
        String raw=ChatColor.translateAlternateColorCodes('&',f.text());
        p.showTitle(Title.title(Component.text(ChatColor.stripColor(raw)),Component.empty(),
                Title.Times.times(Duration.ofMillis(150),Duration.ofSeconds(2),Duration.ofMillis(300))));
    }
    private void tick() {
        if(camera==null || !camera.isValid()){ stop(); return; }
        if(segment>=playbackFrames.size()-1){ stop(); return; }
        var from=playbackFrames.get(segment); var to=playbackFrames.get(segment+1);
        if(to.cut()) {
            if(segmentTick==0) {
                camera.teleport(to.location().clone().subtract(0,1.62,0));
                for(UUID id:new ArrayList<>(returns.keySet())) { Player p=Bukkit.getPlayer(id); if(p!=null) showFrameTitle(p,to); }
            }
        } else {
            double t=Math.min(1.0,(double)segmentTick/ticksPerSegment);
            camera.teleport(interpolate(segment,t).subtract(0,1.62,0));
            if(segmentTick==0) for(UUID id:new ArrayList<>(returns.keySet())) { Player p=Bukkit.getPlayer(id); if(p!=null) showFrameTitle(p,from); }
        }
        segmentTick++;
        if(segmentTick>ticksPerSegment) {
            segment++; segmentTick=0;
            if(segment>=playbackFrames.size()-1) stop();
            else if(!playbackFrames.get(segment+1).cut()) {
                var frame=playbackFrames.get(segment);
                for(UUID id:new ArrayList<>(returns.keySet())) { Player p=Bukkit.getPlayer(id); if(p!=null) showFrameTitle(p,frame); }
            }
        }
    }
    private Location interpolate(int i,double t) {
        var a=playbackFrames.get(i); var b=playbackFrames.get(i+1);
        var before=i>0&&!a.cut()?playbackFrames.get(i-1):a;
        var after=i+2<playbackFrames.size()&&!b.cut()?playbackFrames.get(i+2):b;
        double x=catmull(before.x(),a.x(),b.x(),after.x(),t), y=catmull(before.y(),a.y(),b.y(),after.y(),t), z=catmull(before.z(),a.z(),b.z(),after.z(),t);
        double e=t*t*(3-2*t);
        float yaw=(float)lerpAngle(a.yaw(),b.yaw(),e), pitch=(float)(a.pitch()+(b.pitch()-a.pitch())*e);
        return new Location(Bukkit.getWorld(a.world()),x,y,z,yaw,pitch);
    }
    private double catmull(double p0,double p1,double p2,double p3,double t) {
        double t2=t*t,t3=t2*t;
        return .5*((2*p1)+(-p0+p2)*t+(2*p0-5*p1+4*p2-p3)*t2+(-p0+3*p1-3*p2+p3)*t3);
    }
    private double lerpAngle(double a,double b,double t) { return a+(((b-a+540)%360)-180)*t; }

    public boolean stop(Player player) {
        PlayerState state=returns.remove(player.getUniqueId());
        if(state==null) return false;
        restore(player,state);
        return true;
    }
    public void stop() {
        if(task!=null) task.cancel(); task=null;
        for(var e:new HashMap<>(returns).entrySet()) {
            Player p=Bukkit.getPlayer(e.getKey());
            if(p!=null && p.isOnline()) restore(p,e.getValue());
            returns.remove(e.getKey());
        }
        if(camera!=null && camera.isValid()) camera.remove();
        camera=null; playbackFrames=List.of();
    }
    @EventHandler public void onJoin(PlayerJoinEvent e) {
        PlayerState s=returns.remove(e.getPlayer().getUniqueId());
        if(s!=null) Bukkit.getScheduler().runTask(plugin,()->restore(e.getPlayer(),s));
    }
    private void restore(Player p,PlayerState s) {
        if(!p.isOnline()) return;
        p.setSpectatorTarget(null); p.setGameMode(s.gameMode()); p.teleport(s.location());
        p.setWalkSpeed(s.walkSpeed()); p.setFlySpeed(s.flySpeed()); p.setAllowFlight(s.allowFlight());
        if(s.flying()&&s.allowFlight()) p.setFlying(true);
    }
}