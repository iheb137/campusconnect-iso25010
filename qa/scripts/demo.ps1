<#
  Démonstration des tests en soutenance (quelques secondes à 1 minute chacun).
  L'application doit être démarrée (start.bat) pour "e2e" et "api".

  .\qa\scripts\demo.ps1 junit    # tests JUnit de la suppression de compte (RG-14) et du workflow
  .\qa\scripts\demo.ps1 e2e      # un scénario Playwright visible dans le navigateur
  .\qa\scripts\demo.ps1 api      # collection Newman complète (API)
  .\qa\scripts\demo.ps1 rapports # ouvre les rapports générés dans le navigateur
#>
param([string]$Quoi = "junit")
$Root = Resolve-Path (Join-Path $PSScriptRoot "..\..")
Get-Content (Join-Path $Root "backend\.env") | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object {
  $k, $v = $_ -split '=', 2; Set-Item "env:$k" $v }
if ($env:JAVA_HOME) { $env:PATH = "$env:JAVA_HOME\bin;$env:PATH" }
$Mvn = if ($env:MAVEN_CMD) { $env:MAVEN_CMD } else { Join-Path $Root "backend\mvnw.cmd" }
$env:SHOW_SQL = "false"

switch ($Quoi) {
  "junit" {
    Push-Location (Join-Path $Root "backend")
    & $Mvn -B test "-Dtest=AccountDeletionTests,AccountRulesUnitTest,SessionCompletionTests" "-Djacoco.skip=true"
    Pop-Location
  }
  "e2e" {
    Push-Location (Join-Path $Root "frontend")
    $env:E2E_BASE_URL = "http://localhost:3010"
    npx playwright test --project=chromium --headed --workers=1 -g "FUN-WF-01"
    Pop-Location
  }
  "api" {
    Push-Location $Root
    npx newman run qa/newman/campusconnect.postman_collection.json --env-var "baseUrl=http://localhost:8280"
    Pop-Location
  }
  "rapports" {
    $r = Join-Path $Root "qa\reports"
    foreach ($f in @("jacoco\index.html", "surefire\surefire.html", "playwright\index.html", "newman\index.html",
                     "lighthouse\login.report.html", "ci\e2e-rapports\qa\reports\zap\zap-frontend.html",
                     "ci\docker-k6-rapports\k6\load-dashboard.html")) {
      $p = Join-Path $r $f; if (Test-Path $p) { Start-Process $p }
    }
  }
}
