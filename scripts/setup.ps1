$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$projectRoot = Split-Path $PSScriptRoot -Parent
$toolRoot = Join-Path $projectRoot '.tools'
New-Item -ItemType Directory -Force $toolRoot | Out-Null
if (-not (Get-ChildItem $toolRoot -Directory -Filter 'jdk-21*')) {
    $package = (Invoke-RestMethod 'https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse')[0].binary.package
    $archive = Join-Path $toolRoot 'jdk.zip'
    Invoke-WebRequest -UseBasicParsing $package.link -OutFile $archive
    if ((Get-FileHash $archive -Algorithm SHA256).Hash -ne $package.checksum) { throw 'JDK checksum verification failed.' }
    Expand-Archive $archive $toolRoot -Force
}
foreach ($item in @(
    @{ Folder='apache-maven-3.9.11'; Url='https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.11/apache-maven-3.9.11-bin.zip'; Archive='maven.zip' },
    @{ Folder='apache-tomcat-10.1.42'; Url='https://repo.maven.apache.org/maven2/org/apache/tomcat/tomcat/10.1.42/tomcat-10.1.42.zip'; Archive='tomcat.zip' }
)) {
    if (-not (Test-Path (Join-Path $toolRoot $item.Folder))) {
        $archive = Join-Path $toolRoot $item.Archive
        Invoke-WebRequest -UseBasicParsing $item.Url -OutFile $archive
        $expected = (Invoke-RestMethod ($item.Url + '.sha512')).Trim().Split(' ')[0]
        if ((Get-FileHash $archive -Algorithm SHA512).Hash -ne $expected) { throw "Checksum verification failed for $($item.Folder)." }
        Expand-Archive $archive $toolRoot -Force
    }
}
. (Join-Path $PSScriptRoot 'env.ps1')
foreach ($directory in @('conf','logs','temp','webapps','work')) {New-Item -ItemType Directory -Force (Join-Path $env:CATALINA_BASE $directory) | Out-Null}
Copy-Item "$env:CATALINA_HOME/conf/*" "$env:CATALINA_BASE/conf" -Force
$serverFile = Join-Path $env:CATALINA_BASE 'conf/server.xml'
$serverXml = Get-Content $serverFile -Raw
$serverXml = $serverXml.Replace('port="8080" protocol="HTTP/1.1"','port="8080" address="127.0.0.1" protocol="HTTP/1.1"').Replace('port="8005" shutdown="SHUTDOWN"','port="8005" address="127.0.0.1" shutdown="SHUTDOWN"')
Set-Content $serverFile $serverXml -Encoding UTF8
Write-Host 'Java 21, Maven, and Tomcat are configured locally.'
& $maven -B -ntp -f (Join-Path $projectRoot 'pom.xml') "-Dmaven.repo.local=$projectRoot/.m2/repository" verify
if ($LASTEXITCODE -ne 0) { throw 'Maven build failed.' }
