import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/register")
public class RegisterServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String name = AppUtil.require(req.getParameter("name"));
        String email = AppUtil.require(req.getParameter("email")).toLowerCase();
        String password = AppUtil.require(req.getParameter("password"));
        String classSem = AppUtil.require(req.getParameter("classSem"));
        String year = AppUtil.require(req.getParameter("yearDetail"));
        String goal = AppUtil.require(req.getParameter("goal"));
        String aboutMe = AppUtil.require(req.getParameter("aboutMe"));
        String theme = AppUtil.require(req.getParameter("theme"));

        if (name.isEmpty() || email.isEmpty() || password.isEmpty()) {
            resp.sendRedirect("register.html?error=Name%2C+email+and+password+are+required");
            return;
        }

        if (password.length() < 8) {
            resp.sendRedirect("register.html?error=Password+must+be+at+least+8+characters");
            return;
        }

        int wordCount = aboutMe.isEmpty() ? 0 : aboutMe.split("\\s+").length;
        if (!aboutMe.isEmpty() && (wordCount < 50 || wordCount > 200)) {
            resp.sendRedirect("register.html?error=About+me+must+be+50-200+words");
            return;
        }

        if (theme.isEmpty()) {
            theme = "auto";
        }

        String existsSql = "SELECT id FROM users WHERE email = ?";
        String insertSql = "INSERT INTO users (name, email, password_hash, class_semester, academic_year, goal, about_me, preferred_theme, "
            + "is_verified, verification_token, verification_code, verification_expires_at, streak) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, 0)";

        try (Connection con = DBUtil.getConnection()) {
            try (PreparedStatement ps = con.prepareStatement(existsSql)) {
                ps.setString(1, email);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        resp.sendRedirect("register.html?error=Email+already+registered");
                        return;
                    }
                }
            }

            String token = AppUtil.newToken();
            String code = AppUtil.newNumericCode(6);
            LocalDateTime expiry = AppUtil.nowIndia().plusMinutes(15);
            try (PreparedStatement ps = con.prepareStatement(insertSql)) {
                ps.setString(1, name);
                ps.setString(2, email);
                ps.setString(3, AppUtil.sha256(password));
                ps.setString(4, classSem);
                ps.setString(5, year);
                ps.setString(6, goal);
                ps.setString(7, aboutMe);
                ps.setString(8, theme);
                ps.setString(9, token);
                ps.setString(10, code);
                ps.setTimestamp(11, java.sql.Timestamp.valueOf(expiry));
                ps.executeUpdate();
            }

            String mail = EmailUtil.sendVerificationEmail(email, name, code, token);
            String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name());
            StringBuilder redirect = new StringBuilder("verify.html?email=")
                .append(encodedEmail)
                .append("&mail=").append(mail)
                .append("&success=Account+created.+Enter+the+verification+code+sent+to+email");
            if (!EmailUtil.isSmtpConfigured() || "fallback".equalsIgnoreCase(mail)) {
                redirect.append("&devCode=").append(URLEncoder.encode(code, StandardCharsets.UTF_8.name()));
            }
            resp.sendRedirect(redirect.toString());
        } catch (Exception e) {
            throw new ServletException("Registration failed", e);
        }
    }
}
