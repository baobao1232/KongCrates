package vn.kongcrates;

import java.sql.*;
import java.util.UUID;
import java.nio.file.Files;

final class VirtualKeys implements AutoCloseable {
    private final KongCrates plugin;
    private Connection db;
    VirtualKeys(KongCrates plugin){this.plugin=plugin;}
    void start() throws Exception {
        Files.createDirectories(plugin.getDataFolder().toPath());
        var c=plugin.getConfig();
        boolean mysql=c.getString("database.type","sqlite").equalsIgnoreCase("mysql");
        if(mysql){
            Class.forName("com.mysql.cj.jdbc.Driver");
            db=DriverManager.getConnection(c.getString("database.url","jdbc:mysql://localhost:3306/kongcrates"),c.getString("database.user","root"),c.getString("database.password",""));
        }else{
            Class.forName("org.sqlite.JDBC");
            db=DriverManager.getConnection("jdbc:sqlite:"+plugin.getDataFolder().toPath().resolve("keys.db").toAbsolutePath());
        }
        try(Statement s=db.createStatement()){s.executeUpdate("CREATE TABLE IF NOT EXISTS kc_keys (player VARCHAR(36) NOT NULL, crate VARCHAR(32) NOT NULL, balance BIGINT NOT NULL, PRIMARY KEY(player,crate))");}
    }
    long count(UUID player,String crate)throws SQLException{
        try(PreparedStatement s=db.prepareStatement("SELECT balance FROM kc_keys WHERE player=? AND crate=?")){
            s.setString(1,player.toString());s.setString(2,crate);
            try(ResultSet rs=s.executeQuery()){return rs.next()?rs.getLong(1):0;}
        }
    }
    boolean change(UUID player,String crate,long delta)throws SQLException{
        boolean mysql=plugin.getConfig().getString("database.type","sqlite").equalsIgnoreCase("mysql");
        db.setAutoCommit(false);
        try{
            try(PreparedStatement s=db.prepareStatement(mysql?"INSERT IGNORE INTO kc_keys(player,crate,balance) VALUES(?,?,0)":"INSERT OR IGNORE INTO kc_keys(player,crate,balance) VALUES(?,?,0)")){
                s.setString(1,player.toString());s.setString(2,crate);s.executeUpdate();
            }
            int n;
            try(PreparedStatement s=db.prepareStatement("UPDATE kc_keys SET balance=balance+? WHERE player=? AND crate=? AND balance+? BETWEEN 0 AND 1000000000")){
                s.setLong(1,delta);s.setString(2,player.toString());s.setString(3,crate);s.setLong(4,delta);n=s.executeUpdate();
            }
            db.commit();return n==1;
        }catch(SQLException ex){db.rollback();throw ex;}finally{db.setAutoCommit(true);}
    }
    public void close(){if(db!=null)try{db.close();}catch(SQLException ignored){}}
}
