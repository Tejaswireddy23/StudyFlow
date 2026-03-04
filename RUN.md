## StudyFlow Quick Run

1. Run MySQL schema:
```sql
source c:/Users/Admin/OneDrive/Desktop/StudyFlow/db/schema.sql;
```
If DB already exists from older version, run migration:
```sql
source c:/Users/Admin/OneDrive/Desktop/StudyFlow/db/migrate_v2.sql;
```

2. Put MySQL connector jar in:
`webapp/WEB-INF/lib`  
Example file: `mysql-connector-j-8.3.0.jar`

3. (Optional) Set DB env vars in PowerShell:
```powershell
$env:STUDYFLOW_DB_URL="jdbc:mysql://localhost:3306/studyflow?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:STUDYFLOW_DB_USER="root"
$env:STUDYFLOW_DB_PASSWORD="root"
```

4. (Optional) Enable real email sending (verification/reset):
```powershell
$env:STUDYFLOW_SMTP_ENABLED="true"
$env:STUDYFLOW_SMTP_HOST="smtp.gmail.com"
$env:STUDYFLOW_SMTP_PORT="587"
$env:STUDYFLOW_SMTP_STARTTLS="true"
$env:STUDYFLOW_SMTP_USER="yourmail@gmail.com"
$env:STUDYFLOW_SMTP_PASS="your_16_char_app_password"
$env:STUDYFLOW_SMTP_FROM="yourmail@gmail.com"
$env:STUDYFLOW_SMTP_FROM_NAME="StudyFlow"
$env:STUDYFLOW_BASE_URL="http://localhost:8080/StudyFlow"
```
To avoid setting vars every time, copy this file once and edit values:
`scripts/studyflow-env.sample.ps1` -> `scripts/studyflow-env.ps1`
The run script auto-loads `scripts/studyflow-env.ps1` if present.

Notes:
- For Gmail, use App Password (normal Gmail password will fail).
- If SMTP is not enabled, StudyFlow prints mails in server logs (dev mode).

5. Run one command to compile + deploy + start Tomcat:
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\run-studyflow.ps1 -TomcatHome "C:\apache-tomcat-9.0.xx"
```

6. Open:
`http://localhost:8080/StudyFlow/login.html`

7. New auth pages:
- `verify.html`
- `forgot-password.html`
- `reset-password.html`
