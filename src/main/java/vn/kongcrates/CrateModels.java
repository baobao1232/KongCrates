package vn.kongcrates;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;
import org.joml.Quaternionf;

final class CrateModels {
    static final List<String> TYPES=List.of("vanilla","wood","gold","crystal","dark","custom");
    static String label(String type){return switch(type){case "wood"->"Gỗ";case "gold"->"Hoàng kim";case "crystal"->"Pha lê";case "dark"->"Hắc ám";case "custom"->"Model vật phẩm riêng";default->"Block gốc";};}
    private final KongCrates plugin;
    private final Map<String,Model> models=new HashMap<>();
    private final Set<String> opened=new HashSet<>();
    private BukkitTask task;
    private final Map<UUID,Set<String>> hidden=new HashMap<>();
    private final Map<UUID,String> hitboxes=new HashMap<>();
    String binding(Entity e){return hitboxes.get(e.getUniqueId());}
    private Location blockLocation(String key){try{String[] p=key.split("_");World w=Bukkit.getWorld(UUID.fromString(p[0]));return w==null?null:new Location(w,Integer.parseInt(p[1]),Integer.parseInt(p[2]),Integer.parseInt(p[3]));}catch(RuntimeException ex){return null;}}
    private void restore(Player p,String key){Location at=blockLocation(key);if(at!=null&&p.getWorld().equals(at.getWorld())&&at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4))p.sendBlockChange(at,at.getBlock().getBlockData());}
    private void syncHidden(){
        hidden.keySet().removeIf(id->Bukkit.getPlayer(id)==null);
        for(Player p:Bukkit.getOnlinePlayers()){
            Set<String> old=hidden.computeIfAbsent(p.getUniqueId(),id->new HashSet<>()),next=new HashSet<>();
            for(String key:models.keySet()){Location at=blockLocation(key);if(at==null||!p.getWorld().equals(at.getWorld())||p.getLocation().distanceSquared(at)>128*128)continue;
                p.sendBlockChange(at,Material.BARRIER.createBlockData());next.add(key);
            }
            for(String key:old)if(!next.contains(key))restore(p,key);
            hidden.put(p.getUniqueId(),next);
        }
    }
    CrateModels(KongCrates plugin){this.plugin=plugin;}
    void start(){task=Bukkit.getScheduler().runTaskTimer(plugin,this::refresh,1L,10L);}
    void stop(){if(task!=null)task.cancel();for(Player p:Bukkit.getOnlinePlayers())for(String key:hidden.getOrDefault(p.getUniqueId(),Set.of()))restore(p,key);hidden.clear();models.values().forEach(Model::remove);models.clear();hitboxes.clear();opened.clear();}
    String type(String id){String s=plugin.getConfig().getString("crates."+id+".model.type","vanilla");return TYPES.contains(s)?s:"vanilla";}
    void lid(String location,boolean open){if(location==null)return;if(open)opened.add(location);else opened.remove(location);Model m=models.get(location);if(m!=null)m.pose(open);}
    private void refresh(){
        Set<String> keep=new HashSet<>();
        for(var e:plugin.bindings.entrySet()){
            String key=e.getKey(),id=e.getValue(),type=type(id);if(type.equals("vanilla"))continue;
            String base="crates."+id+".model";
            try{
                String[] p=key.split("_");if(p.length!=4)continue;
                World w=Bukkit.getWorld(UUID.fromString(p[0]));if(w==null)continue;
                int x=Integer.parseInt(p[1]),y=Integer.parseInt(p[2]),z=Integer.parseInt(p[3]);
                if(!w.isChunkLoaded(x>>4,z>>4))continue;
                float scale=(float)plugin.getConfig().getDouble(base+".scale",1);if(!Float.isFinite(scale))scale=1;scale=Math.max(.5f,Math.min(1.5f,scale));
                Location at=new Location(w,x+.5,y,z+.5);
                ItemStack item=plugin.getConfig().getItemStack(base+".item");
                if(type.equals("custom")&&(item==null||item.getType().isAir()))continue;
                int signature=Objects.hash(id,type,scale,item);
                Model m=models.get(key);
                if(m==null||m.signature!=signature||!m.valid()){
                    if(m!=null)m.remove();m=new Model(at,type,scale,item,signature);models.put(key,m);m.pose(opened.contains(key));
                }
                keep.add(key);
            }catch(RuntimeException ex){plugin.getLogger().warning("Không thể hiển thị model "+key+": "+ex.getMessage());}
        }
        var it=models.entrySet().iterator();while(it.hasNext()){var e=it.next();if(!keep.contains(e.getKey())){e.getValue().remove();it.remove();}}
        hitboxes.clear();for(var e:models.entrySet())if(e.getValue().hitbox!=null)hitboxes.put(e.getValue().hitbox.getUniqueId(),e.getKey());
        syncHidden();
    }
    private static final class Model{
        final List<Display> parts=new ArrayList<>();
        final int signature; final float scale; BlockDisplay top,lock; ItemDisplay custom; Interaction hitbox;
        Model(Location at,String type,float scale,ItemStack item,int signature){
            this.scale=scale;this.signature=signature;
            try{
                hitbox=at.getWorld().spawn(at,Interaction.class,e->{e.setPersistent(false);e.setInteractionWidth(Math.max(1,scale));e.setInteractionHeight(Math.max(1,scale));e.setResponsive(true);});
                if(type.equals("custom")){
                    custom=at.getWorld().spawn(at.clone().add(0,.5*scale,0),ItemDisplay.class,d->{d.setPersistent(false);d.setItemStack(item.clone());d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);d.setInterpolationDuration(5);});
                    parts.add(custom);custom.setTransformation(transform(0,0,0,scale,scale,scale,0));return;
                }
                Material body=switch(type){case "gold"->Material.DARK_OAK_PLANKS;case "crystal"->Material.POLISHED_BLACKSTONE;case "dark"->Material.DEEPSLATE_TILES;default->Material.SPRUCE_PLANKS;};
                Material trim=switch(type){case "gold"->Material.GOLD_BLOCK;case "crystal"->Material.AMETHYST_BLOCK;case "dark"->Material.CRYING_OBSIDIAN;default->Material.IRON_BLOCK;};
                part(at,body,-.46f,0,-.35f,.92f,.46f,.7f);
                part(at,trim,-.46f,0,-.35f,.09f,.46f,.7f);
                part(at,trim,.37f,0,-.35f,.09f,.46f,.7f);
                top=part(at,body,-.48f,.46f,.35f,.96f,.19f,.74f);
                lock=part(at,trim,-.09f,.32f,-.39f,.18f,.2f,.08f);
            }catch(RuntimeException ex){remove();throw ex;}
        }
        BlockDisplay part(Location at,Material mat,float x,float y,float z,float sx,float sy,float sz){
            BlockDisplay d=at.getWorld().spawn(at,BlockDisplay.class,e->{e.setPersistent(false);e.setBlock(mat.createBlockData());e.setInterpolationDuration(5);});
            parts.add(d);d.setTransformation(transform(x*scale,y*scale,z*scale,sx*scale,sy*scale,sz*scale,0));return d;
        }
        static Transformation transform(float x,float y,float z,float sx,float sy,float sz,float angle){return new Transformation(new Vector3f(x,y,z),new Quaternionf().rotateX(angle),new Vector3f(sx,sy,sz),new Quaternionf());}
        void pose(boolean open){
            if(custom!=null){custom.setInterpolationDelay(0);custom.setTransformation(transform(0,open?.15f*scale:0,0,scale,scale,scale,open?-.25f:0));return;}
            if(top==null)return;
            // hinge at rear (+Z); the lid extends toward the front (-Z)
            float angle=open?1.15f:0;
            float z=.37f*scale;
            top.setInterpolationDelay(0);
            top.setTransformation(transform(-.48f*scale,.46f*scale+(float)Math.sin(angle)*.74f*scale,z-(float)Math.cos(angle)*.74f*scale,.96f*scale,.19f*scale,.74f*scale,angle));
        }
        boolean valid(){return hitbox!=null&&hitbox.isValid()&&!parts.isEmpty()&&parts.stream().allMatch(Entity::isValid);}
        void remove(){if(hitbox!=null)hitbox.remove();parts.forEach(Entity::remove);parts.clear();}
    }
}
