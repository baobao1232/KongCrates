package vn.kongcrates;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.scheduler.BukkitTask;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

final class CrateHolograms {
    private final KongCrates plugin;
    private final Map<String,TextDisplay> displays=new HashMap<>();
    private BukkitTask task;
    CrateHolograms(KongCrates plugin){this.plugin=plugin;}
    void start(){task=Bukkit.getScheduler().runTaskTimer(plugin,this::refresh,1L,20L);}
    void stop(){if(task!=null)task.cancel();for(TextDisplay d:displays.values())d.remove();displays.clear();}
    private void refresh(){
        Set<String> active=new HashSet<>();
        for(var entry:plugin.bindings.entrySet()){
            String key=entry.getKey(),id=entry.getValue();
            var crate=plugin.crates.get(id);if(crate==null)continue;
            String base="crates."+id+".hologram";
            if(!plugin.getConfig().getBoolean(base+".enabled",true))continue;
            try{
                String[] parts=key.split("_");if(parts.length!=4)continue;
                World w=Bukkit.getWorld(UUID.fromString(parts[0]));if(w==null)continue;
                int x=Integer.parseInt(parts[1]),y=Integer.parseInt(parts[2]),z=Integer.parseInt(parts[3]);
                if(!w.isChunkLoaded(x>>4,z>>4))continue;
                double height=plugin.getConfig().getDouble(base+".height",2.2);
                if(!Double.isFinite(height))height=2.2;
                height=Math.max(1,Math.min(5,height));
                Location at=new Location(w,x+.5,y+height,z+.5);
                String raw=plugin.getConfig().getString(base+".text","{crate}|&eChuột phải: Mở rương|&7Chuột trái: Xem thưởng").replace("{crate}",crate.display()).replace('|','\n');
                var component=LegacyComponentSerializer.legacySection().deserialize(plugin.color(raw));
                TextDisplay d=displays.get(key);
                if(d==null||!d.isValid()){
                    if(d!=null)d.remove();
                    d=w.spawn(at,TextDisplay.class,e->{e.setPersistent(false);e.setBillboard(Display.Billboard.CENTER);e.setSeeThrough(false);e.setShadowed(true);});
                    displays.put(key,d);
                }
                if(d.getLocation().distanceSquared(at)>.001)d.teleport(at);
                if(!component.equals(d.text()))d.text(component);
                active.add(key);
                if(plugin.getConfig().getBoolean(base+".particles",true))w.spawnParticle(Particle.END_ROD,new Location(w,x+.5,y+1.15,z+.5),3,.35,.12,.35,.005);
            }catch(IllegalArgumentException ex){/* invalid stored binding */}
        }
        var it=displays.entrySet().iterator();
        while(it.hasNext()){var entry=it.next();if(!active.contains(entry.getKey())){entry.getValue().remove();it.remove();}}
    }
}
