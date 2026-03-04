param(
    [Parameter(Mandatory = $true)]
    [string]$TomcatHome,

    [Parameter(Mandatory = $false)]
    [string]$AppName = "StudyFlow"
)

$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
$localEnvScript = Join-Path $projectRoot "scripts\studyflow-env.ps1"
$webapp = Join-Path $projectRoot "webapp"
$src = Join-Path $projectRoot "src"
$classesDir = Join-Path $webapp "WEB-INF\classes"
$libDir = Join-Path $webapp "WEB-INF\lib"
$deployDir = Join-Path (Join-Path $TomcatHome "webapps") $AppName

if (!(Test-Path $TomcatHome)) {
    throw "Tomcat path not found: $TomcatHome"
}

$servletApi = Join-Path $TomcatHome "lib\servlet-api.jar"
if (!(Test-Path $servletApi)) {
    throw "servlet-api.jar not found at $servletApi"
}

$mysqlJar = Get-ChildItem -Path $libDir -Filter "mysql-connector*.jar" | Select-Object -First 1
if ($null -eq $mysqlJar) {
    throw "MySQL connector jar not found in $libDir. Add mysql-connector-j-8.x.x.jar first."
}

if (!(Test-Path $classesDir)) {
    New-Item -ItemType Directory -Force -Path $classesDir | Out-Null
}

if (Test-Path $localEnvScript) {
    Write-Host "Loading local env config from scripts/studyflow-env.ps1 ..."
    . $localEnvScript
}

Write-Host "Compiling Java sources..."
$cp = "$servletApi;$($mysqlJar.FullName)"
$javaFiles = Get-ChildItem -Path $src -Filter "*.java" | ForEach-Object { $_.FullName }
javac -cp $cp -d $classesDir $javaFiles

Write-Host "Deploying to Tomcat webapps/$AppName ..."
if (Test-Path $deployDir) {
    Remove-Item -Recurse -Force $deployDir
}
New-Item -ItemType Directory -Force -Path $deployDir | Out-Null
Copy-Item -Recurse -Force (Join-Path $webapp "*") $deployDir

Write-Host "Restarting Tomcat..."
$shutdown = Join-Path $TomcatHome "bin\shutdown.bat"
if (Test-Path $shutdown) {
    & $shutdown | Out-Null
    Start-Sleep -Seconds 2
}
$startup = Join-Path $TomcatHome "bin\startup.bat"
& $startup | Out-Null

Write-Host ""
Write-Host "StudyFlow deployed successfully."
Write-Host "Open: http://localhost:8080/$AppName/login.html"
Write-Host ""
Write-Host "DB env vars supported:"
Write-Host "  STUDYFLOW_DB_URL"
Write-Host "  STUDYFLOW_DB_USER"
Write-Host "  STUDYFLOW_DB_PASSWORD"
Write-Host ""
Write-Host "SMTP env vars supported:"
Write-Host "  STUDYFLOW_SMTP_ENABLED"
Write-Host "  STUDYFLOW_SMTP_HOST"
Write-Host "  STUDYFLOW_SMTP_PORT"
Write-Host "  STUDYFLOW_SMTP_STARTTLS"
Write-Host "  STUDYFLOW_SMTP_USER"
Write-Host "  STUDYFLOW_SMTP_PASS"
Write-Host "  STUDYFLOW_SMTP_FROM"
Write-Host "  STUDYFLOW_SMTP_FROM_NAME"
Write-Host "  STUDYFLOW_BASE_URL"
