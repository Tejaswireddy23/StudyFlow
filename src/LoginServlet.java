import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet("/login")
public class LoginServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String email = AppUtil.require(req.getParameter("email")).toLowerCase();
        String password = AppUtil.require(req.getParameter("password"));

        if (email.isEmpty() || password.isEmpty()) {
            resp.sendRedirect("login.html?error=Email+and+password+are+required");
            return;
        }

        String sql = "SELECT id, password_hash, is_verified, name FROM users WHERE email = ?";
        try (Connection con = DBUtil.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    resp.sendRedirect("login.html?error=Invalid+credentials");
                    return;
                }

                String storedHash = rs.getString("password_hash");
                boolean isVerified = rs.getBoolean("is_verified");
                int userId = rs.getInt("id");
                String name = rs.getString("name");

                if (!storedHash.equals(AppUtil.sha256(password))) {
                    resp.sendRedirect("login.html?error=Invalid+credentials");
                    return;
                }

                if (!isVerified) {
                    String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name());
                    resp.sendRedirect("verify.html?email=" + encodedEmail + "&error=Please+verify+your+email+first");
                    return;
                }

                HttpSession session = req.getSession(true);
                session.setAttribute("userId", userId);
                session.setAttribute("userName", name);
                resp.sendRedirect("home.html");
            }
        } catch (Exception e) {
            throw new ServletException("Login failed", e);
        }
    }
}
