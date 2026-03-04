import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/api/dev-code")
public class DevCodeServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String email = AppUtil.require(req.getParameter("email")).toLowerCase();
        if (email.isEmpty()) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "email required");
            return;
        }

        // Only expose this helper when real SMTP is not configured.
        if (EmailUtil.isSmtpConfigured()) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "dev code disabled");
            return;
        }

        String sql = "SELECT verification_code, verification_expires_at, is_verified FROM users WHERE email = ?";
        try (Connection con = DBUtil.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    AppUtil.writeJson(resp, "{\"ok\":false,\"error\":\"Account not found\"}");
                    return;
                }
                if (rs.getBoolean("is_verified")) {
                    AppUtil.writeJson(resp, "{\"ok\":false,\"error\":\"Already verified\"}");
                    return;
                }
                String code = AppUtil.require(rs.getString("verification_code"));
                Timestamp exp = rs.getTimestamp("verification_expires_at");
                if (code.isEmpty() || exp == null || exp.toLocalDateTime().isBefore(LocalDateTime.now())) {
                    AppUtil.writeJson(resp, "{\"ok\":false,\"error\":\"Code expired. Resend code\"}");
                    return;
                }
                AppUtil.writeJson(resp, "{\"ok\":true,\"code\":\"" + AppUtil.esc(code) + "\"}");
            }
        } catch (Exception e) {
            throw new ServletException("Dev code fetch failed", e);
        }
    }
}
