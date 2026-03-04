import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

public class AppUtil {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String[] QUOTES = new String[] {
        "Small progress each day builds unstoppable momentum.",
        "Focus is the bridge between goals and results.",
        "Discipline feels hard now but regret is harder later.",
        "One deep work session can change your entire week.",
        "You do not need motivation. You need a start.",
        "Consistency beats intensity when you are building a future.",
        "Protect your attention like your most valuable asset."
    };

    private AppUtil() {
    }

    public static String require(String value) {
        return value == null ? "" : value.trim();
    }

    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    public static String newToken() {
        return UUID.randomUUID().toString();
    }

    public static String newNumericCode(int digits) {
        int bound = (int) Math.pow(10, digits);
        int start = (int) Math.pow(10, digits - 1);
        return String.valueOf(start + RANDOM.nextInt(bound - start));
    }

    public static LocalDateTime nowIndia() {
        return LocalDateTime.now(ZoneId.of("Asia/Kolkata"));
    }

    public static int getUserId(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            return -1;
        }
        return (int) session.getAttribute("userId");
    }

    public static void requireAuth(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (getUserId(req) < 0) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Not logged in");
        }
    }

    public static void writeJson(HttpServletResponse resp, String json) throws IOException {
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.getWriter().write(json);
    }

    public static String esc(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }

    public static String quoteOfDay() {
        LocalDate now = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        int index = Math.floorMod(now.getDayOfYear(), QUOTES.length);
        return QUOTES[index];
    }

    public static String greetingForTime(LocalTime time) {
        int hour = time.getHour();
        if (hour < 12) {
            return "Good morning";
        }
        if (hour < 17) {
            return "Good afternoon";
        }
        if (hour < 21) {
            return "Good evening";
        }
        return "Good night";
    }

    public static String autoThemeForTime(LocalTime time) {
        int hour = time.getHour();
        if (hour < 12) {
            return "morning";
        }
        if (hour < 17) {
            return "afternoon";
        }
        if (hour < 21) {
            return "evening";
        }
        return "night";
    }

    public static void evaluateDailyStreak(Connection con, int userId, LocalDate date) throws SQLException {
        String checkUser = "SELECT streak, last_streak_date FROM users WHERE id = ?";
        int currentStreak = 0;
        LocalDate lastDate = null;

        try (PreparedStatement ps = con.prepareStatement(checkUser)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    currentStreak = rs.getInt("streak");
                    Date d = rs.getDate("last_streak_date");
                    if (d != null) {
                        lastDate = d.toLocalDate();
                    }
                }
            }
        }

        if (date.equals(lastDate)) {
            return;
        }

        int totalTasks = 0;
        int doneTasks = 0;
        String taskStats = "SELECT COUNT(*) total, SUM(CASE WHEN status = 'done' THEN 1 ELSE 0 END) done_count "
            + "FROM tasks WHERE user_id = ? AND task_date = ?";
        try (PreparedStatement ps = con.prepareStatement(taskStats)) {
            ps.setInt(1, userId);
            ps.setDate(2, Date.valueOf(date));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    totalTasks = rs.getInt("total");
                    doneTasks = rs.getInt("done_count");
                }
            }
        }

        if (totalTasks == 0) {
            return;
        }

        int newStreak;
        if (doneTasks == totalTasks) {
            if (lastDate != null && lastDate.plusDays(1).equals(date)) {
                newStreak = currentStreak + 1;
            } else {
                newStreak = 1;
            }
        } else {
            newStreak = 0;
        }

        String update = "UPDATE users SET streak = ?, last_streak_date = ? WHERE id = ?";
        try (PreparedStatement ps = con.prepareStatement(update)) {
            ps.setInt(1, newStreak);
            ps.setDate(2, Date.valueOf(date));
            ps.setInt(3, userId);
            ps.executeUpdate();
        }
    }

    public static void markOlderPendingTasksMissed(Connection con, int userId, LocalDate today) throws SQLException {
        String sql = "UPDATE tasks SET status = 'missed' WHERE user_id = ? AND task_date < ? AND status = 'pending'";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setDate(2, Date.valueOf(today));
            ps.executeUpdate();
        }
    }
}
