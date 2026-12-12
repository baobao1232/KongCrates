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
    private final Map<String,TextDisplay> personal=new HashMap<>();
    CrateHolograms(KongCrates plugin){this.plugin=plugin;}
    void start(){task=Bukkit.getScheduler().runTaskTimer(plugin,this::refresh,1L,20L);}
    void stop(){if(task!=null)task.cancel();for(TextDisplay d:displays.values())d.remove();displays.clear();personal.values().forEach(Entity::remove);personal.clear();}
    private void refresh(){
        Set<String> active=new HashSet<>(),privateActive=new HashSet<>();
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
                boolean showKeys=plugin.getConfig().getBoolean(base+".show-keys",true);
                raw=raw.replace("{keys}","");
                if(showKeys)for(Player p:w.getPlayers()){
                    if(p.getLocation().distanceSquared(at)>24*24||!p.hasPermission("kongcrates.use"))continue;
                    String pk=key+"/"+p.getUniqueId();privateActive.add(pk);
                    Location pos=at.clone().add(0,-.55,0);
                    TextDisplay privateText=personal.get(pk);
                    if(privateText==null||!privateText.isValid()){
                        if(privateText!=null)privateText.remove();
                        privateText=w.spawn(pos,TextDisplay.class,e->{e.setPersistent(false);e.setVisibleByDefault(false);e.setBillboard(Display.Billboard.CENTER);e.setShadowed(true);});
                        personal.put(pk,privateText);
                    }
                    p.showEntity(plugin,privateText);
                    if(privateText.getLocation().distanceSquared(pos)>.001)privateText.teleport(pos);
                    long n=plugin.virtual(id)?plugin.virtualKeys.cachedCount(p.getUniqueId(),id):plugin.keyCount(p,crate);
                    privateText.text(LegacyComponentSerializer.legacySection().deserialize(plugin.color("&eChìa khóa của bạn: "+(n<0?"?":n))));
                }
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
                if(plugin.getConfig().getBoolean(base+".particles",true)&&CrateEffects.density(plugin,id)>0){double phase=System.currentTimeMillis()/1500.0;for(int i=0;i<4;i++){double a=phase+i*Math.PI/2;CrateEffects.point(new Location(w,x+.5+Math.cos(a)*.55,y+.75,z+.5+Math.sin(a)*.55),CrateEffects.theme(plugin,id),phase*.2+i*.25,.8f);}}
            }catch(IllegalArgumentException ex){/* invalid stored binding */}
        }
        personal.entrySet().removeIf(e->{if(privateActive.contains(e.getKey()))return false;e.getValue().remove();return true;});
        var it=displays.entrySet().iterator();
        while(it.hasNext()){var entry=it.next();if(!active.contains(entry.getKey())){entry.getValue().remove();it.remove();}}
    }
}
