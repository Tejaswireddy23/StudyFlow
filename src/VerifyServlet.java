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

@WebServlet("/verify")
public class VerifyServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String token = AppUtil.require(req.getParameter("token"));
        if (token.isEmpty()) {
            resp.sendRedirect("verify.html?error=Missing+verification+token");
            return;
        }

        String sql = "UPDATE users SET is_verified = 1, verification_token = NULL, verification_code = NULL, verification_expires_at = NULL "
            + "WHERE verification_token = ?";
        try (Connection con = DBUtil.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, token);
            int rows = ps.executeUpdate();
            if (rows == 0) {
                resp.sendRedirect("verify.html?error=Invalid+or+expired+token");
                return;
            }
            resp.sendRedirect("login.html?success=Email+verified.+You+can+login+now");
        } catch (Exception e) {
            throw new ServletException("Verification failed", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String email = AppUtil.require(req.getParameter("email")).toLowerCase();
        String code = AppUtil.require(req.getParameter("code"));

        if (email.isEmpty() || code.isEmpty()) {
            String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name());
            resp.sendRedirect("verify.html?email=" + encodedEmail + "&error=Email+and+code+are+required");
            return;
        }

        String select = "SELECT verification_code, verification_expires_at, is_verified FROM users WHERE email = ?";
        String verify = "UPDATE users SET is_verified = 1, verification_token = NULL, verification_code = NULL, verification_expires_at = NULL "
            + "WHERE email = ?";

        try (Connection con = DBUtil.getConnection()) {
            try (PreparedStatement ps = con.prepareStatement(select)) {
                ps.setString(1, email);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name());
                        resp.sendRedirect("verify.html?email=" + encodedEmail + "&error=Account+not+found");
                        return;
                    }
                    if (rs.getBoolean("is_verified")) {
                        resp.sendRedirect("login.html?success=Already+verified.+Please+login");
                        return;
                    }
                    String storedCode = AppUtil.require(rs.getString("verification_code"));
                    Timestamp expiry = rs.getTimestamp("verification_expires_at");
                    if (storedCode.isEmpty() || expiry == null || expiry.toLocalDateTime().isBefore(AppUtil.nowIndia())) {
                        String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name());
                        resp.sendRedirect("verify.html?email=" + encodedEmail + "&error=Verification+code+expired.+Resend+code");
                        return;
                    }
                    if (!storedCode.equals(code)) {
                        String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name());
                        resp.sendRedirect("verify.html?email=" + encodedEmail + "&error=Invalid+verification+code");
                        return;
                    }
                }
            }

            try (PreparedStatement ps = con.prepareStatement(verify)) {
                ps.setString(1, email);
                ps.executeUpdate();
            }
            resp.sendRedirect("login.html?success=Email+verified.+You+can+login+now");
        } catch (Exception e) {
            throw new ServletException("Verification failed", e);
        }
    }
}
