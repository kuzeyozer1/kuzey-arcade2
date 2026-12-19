$ErrorActionPreference = 'Stop'
$links = (Invoke-RestMethod 'https://net-secondary.web.minecraft-services.net/api/v1.0/download/links').result.links
$url = ($links | Where-Object { $_.downloadType -eq 'serverBedrockWindows' }).downloadUrl
Write-Host "Downloading $url"
$zip = Join-Path $env:TEMP 'bedrock-server.zip'
$tmp = Join-Path $env:TEMP 'bedrock-server'
# minecraft.net only answers browsers.
$agent = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36'
Invoke-WebRequest $url -OutFile $zip -UseBasicParsing -UserAgent $agent
if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
Expand-Archive $zip $tmp
$here = (Get-Location).Path
Get-ChildItem $tmp -Recurse -File | ForEach-Object {
  $dest = Join-Path $here $_.FullName.Substring($tmp.Length + 1)
  if (-not (Test-Path $dest)) {
    New-Item -ItemType Directory -Force -Path (Split-Path $dest) | Out-Null
    Copy-Item $_.FullName $dest
  }
}
Remove-Item $zip, $tmp -Recurse -Force
