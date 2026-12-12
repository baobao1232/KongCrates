package vn.kongcrates;

import java.util.*;
import org.bukkit.*;

final class CrateEffects {
    static final List<String> THEMES=List.of("galaxy","gold","rainbow","dark","ice","nature","phoenix");
    static final int[][] COLORS={{0x7639dc,0xb65cf2,0x438cff,0x65e8f5},{0xffb300,0xffdc65,0xffefb0,0xff7924},{0xff4545,0xff9f43,0xffe345,0x54de75,0x4d9eff,0xb364f4},{0x34204d,0x7630a8,0xc14bea,0xef426f},{0x367fca,0x72caff,0xb1efff,0xffffff},{0x288c42,0x62cd57,0xc6ed71,0xf6d96b},{0xe32b25,0xff6425,0xffb52c,0xfff08b}};
    static String label(String t){return switch(t){case "gold"->"Hoàng kim";case "rainbow"->"Cầu vồng";case "dark"->"Hắc ám";case "ice"->"Băng giá";case "nature"->"Thiên nhiên";case "phoenix"->"Phượng hoàng";default->"Thiên hà";};}
    static String theme(KongCrates p,String id){String t=p.getConfig().getString("crates."+id+".effects.theme","galaxy");return THEMES.contains(t)?t:"galaxy";}
    static int density(KongCrates p,String id){return Math.max(0,Math.min(3,p.getConfig().getInt("crates."+id+".effects.density",2)));}
    static Color gradient(String theme,double phase){
        int[] palette=COLORS[Math.max(0,THEMES.indexOf(theme))];double f=(phase-Math.floor(phase))*palette.length;
        int i=(int)f,a=palette[i],b=palette[(i+1)%palette.length];double t=f-i;
        return Color.fromRGB(mix(a>>16&255,b>>16&255,t),mix(a>>8&255,b>>8&255,t),mix(a&255,b&255,t));
    }
    private static int mix(int a,int b,double t){return (int)Math.round(a+(b-a)*t);}
    static void point(Location at,String theme,double phase,float size){
        at.getWorld().spawnParticle(Particle.DUST,at,1,0,0,0,0,new Particle.DustOptions(gradient(theme,phase),size));
    }
    static void frame(Location center,Location item,String theme,int density,int tick,boolean reveal,String rarity){
        if(density==0)return;
        String chosen=reveal?switch(rarity){case "legendary"->"gold";case "mythic"->"phoenix";case "epic"->"dark";case "rare"->"ice";default->theme;}:theme;
        int n=density*6;
        double radius=reveal?.65+((tick-72)%24)/24.0*1.4:1.15;
        for(int i=0;i<n;i++){
            double a=i*2*Math.PI/n+tick*.055;
            point(center.clone().add(Math.cos(a)*radius,-.3+ (reveal?.3:0),Math.sin(a)*radius),chosen,i/(double)n+tick*.012,.8f);
            if(i%2==0){double h=i/(double)n*1.6;point(item.clone().add(Math.cos(a*2)*.55,h-.8,Math.sin(a*2)*.55),chosen,i/(double)n+tick*.018,.65f);}
        }
    }
    static void sound(KongCrates p,String id,String key,Location at,Sound fallback,float volume,float pitch){
        String value=p.getConfig().getString("crates."+id+".effects."+key,fallback.name());
        if(value.equalsIgnoreCase("none"))return;
        try{at.getWorld().playSound(at,Sound.valueOf(value.toUpperCase(Locale.ROOT)),volume,pitch);}catch(IllegalArgumentException ex){at.getWorld().playSound(at,fallback,volume,pitch);}
    }
}
