package vn.kongcrates;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class KongCrates extends JavaPlugin implements Listener {
    private NamespacedKey keyTag;
    private CrateEditor editor;
    private CrateAnimation animations;
    private CrateHolograms holograms;
    CrateModels models;
    private CratePacks packs;
    VirtualKeys virtualKeys;
    private org.bukkit.configuration.file.YamlConfiguration language;
    private void loadLanguage(){java.io.File file=new java.io.File(getDataFolder(),"vi.yml");if(!file.exists())saveResource("vi.yml",false);language=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);}
    private void backup(CommandSender sender){try{var dir=getDataFolder().toPath().resolve("backups").resolve(java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")));java.nio.file.Files.createDirectories(dir);saveConfig();java.nio.file.Files.copy(getDataFolder().toPath().resolve("config.yml"),dir.resolve("config.yml"));java.nio.file.Files.copy(getDataFolder().toPath().resolve("vi.yml"),dir.resolve("vi.yml"));if(!getConfig().getString("database.type","sqlite").equalsIgnoreCase("mysql")){virtualKeys.backup(dir.resolve("keys.db"));msg(sender,"Đã sao lưu SQLite và cấu hình: "+dir.getFileName());}else msg(sender,"Đã sao lưu cấu hình; MySQL cần sao lưu bằng mysqldump.");}catch(Exception ex){msg(sender,"Sao lưu chưa hoàn tất: "+ex.getMessage());}}
    AdvancedRewards advanced;
    boolean virtual(String id){return getConfig().getBoolean("crates."+id+".virtual-key",false);}
    long keyCount(Player p,Crate c){if(virtual(c.id()))return balance(p,c.id());long n=0;for(int i=0;i<36;i++){ItemStack item=p.getInventory().getItem(i);if(matches(item,c))n+=item.getAmount();}return n;}
    boolean skipAnimation(Player p){return getConfig().getBoolean("player-options."+p.getUniqueId()+".skip-animation",false);}
    void toggleSkip(Player p){getConfig().set("player-options."+p.getUniqueId()+".skip-animation",!skipAnimation(p));saveConfig();}
    long opens(Player p,String id){try{return virtualKeys.opens(p.getUniqueId(),id);}catch(Exception ex){return -1;}}
    long balance(Player p,String id){try{return virtualKeys.count(p.getUniqueId(),id);}catch(Exception ex){return -1;}}
    boolean changeKeys(CommandSender sender,UUID player,String id,long delta){try{if(virtualKeys.change(player,id,delta,sender.getName(),delta>0?"VKEY_GIVE":"VKEY_TAKE"))return true;msg(sender,"Số chìa khóa không đủ hoặc vượt giới hạn.");}catch(Exception ex){msg(sender,"Cơ sở dữ liệu chìa khóa không khả dụng.");}return false;}
    void auditPhysical(UUID player,String actor,String id,long delta,String kind){
        try{virtualKeys.audit(player,actor,id,kind,delta,"","Chìa khóa vật lý");}catch(Exception ex){getLogger().warning("Không lưu được nhật ký chìa khóa: "+ex.getMessage());}
    }
    void givePhysical(Player p,Crate c,int amount,String actor){give(p,key(c,amount));auditPhysical(p.getUniqueId(),actor,c.id(),amount,"KEY_GIVE");}
    String animationMode(String id){String mode=getConfig().getString("crates."+id+".animation","orbit");return CrateAnimation.MODES.contains(mode)?mode:"orbit";}
    @Override public void onDisable(){if(animations!=null)animations.stopAll();if(holograms!=null)holograms.stop();if(models!=null)models.stop();if(virtualKeys!=null)virtualKeys.close();}
    @EventHandler public void quit(org.bukkit.event.player.PlayerQuitEvent e){animations.stop(e.getPlayer().getUniqueId());virtualKeys.forget(e.getPlayer().getUniqueId());}
    final Map<String, Crate> crates = new LinkedHashMap<>();
    final Map<String, String> bindings = new HashMap<>();
    private final Set<UUID> opening = new HashSet<>();
    record Reward(String id, ItemStack item, double weight, String rarity, boolean giveIcon, double money, List<ItemStack> extras, List<String> commands, boolean broadcast) {}
    record Crate(String id, String display, List<Reward> rewards) {}
    static final class Preview implements InventoryHolder {
        Inventory inventory;
        public Inventory getInventory() { return inventory; }
    }
    @Override public void onEnable() {
        keyTag = new NamespacedKey(this, "crate_key");
        saveDefaultConfig();loadLanguage();
        virtualKeys=new VirtualKeys(this);try{virtualKeys.start();}catch(Exception ex){getLogger().severe("Không kết nối được database chìa khóa: "+ex.getMessage());}
        advanced=new AdvancedRewards(this);
        loadCrates();
        animations = new CrateAnimation(this);
        models=new CrateModels(this);models.start();
        packs=new CratePacks(this);packs.export();getServer().getPluginManager().registerEvents(packs,this);
        holograms = new CrateHolograms(this); holograms.start();
        editor = new CrateEditor(this);
        getServer().getPluginManager().registerEvents(editor, this);
        getServer().getPluginManager().registerEvents(this, this);
        if(Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI"))new CratePlaceholders(this).register();
        getLogger().info("Đã tải " + crates.size() + " rương.");
    }
    void loadCrates() {
        crates.clear(); bindings.clear();
        ConfigurationSection root = getConfig().getConfigurationSection("crates");
        if (root != null) for (String id : root.getKeys(false)) {
            if (!id.matches("[a-z0-9_-]{1,32}")) continue;
            ConfigurationSection c = root.getConfigurationSection(id);
            if (c == null) continue;
            List<Reward> rewards = new ArrayList<>();
            ConfigurationSection rs = c.getConfigurationSection("rewards");
            if (rs != null) for (String rid : rs.getKeys(false)) {
                String p = rid + ".";
                ItemStack custom = rs.getItemStack(p+"stack");
                Material m = custom != null ? custom.getType() : Material.matchMaterial(rs.getString(p+"item", "AIR"));
                double weight = rs.getDouble(p+"weight");
                int amount = custom != null ? custom.getAmount() : rs.getInt(p+"amount", 1);
                if (m == null || m.isAir() || !m.isItem() || !Double.isFinite(weight) || weight <= 0 || amount < 1 || amount > m.getMaxStackSize()) {
                    getLogger().warning("Phần thưởng không hợp lệ: " + id + "/" + rid); continue;
                }
                if (rewards.size() >= 54) { getLogger().warning("Đã đạt giới hạn phần thưởng của " + id); break; }
                ItemStack icon=custom!=null?custom.clone():new ItemStack(m,amount);
                boolean giveIcon=rs.getBoolean(p+"give-icon",true);
                double money=rs.getDouble(p+"money",0);if(!Double.isFinite(money)||money<0||money>1e12)money=0;
                List<ItemStack> extras=new ArrayList<>();for(Object obj:rs.getList(p+"extra-items",List.of()))if(obj instanceof ItemStack i&&!i.getType().isAir()&&i.getAmount()>0&&i.getAmount()<=i.getMaxStackSize()&&extras.size()<27)extras.add(i.clone());
                List<String> commands=rs.getStringList(p+"commands").stream().filter(v->!v.isBlank()&&v.length()<=512&&!v.contains("\n")&&!v.contains("\r")).limit(20).toList();
                String rarity=rs.getString(p+"rarity","common");
                rewards.add(new Reward(rid,icon,weight,rarity,giveIcon,money,List.copyOf(extras),commands,rs.getBoolean(p+"broadcast",false)));
            }
            double total = rewards.stream().mapToDouble(Reward::weight).sum();
            if (!Double.isFinite(total)) { getLogger().warning("Danh sách thưởng không hợp lệ: " + id); continue; }
            crates.put(id, new Crate(id, color(c.getString("display", id)), List.copyOf(rewards)));
        }
        ConfigurationSection bs = getConfig().getConfigurationSection("bindings");
        if (bs != null) for (String b : bs.getKeys(false)) {
            String id = bs.getString(b);
            if (id != null && crates.containsKey(id)) bindings.put(b, id);
        }
    }
    String color(String s) { return ChatColor.translateAlternateColorCodes('&', s); }
    void msg(CommandSender s, String m) { s.sendMessage(color((language==null?"&6[KongCrates] &r":language.getString("prefix","&6[KongCrates] &r"))+(language==null?m:language.getString("messages."+java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(m.getBytes(java.nio.charset.StandardCharsets.UTF_8)),m)))); }
    String blockId(Block b) { return b.getWorld().getUID()+"_"+b.getX()+"_"+b.getY()+"_"+b.getZ(); }
    ItemStack key(Crate c, int amount) {
        ItemStack template = getConfig().getItemStack("crates."+c.id()+".key-template");
        ItemStack i = template == null || template.getType().isAir() ? new ItemStack(Material.TRIPWIRE_HOOK) : template.clone();
        i.setAmount(amount);
        ItemMeta m = i.getItemMeta();
        m.setDisplayName(color(getConfig().getString("crates."+c.id()+".key-name",c.display()+" - Chìa khóa")));
        m.getPersistentDataContainer().set(keyTag, PersistentDataType.STRING, c.id());
        i.setItemMeta(m);
        return i;
    }
    private boolean matches(ItemStack i, Crate c) {
        return i != null && !i.getType().isAir() && i.hasItemMeta()
            && c.id().equals(i.getItemMeta().getPersistentDataContainer().get(keyTag, PersistentDataType.STRING));
    }
    void give(Player p, ItemStack i) {
        for (ItemStack rest : p.getInventory().addItem(i.clone()).values()) p.getWorld().dropItemNaturally(p.getLocation(), rest);
    }
    void preview(Player p, Crate c) {
        if (c.rewards().isEmpty()) { msg(p,"Chưa có phần thưởng."); return; }
        Preview h = new Preview();
        h.inventory = Bukkit.createInventory(h, Math.max(9, ((c.rewards().size()+8)/9)*9), c.display());
        double total = c.rewards().stream().mapToDouble(Reward::weight).sum();
        for (Reward r : c.rewards()) {
            ItemStack i = r.item().clone(); ItemMeta m = i.getItemMeta();
            List<String> lore = m.hasLore() ? new ArrayList<>(m.getLore()) : new ArrayList<>();
            lore.add(color("&7Độ hiếm: "+AdvancedRewards.rarity(r.rarity())));
            if(r.money()>0)lore.add(color("&eTiền: "+r.money()));
            if(!r.extras().isEmpty())lore.add(color("&7Vật phẩm kèm: "+r.extras().size()));
            if(!r.commands().isEmpty())lore.add(color("&7Có phần thưởng đặc biệt"));
            lore.add(color("&7Tỉ lệ: &e"+String.format(Locale.ROOT,"%.2f%%", r.weight()/total*100))); m.setLore(lore);
            i.setItemMeta(m); h.inventory.setItem(h.inventory.firstEmpty(),i);
        }
        p.openInventory(h.inventory);
    }
    void testRoll(Player p, Crate c, String location) {
        if (!p.hasPermission("kongcrates.admin") || c.rewards().isEmpty()) { msg(p,"Chưa có phần thưởng hoặc không có quyền."); return; }
        if(!c.id().equals(bindings.get(location))){msg(p,"Vị trí không thuộc rương đang chỉnh sửa.");return;}
        if(animations.busy(p,location)){msg(p,"Rương đang được mở.");return;}
        Location center;
        try{
            String[] a=location.split("_");
            World w=Bukkit.getWorld(UUID.fromString(a[0]));
            if(w==null||!w.equals(p.getWorld())){msg(p,"Hãy đến thế giới của rương để mở thử.");return;}
            int x=Integer.parseInt(a[1]),y=Integer.parseInt(a[2]),z=Integer.parseInt(a[3]);
            center=new Location(w,x+.5,y+(models.type(c.id()).equals("vanilla")?1.05:Math.max(.85, getConfig().getDouble("crates."+c.id()+".model.scale",1)*.85)),z+.5);
            if(!w.isChunkLoaded(x>>4,z>>4)||p.getLocation().distanceSquared(center)>1024){msg(p,"Hãy đến gần vị trí rương (trong 32 ô).");return;}
        }catch(RuntimeException ex){msg(p,"Vị trí rương không hợp lệ.");return;}
        Reward r=roll(c); p.closeInventory();
        animations.start(p,center,location,animationMode(c.id()),c.rewards(),r);
        msg(p,"&bĐang mở thử rương "+c.display()+" (không mất chìa khóa, không nhận thưởng).");
        if(animationMode(c.id()).equals("instant"))msg(p,"Kết quả thử: "+r.item().getAmount()+" x "+r.item().getType().name());
    }
        private Reward roll(Crate c) {
        double total=c.rewards().stream().mapToDouble(Reward::weight).sum();
        double value=ThreadLocalRandom.current().nextDouble(total);
        for(Reward r:c.rewards()){value-=r.weight();if(value<0)return r;}
        return c.rewards().get(c.rewards().size()-1);
    }
    private Reward rollWithPity(Player p,Crate c){
        int limit=getConfig().getInt("crates."+c.id()+".pity",0);
        if(limit>0){
            try{
                if(virtualKeys.streak(p.getUniqueId(),c.id())>=limit-1){
                    var rare=c.rewards().stream().filter(r->AdvancedRewards.RARITIES.indexOf(r.rarity())>=3).toList();
                    if(!rare.isEmpty())return roll(new Crate(c.id(),c.display(),rare));
                }
            }catch(Exception ex){throw new IllegalStateException("Không đọc được dữ liệu bảo hiểm",ex);}
        }
        return roll(c);
    }
    private void recordOpen(Player p,Crate c,Reward r){
        try{long n=virtualKeys.record(p.getUniqueId(),c.id(),AdvancedRewards.RARITIES.indexOf(r.rarity())>=3,r.id(),p.getName()+" | "+(r.item().getItemMeta().hasDisplayName()?ChatColor.stripColor(r.item().getItemMeta().getDisplayName()):r.item().getType().name())+" x"+r.item().getAmount()+" | "+AdvancedRewards.rarity(r.rarity())+" | Tiền: "+r.money()+" | Stack kèm: "+r.extras().size()+" | Lệnh: "+r.commands().size());
            for(String command:getConfig().getStringList("crates."+c.id()+".milestones."+n)){
                try{Bukkit.dispatchCommand(Bukkit.getConsoleSender(),command.replace("{player}",p.getName()).replace("{uuid}",p.getUniqueId().toString()).replaceFirst("^/",""));}catch(RuntimeException ex){getLogger().warning("Lỗi thưởng mốc: "+ex.getMessage());}
            }
        }catch(Exception ex){getLogger().warning("Không lưu được lượt mở: "+ex.getMessage());}
    }
    void quickOpen(Player p,String id,int count){
        Crate c=crates.get(id);if(c==null||!p.hasPermission("kongcrates.use"))return;
        if(count!=1&&count!=5&&count!=10)return;
        String key=null;Location center=null;double best=36;
        for(var e:bindings.entrySet()){
            if(!e.getValue().equals(id))continue;
            try{String[] a=e.getKey().split("_");if(!p.getWorld().getUID().toString().equals(a[0]))continue;Location pos=new Location(p.getWorld(),Integer.parseInt(a[1])+.5,Integer.parseInt(a[2])+1.05,Integer.parseInt(a[3])+.5);double d=p.getLocation().distanceSquared(pos);if(d<=best){best=d;center=pos;key=e.getKey();}}catch(RuntimeException ignored){}
        }
        if(key==null){msg(p,"Hãy đến gần rương này trong phạm vi 6 ô.");return;}
        if(keyCount(p,c)<count){msg(p,"Không đủ chìa khóa.");return;}
        p.closeInventory();int done=0;
        for(int i=0;i<count;i++){if(!openOne(p,c,center,key,count>1))break;done++;}
        msg(p,"Đã mở "+done+"/"+count+" rương.");
    }
    private void open(Player p, Crate c) {open(p,c,p.getLocation().add(0,1,0),null);}
    private void open(Player p, Crate c,Location center,String location) {openOne(p,c,center,location,false);}
    private boolean openOne(Player p, Crate c,Location center,String location,boolean quick) {
        if (!p.hasPermission("kongcrates.use")) { msg(p,"Bạn không có quyền."); return false; }
        if (c.rewards().isEmpty()) { msg(p,"Chưa có phần thưởng."); return false; }
        if(animations.busy(p,location)){msg(p,"&cRương đang được mở, vui lòng thử lại sau.");return false;}
        if (!opening.add(p.getUniqueId())) return false;
        try {
            if(c.rewards().stream().anyMatch(r->!advanced.ready(r)||(!r.giveIcon()&&r.money()<=0&&r.extras().isEmpty()&&r.commands().isEmpty()))){msg(p,"Rương có phần thưởng chưa cấu hình hoặc thiếu Vault/Economy.");return false;}
            Reward selected;try{selected=rollWithPity(p,c);}catch(IllegalStateException ex){msg(p,"Không đọc được dữ liệu bảo hiểm, chưa trừ chìa khóa.");return false;}
            ItemStack spent=null;
            if(virtual(c.id())){if(!changeKeys(p,p.getUniqueId(),c.id(),-1))return false;}else{
            int slot = -1;
            for (int i=0;i<36;i++) if (matches(p.getInventory().getItem(i), c)) { slot=i; break; }
            if (slot < 0) { msg(p,"&cBạn cần chìa khóa phù hợp."); return false; }
            ItemStack k = p.getInventory().getItem(slot);spent=k.clone();spent.setAmount(1);
            if (k.getAmount()==1) p.getInventory().setItem(slot, null);
            else { k.setAmount(k.getAmount()-1); p.getInventory().setItem(slot,k); }
            auditPhysical(p.getUniqueId(),p.getName(),c.id(),-1,"KEY_TAKE");
            }
            if(!advanced.deliver(p,selected)){
                if(spent!=null){give(p,spent);auditPhysical(p.getUniqueId(),"SYSTEM",c.id(),1,"KEY_REFUND");}else if(!changeKeys(p,p.getUniqueId(),c.id(),1))getLogger().severe("Không hoàn được key cho "+p.getUniqueId()+" / "+c.id());
                msg(p,"Không thể cấp tiền thưởng. Đã yêu cầu hoàn chìa khóa.");return false;
            }
            if(selected.broadcast())Bukkit.broadcastMessage(color("&6[KongCrates] &e"+p.getName()+" &fđã trúng phần thưởng &6"+AdvancedRewards.rarity(selected.rarity())+" &ftừ "+c.display()));
            recordOpen(p,c,selected);
            if(!quick&&!skipAnimation(p))animations.start(p,center,location,animationMode(c.id()),c.rewards(),selected);
            if(quick||skipAnimation(p)||animationMode(c.id()).equals("instant"))CrateEffects.sound(this,c.id(),"win-sound",center,Sound.ENTITY_PLAYER_LEVELUP,1f,1f);
            msg(p,"&aBạn đã nhận phần thưởng "+AdvancedRewards.rarity(selected.rarity())+"!");return true;
        } finally { opening.remove(p.getUniqueId()); }
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void interact(PlayerInteractEvent e) {
        if (e.getHand()!=EquipmentSlot.HAND || e.getClickedBlock()==null) return;
        String id = bindings.get(blockId(e.getClickedBlock()));
        Crate c = crates.get(id); if (c==null) return;
        if (e.getAction()!=Action.RIGHT_CLICK_BLOCK && e.getAction()!=Action.LEFT_CLICK_BLOCK) return;
        e.setCancelled(true);
        if (!e.getPlayer().hasPermission("kongcrates.use")) return;
        if (e.getAction()==Action.LEFT_CLICK_BLOCK) preview(e.getPlayer(),c); else open(e.getPlayer(),c,e.getClickedBlock().getLocation().add(.5,models.type(c.id()).equals("vanilla")?1.05:Math.max(.85, getConfig().getDouble("crates."+c.id()+".model.scale",1)*.85),.5),blockId(e.getClickedBlock()));
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void modelInteract(org.bukkit.event.player.PlayerInteractEntityEvent e){
        String key=models.binding(e.getRightClicked());if(key==null)return;
        e.setCancelled(true);if(e.getHand()!=EquipmentSlot.HAND)return;
        Crate c=crates.get(bindings.get(key));if(c==null)return;
        open(e.getPlayer(),c,e.getRightClicked().getLocation().add(0,Math.max(.85,getConfig().getDouble("crates."+c.id()+".model.scale",1)*.85),0),key);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void modelAttack(org.bukkit.event.entity.EntityDamageByEntityEvent e){
        String key=models.binding(e.getEntity());if(key==null)return;
        e.setCancelled(true);if(!(e.getDamager() instanceof Player p)||!p.hasPermission("kongcrates.use"))return;
        Crate c=crates.get(bindings.get(key));if(c!=null)preview(p,c);
    }
    @EventHandler(ignoreCancelled=true) public void protect(BlockBreakEvent e) {
        if (bindings.containsKey(blockId(e.getBlock()))) { e.setCancelled(true); msg(e.getPlayer(),"Hãy hủy liên kết rương trước."); }
    }
    @EventHandler(ignoreCancelled=true) public void explode(org.bukkit.event.entity.EntityExplodeEvent e) { e.blockList().removeIf(b -> bindings.containsKey(blockId(b))); }
    @EventHandler(ignoreCancelled=true) public void explode(BlockExplodeEvent e) { e.blockList().removeIf(b -> bindings.containsKey(blockId(b))); }
    @EventHandler public void click(InventoryClickEvent e) { if (e.getView().getTopInventory().getHolder() instanceof Preview) e.setCancelled(true); }
    @EventHandler public void drag(InventoryDragEvent e) { if (e.getView().getTopInventory().getHolder() instanceof Preview) e.setCancelled(true); }
    @Override public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length==0) { msg(s,"/kc list | preview <id> | open <id>"); if(s.hasPermission("kongcrates.admin")) msg(s,"/kc editor | create <id> | bind <id> | unbind | give <player> <id> [amount] | reload"); return true; }
        String sub=a[0].toLowerCase(Locale.ROOT);
        if(sub.equals("menu")){if(s instanceof Player p)editor.playerMenu(p,0);return true;}
        if(sub.equals("skip")){if(s instanceof Player p&&p.hasPermission("kongcrates.use")){toggleSkip(p);msg(p,skipAnimation(p)?"Đã bật bỏ qua hoạt ảnh.":"Đã bật hoạt ảnh.");}return true;}
        if(sub.equals("keys")){if(s instanceof Player p)editor.wallet(p,0);else msg(s,"Chỉ dành cho người chơi.");return true;}
        if (sub.equals("list")) { msg(s,String.join(", ",crates.keySet())); return true; }
        if (sub.equals("preview") || sub.equals("open")) {
            if (!(s instanceof Player p) || !s.hasPermission("kongcrates.use")) { msg(s,"Chỉ người chơi có quyền mới được sử dụng."); return true; }
            Crate c=a.length==2?crates.get(a[1]):null;
            if(c==null) { msg(s,"Không tìm thấy rương."); return true; }
            if(sub.equals("preview")) preview(p,c); else open(p,c); return true;
        }
        if (!s.hasPermission("kongcrates.admin")) { msg(s,"Bạn không có quyền."); return true; }
        switch(sub) {
            case "rename", "keyname" -> {
                if(a.length<3 || !crates.containsKey(a[1])) { msg(s,"Dùng /kc "+sub+" <id> <name>"); break; }
                String name=String.join(" ",Arrays.copyOfRange(a,2,a.length));
                if(name.length()>100) { msg(s,"Tên quá dài."); break; }
                getConfig().set("crates."+a[1]+(sub.equals("rename")?".display":".key-name"),name); saveConfig(); loadCrates(); msg(s,"Đã cập nhật tên.");
            }
            case "pack" -> { if(a.length==2&&a[1].equals("export")){packs.export();msg(s,"Đã yêu cầu xuất pack, xem console để kiểm tra.");}else if(s instanceof Player p) packs.send(p);else msg(s,"Dùng /kc pack export"); }
            case "backup" -> backup(s);
            case "history" -> {if(s instanceof Player p)editor.auditMenu(p,null,null);else msg(s,"Chỉ dành cho người chơi.");}
            case "editor" -> { if (s instanceof Player p) editor.list(p,0); else msg(s,"Chỉ dành cho người chơi."); }
            case "reload" -> { animations.stopAll();reloadConfig();loadLanguage(); loadCrates(); msg(s,"Đã tải lại cấu hình."); }
            case "create" -> {
                if(a.length!=2 || !a[1].matches("[a-z0-9_-]{1,32}") || getConfig().contains("crates."+a[1])) { msg(s,"Hãy dùng ID chữ thường chưa tồn tại."); break; }
                String p="crates."+a[1]; getConfig().set(p+".display","&a"+a[1]); getConfig().set(p+".rewards.diamond.item","DIAMOND"); getConfig().set(p+".rewards.diamond.amount",1); getConfig().set(p+".rewards.diamond.weight",1); saveConfig(); loadCrates(); msg(s,"Đã tạo "+a[1]);
            }
            case "bind", "unbind" -> {
                if (!(s instanceof Player p)) { msg(s,"Chỉ dành cho người chơi."); break; }
                Block b=p.getTargetBlockExact(6);
                if(b==null) { msg(s,"Hãy nhìn vào block trong phạm vi 6 ô."); break; }
                String loc=blockId(b);
                if(sub.equals("bind")) {
                    if(a.length!=2 || !crates.containsKey(a[1])) { msg(s,"Không tìm thấy rương."); break; }
                    getConfig().set("bindings."+loc,a[1]);
                } else getConfig().set("bindings."+loc,null);
                saveConfig(); loadCrates(); msg(s,"Đã cập nhật vị trí rương.");
            }
            case "vkey" -> {
                if(a.length!=5||!List.of("give","take","check").contains(a[1])||!crates.containsKey(a[3])){msg(s,"/kc vkey <give|take|check> <player> <id> <amount>");break;}
                OfflinePlayer target=Bukkit.getOfflinePlayer(a[2]);long n;try{n=Long.parseLong(a[4]);}catch(NumberFormatException ex){n=0;}
                if(a[1].equals("check")){try{msg(s,"Chìa khóa ảo: "+virtualKeys.count(target.getUniqueId(),a[3]));}catch(Exception ex){msg(s,"Database không khả dụng.");}break;}
                if(n<1||n>1000000){msg(s,"Số lượng phải từ 1 đến 1000000.");break;}
                if(changeKeys(s,target.getUniqueId(),a[3],a[1].equals("take")?-n:n))msg(s,"Đã cập nhật chìa khóa ảo.");
            }
            case "give" -> {
                if(a.length<3 || a.length>4) { msg(s,"/kc give <player> <id> [amount]"); break; }
                Player p=Bukkit.getPlayerExact(a[1]); Crate c=crates.get(a[2]); int n=1;
                try { if(a.length==4) n=Integer.parseInt(a[3]); } catch(NumberFormatException ex) { n=0; }
                if(p==null || c==null || n<1 || n>2304) { msg(s,"Người chơi, rương hoặc số lượng không hợp lệ (1-2304)."); break; }
                if(virtual(c.id())){if(changeKeys(s,p.getUniqueId(),c.id(),n))msg(s,"Đã cấp "+n+" chìa khóa ảo cho "+p.getName());break;}
                int count=n; while(n>0) { int batch=Math.min(key(c,1).getMaxStackSize(),n); givePhysical(p,c,batch,s.getName()); n-=batch; }
                msg(s,"Đã cấp "+count+" chìa khóa cho "+p.getName());
            }
            default -> msg(s,"Lệnh không hợp lệ. Dùng /kc.");
        }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] a) {
        List<String> options=new ArrayList<>();
        if(a.length==1) { options.addAll(List.of("list","preview","open","keys","menu","skip")); if(s.hasPermission("kongcrates.admin")) options.addAll(List.of("editor","history","backup","pack","rename","keyname","create","bind","unbind","give","vkey","reload")); }
        else if(a.length==2 && (a[0].equals("open") || a[0].equals("preview") || (a[0].equals("bind") && s.hasPermission("kongcrates.admin")))) options.addAll(crates.keySet());
        else if(s.hasPermission("kongcrates.admin") && a[0].equals("give")) { if(a.length==2) Bukkit.getOnlinePlayers().forEach(p->options.add(p.getName())); else if(a.length==3) options.addAll(crates.keySet()); }
        if(a.length==0) return List.of();
        String prefix=a[a.length-1].toLowerCase(Locale.ROOT); return options.stream().filter(x->x.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
