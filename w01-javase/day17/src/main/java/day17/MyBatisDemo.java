package day17;

import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;

public class MyBatisDemo {
    public static void main(String[] args) {
        UnpooledDataSource ds = new UnpooledDataSource(
                "com.mysql.cj.jdbc.Driver",
                "jdbc:mysql://localhost:3306/device_db?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf-8",
                "root",
                "");
        Environment env = new Environment("dev", new JdbcTransactionFactory(), ds);
        Configuration cfg = new Configuration(env);
        cfg.addMapper(DeviceMapper.class);
        SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(cfg);

        try (SqlSession session = factory.openSession()) {
            String name = session.getMapper(DeviceMapper.class).findNameById(1);
            System.out.println("id=1 的设备名：" + name);
        }
    }
}
