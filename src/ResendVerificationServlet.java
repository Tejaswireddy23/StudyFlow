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

@WebServlet("/resend-verification")
public class ResendVerificationServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String email = AppUtil.require(req.getParameter("email")).toLowerCase();
        if (email.isEmpty()) {
            resp.sendRedirect("verify.html?error=Email+is+required");
            return;
        }
        String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8.name());

        String find = "SELECT name, is_verified FROM users WHERE email = ?";
        String update = "UPDATE users SET verification_token = ?, verification_code = ?, verification_expires_at = ? WHERE email = ?";
        try (Connection con = DBUtil.getConnection();
             PreparedStatement findPs = con.prepareStatement(find)) {
            findPs.setString(1, email);
            try (ResultSet rs = findPs.executeQuery()) {
                if (!rs.next()) {
                    resp.sendRedirect("verify.html?email=" + encodedEmail + "&error=Account+not+found");
                    return;
                }
                if (rs.getBoolean("is_verified")) {
                    resp.sendRedirect("login.html?success=Email+already+verified.+Please+login");
                    return;
                }

                String name = rs.getString("name");
                String code = AppUtil.newNumericCode(6);
                String token = AppUtil.newToken();
                LocalDateTime expiry = AppUtil.nowIndia().plusMinutes(15);

                try (PreparedStatement up = con.prepareStatement(update)) {
                    up.setString(1, token);
                    up.setString(2, code);
                    up.setTimestamp(3, java.sql.Timestamp.valueOf(expiry));
                    up.setString(4, email);
                    up.executeUpdate();
                }

                String mail = EmailUtil.sendVerificationEmail(email, name, code, token);
                StringBuilder redirect = new StringBuilder("verify.html?email=")
                    .append(encodedEmail)
                    .append("&mail=").append(mail)
                    .append("&success=Verification+code+resent.+Check+your+email");
                if (!EmailUtil.isSmtpConfigured() || "fallback".equalsIgnoreCase(mail)) {
                    redirect.append("&devCode=").append(URLEncoder.encode(code, StandardCharsets.UTF_8.name()));
                }
                resp.sendRedirect(redirect.toString());
            }
        } catch (Exception e) {
            throw new ServletException("Resend verification failed", e);
        }
    }
}
