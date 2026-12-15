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
    static final List<String> MODES=List.of("orbit","rise","spiral","pendulum","burst","roulette","galaxy","double_helix","fountain","crown","portal","meteor","lotus","carousel","instant","vertical_slots","vault_gate","obsidian_cage","light_pillars","crystal_bloom","ice_shatter","redstone_machine","beacon_ring","tornado","hourglass","butterfly","constellation","wave","treasure_train","atom","implosion","horizontal_reel","horizontal_reel_fast");
    static String label(String mode){return switch(mode){case "rise"->"Bay lên";case "spiral"->"Lốc xoáy";case "pendulum"->"Con lắc";case "burst"->"Bùng nổ";case "roulette"->"Vòng quay may mắn";case "galaxy"->"Thiên hà";case "double_helix"->"Xoắn kép";case "fountain"->"Đài phun báu vật";case "crown"->"Vương miện";case "portal"->"Cổng không gian";case "meteor"->"Mưa sao băng";case "lotus"->"Hoa sen ánh sáng";case "carousel"->"Vòng quay báu vật";case "vertical_slots"->"Máy quay dọc";case "vault_gate"->"Cổng kho báu";case "obsidian_cage"->"Lồng hắc ám";case "light_pillars"->"Trụ ánh sáng";case "crystal_bloom"->"Pha lê nở";case "ice_shatter"->"Băng vỡ";case "redstone_machine"->"Máy cơ khí";case "beacon_ring"->"Vòng thiên quang";case "tornado"->"Lốc báu vật";case "hourglass"->"Đồng hồ cát";case "butterfly"->"Cánh bướm";case "constellation"->"Chòm sao";case "wave"->"Sóng vật phẩm";case "treasure_train"->"Đoàn tàu báu vật";case "atom"->"Quỹ đạo nguyên tử";case "implosion"->"Hội tụ ánh sáng";case "horizontal_reel"->"Roulette ngang (10s)";case "horizontal_reel_fast"->"Roulette ngang (3s)";case "instant"->"Tức thì";default->"Xoay vòng";};}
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
            if(isReel(s)){spawnReel(s,p);}
            else spawnRewardDisplays(s);
            CrateEffects.sound(plugin,s.crate,"open-sound",center,Sound.BLOCK_CHEST_OPEN,.8f,1f);
            s.task=Bukkit.getScheduler().runTaskTimer(plugin,()->tick(s),0L,2L);
        }catch(RuntimeException ex){finish(s);plugin.getLogger().warning("Không thể chạy hoạt ảnh: "+ex.getMessage());}
    }
    private void tick(Session s){
        try{
            Player p=Bukkit.getPlayer(s.player);
            if(p==null||!p.isOnline()||!p.getWorld().equals(s.center.getWorld())||p.getLocation().distanceSquared(s.center)>1024||!s.center.getWorld().isChunkLoaded(s.center.getBlockX()>>4,s.center.getBlockZ()>>4)||!s.item.isValid()||!s.text.isValid()){finish(s);return;}
            if(isReel(s)&&s.elapsed<reelDuration(s)){s.elapsed+=2;tickReel(s);return;}
            s.t+=2;
            if(isReel(s)&&s.t==2)s.t=72;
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
            if(!s.rewardDisplays.isEmpty())animateRewardDisplays(s,reveal);
            if(reveal&&s.marker!=null){s.marker.remove();s.marker=null;}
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
    private static boolean isReel(Session s){return s.mode.equals("horizontal_reel")||s.mode.equals("horizontal_reel_fast");}
    private static int reelDuration(Session s){return s.mode.equals("horizontal_reel_fast")?60:200;}
    private void spawnReel(Session s,Player p){
        // Orient the horizontal strip toward the opener, anchored at the bound crate.
        double yaw=Math.toRadians(p.getLocation().getYaw());
        s.reelX=Math.cos(yaw);s.reelZ=Math.sin(yaw);
        s.reelOffset=java.util.concurrent.ThreadLocalRandom.current().nextInt(s.pool.size());
        s.item.setItemStack(new ItemStack(Material.AIR));
        for(int i=0;i<7;i++){
            ItemDisplay d=s.center.getWorld().spawn(s.center.clone().add(0,1.25,0),ItemDisplay.class,e->{
                e.setPersistent(false);e.setBillboard(Display.Billboard.CENTER);
                e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                e.setTeleportDuration(2);e.setInterpolationDuration(2);
            });
            s.rewardDisplays.add(d);
        }
        s.marker=s.center.getWorld().spawn(s.center.clone().add(0,1.95,0),TextDisplay.class,d->{
            d.setPersistent(false);d.setBillboard(Display.Billboard.CENTER);
            d.text(Component.text("▼",net.kyori.adventure.text.format.NamedTextColor.GOLD));
        });
        s.text.teleport(s.center.clone().add(0,2.35,0));
        tickReel(s);
    }
    private void tickReel(Session s){
        // Cubic ease-out; the selected reward occupies the final center position.
        int duration=reelDuration(s),hold=s.mode.equals("horizontal_reel_fast")?4:10;
        double progress=Math.max(0,Math.min(1,(s.elapsed-hold)/(double)(duration-hold)));
        int steps=s.mode.equals("horizontal_reel_fast")?18:48;
        double travel=steps*(1-Math.pow(1-progress,3));
        int base=(int)Math.floor(travel);
        double fraction=travel-base;
        for(int j=0;j<s.rewardDisplays.size();j++){
            ItemDisplay d=s.rewardDisplays.get(j);
            if(!d.isValid())continue;
            int logical=base+j-3;
            double offset=j-3-fraction;
            ItemStack icon=(logical==steps?s.winner:s.pool.get(Math.floorMod(s.reelOffset+logical,s.pool.size()))).item().clone();
            icon.setAmount(1);
            if(!icon.equals(d.getItemStack()))d.setItemStack(icon);
            Location pos=s.center.clone().add(s.reelX*offset*.62,1.25,s.reelZ*offset*.62);
            d.teleport(pos);
            float scale=(float)(.68*Math.max(0,Math.min(1,3.2-Math.abs(offset))));
            d.setInterpolationDelay(0);
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),new org.joml.Quaternionf(),new org.joml.Vector3f(scale),new org.joml.Quaternionf()));
            if(s.density>0&&Math.abs(offset)<.6&&s.elapsed%4==0)CrateEffects.point(pos,s.theme,progress,.7f);
        }
        if(base!=s.lastReelStep){s.lastReelStep=base;CrateEffects.sound(plugin,s.crate,"tick-sound",s.center,Sound.BLOCK_NOTE_BLOCK_HAT,.5f,1.3f);}
    }
    private void spawnRewardDisplays(Session s){
        int count=switch(s.mode){
            case "vault_gate"->6;
            case "vertical_slots","obsidian_cage","light_pillars","crystal_bloom","ice_shatter","redstone_machine","beacon_ring","tornado","hourglass","butterfly","constellation","wave","treasure_train","atom","implosion"->8;
            default->0;
        };
        if(count==0)return;
        int offset=java.util.concurrent.ThreadLocalRandom.current().nextInt(s.pool.size());
        for(int i=0;i<count;i++){
            ItemStack icon=s.pool.get((offset+i)%s.pool.size()).item().clone();icon.setAmount(1);
            ItemDisplay d=s.center.getWorld().spawn(s.center,ItemDisplay.class,e->{
                e.setPersistent(false);e.setItemStack(icon);e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                e.setBillboard(Display.Billboard.FIXED);e.setInterpolationDuration(2);e.setTeleportDuration(2);
                e.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),new org.joml.Quaternionf(),new org.joml.Vector3f(.65f),new org.joml.Quaternionf()));
            });
            s.rewardDisplays.add(d);
        }
    }
    private void animateRewardDisplays(Session s,boolean reveal){
        if(reveal){for(ItemDisplay d:s.rewardDisplays)d.remove();s.rewardDisplays.clear();return;}
        double t=s.t/72.0;int n=s.rewardDisplays.size();
        for(int j=0;j<n;j++){
            ItemDisplay d=s.rewardDisplays.get(j);if(!d.isValid())continue;
            double phase=j*2*Math.PI/n,a=phase+s.t*.08,r=1.25,h=.6;float scale=.65f;
            switch(s.mode){
                case "vertical_slots" -> {a=0;r=j%2==0?-.85:.85;h=.15+(j/2)*.7;scale=.55f;}
                case "vault_gate" -> {a=0;r=(j%2==0?-1:1)*(.42+1.25*t);h=(j/2)*.7;}
                case "obsidian_cage" -> {r=.85+Math.max(0,t-.65)*4;h=.45+(j%2)*.7;scale=.72f;}
                case "light_pillars" -> {r=1.25;h=.2+1.5*Math.abs(Math.sin(s.t*.1+j));scale=.6f;}
                case "crystal_bloom" -> {r=.2+1.3*Math.sin(Math.PI*t);h=.2+.6*Math.sin(Math.PI*t);scale=.75f;}
                case "ice_shatter" -> {r=t*1.8;h=.3+1.6*Math.sin(Math.PI*t);scale=(float)(.8*(1-t)+.22);}
                case "redstone_machine" -> {r=1.05;h=j%2==0?.2:1.1;a=(j/2)*Math.PI/2+(j%2==0?1:-1)*s.t*.12;}
                case "beacon_ring" -> {r=1.2-.6*t;h=1+.6*Math.sin(a);scale=.55f;}
                case "tornado" -> {h=.15+j*.25;r=.25+h*.6;a=phase+s.t*.25;scale=.55f;}
                case "hourglass" -> {h=.15+j*.24;r=.18+Math.abs(h-1)*1.15;a=phase+s.t*.13;scale=.5f;}
                case "butterfly" -> {a=phase+s.t*.035;r=.65+.65*Math.sin(a*2);h=.9+.65*Math.sin(a);scale=.55f;}
                case "constellation" -> {a=phase+s.t*.025;r=j%2==0?1.45:.65;h=.7+.55*Math.sin(phase+s.t*.08);scale=.55f;}
                case "wave" -> {a=0;r=(j-3.5)*.44;h=.85+.6*Math.sin(j*.8-s.t*.17);scale=.48f;}
                case "treasure_train" -> {a=s.t*.15-j*.45;r=1.35;h=.6+.18*Math.sin(a*2);scale=.55f;}
                case "atom" -> {a=phase+s.t*.19;r=1.1;h=1+.8*Math.sin(a+(j%2)*Math.PI/2);scale=.48f;}
                case "implosion" -> {r=1.8*Math.pow(1-t,1.4)+.12;h=.8+.7*Math.sin(phase)*(1-t);a=phase+s.t*.2;scale=(float)(.4+.4*t);}
            }
            Location pos=s.center.clone().add(Math.cos(a)*r,h,Math.sin(a)*r);
            pos.setYaw((float)(s.t*5+j*45));d.teleport(pos);d.setInterpolationDelay(0);
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),new org.joml.Quaternionf().rotateZ(s.mode.equals("crystal_bloom")?(float)(Math.sin(t*Math.PI)*.55):0),new org.joml.Vector3f(scale),new org.joml.Quaternionf()));
            if(s.mode.equals("vertical_slots")&&s.t%8==0){ItemStack icon=s.pool.get((j+s.t/8)%s.pool.size()).item().clone();icon.setAmount(1);d.setItemStack(icon);}
            if(s.density>0&&s.t%6==0)CrateEffects.point(pos,s.theme,j/(double)n+s.t*.02,.8f);
        }
    }
    private void finish(Session s){
        if(s.task!=null)s.task.cancel();if(s.item!=null)s.item.remove();if(s.text!=null)s.text.remove();if(s.marker!=null)s.marker.remove();for(ItemDisplay d:s.extras)d.remove();s.extras.clear();for(ItemDisplay d:s.rewardDisplays)d.remove();s.rewardDisplays.clear();
        sessions.remove(s.player,s);if(s.location!=null)locations.remove(s.location);plugin.models.lid(s.location,false);
    }
    void stopAll(){for(Session s:new ArrayList<>(sessions.values()))finish(s);}
    void stop(UUID player){Session s=sessions.get(player);if(s!=null)finish(s);}
    private static final class Session{
        final UUID player;final String location,mode;final Location center;final List<KongCrates.Reward> pool;final KongCrates.Reward winner;
        final List<ItemDisplay> rewardDisplays=new ArrayList<>();
        final List<ItemDisplay> extras=new ArrayList<>();
        ItemDisplay item;TextDisplay text,marker;BukkitTask task;int t,elapsed,reelOffset,lastReelStep=-1;double reelX,reelZ;String crate,theme;int density;
        Session(UUID player,String location,Location center,String mode,List<KongCrates.Reward> pool,KongCrates.Reward winner){this.player=player;this.location=location;this.center=center;this.mode=mode;this.pool=pool;this.winner=winner;}
    }
}
