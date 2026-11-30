package devicedb;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class DeviceDao {
    private static final String URL =
        "jdbc:mysql://localhost:3306/device_db?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf-8";
    private static final String USER = "root";
    private static final String PASSWORD = "";

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException(e);
        }
    }

    boolean exists(long id) throws SQLException {
        String sql = "SELECT COUNT(*) FROM device WHERE id = ?";
        try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        }
    }

    String findNameById(long id) throws SQLException {
        String sql = "SELECT name FROM device WHERE id = ?";
        try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("name");
                }
                return null;
            }
        }
    }

    List<String> listAll() throws SQLException {
        String sql = "SELECT name FROM device ORDER BY id";
        List<String> names = new ArrayList<>();
        try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD);
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                names.add(rs.getString("name"));
            }
        }
        return names;
    }

    int updateStatus(long id, String status) throws SQLException {
        String sql = "UPDATE device SET status = ? WHERE id = ?";
        try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setLong(2, id);
            return ps.executeUpdate();
        }
    }

    public static void main(String[] args) throws SQLException {
        DeviceDao dao = new DeviceDao();
        System.out.println("exists(1) = " + dao.exists(1));
        System.out.println("exists(9) = " + dao.exists(9));
        System.out.println("findNameById(1) = " + dao.findNameById(1));
        System.out.println("listAll() = " + dao.listAll());
        int rows = dao.updateStatus(2, "维修中");
        System.out.println("updateStatus(2, 维修中) 影响行数 = " + rows);
        System.out.println("findNameById(2) 状态已改，但 name 不变 = " + dao.findNameById(2));
    }
}
