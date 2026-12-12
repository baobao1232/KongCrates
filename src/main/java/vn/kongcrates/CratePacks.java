package vn.kongcrates;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.HexFormat;
import java.util.zip.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerJoinEvent;

final class CratePacks implements Listener {
    private final KongCrates plugin;
    CratePacks(KongCrates plugin){this.plugin=plugin;}
    void export(){
        try{
            Path dir=plugin.getDataFolder().toPath().resolve("resourcepacks");Files.createDirectories(dir);
            write(dir.resolve("KongCrates-1.21-1.21.3.zip"),false);
            write(dir.resolve("KongCrates-1.21.4.zip"),true);
        }catch(IOException ex){plugin.getLogger().warning("Không xuất được resource pack: "+ex.getMessage());}
    }
    private void entry(ZipOutputStream zip,String path,String json)throws IOException{
        zip.putNextEntry(new ZipEntry(path));zip.write(json.getBytes(StandardCharsets.UTF_8));zip.closeEntry();
    }
    private void write(Path file,boolean modern)throws IOException{
        try(var zip=new ZipOutputStream(Files.newOutputStream(file))){
            entry(zip,"pack.mcmeta",modern?"{\"pack\":{\"pack_format\":46,\"description\":\"KongCrates - Model mẫu\"}}":"{\"pack\":{\"pack_format\":34,\"supported_formats\":[34,42],\"description\":\"KongCrates - Model mẫu\"}}");
            String model="{\"textures\":{\"wood\":\"minecraft:block/dark_oak_planks\",\"gold\":\"minecraft:block/gold_block\",\"particle\":\"minecraft:block/dark_oak_planks\"},\"elements\":[";
            model+=cube(1,0,2,15,8,14,"wood")+","+cube(0,8,1,16,12,15,"wood")+","+cube(1,0,1,3,12,15,"gold")+","+cube(13,0,1,15,12,15,"gold")+","+cube(7,5,0,9,10,2,"gold")+"],\"display\":{\"fixed\":{\"rotation\":[0,0,0],\"translation\":[0,0,0],\"scale\":[1,1,1]}}}";
            entry(zip,"assets/kongcrates/models/item/crate.json",model);
            if(modern)entry(zip,"assets/minecraft/items/paper.json","{\"model\":{\"type\":\"minecraft:range_dispatch\",\"property\":\"minecraft:custom_model_data\",\"index\":0,\"fallback\":{\"type\":\"minecraft:model\",\"model\":\"minecraft:item/paper\"},\"entries\":[{\"threshold\":735001,\"model\":{\"type\":\"minecraft:model\",\"model\":\"kongcrates:item/crate\"}},{\"threshold\":735002,\"model\":{\"type\":\"minecraft:model\",\"model\":\"minecraft:item/paper\"}}]}}");
            else entry(zip,"assets/minecraft/models/item/paper.json","{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"minecraft:item/paper\"},\"overrides\":[{\"predicate\":{\"custom_model_data\":735001},\"model\":\"kongcrates:item/crate\"},{\"predicate\":{\"custom_model_data\":735002},\"model\":\"minecraft:item/paper_base\"}]}");
            if(!modern)entry(zip,"assets/minecraft/models/item/paper_base.json","{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"minecraft:item/paper\"}}");
        }
    }
    private String cube(int x,int y,int z,int X,int Y,int Z,String tex){
        StringBuilder b=new StringBuilder("{\"from\":["+x+","+y+","+z+"],\"to\":["+X+","+Y+","+Z+"],\"faces\":{");
        boolean first=true;for(String face:new String[]{"north","south","east","west","up","down"}){if(!first)b.append(',');first=false;b.append("\"").append(face).append("\":{\"texture\":\"#").append(tex).append("\"}");}
        return b.append("}}").toString();
    }
    void send(Player p){
        String url=plugin.getConfig().getString("resource-pack.url","").trim();
        if(!url.startsWith("https://")&&!url.startsWith("http://")){plugin.msg(p,"Chưa cấu hình URL resource pack.");return;}
        String sha=plugin.getConfig().getString("resource-pack.sha1","").trim();
        try{
            if(!sha.matches("[a-fA-F0-9]{40}")){plugin.msg(p,"Cần SHA-1 gồm 40 ký tự hex của file ZIP.");return;}
            p.setResourcePack(url,HexFormat.of().parseHex(sha),"Resource pack KongCrates",plugin.getConfig().getBoolean("resource-pack.required",false));
        }catch(IllegalArgumentException ex){plugin.msg(p,"Cấu hình resource pack không hợp lệ.");}
    }
    @EventHandler public void join(PlayerJoinEvent e){if(plugin.getConfig().getBoolean("resource-pack.auto-send",false))org.bukkit.Bukkit.getScheduler().runTaskLater(plugin,()->{if(e.getPlayer().isOnline())send(e.getPlayer());},40L);}
}
