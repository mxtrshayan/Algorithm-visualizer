$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$jdkFolder = Get-ChildItem (Join-Path $projectRoot '.tools') -Directory -Filter 'jdk-21*' | Select-Object -First 1
if (-not $jdkFolder) { throw 'Java 21 is missing. Run scripts/setup.ps1 first.' }
$env:JAVA_HOME = $jdkFolder.FullName
$env:PATH = "$env:JAVA_HOME\bin;$projectRoot\.tools\apache-maven-3.9.11\bin;$env:PATH"
$env:CATALINA_HOME = Join-Path $projectRoot '.tools/apache-tomcat-10.1.42'
$env:CATALINA_BASE = Join-Path $projectRoot '.runtime/tomcat'
$env:CATALINA_TMPDIR = Join-Path $env:CATALINA_BASE 'temp'
$env:CATALINA_OPTS = '-Xms128m -Xmx768m -Dfile.encoding=UTF-8'
$maven = Join-Path $projectRoot '.tools/apache-maven-3.9.11/bin/mvn.cmd'
