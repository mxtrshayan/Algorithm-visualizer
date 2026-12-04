param([switch]$SkipBuild)
. (Join-Path $PSScriptRoot 'env.ps1')
if (-not (Test-Path "$env:CATALINA_BASE/conf/server.xml")) { throw 'Run scripts/setup.ps1 to configure Tomcat first.' }
if (-not $SkipBuild) {
    & $maven -B -ntp -f (Join-Path $projectRoot 'pom.xml') "-Dmaven.repo.local=$projectRoot/.m2/repository" verify
    if ($LASTEXITCODE -ne 0) { throw 'Build failed; deployment stopped.' }
}
Copy-Item (Join-Path $projectRoot 'target/algo-studio.war') (Join-Path $env:CATALINA_BASE 'webapps/algo-studio.war') -Force
Write-Host 'Algo Studio: http://localhost:8080/algo-studio/'
& "$env:CATALINA_HOME/bin/catalina.bat" run
