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
    static final List<String> MODES=List.of("orbit","rise","spiral","pendulum","burst","roulette","galaxy","double_helix","fountain","crown","portal","meteor","lotus","carousel","instant","vertical_slots","vault_gate","obsidian_cage","light_pillars","crystal_bloom","ice_shatter","redstone_machine","beacon_ring");
    static String label(String mode){return switch(mode){case "rise"->"Bay lên";case "spiral"->"Lốc xoáy";case "pendulum"->"Con lắc";case "burst"->"Bùng nổ";case "roulette"->"Vòng quay may mắn";case "galaxy"->"Thiên hà";case "double_helix"->"Xoắn kép";case "fountain"->"Đài phun báu vật";case "crown"->"Vương miện";case "portal"->"Cổng không gian";case "meteor"->"Mưa sao băng";case "lotus"->"Hoa sen ánh sáng";case "carousel"->"Vòng quay báu vật";case "vertical_slots"->"Máy quay dọc";case "vault_gate"->"Cổng kho báu";case "obsidian_cage"->"Lồng hắc ám";case "light_pillars"->"Trụ ánh sáng";case "crystal_bloom"->"Pha lê nở";case "ice_shatter"->"Băng vỡ";case "redstone_machine"->"Máy cơ khí";case "beacon_ring"->"Vòng thiên quang";case "instant"->"Tức thì";default->"Xoay vòng";};}
    boolean busy(Player p,String location){return sessions.containsKey(p.getUniqueId())||(location!=null&&locations.contains(location));}
    void start(Player p,Location center,String location,String mode,List<KongCrates.Reward> pool,KongCrates.Reward winner){
        if(mode.equals("instant"))return;
        if(sessions.size()>=Math.max(1,plugin.getConfig().getInt("limits.animations",24)))return;
        Session s=new Session(p.getUniqueId(),location,center.clone(),mode,pool,winner);
        s.crate=location==null?"":plugin.bindings.getOrDefault(location,"");s.theme=CrateEffects.theme(plugin,s.crate);s.density=CrateEffects.density(plugin,s.crate);
        sessions.put(s.player,s);if(location!=null)locations.add(location);
        try{
            plugin.models.lid(location,true);
            s.item=center.getWorld().spawn(center,ItemDisplay.class,d->{d.setPersistent(false);d.setItemStack(pool.get(0).item().clone());d.setBillboard(Display.Billboard.FIXED);d.setTeleportDuration(2);});
            s.text=center.getWorld().spawn(center.clone().add(0,1,0),TextDisplay.class,d->{d.setPersistent(false);d.setBillboard(Display.Billboard.CENTER);d.text(Component.text("Đang mở rương..."));d.setTeleportDuration(2);});
            int count=switch(mode){case "galaxy","carousel"->8;case "double_helix","crown","lotus"->6;case "fountain","portal","meteor"->5;default->0;};
            for(int i=0;i<count;i++){final int index=i; ItemDisplay d=center.getWorld().spawn(center,ItemDisplay.class,e->{e.setPersistent(false);e.setItemStack(pool.get(index%pool.size()).item().clone());e.setTeleportDuration(2);e.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),new org.joml.Quaternionf(),new org.joml.Vector3f(.55f),new org.joml.Quaternionf()));});s.extras.add(d);}
            spawnBlocks(s);
            CrateEffects.sound(plugin,s.crate,"open-sound",center,Sound.BLOCK_CHEST_OPEN,.8f,1f);
            s.task=Bukkit.getScheduler().runTaskTimer(plugin,()->tick(s),0L,2L);
        }catch(RuntimeException ex){finish(s);plugin.getLogger().warning("Không thể chạy hoạt ảnh: "+ex.getMessage());}
    }
    private void tick(Session s){
        try{
            Player p=Bukkit.getPlayer(s.player);
            if(p==null||!p.isOnline()||!p.getWorld().equals(s.center.getWorld())||p.getLocation().distanceSquared(s.center)>1024||!s.center.getWorld().isChunkLoaded(s.center.getBlockX()>>4,s.center.getBlockZ()>>4)||!s.item.isValid()||!s.text.isValid()){finish(s);return;}
            s.t+=2;
            if(s.t>=140){finish(s);return;}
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
            if(!s.extras.isEmpty()){
                double t=s.t/72.0;
                at=s.center.clone().add(0,reveal?1.35:.65+.45*Math.sin(t*Math.PI),0);
                if(reveal){for(ItemDisplay d:s.extras)d.remove();s.extras.clear();}
                else for(int j=0;j<s.extras.size();j++){
                    ItemDisplay d=s.extras.get(j);double phase=2*Math.PI*j/s.extras.size(),a=phase+s.t*.13,r=1.25,h=.65;
                    switch(s.mode){
                        case "galaxy" -> {r=1.5*(1-t)+.15;h=.65+.25*Math.sin(a*2);}
                        case "double_helix" -> {a=s.t*.23+j*Math.PI;h=.15+j*.25+.15*Math.sin(s.t*.12);r=.8;}
                        case "fountain" -> {double u=((s.t/38.0)+j/(double)s.extras.size())%1;r=1.4*u;h=.15+2.2*4*u*(1-u);a=phase;}
                        case "crown" -> {r=1.1;h=1.0+.3*Math.cos(s.t*.16+phase);}
                        case "portal" -> {r=.95;h=1.0+Math.sin(a)*.95;}
                        case "meteor" -> {double u=((s.t/34.0)+j/(double)s.extras.size())%1;r=1.6*(1-u);h=.1+2.8*(1-u);a=phase;}
                        case "lotus" -> {r=(.2+1.25*Math.sin(Math.PI*t))* (1+.16*Math.cos(a*3));h=.3+.85*Math.sin(Math.PI*t);}
                        case "carousel" -> {a=phase+10*(2*t-t*t);r=1.4;h=.85;}
                    }
                    Location pos=s.mode.equals("portal")?s.center.clone().add(Math.cos(a)*r,h,0):s.center.clone().add(Math.cos(a)*r,h,Math.sin(a)*r);
                    pos.setYaw((float)(s.t*7+j*45));d.teleport(pos);
                    if(s.t%8==0)d.setItemStack(s.pool.get((j+s.t/8)%s.pool.size()).item().clone());
                    Particle particle=switch(s.mode){case "galaxy","portal"->Particle.PORTAL;case "meteor"->Particle.FLAME;case "lotus","crown"->Particle.HAPPY_VILLAGER;default->Particle.END_ROD;};
                    if(s.density>0)CrateEffects.point(pos,s.theme,j/(double)s.extras.size()+s.t*.02,.7f);
                }
            }
            if(!s.blocks.isEmpty())animateBlocks(s,reveal);
            if(s.mode.equals("vertical_slots")&&!reveal){at=s.center.clone().add(0,.8+(.7*(1-(s.t%12)/12.0)),0);}
            if(reveal)at=s.center.clone().add(0,1.65+.08*Math.sin(s.t*.15),0);
            at.setYaw((float)(reveal?s.t*3:s.t*9));s.item.teleport(at);s.text.teleport(at.clone().add(0,reveal?1.45:.65,0));
            if(!reveal&&s.t%6==0){s.item.setItemStack(s.pool.get((s.t/6)%s.pool.size()).item().clone());CrateEffects.sound(plugin,s.crate,"tick-sound",s.center,Sound.BLOCK_NOTE_BLOCK_HAT,.5f,1.3f);}
            if(s.t==72){s.item.setItemStack(s.winner.item().clone());s.item.setInterpolationDuration(8);s.item.setInterpolationDelay(0);s.item.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),new org.joml.Quaternionf(),new org.joml.Vector3f(2.3f),new org.joml.Quaternionf()));
                var meta=s.winner.item().getItemMeta();
                Component name=meta!=null&&meta.hasDisplayName()?meta.displayName():Component.translatable(s.winner.item().getType().translationKey());
                s.text.text(Component.text("✦ "+AdvancedRewards.rarity(s.winner.rarity()).toUpperCase(Locale.ROOT)+" ✦",AdvancedRewards.color(s.winner.rarity())).append(Component.newline()).append(name).append(Component.text(s.winner.giveIcon()?" ×"+s.winner.item().getAmount():"")).append(s.winner.money()>0?Component.newline().append(Component.text("Tiền: "+s.winner.money())):Component.empty()));CrateEffects.sound(plugin,s.crate,"win-sound",s.center,Sound.ENTITY_PLAYER_LEVELUP,1f,1f);s.center.getWorld().spawnParticle(Particle.HAPPY_VILLAGER,at,30,.4,.4,.4);}
            CrateEffects.frame(s.center,at,s.theme,s.density,s.t,reveal,s.winner.rarity());
            if(s.density>0&&reveal&&s.t%6==0){Particle effect=switch(s.winner.rarity()){case "rare"->Particle.HAPPY_VILLAGER;case "epic"->Particle.PORTAL;case "legendary"->Particle.FLAME;case "mythic"->Particle.SOUL_FIRE_FLAME;default->Particle.END_ROD;};s.center.getWorld().spawnParticle(effect,at,12,.5,.5,.5,.02);}
            if(s.density>0&&!reveal)s.center.getWorld().spawnParticle(s.mode.equals("burst")?Particle.FLAME:s.mode.equals("spiral")?Particle.PORTAL:Particle.END_ROD,at,s.mode.equals("burst")?8:3,.1,.1,.1,.01);
        }catch(RuntimeException ex){finish(s);plugin.getLogger().warning("Hoạt ảnh bị gián đoạn: "+ex.getMessage());}
    }
    private List<BlockDisplay> spawnBlocks(Session s){
        Material material=switch(s.mode){case "vertical_slots"->Material.QUARTZ_BLOCK;case "vault_gate"->Material.GOLD_BLOCK;case "obsidian_cage"->Material.CRYING_OBSIDIAN;case "light_pillars"->Material.SEA_LANTERN;case "crystal_bloom"->Material.AMETHYST_BLOCK;case "ice_shatter"->Material.PACKED_ICE;case "redstone_machine"->Material.REDSTONE_BLOCK;case "beacon_ring"->Material.BEACON;default->null;};
        if(material==null)return List.of();
        int count=s.mode.equals("vault_gate")?6:8;
        for(int i=0;i<count;i++){
            BlockDisplay d=s.center.getWorld().spawn(s.center,BlockDisplay.class,e->{e.setPersistent(false);e.setBlock(material.createBlockData());e.setInterpolationDuration(2);e.setTeleportDuration(2);});
            s.blocks.add(d);
        }
        // caller already owns all spawned entities, including on partial failure
        return List.of();
    }
    private void animateBlocks(Session s,boolean reveal){
        if(reveal){for(BlockDisplay d:s.blocks)d.remove();s.blocks.clear();return;}
        double t=s.t/72.0;int n=s.blocks.size();
        for(int j=0;j<n;j++){
            BlockDisplay d=s.blocks.get(j);double a=j*2*Math.PI/n+s.t*.08,r=1.25,h=.6;float sx=.25f,sy=.25f,sz=.25f;
            switch(s.mode){
                case "vertical_slots" -> {a=0;r=j%2==0?-.85:.85;h=.15+(j/2)*.55;sy=.42f;}
                case "vault_gate" -> {a=0;r=(j%2==0?-1:1)*(.42+1.25*t);h=(j/2)*.42; sx=.42f;sy=.42f;sz=.18f;}
                case "obsidian_cage" -> {r=.85+Math.max(0,t-.65)*4;h=.65;sy=1.35f;sx=.12f;sz=.12f;}
                case "light_pillars" -> {r=1.25;h=.15;sy=(float)(.2+1.5*Math.abs(Math.sin(s.t*.1+j)));sx=.12f;sz=.12f;}
                case "crystal_bloom" -> {r=.2+1.3*Math.sin(Math.PI*t);h=.2+.6*Math.sin(Math.PI*t);sy=.65f;}
                case "ice_shatter" -> {r=t*1.8;h=.3+1.6*Math.sin(Math.PI*t);sx=sy=sz=(float)(.4*(1-t)+.08);}
                case "redstone_machine" -> {r=1.05;h=j%2==0?.2:1.1;a=j*Math.PI/2+(j%2==0?1:-1)*s.t*.12;}
                case "beacon_ring" -> {r=1.2-.6*t;h=1+.6*Math.sin(a);sx=sy=sz=.18f;}
            }
            double x=Math.cos(a)*r,z=Math.sin(a)*r;
            Location pos=s.center.clone().add(x,h,z);
            d.teleport(pos);d.setInterpolationDelay(0);
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(-sx/2,0,-sz/2),new org.joml.Quaternionf().rotateY((float)a).rotateZ(s.mode.equals("crystal_bloom")?(float)(t*.8):0),new org.joml.Vector3f(sx,sy,sz),new org.joml.Quaternionf()));
            if(s.density>0&&s.t%6==0)CrateEffects.point(pos,s.theme,j/(double)n+s.t*.02,.8f);
        }
    }
    private void finish(Session s){
        if(s.task!=null)s.task.cancel();if(s.item!=null)s.item.remove();if(s.text!=null)s.text.remove();for(ItemDisplay d:s.extras)d.remove();s.extras.clear();for(BlockDisplay d:s.blocks)d.remove();s.blocks.clear();
        sessions.remove(s.player,s);if(s.location!=null)locations.remove(s.location);plugin.models.lid(s.location,false);
    }
    void stopAll(){for(Session s:new ArrayList<>(sessions.values()))finish(s);}
    void stop(UUID player){Session s=sessions.get(player);if(s!=null)finish(s);}
    private static final class Session{
        final UUID player;final String location,mode;final Location center;final List<KongCrates.Reward> pool;final KongCrates.Reward winner;
        final List<BlockDisplay> blocks=new ArrayList<>();
        final List<ItemDisplay> extras=new ArrayList<>();
        ItemDisplay item;TextDisplay text;BukkitTask task;int t;String crate,theme;int density;
        Session(UUID player,String location,Location center,String mode,List<KongCrates.Reward> pool,KongCrates.Reward winner){this.player=player;this.location=location;this.center=center;this.mode=mode;this.pool=pool;this.winner=winner;}
    }
}
