package vn.kongcrates;

import java.sql.*;
import java.util.*;
import java.nio.file.Files;

final class VirtualKeys implements AutoCloseable {
    private final KongCrates plugin;
    private Connection db;
    private boolean mysql;
    private final Map<String,Long> cacheTimes=new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String,Long> cached=new java.util.concurrent.ConcurrentHashMap<>();
    private final Set<String> pending=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile boolean closed;
    private java.util.concurrent.ExecutorService reader;
    long cachedCount(UUID player,String crate){String key=player+"/"+crate;Long value=cached.get(key);if(value!=null&&System.currentTimeMillis()-cacheTimes.getOrDefault(key,0L)<5000)return value;if(!closed&&reader!=null&&pending.add(key)){try{reader.execute(()->{try{synchronized(this){if(!closed){cached.put(key,count(player,crate));cacheTimes.put(key,System.currentTimeMillis());}}}catch(Exception ignored){}finally{pending.remove(key);}});}catch(java.util.concurrent.RejectedExecutionException ex){pending.remove(key);}}return value==null?-1:value;}
    void forget(UUID player){String prefix=player+"/";cached.keySet().removeIf(k->k.startsWith(prefix));cacheTimes.keySet().removeIf(k->k.startsWith(prefix));}
    VirtualKeys(KongCrates plugin){this.plugin=plugin;}
    synchronized void start() throws Exception {
        Files.createDirectories(plugin.getDataFolder().toPath());
        var c=plugin.getConfig();
        mysql=c.getString("database.type","sqlite").equalsIgnoreCase("mysql");
        if(mysql){
            Class.forName("com.mysql.cj.jdbc.Driver");
            db=DriverManager.getConnection(c.getString("database.url","jdbc:mysql://localhost:3306/kongcrates"),c.getString("database.user","root"),c.getString("database.password",""));
        }else{
            Class.forName("org.sqlite.JDBC");
            db=DriverManager.getConnection("jdbc:sqlite:"+plugin.getDataFolder().toPath().resolve("keys.db").toAbsolutePath());
            try(Statement s=db.createStatement()){s.execute("PRAGMA busy_timeout=3000");}
        }
        try(Statement s=db.createStatement()){s.executeUpdate("CREATE TABLE IF NOT EXISTS kc_keys (player VARCHAR(36) NOT NULL, crate VARCHAR(32) NOT NULL, balance BIGINT NOT NULL, PRIMARY KEY(player,crate))");s.executeUpdate("CREATE TABLE IF NOT EXISTS kc_opens (player VARCHAR(36) NOT NULL, crate VARCHAR(32) NOT NULL, total BIGINT NOT NULL, streak BIGINT NOT NULL, PRIMARY KEY(player,crate))");s.executeUpdate("CREATE TABLE IF NOT EXISTS kc_audit (id "+(mysql?"BIGINT AUTO_INCREMENT PRIMARY KEY":"INTEGER PRIMARY KEY AUTOINCREMENT")+", ts BIGINT NOT NULL, player VARCHAR(36) NOT NULL, actor VARCHAR(100) NOT NULL, crate VARCHAR(32) NOT NULL, kind VARCHAR(24) NOT NULL, delta BIGINT NOT NULL, reward VARCHAR(64) NOT NULL, detail VARCHAR(512) NOT NULL)");}
        for(String[] index:new String[][]{{"kc_audit_player","player,id"},{"kc_audit_crate","crate,kind,id"}}){
            try(Statement st=db.createStatement()){st.executeUpdate("CREATE INDEX "+(mysql?"":"IF NOT EXISTS ")+index[0]+" ON kc_audit("+index[1]+")");}catch(SQLException ex){if(!mysql||ex.getErrorCode()!=1061)plugin.getLogger().warning("Không tạo được index: "+ex.getMessage());}
        }
        reader=java.util.concurrent.Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"KongCrates-key-reader");t.setDaemon(true);return t;});
    }
    synchronized long count(UUID player,String crate)throws SQLException{
        try(PreparedStatement s=db.prepareStatement("SELECT balance FROM kc_keys WHERE player=? AND crate=?")){
            s.setString(1,player.toString());s.setString(2,crate);
            try(ResultSet rs=s.executeQuery()){return rs.next()?rs.getLong(1):0;}
        }
    }
    synchronized boolean change(UUID player,String crate,long delta,String actor,String kind)throws SQLException{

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
            db.commit();if(n==1){cached.remove(player+"/"+crate);cacheTimes.remove(player+"/"+crate);}return n==1;
        }catch(SQLException ex){db.rollback();throw ex;}finally{db.setAutoCommit(true);}
    }
    synchronized long opens(UUID player,String crate)throws SQLException{return stat(player,crate,"total");}
    synchronized long streak(UUID player,String crate)throws SQLException{return stat(player,crate,"streak");}
    private long stat(UUID player,String crate,String column)throws SQLException{
        try(PreparedStatement s=db.prepareStatement("SELECT "+column+" FROM kc_opens WHERE player=? AND crate=?")){
            s.setString(1,player.toString());s.setString(2,crate);try(ResultSet rs=s.executeQuery()){return rs.next()?rs.getLong(1):0;}
        }
    }
    synchronized long record(UUID player,String crate,boolean rare,String reward,String detail)throws SQLException{
        db.setAutoCommit(false);
        try{
            try(PreparedStatement s=db.prepareStatement(mysql?"INSERT IGNORE INTO kc_opens(player,crate,total,streak) VALUES(?,?,0,0)":"INSERT OR IGNORE INTO kc_opens(player,crate,total,streak) VALUES(?,?,0,0)")){s.setString(1,player.toString());s.setString(2,crate);s.executeUpdate();}
            try(PreparedStatement s=db.prepareStatement("UPDATE kc_opens SET total=total+1, streak="+(rare?"0":"streak+1")+" WHERE player=? AND crate=?")){s.setString(1,player.toString());s.setString(2,crate);s.executeUpdate();}
            long n=opens(player,crate);audit(player,player.toString(),crate,"OPEN",0,reward,detail);db.commit();return n;
        }catch(SQLException ex){db.rollback();throw ex;}finally{db.setAutoCommit(true);}
    }
    record Audit(long id,long time,String player,String actor,String crate,String kind,long delta,String reward,String detail){}
    record Win(String reward,long count){}
    synchronized void audit(UUID player,String actor,String crate,String kind,long delta,String reward,String detail)throws SQLException{
        try(PreparedStatement s=db.prepareStatement("INSERT INTO kc_audit(ts,player,actor,crate,kind,delta,reward,detail) VALUES(?,?,?,?,?,?,?,?)")){
            s.setLong(1,System.currentTimeMillis());s.setString(2,player.toString());s.setString(3,cut(actor,100));s.setString(4,crate);s.setString(5,kind);s.setLong(6,delta);s.setString(7,cut(reward,64));s.setString(8,cut(detail,512));s.executeUpdate();
        }
    }
    private String cut(String s,int n){return s.length()>n?s.substring(0,n):s;}
    synchronized List<Audit> history(String player,String crate,String kind,long before)throws SQLException{
        String sql="SELECT id,ts,player,actor,crate,kind,delta,reward,detail FROM kc_audit WHERE id<?"+(player==null?"":" AND player=?")+(crate==null?"":" AND crate=?")+(kind==null?"":kind.equals("KEY")?" AND kind<>'OPEN'":" AND kind=?")+" ORDER BY id DESC LIMIT 46";
        try(PreparedStatement s=db.prepareStatement(sql)){
            int i=1;s.setLong(i++,before);if(player!=null)s.setString(i++,player);if(crate!=null)s.setString(i++,crate);if(kind!=null&&!kind.equals("KEY"))s.setString(i++,kind);
            List<Audit> out=new ArrayList<>();try(ResultSet rs=s.executeQuery()){while(rs.next())out.add(new Audit(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getLong(7),rs.getString(8),rs.getString(9)));}return out;
        }
    }
    synchronized List<Win> wins(String crate)throws SQLException{
        try(PreparedStatement s=db.prepareStatement("SELECT reward,COUNT(*) FROM kc_audit WHERE crate=? AND kind='OPEN' GROUP BY reward ORDER BY COUNT(*) DESC")){
            s.setString(1,crate);List<Win> out=new ArrayList<>();try(ResultSet rs=s.executeQuery()){while(rs.next())out.add(new Win(rs.getString(1),rs.getLong(2)));}return out;
        }
    }
    synchronized void backup(java.nio.file.Path target)throws Exception{
        if(mysql)throw new IllegalStateException("MySQL cần dùng mysqldump.");
        try(Statement st=db.createStatement()){st.execute("VACUUM INTO '"+target.toAbsolutePath().toString().replace("'","''")+"'");}
    }
    public synchronized void close(){closed=true;if(reader!=null)reader.shutdownNow();cached.clear();cacheTimes.clear();pending.clear();if(db!=null)try{db.close();}catch(SQLException ignored){}}
}
