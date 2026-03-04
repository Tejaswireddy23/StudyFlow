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

@WebServlet("/forgot-password")
public class ForgotPasswordServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String email = AppUtil.require(req.getParameter("email")).toLowerCase();
        if (email.isEmpty()) {
            resp.sendRedirect("forgot-password.html?error=Email+is+required");
            return;
        }

        String find = "SELECT name FROM users WHERE email = ?";
        String update = "UPDATE users SET reset_token = ?, reset_code = ?, reset_expires_at = ? WHERE email = ?";
        try (Connection con = DBUtil.getConnection();
             PreparedStatement findPs = con.prepareStatement(find)) {
            findPs.setString(1, email);
            try (ResultSet rs = findPs.executeQuery()) {
                if (!rs.next()) {
                    resp.sendRedirect("forgot-password.html?success=If+this+email+exists%2C+reset+instructions+were+sent");
                    return;
                }
                String name = rs.getString("name");
                String token = AppUtil.newToken();
                String code = AppUtil.newNumericCode(6);
                LocalDateTime expiry = AppUtil.nowIndia().plusMinutes(15);

                try (PreparedStatement up = con.prepareStatement(update)) {
                    up.setString(1, token);
                    up.setString(2, code);
                    up.setTimestamp(3, java.sql.Timestamp.valueOf(expiry));
                    up.setString(4, email);
                    up.executeUpdate();
                }

                EmailUtil.sendResetEmail(email, name, code, token);
                String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name());
                resp.sendRedirect("reset-password.html?email=" + encodedEmail + "&success=Reset+code+sent.+Enter+code+and+new+password");
            }
        } catch (Exception e) {
            throw new ServletException("Forgot password failed", e);
        }
    }
}
