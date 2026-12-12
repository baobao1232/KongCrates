package vn.kongcrates;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.configuration.ConfigurationSection;

final class CrateEditor implements Listener {
    private final KongCrates plugin;
    CrateEditor(KongCrates plugin) { this.plugin = plugin; }
    private static final class Menu implements InventoryHolder {
        Inventory inventory;
        final Map<Integer,Runnable> actions = new HashMap<>();
        String addTo;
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
        List<String> ids = new ArrayList<>(plugin.crates.keySet());
        int current=Math.max(0,Math.min(page,Math.max(0,(ids.size()-1)/45)));
        Menu m=menu("&8KongCrates | Crates");
        for(int j=current*45;j<Math.min(ids.size(),current*45+45);j++) {
            String id=ids.get(j);
            button(m,j%45,Material.CHEST,plugin.crates.get(id).display(),()->detail(p,id),"&7ID: "+id,"&eClick to edit");
        }
        button(m,45,Material.ARROW,"&ePrevious",()->list(p,current-1));
        button(m,49,Material.EMERALD,"&aCreate crate",()->{
            String id=newId("crate_"); plugin.getConfig().set(path(id)+".display","&a"+id);
            plugin.getConfig().createSection(path(id)+".rewards"); save(); detail(p,id);
        });
        button(m,53,Material.ARROW,"&eNext",()->list(p,current+1));
        p.openInventory(m.inventory);
    }
    private void detail(Player p,String id) {
        if(!exists(id)) {list(p,0);return;}
        Menu m=menu("&8Edit | "+id);
        button(m,10,Material.CHEST,"&aRewards",()->rewards(p,id,0),"&7Add, remove or edit rewards");
        button(m,12,Material.TRIPWIRE_HOOK,"&eGive key",()->{if(exists(id)) plugin.give(p,plugin.key(plugin.crates.get(id),1));});
        button(m,14,Material.ENDER_EYE,"&bPreview",()->{if(exists(id)) plugin.preview(p,plugin.crates.get(id));});
        button(m,16,Material.PAPER,"&bRename",()->{p.closeInventory(); plugin.msg(p,"Use /kc rename "+id+" <display name>");});
        button(m,28,Material.WRITABLE_BOOK,"&eDuplicate",()->{
            if(!exists(id)) return;
            String copy=newId("copy_");
            ConfigurationSection src=plugin.getConfig().getConfigurationSection(path(id));
            if(src==null)return;
            ConfigurationSection dst=plugin.getConfig().createSection(path(copy));
            for(String k:src.getKeys(true)) if(!src.isConfigurationSection(k)) dst.set(k,src.get(k) instanceof ItemStack i?i.clone():src.get(k));
            save(); detail(p,copy);
        });
        button(m,30,Material.REDSTONE_BLOCK,"&cDelete crate",()->confirm(p,id));
        button(m,32,Material.COMPASS,"&eBind location",()->{p.closeInventory();plugin.msg(p,"Look at a block and use /kc bind "+id);});
        button(m,34,Material.NAME_TAG,"&eKey settings",()->{p.closeInventory();plugin.msg(p,"Use /kc keyname "+id+" <name>");});
        button(m,49,Material.ARROW,"&eBack",()->list(p,0));
        p.openInventory(m.inventory);
    }
    private void confirm(Player p,String id) {
        Menu m=menu("&4Delete | "+id);
        button(m,20,Material.RED_WOOL,"&cConfirm deletion",()->{
            if(exists(id)) {
                plugin.getConfig().set(path(id),null);
                for(var entry:new HashMap<>(plugin.bindings).entrySet()) if(entry.getValue().equals(id)) plugin.getConfig().set("bindings."+entry.getKey(),null);
                save();
            }
            list(p,0);
        });
        button(m,24,Material.GREEN_WOOL,"&aCancel",()->detail(p,id)); p.openInventory(m.inventory);
    }
    private void rewards(Player p,String id,int page) {
        if(!exists(id)){list(p,0);return;}
        var rs=plugin.crates.get(id).rewards();
        int current=Math.max(0,Math.min(page,Math.max(0,(rs.size()-1)/45)));
        Menu m=menu("&8Rewards | "+id); m.addTo=id;
        double total=rs.stream().mapToDouble(KongCrates.Reward::weight).sum();
        for(int j=current*45;j<Math.min(rs.size(),current*45+45);j++) {
            var r=rs.get(j); ItemStack i=r.item().clone(); ItemMeta meta=i.getItemMeta();
            List<String> lore=meta.hasLore()?new ArrayList<>(meta.getLore()):new ArrayList<>();
            lore.add(plugin.color("&7Weight: "+r.weight()));
            lore.add(plugin.color("&eChance: "+String.format(Locale.ROOT,"%.2f%%",r.weight()/total*100)));
            lore.add(plugin.color("&bClick to edit")); meta.setLore(lore); i.setItemMeta(meta);
            m.inventory.setItem(j%45,i); m.actions.put(j%45,()->reward(p,id,r.id()));
        }
        button(m,45,Material.ARROW,"&ePrevious",()->rewards(p,id,current-1));
        button(m,48,Material.BOOK,"&aAdd reward",()->plugin.msg(p,"Click an item in your own inventory to copy it."),"&7Click an item in your inventory");
        button(m,49,Material.ARROW,"&eBack",()->detail(p,id));
        button(m,53,Material.ARROW,"&eNext",()->rewards(p,id,current+1)); p.openInventory(m.inventory);
    }
    private void reward(Player p,String id,String rid) {
        if(!exists(id)){list(p,0);return;}
        var r=plugin.crates.get(id).rewards().stream().filter(x->x.id().equals(rid)).findFirst().orElse(null);
        if(r==null){rewards(p,id,0);return;}
        String base=path(id)+".rewards."+rid;
        Menu m=menu("&8Reward settings"); m.inventory.setItem(13,r.item().clone());
        int[] steps={-10,-1,1,10}; int[] slots={19,20,24,25};
        for(int j=0;j<steps.length;j++){int d=steps[j];button(m,slots[j],d<0?Material.RED_DYE:Material.LIME_DYE,"&eWeight "+(d>0?"+":"")+d,()->{
            if(!plugin.getConfig().contains(base))return;
            double old=plugin.getConfig().getDouble(base+".weight");
            plugin.getConfig().set(base+".weight",Math.max(0.01,Math.min(1000000,old+d))); save();reward(p,id,rid);
        });}
        button(m,22,Material.PAPER,"&eWeight: "+r.weight(),()->{});
        for(int d:new int[]{-1,1}) button(m,d<0?29:33,Material.HOPPER,"&eAmount "+(d>0?"+1":"-1"),()->{
            if(!exists(id))return;
            var live=plugin.crates.get(id).rewards().stream().filter(x->x.id().equals(rid)).findFirst().orElse(null);if(live==null)return;
            ItemStack i=live.item().clone();i.setAmount(Math.max(1,Math.min(i.getMaxStackSize(),i.getAmount()+d)));
            plugin.getConfig().set(base+".stack",i);save();reward(p,id,rid);
        });
        button(m,40,Material.BARRIER,"&cRemove reward",()->{plugin.getConfig().set(base,null);save();rewards(p,id,0);});
        button(m,49,Material.ARROW,"&eBack",()->rewards(p,id,0));p.openInventory(m.inventory);
    }
    @EventHandler public void click(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;
        e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p)||!p.hasPermission("kongcrates.admin"))return;
        if(e.getClick()!=ClickType.LEFT && e.getClick()!=ClickType.RIGHT)return;
        int slot=e.getRawSlot();
        if(slot<0)return;
        if(slot>=m.inventory.getSize()) {
            if(m.addTo==null || !exists(m.addTo))return;
            ItemStack item=e.getCurrentItem();
            if(item==null||item.getType().isAir()||item.getAmount()<1||item.getAmount()>item.getMaxStackSize())return;
            ItemStack copy=item.clone();
            Bukkit.getScheduler().runTask(plugin,()->{
                if(!p.isOnline()||!p.hasPermission("kongcrates.admin")||p.getOpenInventory().getTopInventory().getHolder()!=m||!exists(m.addTo))return;
                if(plugin.crates.get(m.addTo).rewards().size()>=54){plugin.msg(p,"Maximum 54 rewards.");return;}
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
