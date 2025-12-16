package org.example;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class LeasingDB {
    private static final String DB_URL = "jdbc:sqlite:leasing_bot.db";

    public static void initializeDatabase() {
        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement()) {

            String createAdminsTable = """
            CREATE TABLE IF NOT EXISTS admins (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                chat_id INTEGER UNIQUE NOT NULL,
                username TEXT,
                full_name TEXT,
                role TEXT DEFAULT 'admin',
                created_at DATETIME DEFAULT CURRENT_TIMESTAMP
            )
        """;

            String createUsersTable = """
            CREATE TABLE IF NOT EXISTS users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                chat_id INTEGER UNIQUE NOT NULL,
                username TEXT,
                full_name TEXT,
                phone TEXT,
                status TEXT DEFAULT 'active',
                created_at DATETIME DEFAULT CURRENT_TIMESTAMP
            )
        """;

            String createPropertiesTable = """
            CREATE TABLE IF NOT EXISTS properties (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                description TEXT,
                address TEXT NOT NULL,
                price DECIMAL(10,2) NOT NULL,
                rooms INTEGER,
                area DECIMAL(8,2),
                type TEXT DEFAULT 'apartment',
                status TEXT DEFAULT 'available',
                created_by INTEGER,
                created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY (created_by) REFERENCES admins (id)
            )
        """;

            String createBookingsTable = """
            CREATE TABLE IF NOT EXISTS bookings (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                property_id INTEGER NOT NULL,
                user_chat_id INTEGER NOT NULL,  -- ИЗМЕНЕНО: храним chat_id напрямую
                start_date TEXT NOT NULL,
                end_date TEXT NOT NULL,
                status TEXT DEFAULT 'active',
                created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY (property_id) REFERENCES properties (id)
                -- УБРАНА ссылка на users т.к. храним chat_id напрямую
            )
        """;

            stmt.execute(createAdminsTable);
            stmt.execute(createUsersTable);
            stmt.execute(createPropertiesTable);
            stmt.execute(createBookingsTable);

            addDefaultAdmin();

        } catch (SQLException e) {
            System.out.println("Ошибка инициализации БД: " + e.getMessage());
        }
    }

    private static void addDefaultAdmin() {
        addAdmin(123456789L, "ваш_username", "Ваше Имя");
    }

    public static boolean addAdmin(long chatId, String username, String fullName) {
        String sql = "INSERT OR IGNORE INTO admins (chat_id, username, full_name) VALUES (?, ?, ?)";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, chatId);
            pstmt.setString(2, username);
            pstmt.setString(3, fullName);

            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            System.out.println("Ошибка добавления админа: " + e.getMessage());
            return false;
        }
    }

    public static boolean updateAdminFullName(long chatId, String fullName) {
        String sql = "UPDATE admins SET full_name = ? WHERE chat_id = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, fullName);
            pstmt.setLong(2, chatId);

            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            System.out.println("Ошибка обновления имени админа: " + e.getMessage());
            return false;
        }
    }

    public static boolean isAdmin(long chatId) {
        String sql = "SELECT 1 FROM admins WHERE chat_id = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, chatId);
            ResultSet rs = pstmt.executeQuery();
            return rs.next();
        } catch (SQLException e) {
            System.out.println("Ошибка проверки админа: " + e.getMessage());
            return false;
        }
    }

    public static List<Long> getAllAdminChatIds() {
        List<Long> chatIds = new ArrayList<>();
        String sql = "SELECT chat_id FROM admins";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                chatIds.add(rs.getLong("chat_id"));
            }
        } catch (SQLException e) {
            System.out.println("Ошибка получения админов: " + e.getMessage());
        }
        return chatIds;
    }

    public static boolean removeAdmin(long chatId) {
        String sql = "DELETE FROM admins WHERE chat_id = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, chatId);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            System.out.println("Ошибка удаления админа: " + e.getMessage());
            return false;
        }
    }

    public static void addOrUpdateUser(long chatId, String username, String fullName) {
        String sql = "INSERT OR REPLACE INTO users (chat_id, username, full_name) VALUES (?, ?, ?)";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, chatId);
            pstmt.setString(2, username);
            pstmt.setString(3, fullName);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.out.println("Ошибка добавления пользователя: " + e.getMessage());
        }
    }

    public static boolean updateUserPhone(long chatId, String phone) {
        String sql = "UPDATE users SET phone = ? WHERE chat_id = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, phone);
            pstmt.setLong(2, chatId);

            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            System.out.println("Ошибка обновления телефона: " + e.getMessage());
            return false;
        }
    }

    public static boolean hasPhone(long chatId) {
        String sql = "SELECT phone FROM users WHERE chat_id = ? AND phone IS NOT NULL";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, chatId);
            ResultSet rs = pstmt.executeQuery();
            return rs.next();
        } catch (SQLException e) {
            System.out.println("Ошибка проверки телефона: " + e.getMessage());
            return false;
        }
    }

    public static boolean userExists(long chatId) {
        String sql = "SELECT 1 FROM users WHERE chat_id = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, chatId);
            ResultSet rs = pstmt.executeQuery();
            return rs.next();
        } catch (SQLException e) {
            System.out.println("Ошибка проверки пользователя: " + e.getMessage());
            return false;
        }
    }

    public static int getUsersCount() {
        String sql = "SELECT COUNT(*) as count FROM users";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            return rs.getInt("count");
        } catch (SQLException e) {
            System.out.println("Ошибка получения количества пользователей: " + e.getMessage());
            return 0;
        }
    }

    public static int getUsersWithPhoneCount() {
        String sql = "SELECT COUNT(*) as count FROM users WHERE phone IS NOT NULL";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            return rs.getInt("count");
        } catch (SQLException e) {
            System.out.println("Ошибка получения количества пользователей с телефоном: " + e.getMessage());
            return 0;
        }
    }

    public static boolean addProperty(long adminChatId, String title, String description,
                                      String address, double price, int rooms,
                                      double area, String type) {
        String sql = """
            INSERT INTO properties (title, description, address, price, rooms, area, type, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, 
                (SELECT id FROM admins WHERE chat_id = ?))
            """;

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, title);
            pstmt.setString(2, description);
            pstmt.setString(3, address);
            pstmt.setDouble(4, price);
            pstmt.setInt(5, rooms);
            pstmt.setDouble(6, area);
            pstmt.setString(7, type);
            pstmt.setLong(8, adminChatId);

            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            System.out.println("Ошибка добавления недвижимости: " + e.getMessage());
            return false;
        }
    }

    public static List<Property> getAvailableProperties() {
        List<Property> properties = new ArrayList<>();
        String sql = "SELECT * FROM properties WHERE status = 'available'";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                Property property = new Property();
                property.id = rs.getInt("id");
                property.title = rs.getString("title");
                property.description = rs.getString("description");
                property.address = rs.getString("address");
                property.price = rs.getDouble("price");
                property.rooms = rs.getInt("rooms");
                property.area = rs.getDouble("area");
                property.type = rs.getString("type");
                property.status = rs.getString("status");
                properties.add(property);
            }
        } catch (SQLException e) {
            System.out.println("Ошибка получения доступной недвижимости: " + e.getMessage());
        }
        return properties;
    }

    public static Property getPropertyById(int propertyId) {
        String sql = "SELECT * FROM properties WHERE id = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, propertyId);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                Property property = new Property();
                property.id = rs.getInt("id");
                property.title = rs.getString("title");
                property.description = rs.getString("description");
                property.address = rs.getString("address");
                property.price = rs.getDouble("price");
                property.rooms = rs.getInt("rooms");
                property.area = rs.getDouble("area");
                property.type = rs.getString("type");
                property.status = rs.getString("status");
                return property;
            }
        } catch (SQLException e) {
            System.out.println("Ошибка получения недвижимости по ID: " + e.getMessage());
        }
        return null;
    }

    public static boolean updatePropertyStatus(int propertyId, String status) {
        String sql = "UPDATE properties SET status = ? WHERE id = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, status);
            pstmt.setInt(2, propertyId);

            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            System.out.println("Ошибка обновления статуса недвижимости: " + e.getMessage());
            return false;
        }
    }

    public static int getPropertiesCount() {
        String sql = "SELECT COUNT(*) as count FROM properties";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            return rs.getInt("count");
        } catch (SQLException e) {
            System.out.println("Ошибка получения количества объектов: " + e.getMessage());
            return 0;
        }
    }

    public static int getAvailablePropertiesCount() {
        String sql = "SELECT COUNT(*) as count FROM properties WHERE status = 'available'";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            return rs.getInt("count");
        } catch (SQLException e) {
            System.out.println("Ошибка получения количества доступных объектов: " + e.getMessage());
            return 0;
        }
    }

    public static void debugUserInfo(long userChatId) {
        String sql = "SELECT id, chat_id, username FROM users WHERE chat_id = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, userChatId);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                System.out.println("👤 Пользователь найден:");
                System.out.println("   ID: " + rs.getInt("id"));
                System.out.println("   Chat ID: " + rs.getLong("chat_id"));
                System.out.println("   Username: " + rs.getString("username"));
            } else {
                System.out.println("❌ Пользователь не найден в базе!");
            }

        } catch (SQLException e) {
            System.out.println("❌ Ошибка проверки пользователя: " + e.getMessage());
        }
    }


    public static boolean addBooking(int propertyId, long userChatId, String startDate, String endDate) {
        System.out.println("🔄 Добавление бронирования:");
        System.out.println("   Property ID: " + propertyId);
        System.out.println("   User Chat ID: " + userChatId);
        System.out.println("   Start Date: " + startDate);
        System.out.println("   End Date: " + endDate);

        debugUserInfo(userChatId);

        String sql = """
        INSERT INTO bookings (property_id, user_chat_id, start_date, end_date)
        VALUES (?, ?, ?, ?)
        """;

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, propertyId);
            pstmt.setLong(2, userChatId);
            pstmt.setString(3, startDate);
            pstmt.setString(4, endDate);

            boolean result = pstmt.executeUpdate() > 0;
            System.out.println(result ? "✅ Бронирование успешно добавлено" : "❌ Ошибка добавления бронирования");
            return result;

        } catch (SQLException e) {
            System.out.println("❌ Ошибка добавления бронирования: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    public static List<Booking> getUserBookings(long userChatId) {
        List<Booking> bookings = new ArrayList<>();
        System.out.println("🔍 Поиск бронирований для пользователя chat_id: " + userChatId);

        String sql = """
        SELECT b.id, b.start_date, b.end_date, b.status, 
               p.title, p.address, p.price, p.rooms, p.area, p.type
        FROM bookings b
        JOIN properties p ON b.property_id = p.id
        WHERE b.user_chat_id = ?  -- ИЗМЕНЕНО: ищем по user_chat_id
        ORDER BY b.created_at DESC
        """;

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, userChatId);
            ResultSet rs = pstmt.executeQuery();

            int count = 0;
            while (rs.next()) {
                count++;
                Booking booking = new Booking();
                booking.id = rs.getInt("id");
                booking.startDate = rs.getString("start_date");
                booking.endDate = rs.getString("end_date");
                booking.status = rs.getString("status");
                booking.propertyTitle = rs.getString("title");
                booking.propertyAddress = rs.getString("address");
                booking.propertyPrice = rs.getDouble("price");
                booking.propertyRooms = rs.getInt("rooms");
                booking.propertyArea = rs.getDouble("area");
                booking.propertyType = rs.getString("type");
                bookings.add(booking);

                System.out.println("✅ Найдено бронирование: " + booking.propertyTitle +
                        " с " + booking.startDate + " по " + booking.endDate);
            }

            System.out.println("📊 Всего найдено бронирований: " + count);

        } catch (SQLException e) {
            System.out.println("❌ Ошибка получения бронирований пользователя: " + e.getMessage());
            e.printStackTrace();
        }
        return bookings;
    }

    public static int getBookingsCount() {
        String sql = "SELECT COUNT(*) as count FROM bookings";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            return rs.getInt("count");
        } catch (SQLException e) {
            System.out.println("Ошибка получения количества бронирований: " + e.getMessage());
            return 0;
        }
    }

    public static void debugAllBookings() {
        System.out.println("📋 Все бронирования в базе:");

        String sql = """
        SELECT b.id, b.user_chat_id, b.property_id, b.start_date, b.end_date, p.title
        FROM bookings b
        LEFT JOIN properties p ON b.property_id = p.id
        """;

        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                System.out.println("   Booking ID: " + rs.getInt("id") +
                        ", User Chat ID: " + rs.getLong("user_chat_id") +
                        ", Property: " + rs.getString("title") +
                        ", Dates: " + rs.getString("start_date") + " - " + rs.getString("end_date"));
            }

        } catch (SQLException e) {
            System.out.println("❌ Ошибка получения всех бронирований: " + e.getMessage());
        }
    }

    public static class Property {
        public int id;
        public String title;
        public String description;
        public String address;
        public double price;
        public int rooms;
        public double area;
        public String type;
        public String status;
    }

    public static class Booking {
        public int id;
        public String startDate;
        public String endDate;
        public String status;
        public String propertyTitle;
        public String propertyAddress;
        public double propertyPrice;
        public int propertyRooms;
        public double propertyArea;
        public String propertyType;
    }
}
