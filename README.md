diff --git a/c:\Users\Admin\OneDrive\Desktop\StudyFlow\README.md b/c:\Users\Admin\OneDrive\Desktop\StudyFlow\README.md
new file mode 100644
--- /dev/null
+++ b/c:\Users\Admin\OneDrive\Desktop\StudyFlow\README.md
@@ -0,0 +1,81 @@
+# StudyFlow
+
+StudyFlow is a Core Java (Servlet-based) student productivity web app with:
+- authentication (register, login, email/code verification, forgot password)
+- profile + dashboard
+- daily task tracking with streaks
+- subject/library management with PDF upload
+- focus timer / pomodoro support
+- dark themed UI with time-based theme behavior
+
+## Tech Stack
+- Core Java Servlets
+- Apache Tomcat 9
+- MySQL
+- HTML, CSS, JavaScript (no frontend framework)
+
+## Project Structure
+- `src/` - Java servlets and utilities
+- `webapp/` - HTML/CSS/JS and `WEB-INF`
+- `db/` - schema + migrations
+- `scripts/` - compile/deploy/start scripts
+
+## Prerequisites
+- JDK (Java 17+ recommended)
+- MySQL running locally
+- Tomcat 9 installed
+
+## Database Setup
+Run schema:
+```sql
+source c:/Users/Admin/OneDrive/Desktop/StudyFlow/db/schema.sql;
+```
+
+If upgrading from old DB version:
+```sql
+source c:/Users/Admin/OneDrive/Desktop/StudyFlow/db/migrate_v2.sql;
+```
+
+## Configure Local Environment
+Create a local config file (do not commit secrets):
+
+1. Copy:
+`scripts/studyflow-env.sample.ps1` -> `scripts/studyflow-env.ps1`
+2. Update DB and SMTP values in `scripts/studyflow-env.ps1`
+
+`scripts/studyflow-env.ps1` is ignored by git.
+
+## Run the Project
+```powershell
+powershell -ExecutionPolicy Bypass -File .\scripts\run-studyflow.ps1 -TomcatHome "C:\Program Files\Apache Software Foundation\Tomcat 9.0"
+```
+
+Open:
+`http://localhost:8080/StudyFlow/login.html`
+
+## Email Verification Behavior
+- If SMTP is configured correctly, verification email is queued/sent.
+- If SMTP is unavailable or rejected, StudyFlow uses dev fallback and shows verification code in the verify page.
+- Gmail SMTP usually requires App Password authentication from Google account settings.
+
+## Main Features
+- Register/Login
+- Email + code verification
+- Forgot/Reset password
+- Profile details (name, class/semester, year, goal, about me, photo URL)
+- Daily quote + greeting
+- Daily tasks (add/done/delete) + streak logic
+- Subjects split into Semester and Skill categories
+- Multiple PDF upload per subject
+- Embedded/downloadable PDF access
+- Focus timer + pomodoro presets
+- Resume section in dashboard/profile flow
+
+## Common Issues
+- **Page not found**: Use exact app path with case: `/StudyFlow/...`
+- **Mail not coming**: check SMTP credentials; use dev code fallback on verify page
+- **Cannot login after register**: verify account first
+- **UI looks stale**: hard refresh browser (`Ctrl+F5`)
+
+## Security Note
+Never commit real passwords, SMTP secrets, or personal tokens to GitHub.
