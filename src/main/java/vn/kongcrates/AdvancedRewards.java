package vn.kongcrates;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredServiceProvider;
import net.kyori.adventure.text.format.NamedTextColor;

final class AdvancedRewards {
    static final List<String> RARITIES=List.of("common","rare","epic","legendary","mythic");
    static String rarity(String s){return switch(s){case "rare"->"Hiếm";case "epic"->"Sử thi";case "legendary"->"Huyền thoại";case "mythic"->"Thần thoại";default->"Thường";};}
    static NamedTextColor color(String s){return switch(s){case "rare"->NamedTextColor.AQUA;case "epic"->NamedTextColor.LIGHT_PURPLE;case "legendary"->NamedTextColor.GOLD;case "mythic"->NamedTextColor.RED;default->NamedTextColor.WHITE;};}
    private final KongCrates plugin;
    AdvancedRewards(KongCrates plugin){this.plugin=plugin;}
    Object economy(){
        try{
            Class<?> api=Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> registration=Bukkit.getServicesManager().getRegistration(api);
            return registration==null?null:registration.getProvider();
        }catch(ReflectiveOperationException|LinkageError ex){return null;}
    }
    boolean deposit(Player p,double amount){
        try{
            Object provider=economy();if(provider==null)return false;
            Class<?> api=Class.forName("net.milkbowl.vault.economy.Economy");
            Object response=api.getMethod("depositPlayer",OfflinePlayer.class,double.class).invoke(provider,p,amount);
            return Boolean.TRUE.equals(response.getClass().getMethod("transactionSuccess").invoke(response));
        }catch(ReflectiveOperationException|LinkageError ex){plugin.getLogger().warning("Vault: "+ex.getMessage());return false;}
    }
    boolean ready(KongCrates.Reward r){return r.money()<=0||economy()!=null;}
    boolean deliver(Player p,KongCrates.Reward r){
        if(r.money()>0&&!deposit(p,r.money()))return false;
        if(r.giveIcon())plugin.give(p,r.item());
        for(ItemStack item:r.extras())plugin.give(p,item);
        for(String command:r.commands()){
            String line=command.replace("{player}",p.getName()).replace("{uuid}",p.getUniqueId().toString());
            if(line.startsWith("/"))line=line.substring(1);
            try{if(!Bukkit.dispatchCommand(Bukkit.getConsoleSender(),line))plugin.getLogger().warning("Lệnh thưởng không thành công: "+line);}catch(RuntimeException ex){plugin.getLogger().warning("Lỗi lệnh thưởng: "+ex.getMessage());}
        }
        return true;
    }
}
