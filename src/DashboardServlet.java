import java.io.IOException;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalDateTime;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/api/dashboard")
public class DashboardServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int userId = AppUtil.getUserId(req);
        if (userId < 0) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        String sql = "SELECT name, email, class_semester, academic_year, goal, about_me, profile_photo_url, preferred_theme, "
            + "resume_text, resume_link, streak FROM users WHERE id = ?";
        String taskSql = "SELECT COUNT(*) total, SUM(CASE WHEN status='done' THEN 1 ELSE 0 END) done_count FROM tasks WHERE user_id = ? AND task_date = ?";
        LocalDateTime now = AppUtil.nowIndia();
        LocalDate today = now.toLocalDate();

        try (Connection con = DBUtil.getConnection()) {
            AppUtil.markOlderPendingTasksMissed(con, userId, today);
            AppUtil.evaluateDailyStreak(con, userId, today.minusDays(1));

            String userJson;
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                        return;
                    }
                    userJson = "{\"name\":\"" + AppUtil.esc(rs.getString("name"))
                        + "\",\"email\":\"" + AppUtil.esc(rs.getString("email"))
                        + "\",\"classSemester\":\"" + AppUtil.esc(rs.getString("class_semester"))
                        + "\",\"yearDetail\":\"" + AppUtil.esc(rs.getString("academic_year"))
                        + "\",\"goal\":\"" + AppUtil.esc(rs.getString("goal"))
                        + "\",\"aboutMe\":\"" + AppUtil.esc(rs.getString("about_me"))
                        + "\",\"photo\":\"" + AppUtil.esc(rs.getString("profile_photo_url"))
                        + "\",\"preferredTheme\":\"" + AppUtil.esc(rs.getString("preferred_theme"))
                        + "\",\"resumeText\":\"" + AppUtil.esc(rs.getString("resume_text"))
                        + "\",\"resumeLink\":\"" + AppUtil.esc(rs.getString("resume_link"))
                        + "\",\"streak\":" + rs.getInt("streak") + "}";
                }
            }

            int total = 0;
            int done = 0;
            try (PreparedStatement ps = con.prepareStatement(taskSql)) {
                ps.setInt(1, userId);
                ps.setDate(2, Date.valueOf(today));
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        total = rs.getInt("total");
                        done = rs.getInt("done_count");
                    }
                }
            }

            String json = "{\"user\":" + userJson
                + ",\"dailyQuote\":\"" + AppUtil.esc(AppUtil.quoteOfDay()) + "\""
                + ",\"greeting\":\"" + AppUtil.esc(AppUtil.greetingForTime(now.toLocalTime())) + "\""
                + ",\"timeTheme\":\"" + AppUtil.esc(AppUtil.autoThemeForTime(now.toLocalTime())) + "\""
                + ",\"todayStats\":{\"total\":" + total + ",\"done\":" + done + "}}";
            AppUtil.writeJson(resp, json);
        } catch (Exception e) {
            throw new ServletException("Dashboard fetch failed", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int userId = AppUtil.getUserId(req);
        if (userId < 0) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        String action = AppUtil.require(req.getParameter("action"));
        if ("resume".equals(action)) {
            saveResume(req, resp, userId);
            return;
        }

        String name = AppUtil.require(req.getParameter("name"));
        String classSem = AppUtil.require(req.getParameter("classSemester"));
        String yearDetail = AppUtil.require(req.getParameter("yearDetail"));
        String goal = AppUtil.require(req.getParameter("goal"));
        String about = AppUtil.require(req.getParameter("aboutMe"));
        String photo = AppUtil.require(req.getParameter("photo"));
        String preferredTheme = AppUtil.require(req.getParameter("preferredTheme"));
        String resumeText = AppUtil.require(req.getParameter("resumeText"));
        String resumeLink = AppUtil.require(req.getParameter("resumeLink"));

        if (preferredTheme.isEmpty()) {
            preferredTheme = "auto";
        }

        if (!about.isEmpty() && (about.split("\\s+").length < 50 || about.split("\\s+").length > 200)) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "About me must be 50-200 words");
            return;
        }

        String sql = "UPDATE users SET name=?, class_semester=?, academic_year=?, goal=?, about_me=?, profile_photo_url=?, "
            + "preferred_theme=?, resume_text=?, resume_link=? WHERE id=?";
        try (Connection con = DBUtil.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, classSem);
            ps.setString(3, yearDetail);
            ps.setString(4, goal);
            ps.setString(5, about);
            ps.setString(6, photo);
            ps.setString(7, preferredTheme);
            ps.setString(8, resumeText);
            ps.setString(9, resumeLink);
            ps.setInt(10, userId);
            ps.executeUpdate();
            AppUtil.writeJson(resp, "{\"ok\":true}");
        } catch (Exception e) {
            throw new ServletException("Profile update failed", e);
        }
    }

    private void saveResume(HttpServletRequest req, HttpServletResponse resp, int userId) throws ServletException, IOException {
        String resumeText = AppUtil.require(req.getParameter("resumeText"));
        String resumeLink = AppUtil.require(req.getParameter("resumeLink"));
        String sql = "UPDATE users SET resume_text=?, resume_link=? WHERE id=?";
        try (Connection con = DBUtil.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, resumeText);
            ps.setString(2, resumeLink);
            ps.setInt(3, userId);
            ps.executeUpdate();
            AppUtil.writeJson(resp, "{\"ok\":true}");
        } catch (Exception e) {
            throw new ServletException("Resume update failed", e);
        }
    }
}
