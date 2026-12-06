param([ValidateSet('exe','msi')][string]$Type = 'exe')
$ErrorActionPreference = 'Stop'
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root
./mvnw.cmd -pl app clean verify -Ppackage
$Jar = Get-ChildItem 'app/target/wayfar-*.jar' | Where-Object { $_.Name -notmatch 'original-' } | Select-Object -First 1
if (-not $Jar) { throw 'Application JAR not found' }
$Version = $Jar.BaseName -replace '^wayfar-', ''
$PackageInput = Join-Path ([System.IO.Path]::GetTempPath()) ([System.Guid]::NewGuid().ToString())
New-Item -ItemType Directory -Force $PackageInput | Out-Null
Copy-Item $Jar.FullName $PackageInput
Copy-Item 'app/target/modules/*.jar' $PackageInput
$Version = $Version -replace '-SNAPSHOT$', ''
New-Item -ItemType Directory -Force dist | Out-Null
jpackage --type $Type --name Wayfar --app-version $Version `
  --input $PackageInput --main-jar $Jar.Name `
  --icon 'app/src/main/resources/africa/jopen/wayfar/ui/app-icon.ico' `
  --main-class africa.jopen.wayfar.WayfarApp --dest dist `
  --vendor Wayfar --description 'Wayfar SSH and SFTP client' `
  --java-options '--enable-native-access=javafx.graphics' `
  --java-options '--add-reads=africa.jopen.wayfar=ALL-UNNAMED' `
  --java-options '--add-reads=com.techsenger.jeditermfx.core=ALL-UNNAMED' `
  --jlink-options '--strip-debug --no-header-files --no-man-pages --compress=2'
if ($LASTEXITCODE -ne 0) { throw "jpackage failed: $LASTEXITCODE" }
Remove-Item -Recurse -Force $PackageInput
Write-Host "Installer created under $Root/dist"
