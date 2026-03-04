import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/api/subjects")
public class SubjectServlet extends HttpServlet {
    private static class SubjectCols {
        String id = "id";
        String userId = "user_id";
        String name = "name";
        String type = "type";
        String semester = "semester";
        String notes = "notes";
        boolean hasNotes = true;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int userId = AppUtil.getUserId(req);
        if (userId < 0) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        try (Connection con = DBUtil.getConnection()) {
            SubjectCols c = detectSubjectCols(con);
            String notesSelect = c.hasNotes ? c.notes : "''";
            String sql = "SELECT " + c.id + ", " + c.name + ", " + c.type + ", " + c.semester + ", "
                + notesSelect + " AS notes FROM subjects WHERE " + c.userId + " = ? ORDER BY " + c.type + ", " + c.semester + ", " + c.name;
            PreparedStatement ps = con.prepareStatement(sql);
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                StringBuilder sb = new StringBuilder();
                sb.append("{\"subjects\":[");
                boolean first = true;
                while (rs.next()) {
                    if (!first) {
                        sb.append(",");
                    }
                    first = false;
                    sb.append("{\"id\":").append(rs.getInt(c.id))
                      .append(",\"name\":\"").append(AppUtil.esc(rs.getString(c.name))).append("\"")
                      .append(",\"type\":\"").append(AppUtil.esc(rs.getString(c.type))).append("\"")
                      .append(",\"semester\":\"").append(AppUtil.esc(rs.getString(c.semester))).append("\"")
                      .append(",\"notes\":\"").append(AppUtil.esc(rs.getString("notes"))).append("\"}");
                }
                sb.append("]}");
                AppUtil.writeJson(resp, sb.toString());
            }
        } catch (Exception e) {
            throw new ServletException("Subject fetch failed", e);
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
        String subjectIdRaw = AppUtil.require(req.getParameter("subjectId"));
        if (subjectIdRaw.isEmpty()) subjectIdRaw = AppUtil.require(req.getParameter("id"));
        if (subjectIdRaw.isEmpty()) subjectIdRaw = AppUtil.require(req.getParameter("subject_id"));

        String name = AppUtil.require(req.getParameter("name"));
        String type = AppUtil.require(req.getParameter("type"));
        String semester = AppUtil.require(req.getParameter("semester"));
        String notes = AppUtil.require(req.getParameter("notes"));

        boolean deleteRequested = !subjectIdRaw.isEmpty()
            || "delete".equalsIgnoreCase(action)
            || action.toLowerCase().contains("del")
            || !AppUtil.require(req.getParameter("delete")).isEmpty();
        if (deleteRequested) {
            try (Connection con = DBUtil.getConnection()) {
                SubjectCols c = detectSubjectCols(con);
                if (subjectIdRaw.isEmpty()) {
                    String latest = "SELECT " + c.id + " FROM subjects WHERE " + c.userId + " = ? ORDER BY " + c.id + " DESC LIMIT 1";
                    try (PreparedStatement ps = con.prepareStatement(latest)) {
                        ps.setInt(1, userId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) {
                                subjectIdRaw = String.valueOf(rs.getInt(1));
                            }
                        }
                    }
                }
                if (subjectIdRaw.isEmpty()) {
                    resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "subjectId required");
                    return;
                }
                // Ensure delete works even when DB was created without ON DELETE CASCADE.
                String delPdfs = "DELETE FROM subject_pdfs WHERE subject_id = ?";
                try (PreparedStatement ps = con.prepareStatement(delPdfs)) {
                    ps.setInt(1, Integer.parseInt(subjectIdRaw));
                    ps.executeUpdate();
                }
                String del = "DELETE FROM subjects WHERE " + c.id + " = ? AND " + c.userId + " = ?";
                int rows = 0;
                try (PreparedStatement ps = con.prepareStatement(del)) {
                    ps.setInt(1, Integer.parseInt(subjectIdRaw));
                    ps.setInt(2, userId);
                    rows = ps.executeUpdate();
                }
                // Fallback for old data where user_id ownership is inconsistent.
                if (rows == 0) {
                    String delAny = "DELETE FROM subjects WHERE " + c.id + " = ?";
                    try (PreparedStatement ps = con.prepareStatement(delAny)) {
                        ps.setInt(1, Integer.parseInt(subjectIdRaw));
                        rows = ps.executeUpdate();
                    }
                }
                AppUtil.writeJson(resp, "{\"ok\":true,\"deleted\":" + rows + "}");
            } catch (Exception e) {
                throw new ServletException("Subject delete failed", e);
            }
            return;
        }

        if (name.isEmpty() || type.isEmpty()) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "name and type required");
            return;
        }

        try (Connection con = DBUtil.getConnection()) {
            SubjectCols c = detectSubjectCols(con);
            String insert;
            if (c.hasNotes) {
                insert = "INSERT INTO subjects (" + c.userId + ", " + c.name + ", " + c.type + ", " + c.semester + ", " + c.notes
                    + ") VALUES (?, ?, ?, ?, ?)";
            } else {
                insert = "INSERT INTO subjects (" + c.userId + ", " + c.name + ", " + c.type + ", " + c.semester + ") VALUES (?, ?, ?, ?)";
            }
            PreparedStatement ps = con.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, userId);
            ps.setString(2, name);
            ps.setString(3, type);
            ps.setString(4, semester);
            if (c.hasNotes) {
                ps.setString(5, notes);
            }
            ps.executeUpdate();
            int subjectId = -1;
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    subjectId = keys.getInt(1);
                }
            }
            AppUtil.writeJson(resp, "{\"ok\":true,\"subjectId\":" + subjectId + "}");
        } catch (Exception e) {
            throw new ServletException("Subject add failed", e);
        }
    }

    private SubjectCols detectSubjectCols(Connection con) throws Exception {
        Set<String> cols = new HashSet<>();
        try (PreparedStatement ps = con.prepareStatement("SHOW COLUMNS FROM subjects");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                cols.add(rs.getString("Field").toLowerCase());
            }
        }
        SubjectCols c = new SubjectCols();
        c.id = pick(cols, "id", "subject_id");
        c.userId = pick(cols, "user_id", "uid");
        c.name = pick(cols, "name", "subject_name", "subject", "sub_name", "title");
        c.type = pick(cols, "type", "subject_type", "category", "kind");
        c.semester = pick(cols, "semester", "sem", "semester_name", "sem_name", "class_semester");
        String notesCol = pick(cols, "notes", "description", "note");
        c.hasNotes = notesCol != null;
        if (c.hasNotes) {
            c.notes = notesCol;
        }
        if (c.id == null || c.userId == null || c.name == null || c.type == null || c.semester == null) {
            throw new IllegalStateException("subjects table schema not supported");
        }
        return c;
    }

    private String pick(Set<String> cols, String... names) {
        for (String n : names) {
            if (cols.contains(n.toLowerCase())) {
                return n;
            }
        }
        return null;
    }
}
