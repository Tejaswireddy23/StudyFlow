import java.io.IOException;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/api/tasks")
public class TaskServlet extends HttpServlet {
    private static class TaskCols {
        String id = "id";
        String userId = "user_id";
        String title = "title";
        String status = "status";
        String reminder = "reminder_time";
        String taskDate = "task_date";
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int userId = AppUtil.getUserId(req);
        if (userId < 0) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        LocalDate date = LocalDate.now();
        String dateParam = AppUtil.require(req.getParameter("date"));
        if (!dateParam.isEmpty()) {
            date = LocalDate.parse(dateParam);
        }

        try (Connection con = DBUtil.getConnection()) {
            TaskCols c = detectTaskCols(con);
            AppUtil.markOlderPendingTasksMissed(con, userId, LocalDate.now());
            String sql = "SELECT " + c.id + ", " + c.title + ", " + c.status + ", " + c.reminder
                + " FROM tasks WHERE " + c.userId + " = ? AND " + c.taskDate + " = ? ORDER BY " + c.id + " DESC";
            StringBuilder sb = new StringBuilder();
            sb.append("{\"tasks\":[");
            boolean first = true;

            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, userId);
                ps.setDate(2, Date.valueOf(date));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        if (!first) {
                            sb.append(",");
                        }
                        first = false;
                        sb.append("{\"id\":").append(rs.getInt(c.id))
                            .append(",\"title\":\"").append(AppUtil.esc(rs.getString(c.title))).append("\"")
                            .append(",\"status\":\"").append(AppUtil.esc(rs.getString(c.status))).append("\"")
                            .append(",\"reminderTime\":\"").append(AppUtil.esc(rs.getString(c.reminder))).append("\"}");
                    }
                }
            }

            sb.append("]}");
            AppUtil.writeJson(resp, sb.toString());
        } catch (Exception e) {
            throw new ServletException("Task fetch failed", e);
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
        String taskIdRaw = AppUtil.require(req.getParameter("taskId"));
        if (taskIdRaw.isEmpty()) {
            taskIdRaw = AppUtil.require(req.getParameter("id"));
        }
        if (taskIdRaw.isEmpty()) {
            taskIdRaw = AppUtil.require(req.getParameter("task_id"));
        }
        if (action.isEmpty() && !taskIdRaw.isEmpty() && AppUtil.require(req.getParameter("title")).isEmpty()) {
            action = "delete";
        }
        LocalDate today = LocalDate.now();

        try (Connection con = DBUtil.getConnection()) {
            TaskCols c = detectTaskCols(con);
            AppUtil.markOlderPendingTasksMissed(con, userId, today);

            if ("add".equals(action)) {
                String title = AppUtil.require(req.getParameter("title"));
                String reminderTime = AppUtil.require(req.getParameter("reminderTime"));
                if (title.isEmpty()) {
                    resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "Task title required");
                    return;
                }
                String insert = "INSERT INTO tasks (" + c.userId + ", " + c.title + ", " + c.taskDate + ", " + c.status + ", " + c.reminder
                    + ") VALUES (?, ?, ?, 'pending', ?)";
                try (PreparedStatement ps = con.prepareStatement(insert)) {
                    ps.setInt(1, userId);
                    ps.setString(2, title);
                    ps.setDate(3, Date.valueOf(today));
                    ps.setString(4, reminderTime);
                    ps.executeUpdate();
                }
                AppUtil.writeJson(resp, "{\"ok\":true}");
                return;
            }

            if ("done".equalsIgnoreCase(action)) {
                int taskId = parseTaskId(taskIdRaw, resp);
                if (taskId < 0) {
                    return;
                }
                String update = "UPDATE tasks SET " + c.status + " = 'done' WHERE " + c.id + " = ? AND " + c.userId + " = ? AND "
                    + c.taskDate + " = ? AND " + c.status + " <> 'done'";
                try (PreparedStatement ps = con.prepareStatement(update)) {
                    ps.setInt(1, taskId);
                    ps.setInt(2, userId);
                    ps.setDate(3, Date.valueOf(today));
                    ps.executeUpdate();
                }
                AppUtil.evaluateDailyStreak(con, userId, today);
                AppUtil.writeJson(resp, "{\"ok\":true}");
                return;
            }

            if ("miss".equalsIgnoreCase(action)) {
                int taskId = parseTaskId(taskIdRaw, resp);
                if (taskId < 0) {
                    return;
                }
                String update = "UPDATE tasks SET " + c.status + " = 'missed' WHERE " + c.id + " = ? AND " + c.userId + " = ? AND "
                    + c.taskDate + " = ? AND " + c.status + " = 'pending'";
                try (PreparedStatement ps = con.prepareStatement(update)) {
                    ps.setInt(1, taskId);
                    ps.setInt(2, userId);
                    ps.setDate(3, Date.valueOf(today));
                    ps.executeUpdate();
                }
                AppUtil.evaluateDailyStreak(con, userId, today);
                AppUtil.writeJson(resp, "{\"ok\":true}");
                return;
            }

            if ("delete".equalsIgnoreCase(action) || "remove".equalsIgnoreCase(action)
                || "deleteTask".equalsIgnoreCase(action)) {
                int taskId = parseTaskId(taskIdRaw, resp);
                if (taskId < 0) {
                    return;
                }
                String del = "DELETE FROM tasks WHERE " + c.id + " = ? AND " + c.userId + " = ?";
                try (PreparedStatement ps = con.prepareStatement(del)) {
                    ps.setInt(1, taskId);
                    ps.setInt(2, userId);
                    ps.executeUpdate();
                }
                AppUtil.evaluateDailyStreak(con, userId, today);
                AppUtil.writeJson(resp, "{\"ok\":true}");
                return;
            }

            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "Unknown action");
        } catch (Exception e) {
            throw new ServletException("Task action failed", e);
        }
    }

    private int parseTaskId(String raw, HttpServletResponse resp) throws IOException {
        if (raw == null || raw.trim().isEmpty()) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "taskId required");
            return -1;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "invalid taskId");
            return -1;
        }
    }

    private TaskCols detectTaskCols(Connection con) throws Exception {
        Set<String> cols = new HashSet<>();
        try (PreparedStatement ps = con.prepareStatement("SHOW COLUMNS FROM tasks");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                cols.add(rs.getString("Field").toLowerCase());
            }
        }

        TaskCols c = new TaskCols();
        c.id = pick(cols, "id", "task_id");
        c.userId = pick(cols, "user_id", "uid", "student_id");
        c.title = pick(cols, "title", "task", "task_name", "name");
        c.status = pick(cols, "status", "task_status");
        c.reminder = pick(cols, "reminder_time", "reminder", "remind_time");
        c.taskDate = pick(cols, "task_date", "date", "task_day");

        if (c.id == null || c.userId == null || c.title == null || c.status == null || c.reminder == null || c.taskDate == null) {
            throw new IllegalStateException("tasks table schema not supported");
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
