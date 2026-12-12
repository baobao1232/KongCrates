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
    final Map<String, Crate> crates = new LinkedHashMap<>();
    final Map<String, String> bindings = new HashMap<>();
    private final Set<UUID> opening = new HashSet<>();
    record Reward(String id, ItemStack item, double weight) {}
    record Crate(String id, String display, List<Reward> rewards) {}
    static final class Preview implements InventoryHolder {
        Inventory inventory;
        public Inventory getInventory() { return inventory; }
    }
    @Override public void onEnable() {
        keyTag = new NamespacedKey(this, "crate_key");
        saveDefaultConfig();
        loadCrates();
        editor = new CrateEditor(this);
        getServer().getPluginManager().registerEvents(editor, this);
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("Loaded " + crates.size() + " crates.");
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
                    getLogger().warning("Invalid reward: " + id + "/" + rid); continue;
                }
                if (rewards.size() >= 54) { getLogger().warning("Reward limit reached for " + id); break; }
                rewards.add(new Reward(rid, custom != null ? custom.clone() : new ItemStack(m, amount), weight));
            }
            double total = rewards.stream().mapToDouble(Reward::weight).sum();
            if (!Double.isFinite(total)) { getLogger().warning("No valid reward pool: " + id); continue; }
            crates.put(id, new Crate(id, color(c.getString("display", id)), List.copyOf(rewards)));
        }
        ConfigurationSection bs = getConfig().getConfigurationSection("bindings");
        if (bs != null) for (String b : bs.getKeys(false)) {
            String id = bs.getString(b);
            if (id != null && crates.containsKey(id)) bindings.put(b, id);
        }
    }
    String color(String s) { return ChatColor.translateAlternateColorCodes('&', s); }
    void msg(CommandSender s, String m) { s.sendMessage(color("&6[KongCrates] &r" + m)); }
    String blockId(Block b) { return b.getWorld().getUID()+"_"+b.getX()+"_"+b.getY()+"_"+b.getZ(); }
    ItemStack key(Crate c, int amount) {
        ItemStack template = getConfig().getItemStack("crates."+c.id()+".key-template");
        ItemStack i = template == null || template.getType().isAir() ? new ItemStack(Material.TRIPWIRE_HOOK) : template.clone();
        i.setAmount(amount);
        ItemMeta m = i.getItemMeta();
        m.setDisplayName(color(getConfig().getString("crates."+c.id()+".key-name",c.display()+" Key")));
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
        if (c.rewards().isEmpty()) { msg(p,"No rewards configured."); return; }
        Preview h = new Preview();
        h.inventory = Bukkit.createInventory(h, Math.max(9, ((c.rewards().size()+8)/9)*9), c.display());
        double total = c.rewards().stream().mapToDouble(Reward::weight).sum();
        for (Reward r : c.rewards()) {
            ItemStack i = r.item().clone(); ItemMeta m = i.getItemMeta();
            List<String> lore = m.hasLore() ? new ArrayList<>(m.getLore()) : new ArrayList<>();
            lore.add(color("&7Chance: &e"+String.format(Locale.ROOT,"%.2f%%", r.weight()/total*100))); m.setLore(lore);
            i.setItemMeta(m); h.inventory.setItem(h.inventory.firstEmpty(),i);
        }
        p.openInventory(h.inventory);
    }
    void testRoll(Player p, Crate c) {
        if (!p.hasPermission("kongcrates.admin") || c.rewards().isEmpty()) { msg(p,"No rewards configured or permission denied."); return; }
        Reward r = roll(c); msg(p,"&bTest only: "+r.item().getAmount()+" x "+r.item().getType().name()+" (no items granted)");
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }
    private Reward roll(Crate c) {
        double total=c.rewards().stream().mapToDouble(Reward::weight).sum();
        double value=ThreadLocalRandom.current().nextDouble(total);
        for(Reward r:c.rewards()){value-=r.weight();if(value<0)return r;}
        return c.rewards().get(c.rewards().size()-1);
    }
    private void open(Player p, Crate c) {
        if (!p.hasPermission("kongcrates.use")) { msg(p,"No permission."); return; }
        if (c.rewards().isEmpty()) { msg(p,"No rewards configured."); return; }
        if (!opening.add(p.getUniqueId())) return;
        try {
            int slot = -1;
            for (int i=0;i<36;i++) if (matches(p.getInventory().getItem(i), c)) { slot=i; break; }
            if (slot < 0) { msg(p,"&cYou need a matching key."); return; }
            Reward selected = roll(c);
            ItemStack k = p.getInventory().getItem(slot);
            if (k.getAmount()==1) p.getInventory().setItem(slot, null);
            else { k.setAmount(k.getAmount()-1); p.getInventory().setItem(slot,k); }
            give(p, selected.item());
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0,1,0), 20, .4,.5,.4);
            msg(p,"&aWon "+selected.item().getAmount()+" x "+selected.item().getType().name());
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
        if (e.getAction()==Action.LEFT_CLICK_BLOCK) preview(e.getPlayer(),c); else open(e.getPlayer(),c);
    }
    @EventHandler(ignoreCancelled=true) public void protect(BlockBreakEvent e) {
        if (bindings.containsKey(blockId(e.getBlock()))) { e.setCancelled(true); msg(e.getPlayer(),"Unbind the crate first."); }
    }
    @EventHandler(ignoreCancelled=true) public void explode(org.bukkit.event.entity.EntityExplodeEvent e) { e.blockList().removeIf(b -> bindings.containsKey(blockId(b))); }
    @EventHandler(ignoreCancelled=true) public void explode(BlockExplodeEvent e) { e.blockList().removeIf(b -> bindings.containsKey(blockId(b))); }
    @EventHandler public void click(InventoryClickEvent e) { if (e.getView().getTopInventory().getHolder() instanceof Preview) e.setCancelled(true); }
    @EventHandler public void drag(InventoryDragEvent e) { if (e.getView().getTopInventory().getHolder() instanceof Preview) e.setCancelled(true); }
    @Override public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length==0) { msg(s,"/kc list | preview <id> | open <id>"); if(s.hasPermission("kongcrates.admin")) msg(s,"/kc editor | create <id> | bind <id> | unbind | give <player> <id> [amount] | reload"); return true; }
        String sub=a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("list")) { msg(s,String.join(", ",crates.keySet())); return true; }
        if (sub.equals("preview") || sub.equals("open")) {
            if (!(s instanceof Player p) || !s.hasPermission("kongcrates.use")) { msg(s,"Player permission required."); return true; }
            Crate c=a.length==2?crates.get(a[1]):null;
            if(c==null) { msg(s,"Unknown crate."); return true; }
            if(sub.equals("preview")) preview(p,c); else open(p,c); return true;
        }
        if (!s.hasPermission("kongcrates.admin")) { msg(s,"No permission."); return true; }
        switch(sub) {
            case "rename", "keyname" -> {
                if(a.length<3 || !crates.containsKey(a[1])) { msg(s,"Use /kc "+sub+" <id> <name>"); break; }
                String name=String.join(" ",Arrays.copyOfRange(a,2,a.length));
                if(name.length()>100) { msg(s,"Name too long."); break; }
                getConfig().set("crates."+a[1]+(sub.equals("rename")?".display":".key-name"),name); saveConfig(); loadCrates(); msg(s,"Updated name.");
            }
            case "editor" -> { if (s instanceof Player p) editor.list(p,0); else msg(s,"Players only."); }
            case "reload" -> { reloadConfig(); loadCrates(); msg(s,"Reloaded."); }
            case "create" -> {
                if(a.length!=2 || !a[1].matches("[a-z0-9_-]{1,32}") || getConfig().contains("crates."+a[1])) { msg(s,"Use a unique lowercase ID."); break; }
                String p="crates."+a[1]; getConfig().set(p+".display","&a"+a[1]); getConfig().set(p+".rewards.diamond.item","DIAMOND"); getConfig().set(p+".rewards.diamond.amount",1); getConfig().set(p+".rewards.diamond.weight",1); saveConfig(); loadCrates(); msg(s,"Created "+a[1]);
            }
            case "bind", "unbind" -> {
                if (!(s instanceof Player p)) { msg(s,"Players only."); break; }
                Block b=p.getTargetBlockExact(6);
                if(b==null) { msg(s,"Look at a block within 6 blocks."); break; }
                String loc=blockId(b);
                if(sub.equals("bind")) {
                    if(a.length!=2 || !crates.containsKey(a[1])) { msg(s,"Unknown crate."); break; }
                    getConfig().set("bindings."+loc,a[1]);
                } else getConfig().set("bindings."+loc,null);
                saveConfig(); loadCrates(); msg(s,"Updated block binding.");
            }
            case "give" -> {
                if(a.length<3 || a.length>4) { msg(s,"/kc give <player> <id> [amount]"); break; }
                Player p=Bukkit.getPlayerExact(a[1]); Crate c=crates.get(a[2]); int n=1;
                try { if(a.length==4) n=Integer.parseInt(a[3]); } catch(NumberFormatException ex) { n=0; }
                if(p==null || c==null || n<1 || n>2304) { msg(s,"Invalid player, crate or amount (1-2304)."); break; }
                int count=n; while(n>0) { int batch=Math.min(key(c,1).getMaxStackSize(),n); give(p,key(c,batch)); n-=batch; }
                msg(s,"Gave "+count+" keys to "+p.getName());
            }
            default -> msg(s,"Unknown command. Use /kc.");
        }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] a) {
        List<String> options=new ArrayList<>();
        if(a.length==1) { options.addAll(List.of("list","preview","open")); if(s.hasPermission("kongcrates.admin")) options.addAll(List.of("editor","rename","keyname","create","bind","unbind","give","reload")); }
        else if(a.length==2 && (a[0].equals("open") || a[0].equals("preview") || (a[0].equals("bind") && s.hasPermission("kongcrates.admin")))) options.addAll(crates.keySet());
        else if(s.hasPermission("kongcrates.admin") && a[0].equals("give")) { if(a.length==2) Bukkit.getOnlinePlayers().forEach(p->options.add(p.getName())); else if(a.length==3) options.addAll(crates.keySet()); }
        if(a.length==0) return List.of();
        String prefix=a[a.length-1].toLowerCase(Locale.ROOT); return options.stream().filter(x->x.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
