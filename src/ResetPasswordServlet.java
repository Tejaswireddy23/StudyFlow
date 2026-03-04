import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/reset-password")
public class ResetPasswordServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String email = AppUtil.require(req.getParameter("email")).toLowerCase();
        String token = AppUtil.require(req.getParameter("token"));
        String code = AppUtil.require(req.getParameter("code"));
        String newPassword = AppUtil.require(req.getParameter("newPassword"));

        if (email.isEmpty() || newPassword.isEmpty()) {
            String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name());
            resp.sendRedirect("reset-password.html?email=" + encodedEmail + "&error=Email+and+new+password+are+required");
            return;
        }
        if (newPassword.length() < 6) {
            String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name());
            resp.sendRedirect("reset-password.html?email=" + encodedEmail + "&error=Password+must+be+at+least+6+characters");
            return;
        }
        String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name());

        String select = "SELECT reset_token, reset_code, reset_expires_at FROM users WHERE email = ?";
        String update = "UPDATE users SET password_hash = ?, reset_token = NULL, reset_code = NULL, reset_expires_at = NULL WHERE email = ?";

        try (Connection con = DBUtil.getConnection();
             PreparedStatement ps = con.prepareStatement(select)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    resp.sendRedirect("reset-password.html?email=" + encodedEmail + "&error=Account+not+found");
                    return;
                }
                String storedToken = AppUtil.require(rs.getString("reset_token"));
                String storedCode = AppUtil.require(rs.getString("reset_code"));
                Timestamp expiry = rs.getTimestamp("reset_expires_at");
                if (storedToken.isEmpty() || storedCode.isEmpty() || expiry == null
                    || expiry.toLocalDateTime().isBefore(AppUtil.nowIndia())) {
                    resp.sendRedirect("forgot-password.html?error=Reset+request+expired.+Request+again");
                    return;
                }

                boolean tokenMatch = !token.isEmpty() && storedToken.equals(token);
                boolean codeMatch = !code.isEmpty() && storedCode.equals(code);
                if (!tokenMatch && !codeMatch) {
                    resp.sendRedirect("reset-password.html?email=" + encodedEmail + "&error=Invalid+reset+code+or+token");
                    return;
                }
            }

            try (PreparedStatement up = con.prepareStatement(update)) {
                up.setString(1, AppUtil.sha256(newPassword));
                up.setString(2, email);
                up.executeUpdate();
            }
            resp.sendRedirect("login.html?success=Password+reset+successful.+Please+login");
        } catch (Exception e) {
            throw new ServletException("Reset password failed", e);
        }
    }
}
