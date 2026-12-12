package vn.kongcrates;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.Bukkit;

final class CratePlaceholders extends PlaceholderExpansion {
    private final KongCrates plugin;
    CratePlaceholders(KongCrates plugin){this.plugin=plugin;}
    @Override public String getIdentifier(){return "kongcrates";}
    @Override public String getAuthor(){return "GameLifeStudio";}
    @Override public String getVersion(){return plugin.getDescription().getVersion();}
    @Override public boolean persist(){return true;}
    @Override public String onRequest(OfflinePlayer player,String params){
        if(player==null)return "";
        // Bukkit inventories and the shared JDBC connection are main-thread only.
        if(!Bukkit.isPrimaryThread())return "";
        int split=params.indexOf('_');if(split<0)return null;
        String type=params.substring(0,split),id=params.substring(split+1);
        var crate=plugin.crates.get(id);if(crate==null)return "";
        Player p=player.getPlayer();
        try{
            return switch(type){
                case "keys" -> plugin.virtual(id)?Long.toString(plugin.virtualKeys.count(player.getUniqueId(),id)):p==null?"":Long.toString(plugin.keyCount(p,crate));
                case "opens" -> Long.toString(plugin.virtualKeys.opens(player.getUniqueId(),id));
                case "pity" -> Long.toString(plugin.virtualKeys.streak(player.getUniqueId(),id));
                default -> null;
            };
        }catch(Exception ex){return "";}
    }
}
