import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Set;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;

@WebServlet("/api/pdfs")
@MultipartConfig
public class PdfServlet extends HttpServlet {
    private static class SubjectCols {
        String id = "id";
        String userId = "user_id";
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int userId = AppUtil.getUserId(req);
        if (userId < 0) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        String mode = AppUtil.require(req.getParameter("mode"));
        if ("download".equals(mode)) {
            try {
                download(req, resp, userId);
            } catch (Exception e) {
                throw new ServletException("PDF download failed", e);
            }
            return;
        }

        int subjectId = Integer.parseInt(req.getParameter("subjectId"));
        try (Connection con = DBUtil.getConnection()) {
            SubjectCols c = detectSubjectCols(con);
            String sql = "SELECT p.id, p.file_name FROM subject_pdfs p JOIN subjects s ON p.subject_id = s." + c.id
                + " WHERE p.subject_id = ? AND s." + c.userId + " = ?";
            PreparedStatement ps = con.prepareStatement(sql);
            ps.setInt(1, subjectId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                StringBuilder sb = new StringBuilder();
                sb.append("{\"pdfs\":[");
                boolean first = true;
                while (rs.next()) {
                    if (!first) {
                        sb.append(",");
                    }
                    first = false;
                    sb.append("{\"id\":").append(rs.getInt("id"))
                        .append(",\"fileName\":\"").append(AppUtil.esc(rs.getString("file_name"))).append("\"}");
                }
                sb.append("]}");
                AppUtil.writeJson(resp, sb.toString());
            }
        } catch (Exception e) {
            throw new ServletException("PDF list failed", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int userId = AppUtil.getUserId(req);
        if (userId < 0) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        int subjectId = Integer.parseInt(req.getParameter("subjectId"));
        Part filePart = req.getPart("pdf");
        if (filePart == null || filePart.getSize() == 0) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "PDF file required");
            return;
        }

        String fileName = filePart.getSubmittedFileName();
        if (fileName == null || !fileName.toLowerCase().endsWith(".pdf")) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "Only PDF files are allowed");
            return;
        }

        try (Connection con = DBUtil.getConnection()) {
            SubjectCols c = detectSubjectCols(con);
            String checkSql = "SELECT " + c.id + " FROM subjects WHERE " + c.id + " = ? AND " + c.userId + " = ?";
            try (PreparedStatement check = con.prepareStatement(checkSql)) {
                check.setInt(1, subjectId);
                check.setInt(2, userId);
                try (ResultSet rs = check.executeQuery()) {
                    if (!rs.next()) {
                        resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Invalid subject");
                        return;
                    }
                }
            }

            String uploadRoot = getServletContext().getRealPath("/uploads");
            if (uploadRoot == null) {
                uploadRoot = System.getProperty("java.io.tmpdir") + File.separator + "studyflow_uploads";
            }
            File uploadDir = new File(uploadRoot, String.valueOf(userId));
            if (!uploadDir.exists() && !uploadDir.mkdirs()) {
                throw new IOException("Unable to create upload directory");
            }

            String safeName = System.currentTimeMillis() + "_" + fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
            File target = new File(uploadDir, safeName);
            try (java.io.InputStream in = filePart.getInputStream()) {
                Files.copy(in, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }

            String insert = "INSERT INTO subject_pdfs (subject_id, file_name, file_path) VALUES (?, ?, ?)";
            try (PreparedStatement ps = con.prepareStatement(insert)) {
                ps.setInt(1, subjectId);
                ps.setString(2, fileName);
                ps.setString(3, target.getAbsolutePath());
                ps.executeUpdate();
            }

            AppUtil.writeJson(resp, "{\"ok\":true}");
        } catch (Exception e) {
            throw new ServletException("PDF upload failed", e);
        }
    }

    private void download(HttpServletRequest req, HttpServletResponse resp, int userId) throws Exception {
        int pdfId = Integer.parseInt(req.getParameter("pdfId"));

        try (Connection con = DBUtil.getConnection()) {
            SubjectCols c = detectSubjectCols(con);
            String sql = "SELECT p.file_name, p.file_path FROM subject_pdfs p "
                + "JOIN subjects s ON p.subject_id = s." + c.id + " WHERE p.id = ? AND s." + c.userId + " = ?";
            PreparedStatement ps = con.prepareStatement(sql);
            ps.setInt(1, pdfId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }

                String fileName = rs.getString("file_name");
                String filePath = rs.getString("file_path");
                File file = new File(filePath);
                if (!file.exists()) {
                    resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }

                resp.setContentType("application/pdf");
                resp.setHeader("Content-Disposition", "inline; filename=\"" + fileName.replace("\"", "") + "\"");
                try (FileInputStream fis = new FileInputStream(file);
                     OutputStream os = resp.getOutputStream()) {
                    byte[] buf = new byte[8192];
                    int len;
                    while ((len = fis.read(buf)) != -1) {
                        os.write(buf, 0, len);
                    }
                }
            }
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
        c.id = pick(cols, "id", "subject_id", "sid");
        c.userId = pick(cols, "user_id", "uid", "student_id");
        if (c.id == null || c.userId == null) {
            throw new IllegalStateException("subjects table schema not supported for pdfs");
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
