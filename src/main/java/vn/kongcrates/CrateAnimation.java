package vn.kongcrates;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import net.kyori.adventure.text.Component;

final class CrateAnimation {
    private final KongCrates plugin;
    private final Map<UUID,Session> sessions=new HashMap<>();
    private final Set<String> locations=new HashSet<>();
    CrateAnimation(KongCrates plugin){this.plugin=plugin;}
    static final List<String> MODES=List.of("orbit","rise","spiral","pendulum","burst","roulette","instant");
    static String label(String mode){return switch(mode){case "rise"->"Bay lên";case "spiral"->"Lốc xoáy";case "pendulum"->"Con lắc";case "burst"->"Bùng nổ";case "roulette"->"Vòng quay may mắn";case "instant"->"Tức thì";default->"Xoay vòng";};}
    boolean busy(Player p,String location){return sessions.containsKey(p.getUniqueId())||(location!=null&&locations.contains(location));}
    void start(Player p,Location center,String location,String mode,List<KongCrates.Reward> pool,KongCrates.Reward winner){
        if(mode.equals("instant"))return;
        Session s=new Session(p.getUniqueId(),location,center.clone(),mode,pool,winner);
        sessions.put(s.player,s);if(location!=null)locations.add(location);
        plugin.models.lid(location,true);
        try{
            s.item=center.getWorld().spawn(center,ItemDisplay.class,d->{d.setPersistent(false);d.setItemStack(pool.get(0).item().clone());d.setBillboard(Display.Billboard.FIXED);d.setTeleportDuration(2);});
            s.text=center.getWorld().spawn(center.clone().add(0,1,0),TextDisplay.class,d->{d.setPersistent(false);d.setBillboard(Display.Billboard.CENTER);d.text(Component.text("Đang mở rương..."));d.setTeleportDuration(2);});
            s.task=Bukkit.getScheduler().runTaskTimer(plugin,()->tick(s),0L,2L);
        }catch(RuntimeException ex){finish(s);plugin.getLogger().warning("Không thể chạy hoạt ảnh: "+ex.getMessage());}
    }
    private void tick(Session s){
        try{
            Player p=Bukkit.getPlayer(s.player);
            if(p==null||!p.isOnline()||!p.getWorld().equals(s.center.getWorld())||p.getLocation().distanceSquared(s.center)>1024||!s.item.isValid()||!s.text.isValid()){finish(s);return;}
            s.t+=2;
            if(s.t>=100){finish(s);return;}
            boolean reveal=s.t>=72;
            double angle=s.t*.23;
            double radius=reveal?0:s.mode.equals("rise")?0:0.85*(1-s.t/85.0);
            Location at=s.center.clone().add(Math.cos(angle)*radius,Math.min(1.35,s.t/55.0),Math.sin(angle)*radius);
            if(!reveal){
                double t=s.t/72.0;
                at=switch(s.mode){
                    case "spiral" -> s.center.clone().add(Math.cos(angle*2)*(.25+t*.8),t*1.5,Math.sin(angle*2)*(.25+t*.8));
                    case "pendulum" -> s.center.clone().add(Math.sin(angle)*1.15,.8+Math.abs(Math.sin(angle))*.6,0);
                    case "burst" -> s.center.clone().add(Math.cos(angle)*Math.abs(Math.sin(angle*.5)),.25+Math.abs(Math.sin(angle*.5))*1.5,Math.sin(angle)*Math.abs(Math.sin(angle*.5)));
                    case "roulette" -> s.center.clone().add(Math.cos(angle*(2-t))*1.05,.8,Math.sin(angle*(2-t))*1.05);
                    default -> at;
                };
            }
            at.setYaw((float)(s.t*9));s.item.teleport(at);s.text.teleport(at.clone().add(0,.65,0));
            if(!reveal&&s.t%6==0){s.item.setItemStack(s.pool.get((s.t/6)%s.pool.size()).item().clone());p.playSound(s.center,Sound.BLOCK_NOTE_BLOCK_HAT,.5f,1.3f);}
            if(s.t==72){s.item.setItemStack(s.winner.item().clone());s.text.text(Component.text("Phần thưởng x"+s.winner.item().getAmount()));p.playSound(s.center,Sound.ENTITY_PLAYER_LEVELUP,1f,1f);s.center.getWorld().spawnParticle(Particle.HAPPY_VILLAGER,at,30,.4,.4,.4);}
            if(!reveal)s.center.getWorld().spawnParticle(s.mode.equals("burst")?Particle.FLAME:s.mode.equals("spiral")?Particle.PORTAL:Particle.END_ROD,at,s.mode.equals("burst")?8:3,.1,.1,.1,.01);
        }catch(RuntimeException ex){finish(s);plugin.getLogger().warning("Hoạt ảnh bị gián đoạn: "+ex.getMessage());}
    }
    private void finish(Session s){
        if(s.task!=null)s.task.cancel();if(s.item!=null)s.item.remove();if(s.text!=null)s.text.remove();
        sessions.remove(s.player,s);if(s.location!=null)locations.remove(s.location);plugin.models.lid(s.location,false);
    }
    void stopAll(){for(Session s:new ArrayList<>(sessions.values()))finish(s);}
    void stop(UUID player){Session s=sessions.get(player);if(s!=null)finish(s);}
    private static final class Session{
        final UUID player;final String location,mode;final Location center;final List<KongCrates.Reward> pool;final KongCrates.Reward winner;
        ItemDisplay item;TextDisplay text;BukkitTask task;int t;
        Session(UUID player,String location,Location center,String mode,List<KongCrates.Reward> pool,KongCrates.Reward winner){this.player=player;this.location=location;this.center=center;this.mode=mode;this.pool=pool;this.winner=winner;}
    }
}
