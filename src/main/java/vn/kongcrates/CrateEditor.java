package vn.kongcrates;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.block.Action;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.configuration.ConfigurationSection;

final class CrateEditor implements Listener {
    private final KongCrates plugin;
    private final Map<UUID,Consumer<String>> inputs = new ConcurrentHashMap<>();
    private final Map<UUID,String> bindMode = new HashMap<>();
    private void ask(Player p,String prompt,Consumer<String> action) {
        p.closeInventory(); bindMode.remove(p.getUniqueId()); inputs.put(p.getUniqueId(),action);
        plugin.msg(p,prompt+" (nhập cancel để thoát)");
        Bukkit.getScheduler().runTaskLater(plugin,()->inputs.remove(p.getUniqueId(),action),1200L);
    }
    @EventHandler(priority=EventPriority.LOWEST) public void chat(AsyncPlayerChatEvent e) {
        Player p=e.getPlayer(); Consumer<String> action=inputs.remove(p.getUniqueId()); if(action==null)return;
        e.setCancelled(true); String value=e.getMessage().trim();
        Bukkit.getScheduler().runTask(plugin,()->{if(!p.isOnline()||!p.hasPermission("kongcrates.admin"))return; if((value.equalsIgnoreCase("cancel")||value.equalsIgnoreCase("hủy")||value.equalsIgnoreCase("huy"))){list(p,0);return;} action.accept(value);});
    }
    @EventHandler public void quit(PlayerQuitEvent e){inputs.remove(e.getPlayer().getUniqueId());bindMode.remove(e.getPlayer().getUniqueId());}
    @EventHandler(priority=EventPriority.LOWEST) public void bind(PlayerInteractEvent e){
        Player p=e.getPlayer(); String id=bindMode.get(p.getUniqueId());
        if(id==null||e.getHand()!=EquipmentSlot.HAND||e.getAction()!=Action.RIGHT_CLICK_BLOCK||e.getClickedBlock()==null)return;
        bindMode.remove(p.getUniqueId()); if(!p.hasPermission("kongcrates.admin")||!exists(id))return;
        e.setCancelled(true); plugin.getConfig().set("bindings."+plugin.blockId(e.getClickedBlock()),id);save();plugin.msg(p,"Đã gắn rương "+id); Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline()&&p.hasPermission("kongcrates.admin"))detail(p,id);});
    }
    CrateEditor(KongCrates plugin) { this.plugin = plugin; }
    private static final class Menu implements InventoryHolder {
        Inventory inventory;
        final Map<Integer,Runnable> actions = new HashMap<>();
        String addTo;
        String keyTo;
        String modelTo;
        boolean wallet;
        String rewardIconPath;
        String rewardExtraPath;
        Runnable rewardRefresh;
        Menu() {}
        public Inventory getInventory() { return inventory; }
    }
    private Menu menu(String title) {
        Menu m = new Menu();
        m.inventory = Bukkit.createInventory(m,54,plugin.color(title));
        return m;
    }
    private ItemStack icon(Material mat,String name,String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(plugin.color(name));
        meta.setLore(Arrays.stream(lore).map(plugin::color).toList());
        item.setItemMeta(meta); return item;
    }
    private void button(Menu m,int slot,Material mat,String name,Runnable action,String... lore) {
        m.inventory.setItem(slot,icon(mat,name,lore)); m.actions.put(slot,action);
    }
    private void save() { plugin.saveConfig(); plugin.loadCrates(); }
    private String path(String id) { return "crates."+id; }
    private boolean exists(String id) { return plugin.crates.containsKey(id); }
    private String newId(String prefix) {
        String id; do { id=prefix+UUID.randomUUID().toString().substring(0,8); } while(plugin.getConfig().contains(path(id))); return id;
    }
    void list(Player p,int page) {
        inputs.remove(p.getUniqueId()); bindMode.remove(p.getUniqueId());
        List<String> ids = new ArrayList<>(plugin.crates.keySet());
        int current=Math.max(0,Math.min(page,Math.max(0,(ids.size()-1)/45)));
        Menu m=menu("&8KongCrates | Danh sách rương");
        for(int j=current*45;j<Math.min(ids.size(),current*45+45);j++) {
            String id=ids.get(j);
            ItemStack icon=currentModel(id);ItemMeta meta=icon.getItemMeta();meta.setDisplayName(plugin.crates.get(id).display());List<String> lore=new ArrayList<>(meta.getLore());lore.add(plugin.color("&7ID: "+id));lore.add(plugin.color("&eBấm để chỉnh sửa rương"));meta.setLore(lore);icon.setItemMeta(meta);m.inventory.setItem(j%45,icon);m.actions.put(j%45,()->detail(p,id));
        }
        button(m,45,Material.ARROW,"&eTrang trước",()->list(p,current-1));
        button(m,47,Material.BOOK,"&eNhật ký",()->auditMenu(p,null,null));
        button(m,49,Material.EMERALD,"&aTạo rương",()->{
            ask(p,"Nhập ID rương (chữ thường không dấu, số, _ hoặc -)",id->{
                if(!id.matches("[a-z0-9_-]{1,32}")||plugin.getConfig().contains(path(id))){plugin.msg(p,"ID không hợp lệ hoặc đã tồn tại.");list(p,0);return;}
                plugin.getConfig().set(path(id)+".display","&a"+id);plugin.getConfig().createSection(path(id)+".rewards");save();detail(p,id);
            });
        });
        button(m,53,Material.ARROW,"&eTrang sau",()->list(p,current+1));
        p.openInventory(m.inventory);
    }
    void auditMenu(Player p,String player,String crate){
        if(!p.hasPermission("kongcrates.admin"))return;
        Menu m=menu("&8Nhật ký KongCrates");
        button(m,10,Material.BOOK,"&eLịch sử mở",()->auditRows(p,player,crate,"OPEN",Long.MAX_VALUE,List.of()));
        button(m,12,Material.TRIPWIRE_HOOK,"&eNhật ký chìa khóa",()->auditRows(p,player,crate,"KEY",Long.MAX_VALUE,List.of()));
        button(m,14,Material.PLAYER_HEAD,"&eLọc người chơi",()->ask(p,"Nhập tên người chơi đã từng vào server hoặc UUID; * để bỏ lọc",v->{
            if(v.equals("*")){auditMenu(p,null,crate);return;}
            try{UUID uuid;try{uuid=UUID.fromString(v);}catch(IllegalArgumentException ex){var target=Bukkit.getOfflinePlayerIfCached(v);if(target==null){plugin.msg(p,"Không tìm thấy người chơi trong cache; hãy nhập UUID.");auditMenu(p,player,crate);return;}uuid=target.getUniqueId();}auditMenu(p,uuid.toString(),crate);}catch(RuntimeException ex){auditMenu(p,player,crate);}
        }),"&7"+(player==null?"Tất cả":player));
        button(m,16,Material.CHEST,"&eLọc rương",()->ask(p,"Nhập ID rương hoặc * để bỏ lọc",v->auditMenu(p,player,v.equals("*")?null:v.matches("[a-z0-9_-]{1,32}")?v:crate)),"&7"+(crate==null?"Tất cả":crate));
        if(crate!=null)button(m,22,Material.PAPER,"&eThống kê tỉ lệ thực tế",()->winStats(p,crate,0));
        button(m,49,Material.ARROW,"&eQuay lại",()->list(p,0));p.openInventory(m.inventory);
    }
    private void auditRows(Player p,String player,String crate,String kind,long before,List<Long> previous){
        if(!p.hasPermission("kongcrates.admin"))return;
        try{
            var rows=plugin.virtualKeys.history(player,crate,kind,before);Menu m=menu("&8"+(kind.equals("OPEN")?"Lịch sử mở":"Nhật ký chìa khóa"));
            for(int j=0;j<Math.min(45,rows.size());j++){
                var a=rows.get(j);String time=java.time.Instant.ofEpochMilli(a.time()).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
                String action=switch(a.kind()){case "OPEN"->"Mở rương";case "KEY_GIVE","VKEY_GIVE"->"Cấp chìa khóa";case "KEY_REFUND"->"Hoàn chìa khóa";default->"Trừ chìa khóa";};
                m.inventory.setItem(j,icon(kind.equals("OPEN")?Material.CHEST:Material.TRIPWIRE_HOOK,"&e"+action+" #"+a.id(),"&7"+time,"&7UUID: "+a.player(),"&7Thực hiện: "+a.actor(),"&7Rương: "+a.crate(),"&7Thay đổi: "+a.delta(),"&7"+a.detail()));
            }
            if(!previous.isEmpty())button(m,45,Material.ARROW,"&eTrang trước",()->auditRows(p,player,crate,kind,previous.get(previous.size()-1),previous.subList(0,previous.size()-1)));
            if(rows.size()>45)button(m,53,Material.ARROW,"&eTrang sau",()->{List<Long> trail=new ArrayList<>(previous);trail.add(before);auditRows(p,player,crate,kind,rows.get(44).id(),trail);});
            button(m,49,Material.ARROW,"&eQuay lại",()->auditMenu(p,player,crate));p.openInventory(m.inventory);
        }catch(Exception ex){plugin.msg(p,"Không đọc được nhật ký: "+ex.getClass().getSimpleName());}
    }
    private void winStats(Player p,String id,int page){
        try{
            var wins=plugin.virtualKeys.wins(id);long total=wins.stream().mapToLong(VirtualKeys.Win::count).sum();Menu m=menu("&8Thống kê | "+id);
            var c=plugin.crates.get(id);int current=Math.max(0,Math.min(page,Math.max(0,(wins.size()-1)/45)));
            for(int j=current*45;j<Math.min(wins.size(),current*45+45);j++){
                var w=wins.get(j);var reward=c==null?null:c.rewards().stream().filter(r->r.id().equals(w.reward())).findFirst().orElse(null);
                ItemStack i=reward==null?new ItemStack(Material.PAPER):reward.item().clone();i.setAmount(1);ItemMeta meta=i.getItemMeta();
                List<String> lore=new ArrayList<>();meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());lore.add(plugin.color("&eSố lần trúng: "+w.count()));lore.add(plugin.color("&eTỉ lệ thực tế: "+String.format(Locale.ROOT,"%.2f%%",100.0*w.count()/total)));if(reward!=null)lore.add(plugin.color("&7Tỉ lệ cấu hình hiện tại: "+String.format(Locale.ROOT,"%.2f%%",chance(id,w.reward()))));meta.setLore(lore);i.setItemMeta(meta);m.inventory.setItem(j%45,i);
            }
            button(m,45,Material.ARROW,"&eTrang trước",()->winStats(p,id,current-1));button(m,53,Material.ARROW,"&eTrang sau",()->winStats(p,id,current+1));button(m,49,Material.ARROW,"&eQuay lại | Tổng lượt ghi nhận: "+total,()->auditMenu(p,null,id));p.openInventory(m.inventory);
        }catch(Exception ex){plugin.msg(p,"Không đọc được thống kê.");}
    }
    private void detail(Player p,String id) {
        if(!exists(id)) {list(p,0);return;}
        Menu m=menu("&8Chỉnh sửa | "+id);
        button(m,10,Material.CHEST,"&aPhần thưởng",()->rewards(p,id,0),"&7Thêm, xóa hoặc chỉnh phần thưởng");
        button(m,12,Material.TRIPWIRE_HOOK,"&eNhận chìa khóa",()->{if(exists(id)) {if(plugin.virtual(id))plugin.changeKeys(p,p.getUniqueId(),id,1);else plugin.givePhysical(p,plugin.crates.get(id),1,p.getName());}});
        button(m,14,Material.ENDER_EYE,"&bXem trước",()->{if(exists(id)) plugin.preview(p,plugin.crates.get(id));});
        button(m,16,Material.PAPER,"&bĐổi tên",()->ask(p,"Nhập tên hiển thị (hỗ trợ mã màu &)",name->{if(exists(id)&&!name.isBlank()&&name.length()<=100){plugin.getConfig().set(path(id)+".display",name);save();}detail(p,id);}));
        button(m,28,Material.WRITABLE_BOOK,"&eNhân bản",()->{
            if(!exists(id)) return;
            String copy=newId("copy_");
            ConfigurationSection src=plugin.getConfig().getConfigurationSection(path(id));
            if(src==null)return;
            ConfigurationSection dst=plugin.getConfig().createSection(path(copy));
            for(String k:src.getKeys(true)) if(!src.isConfigurationSection(k)) dst.set(k,src.get(k) instanceof ItemStack i?i.clone():src.get(k));
            save(); detail(p,copy);
        });
        button(m,30,Material.REDSTONE_BLOCK,"&cXóa rương",()->confirm(p,id));
        button(m,32,Material.COMPASS,"&eGắn vị trí",()->{p.closeInventory();bindMode.put(p.getUniqueId(),id);plugin.msg(p,"Nhấn chuột phải vào block để gắn rương. /kc editor để hủy."); Bukkit.getScheduler().runTaskLater(plugin,()->bindMode.remove(p.getUniqueId(),id),600L); });
        button(m,34,Material.NAME_TAG,"&eCài đặt chìa khóa",()->keys(p,id));
        button(m,38,Material.BLAZE_POWDER,"&eHoạt ảnh: "+CrateAnimation.label(plugin.animationMode(id)),()->animationMenu(p,id),"&7Bấm để chọn hoạt ảnh");
        m.inventory.setItem(42,currentModel(id));m.actions.put(42,()->modelMenu(p,id));
        button(m,40,Material.OAK_SIGN,"&bChữ nổi",()->hologramMenu(p,id));
        button(m,43,Material.BOOK,"&eThống kê rương",()->auditMenu(p,null,id));
        button(m,44,Material.TOTEM_OF_UNDYING,"&eBảo hiểm lượt mở",()->pityMenu(p,id));
        button(m,36,Material.EXPERIENCE_BOTTLE,"&bMở thử",()->{if(exists(id))testLocations(p,id,0);},"&7Không mất chìa khóa và không nhận thưởng");
        button(m,49,Material.ARROW,"&eQuay lại",()->list(p,0));
        p.openInventory(m.inventory);
    }
    private ItemStack currentModel(String id){
        String type=plugin.models.type(id);
        ItemStack item=type.equals("custom")?plugin.getConfig().getItemStack(path(id)+".model.item"):null;
        List<String> lore=new ArrayList<>();
        lore.add(plugin.color("&7Loại: &e"+CrateModels.label(type)));
        int count=0;
        for(var e:plugin.bindings.entrySet()){
            if(!e.getValue().equals(id))continue;count++;
            if(count>5)continue;
            try{String[] a=e.getKey().split("_");World w=Bukkit.getWorld(UUID.fromString(a[0]));int x=Integer.parseInt(a[1]),y=Integer.parseInt(a[2]),z=Integer.parseInt(a[3]);
                lore.add(plugin.color("&7"+(w==null?"Thế giới chưa tải":w.getName())+" | "+x+", "+y+", "+z));
                if(w!=null&&w.isChunkLoaded(x>>4,z>>4)){Material mat=w.getBlockAt(x,y,z).getType();lore.add(plugin.color("&8Block gốc: "+mat.name()));if(type.equals("vanilla")&&item==null&&mat.isItem()&&!mat.isAir())item=new ItemStack(mat);}
            }catch(RuntimeException ignored){}
        }
        lore.add(plugin.color("&7Số vị trí đã gắn: "+count));
        if(count==0)lore.add(plugin.color("&cChưa gắn vị trí"));
        if(item==null)item=new ItemStack(switch(type){case "wood"->Material.SPRUCE_PLANKS;case "gold"->Material.GOLD_BLOCK;case "crystal"->Material.AMETHYST_BLOCK;case "dark"->Material.CRYING_OBSIDIAN;case "custom"->Material.PAPER;default->Material.CHEST;});
        item=item.clone();item.setAmount(1);ItemMeta meta=item.getItemMeta();
        List<String> original=meta.hasLore()?new ArrayList<>(meta.getLore()):new ArrayList<>();
        if(meta.hasDisplayName())original.add(plugin.color("&7Vật phẩm: ")+meta.getDisplayName());
        original.addAll(lore);original.add(plugin.color("&eBấm để chỉnh model"));
        meta.setDisplayName(plugin.color("&6Model hiện tại"));meta.setLore(original);item.setItemMeta(meta);return item;
    }
    private void modelMenu(Player p,String id){
        if(!exists(id)){list(p,0);return;}
        Menu m=menu("&8Model rương");m.inventory.setItem(4,currentModel(id));m.modelTo=id;String base=path(id)+".model";
        Material[] icons={Material.CHEST,Material.SPRUCE_PLANKS,Material.GOLD_BLOCK,Material.AMETHYST_BLOCK,Material.CRYING_OBSIDIAN,Material.PAPER};
        for(int j=0;j<CrateModels.TYPES.size();j++){String type=CrateModels.TYPES.get(j);button(m,10+j,icons[j],"&e"+CrateModels.label(type),()->{if(exists(id)){if(type.equals("custom")&&plugin.getConfig().getItemStack(base+".item")==null){plugin.msg(p,"Bấm vật phẩm trong túi đồ để chọn model.");return;}plugin.getConfig().set(base+".type",type);save();modelMenu(p,id);}},type.equals(plugin.models.type(id))?"&aĐang dùng":"&7Bấm để chọn");}
        button(m,22,Material.FEATHER,"&eKích thước: "+plugin.getConfig().getDouble(base+".scale",1),()->ask(p,"Nhập kích thước 0.5 đến 1.5",value->{try{double n=Double.parseDouble(value.replace(',','.'));if(!Double.isFinite(n)||n<.5||n>1.5)throw new NumberFormatException();if(exists(id)){plugin.getConfig().set(base+".scale",n);save();}}catch(NumberFormatException ex){plugin.msg(p,"Kích thước không hợp lệ.");}modelMenu(p,id);}));
        button(m,24,Material.BOOK,"&bModel từ túi đồ",()->plugin.msg(p,"Bấm vật phẩm custom model trong túi đồ để sao chép."),"&7Model thay thế hình ảnh block đã gắn");
        button(m,31,Material.PAPER,"&eModel mẫu resource pack",()->{if(exists(id)){ItemStack i=new ItemStack(Material.PAPER);ItemMeta meta=i.getItemMeta();meta.setCustomModelData(735001);i.setItemMeta(meta);plugin.getConfig().set(base+".item",i);plugin.getConfig().set(base+".type","custom");save();modelMenu(p,id);}},"&7Cần cài pack mẫu trước");
        button(m,49,Material.ARROW,"&eQuay lại",()->detail(p,id));p.openInventory(m.inventory);
    }
    private void animationMenu(Player p,String id){
        if(!exists(id)){list(p,0);return;}
        Menu m=menu("&8Chọn hoạt ảnh");
        Material[] icons={Material.ENDER_PEARL,Material.FEATHER,Material.BLAZE_POWDER,Material.ENDER_EYE,Material.FIREWORK_ROCKET,Material.AMETHYST_SHARD,Material.NETHER_STAR,Material.PRISMARINE_CRYSTALS,Material.WATER_BUCKET,Material.GOLDEN_HELMET,Material.ENDER_EYE,Material.FIRE_CHARGE,Material.PINK_TULIP,Material.DIAMOND,Material.CLOCK,Material.QUARTZ_BLOCK,Material.GOLD_BLOCK,Material.OBSIDIAN,Material.SEA_LANTERN,Material.AMETHYST_BLOCK,Material.ICE,Material.REDSTONE_BLOCK,Material.BEACON,Material.WIND_CHARGE,Material.CLOCK,Material.PINK_DYE,Material.NETHER_STAR,Material.PRISMARINE_SHARD,Material.MINECART,Material.ENDER_EYE,Material.END_CRYSTAL};
        for(int j=0;j<CrateAnimation.MODES.size();j++){String mode=CrateAnimation.MODES.get(j);button(m,j,icons[j%icons.length],"&e"+CrateAnimation.label(mode),()->{if(exists(id)){plugin.getConfig().set(path(id)+".animation",mode);save();animationMenu(p,id);}},mode.equals(plugin.animationMode(id))?"&aĐang sử dụng":"&7Bấm để chọn");}
        button(m,38,Material.FIREWORK_STAR,"&eMàu sắc và âm thanh",()->effectsMenu(p,id));
        button(m,40,Material.EXPERIENCE_BOTTLE,"&bMở thử",()->{if(exists(id))testLocations(p,id,0);});
        button(m,49,Material.ARROW,"&eQuay lại",()->detail(p,id));p.openInventory(m.inventory);
    }
    private void effectsMenu(Player p,String id){
        if(!exists(id)){list(p,0);return;}
        Menu m=menu("&8Màu sắc và âm thanh");String base=path(id)+".effects";
        Material[] icons={Material.PURPLE_DYE,Material.YELLOW_DYE,Material.PINK_DYE,Material.BLACK_DYE,Material.LIGHT_BLUE_DYE,Material.LIME_DYE,Material.ORANGE_DYE};
        for(int j=0;j<CrateEffects.THEMES.size();j++){String theme=CrateEffects.THEMES.get(j);button(m,10+j,icons[j],"&e"+CrateEffects.label(theme),()->{if(exists(id)){plugin.getConfig().set(base+".theme",theme);save();effectsMenu(p,id);}},theme.equals(CrateEffects.theme(plugin,id))?"&aĐang dùng":"&7Bấm để chọn");}
        button(m,22,Material.GLOWSTONE_DUST,"&eMật độ: "+List.of("Tắt","Thấp","Vừa","Cao").get(CrateEffects.density(plugin,id)),()->{if(exists(id)){plugin.getConfig().set(base+".density",(CrateEffects.density(plugin,id)+1)%4);save();effectsMenu(p,id);}});
        String[] keys={"open-sound","tick-sound","win-sound"};String[] labels={"Mở rương","Quay thưởng","Trúng thưởng"};Sound[] defaults={Sound.BLOCK_CHEST_OPEN,Sound.BLOCK_NOTE_BLOCK_HAT,Sound.ENTITY_PLAYER_LEVELUP};
        for(int j=0;j<3;j++){String k=keys[j];Sound def=defaults[j];button(m,29+j*2,Material.NOTE_BLOCK,"&eÂm thanh "+labels[j],()->ask(p,"Nhập tên Sound Minecraft hoặc none để tắt",v->{try{String value=v.toUpperCase(Locale.ROOT);if(!value.equals("NONE"))Sound.valueOf(value);if(exists(id)){plugin.getConfig().set(base+"."+k,value);save();}}catch(IllegalArgumentException ex){plugin.msg(p,"Âm thanh không hợp lệ.");}effectsMenu(p,id);}),"&7"+plugin.getConfig().getString(base+"."+k,def.name()));}
        button(m,40,Material.EXPERIENCE_BOTTLE,"&bMở thử",()->testLocations(p,id,0));
        button(m,49,Material.ARROW,"&eQuay lại",()->animationMenu(p,id));p.openInventory(m.inventory);
    }
    private void testLocations(Player p,String id,int page){
        if(!exists(id)){list(p,0);return;}
        List<String> locations=plugin.bindings.entrySet().stream().filter(e->e.getValue().equals(id)).map(Map.Entry::getKey).sorted().toList();
        if(locations.isEmpty()){plugin.msg(p,"Rương này chưa được gắn vị trí. Hãy gắn vị trí trước khi mở thử.");return;}
        if(locations.size()==1){plugin.testRoll(p,plugin.crates.get(id),locations.get(0));return;}
        int current=Math.max(0,Math.min(page,(locations.size()-1)/45));
        Menu m=menu("&8Chọn vị trí mở thử | "+id);
        for(int j=current*45;j<Math.min(locations.size(),current*45+45);j++){
            String key=locations.get(j);String[] a=key.split("_");if(a.length!=4)continue;
            String world;try{World w=Bukkit.getWorld(UUID.fromString(a[0]));world=w==null?"Thế giới chưa tải":w.getName();}catch(IllegalArgumentException ex){continue;}
            button(m,j%45,Material.COMPASS,"&e"+world+" | "+a[1]+", "+a[2]+", "+a[3],()->{if(exists(id))plugin.testRoll(p,plugin.crates.get(id),key);},"&7Chỉ mở thử tại vị trí này");
        }
        button(m,45,Material.ARROW,"&eTrang trước",()->testLocations(p,id,current-1));
        button(m,49,Material.ARROW,"&eQuay lại",()->animationMenu(p,id));
        button(m,53,Material.ARROW,"&eTrang sau",()->testLocations(p,id,current+1));
        p.openInventory(m.inventory);
    }
    private void hologramMenu(Player p,String id){
        if(!exists(id)){list(p,0);return;}
        Menu m=menu("&8Cài đặt chữ nổi");String base=path(id)+".hologram";
        boolean enabled=plugin.getConfig().getBoolean(base+".enabled",true);
        button(m,20,enabled?Material.LIME_DYE:Material.GRAY_DYE,enabled?"&aĐang bật":"&cĐang tắt",()->{if(exists(id)){plugin.getConfig().set(base+".enabled",!plugin.getConfig().getBoolean(base+".enabled",true));save();hologramMenu(p,id);}});
        button(m,22,Material.NAME_TAG,"&eNội dung chữ nổi",()->ask(p,"Nhập chữ nổi, dùng {crate} cho tên rương và | để xuống dòng",value->{if(exists(id)&&!value.isBlank()&&value.length()<=200){plugin.getConfig().set(base+".text",value);save();}hologramMenu(p,id);}));
        button(m,24,Material.FEATHER,"&eĐộ cao",()->ask(p,"Nhập độ cao (1 đến 5 ô)",value->{try{double h=Double.parseDouble(value.replace(',','.'));if(!Double.isFinite(h)||h<1||h>5)throw new NumberFormatException();if(exists(id)){plugin.getConfig().set(base+".height",h);save();}}catch(NumberFormatException ex){plugin.msg(p,"Độ cao không hợp lệ.");}hologramMenu(p,id);}));
        button(m,49,Material.ARROW,"&eQuay lại",()->detail(p,id));p.openInventory(m.inventory);
    }
    private void pityMenu(Player p,String id){
        if(!exists(id)){list(p,0);return;}
        Menu m=menu("&8Bảo hiểm và mốc thưởng");String base=path(id);
        button(m,20,Material.TOTEM_OF_UNDYING,"&eBảo hiểm: "+plugin.getConfig().getInt(base+".pity",0),()->ask(p,"Nhập số lượt bảo đảm Huyền thoại/Thần thoại (0 để tắt)",v->{try{int n=Integer.parseInt(v);if(n<0||n>100000)throw new NumberFormatException();if(exists(id)){plugin.getConfig().set(base+".pity",n);save();}}catch(NumberFormatException ex){plugin.msg(p,"Số lượt không hợp lệ.");}pityMenu(p,id);}),"&7Cần có phần thưởng Huyền thoại hoặc Thần thoại");
        button(m,24,Material.COMMAND_BLOCK,"&eThêm lệnh thưởng mốc",()->ask(p,"Nhập mốc và lệnh, ví dụ: 100 give {player} diamond 5",v->{try{String[] a=v.split(" ",2);long n=Long.parseLong(a[0]);if(n<1||n>1000000000||a.length<2||a[1].isBlank()||a[1].length()>512)throw new IllegalArgumentException();if(exists(id)){String key=base+".milestones."+n;List<String> cmds=plugin.getConfig().getStringList(key);if(cmds.size()>=20)throw new IllegalArgumentException();cmds.add(a[1]);plugin.getConfig().set(key,cmds);save();}}catch(IllegalArgumentException ex){plugin.msg(p,"Mốc hoặc lệnh không hợp lệ.");}pityMenu(p,id);}));
        button(m,31,Material.BARRIER,"&cXóa mốc thưởng",()->ask(p,"Nhập số lượt của mốc cần xóa",v->{try{long n=Long.parseLong(v);if(n>0&&exists(id)){plugin.getConfig().set(base+".milestones."+n,null);save();}}catch(NumberFormatException ex){plugin.msg(p,"Mốc không hợp lệ.");}pityMenu(p,id);}));
        button(m,49,Material.ARROW,"&eQuay lại",()->detail(p,id));p.openInventory(m.inventory);
    }
    void playerMenu(Player p,int page){
        if(!p.hasPermission("kongcrates.use"))return;
        List<String> ids=new ArrayList<>(plugin.crates.keySet());int current=Math.max(0,Math.min(page,Math.max(0,(ids.size()-1)/45)));
        Menu m=menu("&8Danh sách rương thưởng");m.wallet=true;
        for(int j=current*45;j<Math.min(ids.size(),current*45+45);j++){
            String id=ids.get(j);var c=plugin.crates.get(id);long keys=plugin.keyCount(p,c),opens=plugin.opens(p,id);
            button(m,j%45,Material.CHEST,c.display(),()->playerCrate(p,id),"&eChìa khóa: "+(keys<0?"Không khả dụng":keys),"&7Lượt mở: "+(opens<0?"Không khả dụng":opens),"&aBấm để xem rương");
        }
        button(m,45,Material.ARROW,"&eTrang trước",()->playerMenu(p,current-1));
        button(m,49,Material.CLOCK,plugin.skipAnimation(p)?"&eBỏ qua hoạt ảnh: Bật":"&aBỏ qua hoạt ảnh: Tắt",()->{plugin.toggleSkip(p);playerMenu(p,current);});
        button(m,53,Material.ARROW,"&eTrang sau",()->playerMenu(p,current+1));p.openInventory(m.inventory);
    }
    private void playerCrate(Player p,String id){
        if(!p.hasPermission("kongcrates.use")||!exists(id))return;
        Menu m=menu("&8"+plugin.crates.get(id).display());m.wallet=true;m.inventory.setItem(4,currentModel(id));
        button(m,13,Material.ENDER_EYE,"&bXem phần thưởng",()->{if(exists(id))plugin.preview(p,plugin.crates.get(id));});
        for(int n:new int[]{1,5,10})button(m,n==1?20:n==5?22:24,Material.TRIPWIRE_HOOK,"&eMở "+n+" rương",()->plugin.quickOpen(p,id,n),n==1?"&7Theo tùy chọn hoạt ảnh":"&7Mở nhanh không hoạt ảnh","&7Cần đứng gần rương");
        button(m,49,Material.ARROW,"&eQuay lại",()->playerMenu(p,0));p.openInventory(m.inventory);
    }
    void wallet(Player p,int page){
        if(!p.hasPermission("kongcrates.use"))return;
        List<String> ids=plugin.crates.keySet().stream().filter(plugin::virtual).toList();
        int current=Math.max(0,Math.min(page,Math.max(0,(ids.size()-1)/45)));
        Menu m=menu("&8Chìa khóa ảo của bạn");m.wallet=true;
        for(int j=current*45;j<Math.min(ids.size(),current*45+45);j++){
            String id=ids.get(j);long n=plugin.balance(p,id);
            m.inventory.setItem(j%45,icon(Material.TRIPWIRE_HOOK,plugin.crates.get(id).display(),"&eSố lượng: "+(n<0?"Không khả dụng":Long.toString(n))));
        }
        button(m,45,Material.ARROW,"&eTrang trước",()->wallet(p,current-1));
        button(m,53,Material.ARROW,"&eTrang sau",()->wallet(p,current+1));p.openInventory(m.inventory);
    }
    private void keys(Player p,String id){
        if(!exists(id)){list(p,0);return;}
        Menu m=menu("&8Cài đặt chìa khóa | "+id);m.keyTo=id;m.inventory.setItem(13,plugin.key(plugin.crates.get(id),1));
        button(m,31,Material.ENDER_CHEST,plugin.virtual(id)?"&aChìa khóa ảo":"&eChìa khóa vật lý",()->{if(exists(id)){plugin.getConfig().set(path(id)+".virtual-key",!plugin.virtual(id));save();keys(p,id);}},"&7Bấm để chuyển loại; không chuyển đổi số dư cũ");
        button(m,20,Material.NAME_TAG,"&eĐổi tên",()->ask(p,"Nhập tên chìa khóa",name->{if(exists(id)&&!name.isBlank()&&name.length()<=100){plugin.getConfig().set(path(id)+".key-name",name);save();}keys(p,id);}));
        button(m,22,Material.BOOK,"&aĐổi hình dạng",()->plugin.msg(p,"Bấm vào vật phẩm trong túi đồ của bạn."),"&7Sao chép thuộc tính, không lấy vật phẩm");
        button(m,24,Material.TRIPWIRE_HOOK,"&eKhôi phục hình dạng",()->{if(exists(id)){plugin.getConfig().set(path(id)+".key-template",null);save();}keys(p,id);});
        button(m,49,Material.ARROW,"&eQuay lại",()->detail(p,id));p.openInventory(m.inventory);
    }
    private void confirm(Player p,String id) {
        Menu m=menu("&4Xóa | "+id);
        button(m,20,Material.RED_WOOL,"&cXác nhận xóa",()->{
            if(exists(id)) {
                plugin.getConfig().set(path(id),null);
                for(var entry:new HashMap<>(plugin.bindings).entrySet()) if(entry.getValue().equals(id)) plugin.getConfig().set("bindings."+entry.getKey(),null);
                save();
            }
            list(p,0);
        });
        button(m,24,Material.GREEN_WOOL,"&aHủy",()->detail(p,id)); p.openInventory(m.inventory);
    }
    private void rewards(Player p,String id,int page) {
        if(!exists(id)){list(p,0);return;}
        var rs=plugin.crates.get(id).rewards();
        int current=Math.max(0,Math.min(page,Math.max(0,(rs.size()-1)/45)));
        Menu m=menu("&8Phần thưởng | "+id); m.addTo=id;
        double total=rs.stream().mapToDouble(KongCrates.Reward::weight).sum();
        for(int j=current*45;j<Math.min(rs.size(),current*45+45);j++) {
            var r=rs.get(j); ItemStack i=r.item().clone(); ItemMeta meta=i.getItemMeta();
            List<String> lore=meta.hasLore()?new ArrayList<>(meta.getLore()):new ArrayList<>();
            lore.add(plugin.color("&7Độ hiếm: "+AdvancedRewards.rarity(r.rarity())));
            lore.add(plugin.color("&eTỉ lệ: "+String.format(Locale.ROOT,"%.2f%%",r.weight()/total*100)));
            lore.add(plugin.color("&bBấm để chỉnh sửa")); meta.setLore(lore); i.setItemMeta(meta);
            m.inventory.setItem(j%45,i); m.actions.put(j%45,()->reward(p,id,r.id()));
        }
        button(m,45,Material.ARROW,"&eTrang trước",()->rewards(p,id,current-1));
        button(m,48,Material.BOOK,"&aThêm phần thưởng",()->plugin.msg(p,"Bấm vào vật phẩm trong túi đồ để sao chép."),"&7Bấm vật phẩm trong túi đồ");
        button(m,50,Material.EMERALD,"&aTạo phần thưởng đặc biệt",()->{
            if(!exists(id)||plugin.crates.get(id).rewards().size()>=54){plugin.msg(p,"Tối đa 54 phần thưởng.");return;}
            String rid=UUID.randomUUID().toString(),base=path(id)+".rewards."+rid;
            plugin.getConfig().set(base+".stack",new ItemStack(Material.PAPER));plugin.getConfig().set(base+".weight",10.0);plugin.getConfig().set(base+".give-icon",false);save();advancedMenu(p,id,rid);
        });
        button(m,49,Material.ARROW,"&eQuay lại",()->detail(p,id));
        button(m,53,Material.ARROW,"&eTrang sau",()->rewards(p,id,current+1)); p.openInventory(m.inventory);
    }
    private double chance(String id,String rid){
        var c=plugin.crates.get(id);if(c==null)return 0;
        double total=c.rewards().stream().mapToDouble(KongCrates.Reward::weight).sum();
        return total<=0?0:c.rewards().stream().filter(r->r.id().equals(rid)).mapToDouble(r->100*r.weight()/total).findFirst().orElse(0);
    }
    private void setChance(Player p,String id,String rid,double percent){
        var c=plugin.crates.get(id);if(c==null)return;
        if(c.rewards().stream().noneMatch(r->r.id().equals(rid)))return;
        if(c.rewards().size()==1){plugin.msg(p,"Chỉ có một phần thưởng nên tỉ lệ luôn là 100%.");return;}
        if(!Double.isFinite(percent)||percent<0.01||percent>99.99){plugin.msg(p,"Tỉ lệ phải từ 0.01% đến 99.99%.");return;}
        double other=c.rewards().stream().filter(r->!r.id().equals(rid)).mapToDouble(KongCrates.Reward::weight).sum();
        for(var r:c.rewards())plugin.getConfig().set(path(id)+".rewards."+r.id()+".weight",r.id().equals(rid)?percent:r.weight()/other*(100-percent));
        save();plugin.msg(p,"Đã đặt tỉ lệ trúng "+percent+"%. Tổng tỉ lệ là 100%.");
    }
    private void reward(Player p,String id,String rid) {
        if(!exists(id)){list(p,0);return;}
        var r=plugin.crates.get(id).rewards().stream().filter(x->x.id().equals(rid)).findFirst().orElse(null);
        if(r==null){rewards(p,id,0);return;}
        String base=path(id)+".rewards."+rid;
        Menu m=menu("&8Chỉnh phần thưởng"); m.inventory.setItem(13,r.item().clone());
        double chance=chance(id,rid);
        int[] steps={-10,-1,1,10}; int[] slots={19,20,24,25};
        for(int j=0;j<steps.length;j++){int d=steps[j];button(m,slots[j],d<0?Material.RED_DYE:Material.LIME_DYE,"&eTỉ lệ "+(d>0?"+":"")+d+"%",()->{
            setChance(p,id,rid,Math.max(0.01,Math.min(99.99,chance(id,rid)+d)));reward(p,id,rid);
        });}
        button(m,22,Material.PAPER,"&eTỉ lệ trúng: "+String.format(Locale.ROOT,"%.2f%%",chance),()->ask(p,"Nhập phần trăm trúng (0.01 đến 99.99; ví dụ 5 hoặc 2.5)",value->{
            try{setChance(p,id,rid,Double.parseDouble(value.replace("%","").replace(',','.').trim()));}catch(NumberFormatException ex){plugin.msg(p,"Tỉ lệ không hợp lệ.");}reward(p,id,rid);
        }),"&7Bấm để nhập phần trăm","&7Các phần thưởng khác tự điều chỉnh");
        for(int d:new int[]{-1,1}) button(m,d<0?29:33,Material.HOPPER,"&eSố lượng "+(d>0?"+1":"-1"),()->{
            if(!exists(id))return;
            var live=plugin.crates.get(id).rewards().stream().filter(x->x.id().equals(rid)).findFirst().orElse(null);if(live==null)return;
            ItemStack i=live.item().clone();i.setAmount(Math.max(1,Math.min(i.getMaxStackSize(),i.getAmount()+d)));
            plugin.getConfig().set(base+".stack",i);save();reward(p,id,rid);
        });
        button(m,36,Material.NETHER_STAR,"&ePhần thưởng nâng cao",()->advancedMenu(p,id,rid));
        button(m,40,Material.BARRIER,"&cXóa phần thưởng",()->{plugin.getConfig().set(base,null);save();rewards(p,id,0);});
        button(m,49,Material.ARROW,"&eQuay lại",()->rewards(p,id,0));p.openInventory(m.inventory);
    }
    private boolean rewardExists(String base){return plugin.getConfig().isConfigurationSection(base);}
    private void advancedMenu(Player p,String id,String rid){
        String base=path(id)+".rewards."+rid;
        if(!exists(id)||!rewardExists(base)){rewards(p,id,0);return;}
        var cfg=plugin.getConfig();
        var r=plugin.crates.get(id).rewards().stream().filter(v->v.id().equals(rid)).findFirst().orElse(null);
        if(r==null){rewards(p,id,0);return;}
        Menu m=menu("&8Phần thưởng nâng cao");m.inventory.setItem(4,r.item().clone());
        button(m,10,Material.NETHER_STAR,"&eĐộ hiếm: "+AdvancedRewards.rarity(r.rarity()),()->{if(rewardExists(base)){int next=(AdvancedRewards.RARITIES.indexOf(r.rarity())+1)%AdvancedRewards.RARITIES.size();cfg.set(base+".rarity",AdvancedRewards.RARITIES.get(next));save();}advancedMenu(p,id,rid);});
        button(m,12,Material.EMERALD,"&aTiền: "+r.money(),()->ask(p,"Nhập số tiền Vault (0 để tắt)",value->{try{double n=Double.parseDouble(value.replace(',','.'));if(!Double.isFinite(n)||n<0||n>1e12)throw new NumberFormatException();if(rewardExists(base)){cfg.set(base+".money",n);save();}}catch(NumberFormatException ex){plugin.msg(p,"Số tiền không hợp lệ.");}advancedMenu(p,id,rid);}),plugin.advanced.economy()==null?"&cChưa có Vault/Economy":"&aVault khả dụng");
        button(m,14,Material.COMMAND_BLOCK,"&eLệnh thưởng: "+r.commands().size(),()->commandMenu(p,id,rid));
        button(m,16,Material.CHEST,"&eVật phẩm kèm: "+r.extras().size(),()->extraMenu(p,id,rid));
        button(m,28,r.giveIcon()?Material.LIME_DYE:Material.GRAY_DYE,r.giveIcon()?"&aCấp cả vật phẩm đại diện":"&7Chỉ dùng icon hiển thị",()->{if(rewardExists(base)){cfg.set(base+".give-icon",!r.giveIcon());save();}advancedMenu(p,id,rid);});
        button(m,30,Material.NAME_TAG,"&eĐổi tên hiển thị",()->ask(p,"Nhập tên (hỗ trợ mã màu &)",value->{if(rewardExists(base)&&!value.isBlank()&&value.length()<=100){ItemStack i=r.item().clone();ItemMeta meta=i.getItemMeta();meta.setDisplayName(plugin.color(value));i.setItemMeta(meta);cfg.set(base+".stack",i);save();}advancedMenu(p,id,rid);}));
        button(m,32,Material.PAPER,"&eĐổi mô tả",()->ask(p,"Nhập mô tả, dùng | để xuống dòng",value->{if(rewardExists(base)&&value.length()<=300){ItemStack i=r.item().clone();ItemMeta meta=i.getItemMeta();meta.setLore(Arrays.stream(value.split("\\|")).map(plugin::color).toList());i.setItemMeta(meta);cfg.set(base+".stack",i);save();}advancedMenu(p,id,rid);}));
        button(m,34,Material.BELL,r.broadcast()?"&aThông báo toàn server: Bật":"&7Thông báo toàn server: Tắt",()->{if(rewardExists(base)){cfg.set(base+".broadcast",!r.broadcast());save();}advancedMenu(p,id,rid);});
        m.rewardIconPath=base;m.rewardRefresh=()->advancedMenu(p,id,rid);
        button(m,40,Material.ITEM_FRAME,"&bĐổi icon",()->plugin.msg(p,"Bấm vật phẩm trong túi đồ để đổi icon."));
        button(m,49,Material.ARROW,"&eQuay lại",()->reward(p,id,rid));p.openInventory(m.inventory);
    }
    private void commandMenu(Player p,String id,String rid){
        String base=path(id)+".rewards."+rid;if(!rewardExists(base)){rewards(p,id,0);return;}
        List<String> cmds=plugin.getConfig().getStringList(base+".commands");
        Menu m=menu("&8Lệnh thưởng");
        for(int j=0;j<Math.min(20,cmds.size());j++){int index=j;String line=cmds.get(j);button(m,j,Material.COMMAND_BLOCK,"&eLệnh "+(j+1),()->{if(rewardExists(base)){List<String> live=plugin.getConfig().getStringList(base+".commands");if(index<live.size()&&live.get(index).equals(line)){live.remove(index);plugin.getConfig().set(base+".commands",live);save();}}commandMenu(p,id,rid);},"&7"+line,"&cBấm để xóa");}
        button(m,40,Material.EMERALD,"&aThêm lệnh console",()->ask(p,"Nhập lệnh không có dấu / đầu dòng; dùng {player}, {uuid}",value->{if(rewardExists(base)){List<String> live=plugin.getConfig().getStringList(base+".commands");if(!value.isBlank()&&value.length()<=512&&live.size()<20){live.add(value);plugin.getConfig().set(base+".commands",live);save();}}commandMenu(p,id,rid);}));
        button(m,49,Material.ARROW,"&eQuay lại",()->advancedMenu(p,id,rid));p.openInventory(m.inventory);
    }
    private void extraMenu(Player p,String id,String rid){
        String base=path(id)+".rewards."+rid;if(!rewardExists(base)){rewards(p,id,0);return;}
        List<?> raw=plugin.getConfig().getList(base+".extra-items",List.of());Menu m=menu("&8Vật phẩm kèm");
        for(int j=0;j<Math.min(27,raw.size());j++){if(!(raw.get(j) instanceof ItemStack i))continue;int index=j;m.inventory.setItem(j,i.clone());m.actions.put(j,()->{if(rewardExists(base)){List<Object> live=new ArrayList<>(plugin.getConfig().getList(base+".extra-items",List.of()));if(index<live.size()&&Objects.equals(live.get(index),i)){live.remove(index);plugin.getConfig().set(base+".extra-items",live);save();}}extraMenu(p,id,rid);});}
        m.rewardExtraPath=base;m.rewardRefresh=()->extraMenu(p,id,rid);
        button(m,40,Material.BOOK,"&aThêm vật phẩm",()->plugin.msg(p,"Bấm vật phẩm trong túi đồ để sao chép. Bấm vật phẩm kèm để xóa."));
        button(m,49,Material.ARROW,"&eQuay lại",()->advancedMenu(p,id,rid));p.openInventory(m.inventory);
    }
    @EventHandler public void click(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;
        e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p))return;
        if(m.wallet){Runnable action=m.actions.get(e.getRawSlot());if(action!=null&&p.hasPermission("kongcrates.use"))Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline()&&p.hasPermission("kongcrates.use")&&p.getOpenInventory().getTopInventory().getHolder()==m)action.run();});return;}
        if(!p.hasPermission("kongcrates.admin"))return;
        if(e.getClick()!=ClickType.LEFT && e.getClick()!=ClickType.RIGHT)return;
        int slot=e.getRawSlot();
        if(slot<0)return;
        if(slot>=m.inventory.getSize()) {
            if(m.rewardIconPath!=null||m.rewardExtraPath!=null){
                ItemStack i=e.getCurrentItem();if(i==null||i.getType().isAir())return;ItemStack copy=i.clone();
                Bukkit.getScheduler().runTask(plugin,()->{
                    if(!p.isOnline()||!p.hasPermission("kongcrates.admin")||p.getOpenInventory().getTopInventory().getHolder()!=m)return;
                    String base=m.rewardIconPath!=null?m.rewardIconPath:m.rewardExtraPath;if(!rewardExists(base))return;
                    if(m.rewardIconPath!=null)plugin.getConfig().set(base+".stack",copy);
                    else{List<Object> live=new ArrayList<>(plugin.getConfig().getList(base+".extra-items",List.of()));if(live.size()>=27){plugin.msg(p,"Tối đa 27 vật phẩm kèm.");return;}live.add(copy);plugin.getConfig().set(base+".extra-items",live);}
                    save();m.rewardRefresh.run();
                });return;
            }
            if(m.modelTo!=null&&exists(m.modelTo)){
                ItemStack i=e.getCurrentItem();if(i==null||i.getType().isAir())return;ItemStack copy=i.clone();copy.setAmount(1);
                Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline()&&p.hasPermission("kongcrates.admin")&&p.getOpenInventory().getTopInventory().getHolder()==m&&exists(m.modelTo)){String base=path(m.modelTo)+".model";plugin.getConfig().set(base+".item",copy);plugin.getConfig().set(base+".type","custom");save();modelMenu(p,m.modelTo);}});return;
            }
            if(m.keyTo!=null && exists(m.keyTo)){
                ItemStack item=e.getCurrentItem();if(item==null||item.getType().isAir())return;
                ItemStack copy=item.clone();copy.setAmount(1);
                Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline()&&p.hasPermission("kongcrates.admin")&&p.getOpenInventory().getTopInventory().getHolder()==m&&exists(m.keyTo)){plugin.getConfig().set(path(m.keyTo)+".key-template",copy);save();keys(p,m.keyTo);}});return;
            }
            if(m.addTo==null || !exists(m.addTo))return;
            ItemStack item=e.getCurrentItem();
            if(item==null||item.getType().isAir()||item.getAmount()<1||item.getAmount()>item.getMaxStackSize())return;
            ItemStack copy=item.clone();
            Bukkit.getScheduler().runTask(plugin,()->{
                if(!p.isOnline()||!p.hasPermission("kongcrates.admin")||p.getOpenInventory().getTopInventory().getHolder()!=m||!exists(m.addTo))return;
                if(plugin.crates.get(m.addTo).rewards().size()>=54){plugin.msg(p,"Tối đa 54 phần thưởng.");return;}
                String base=path(m.addTo)+".rewards."+UUID.randomUUID();
                plugin.getConfig().set(base+".stack",copy);plugin.getConfig().set(base+".weight",10.0);save();rewards(p,m.addTo,0);
            });return;
        }
        Runnable action=m.actions.get(slot);
        if(action!=null) Bukkit.getScheduler().runTask(plugin,()->{
            if(p.isOnline()&&p.hasPermission("kongcrates.admin")&&p.getOpenInventory().getTopInventory().getHolder()==m)action.run();
        });
    }
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
}
