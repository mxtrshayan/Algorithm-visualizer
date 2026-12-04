. (Join-Path $PSScriptRoot 'env.ps1')
& $maven -B -ntp -f (Join-Path $projectRoot 'pom.xml') "-Dmaven.repo.local=$projectRoot/.m2/repository" verify
if ($LASTEXITCODE -ne 0) { throw 'Verification failed.' }
