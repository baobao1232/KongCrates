package vn.kongcrates;

import java.sql.*;
import java.util.*;
import java.nio.file.Files;

final class VirtualKeys implements AutoCloseable {
    private final KongCrates plugin;
    private Connection db;
    private boolean mysql;
    VirtualKeys(KongCrates plugin){this.plugin=plugin;}
    void start() throws Exception {
        Files.createDirectories(plugin.getDataFolder().toPath());
        var c=plugin.getConfig();
        mysql=c.getString("database.type","sqlite").equalsIgnoreCase("mysql");
        if(mysql){
            Class.forName("com.mysql.cj.jdbc.Driver");
            db=DriverManager.getConnection(c.getString("database.url","jdbc:mysql://localhost:3306/kongcrates"),c.getString("database.user","root"),c.getString("database.password",""));
        }else{
            Class.forName("org.sqlite.JDBC");
            db=DriverManager.getConnection("jdbc:sqlite:"+plugin.getDataFolder().toPath().resolve("keys.db").toAbsolutePath());
        }
        try(Statement s=db.createStatement()){s.executeUpdate("CREATE TABLE IF NOT EXISTS kc_keys (player VARCHAR(36) NOT NULL, crate VARCHAR(32) NOT NULL, balance BIGINT NOT NULL, PRIMARY KEY(player,crate))");s.executeUpdate("CREATE TABLE IF NOT EXISTS kc_opens (player VARCHAR(36) NOT NULL, crate VARCHAR(32) NOT NULL, total BIGINT NOT NULL, streak BIGINT NOT NULL, PRIMARY KEY(player,crate))");s.executeUpdate("CREATE TABLE IF NOT EXISTS kc_audit (id "+(mysql?"BIGINT AUTO_INCREMENT PRIMARY KEY":"INTEGER PRIMARY KEY AUTOINCREMENT")+", ts BIGINT NOT NULL, player VARCHAR(36) NOT NULL, actor VARCHAR(100) NOT NULL, crate VARCHAR(32) NOT NULL, kind VARCHAR(24) NOT NULL, delta BIGINT NOT NULL, reward VARCHAR(64) NOT NULL, detail VARCHAR(512) NOT NULL)");}
    }
    long count(UUID player,String crate)throws SQLException{
        try(PreparedStatement s=db.prepareStatement("SELECT balance FROM kc_keys WHERE player=? AND crate=?")){
            s.setString(1,player.toString());s.setString(2,crate);
            try(ResultSet rs=s.executeQuery()){return rs.next()?rs.getLong(1):0;}
        }
    }
    boolean change(UUID player,String crate,long delta,String actor,String kind)throws SQLException{

        db.setAutoCommit(false);
        try{
            try(PreparedStatement s=db.prepareStatement(mysql?"INSERT IGNORE INTO kc_keys(player,crate,balance) VALUES(?,?,0)":"INSERT OR IGNORE INTO kc_keys(player,crate,balance) VALUES(?,?,0)")){
                s.setString(1,player.toString());s.setString(2,crate);s.executeUpdate();
            }
            int n;
            try(PreparedStatement s=db.prepareStatement("UPDATE kc_keys SET balance=balance+? WHERE player=? AND crate=? AND balance+? BETWEEN 0 AND 1000000000")){
                s.setLong(1,delta);s.setString(2,player.toString());s.setString(3,crate);s.setLong(4,delta);n=s.executeUpdate();
            }
            if(n==1)audit(player,actor,crate,kind,delta,"", "Số dư: "+count(player,crate));
            db.commit();return n==1;
        }catch(SQLException ex){db.rollback();throw ex;}finally{db.setAutoCommit(true);}
    }
    long opens(UUID player,String crate)throws SQLException{return stat(player,crate,"total");}
    long streak(UUID player,String crate)throws SQLException{return stat(player,crate,"streak");}
    private long stat(UUID player,String crate,String column)throws SQLException{
        try(PreparedStatement s=db.prepareStatement("SELECT "+column+" FROM kc_opens WHERE player=? AND crate=?")){
            s.setString(1,player.toString());s.setString(2,crate);try(ResultSet rs=s.executeQuery()){return rs.next()?rs.getLong(1):0;}
        }
    }
    long record(UUID player,String crate,boolean rare,String reward,String detail)throws SQLException{
        db.setAutoCommit(false);
        try{
            try(PreparedStatement s=db.prepareStatement(mysql?"INSERT IGNORE INTO kc_opens(player,crate,total,streak) VALUES(?,?,0,0)":"INSERT OR IGNORE INTO kc_opens(player,crate,total,streak) VALUES(?,?,0,0)")){s.setString(1,player.toString());s.setString(2,crate);s.executeUpdate();}
            try(PreparedStatement s=db.prepareStatement("UPDATE kc_opens SET total=total+1, streak="+(rare?"0":"streak+1")+" WHERE player=? AND crate=?")){s.setString(1,player.toString());s.setString(2,crate);s.executeUpdate();}
            long n=opens(player,crate);audit(player,player.toString(),crate,"OPEN",0,reward,detail);db.commit();return n;
        }catch(SQLException ex){db.rollback();throw ex;}finally{db.setAutoCommit(true);}
    }
    record Audit(long id,long time,String player,String actor,String crate,String kind,long delta,String reward,String detail){}
    record Win(String reward,long count){}
    void audit(UUID player,String actor,String crate,String kind,long delta,String reward,String detail)throws SQLException{
        try(PreparedStatement s=db.prepareStatement("INSERT INTO kc_audit(ts,player,actor,crate,kind,delta,reward,detail) VALUES(?,?,?,?,?,?,?,?)")){
            s.setLong(1,System.currentTimeMillis());s.setString(2,player.toString());s.setString(3,cut(actor,100));s.setString(4,crate);s.setString(5,kind);s.setLong(6,delta);s.setString(7,cut(reward,64));s.setString(8,cut(detail,512));s.executeUpdate();
        }
    }
    private String cut(String s,int n){return s.length()>n?s.substring(0,n):s;}
    List<Audit> history(String player,String crate,String kind,long before)throws SQLException{
        String sql="SELECT id,ts,player,actor,crate,kind,delta,reward,detail FROM kc_audit WHERE id<?"+(player==null?"":" AND player=?")+(crate==null?"":" AND crate=?")+(kind==null?"":kind.equals("KEY")?" AND kind<>'OPEN'":" AND kind=?")+" ORDER BY id DESC LIMIT 46";
        try(PreparedStatement s=db.prepareStatement(sql)){
            int i=1;s.setLong(i++,before);if(player!=null)s.setString(i++,player);if(crate!=null)s.setString(i++,crate);if(kind!=null&&!kind.equals("KEY"))s.setString(i++,kind);
            List<Audit> out=new ArrayList<>();try(ResultSet rs=s.executeQuery()){while(rs.next())out.add(new Audit(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getLong(7),rs.getString(8),rs.getString(9)));}return out;
        }
    }
    List<Win> wins(String crate)throws SQLException{
        try(PreparedStatement s=db.prepareStatement("SELECT reward,COUNT(*) FROM kc_audit WHERE crate=? AND kind='OPEN' GROUP BY reward ORDER BY COUNT(*) DESC")){
            s.setString(1,crate);List<Win> out=new ArrayList<>();try(ResultSet rs=s.executeQuery()){while(rs.next())out.add(new Win(rs.getString(1),rs.getLong(2)));}return out;
        }
    }
    public void close(){if(db!=null)try{db.close();}catch(SQLException ignored){}}
}
