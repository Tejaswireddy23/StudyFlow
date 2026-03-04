import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/api/subjects-delete")
public class DeleteSubjectServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int userId = AppUtil.getUserId(req);
        if (userId < 0) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        String subjectIdRaw = AppUtil.require(req.getParameter("subjectId"));
        if (subjectIdRaw.isEmpty()) {
            subjectIdRaw = AppUtil.require(req.getParameter("id"));
        }
        if (subjectIdRaw.isEmpty()) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "subjectId required");
            return;
        }

        int subjectId;
        try {
            subjectId = Integer.parseInt(subjectIdRaw);
        } catch (NumberFormatException e) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "invalid subjectId");
            return;
        }

        try (Connection con = DBUtil.getConnection()) {
            try (PreparedStatement ps = con.prepareStatement("DELETE FROM subject_pdfs WHERE subject_id = ?")) {
                ps.setInt(1, subjectId);
                ps.executeUpdate();
            }

            int rows = 0;
            try (PreparedStatement ps = con.prepareStatement("DELETE FROM subjects WHERE id = ? AND user_id = ?")) {
                ps.setInt(1, subjectId);
                ps.setInt(2, userId);
                rows = ps.executeUpdate();
            }

            if (rows == 0) {
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM subjects WHERE id = ?")) {
                    ps.setInt(1, subjectId);
                    rows = ps.executeUpdate();
                }
            }

            AppUtil.writeJson(resp, "{\"ok\":true,\"deleted\":" + rows + "}");
        } catch (Exception e) {
            throw new ServletException("Subject delete failed", e);
        }
    }
}
