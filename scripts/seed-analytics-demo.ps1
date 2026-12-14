param(
  [Parameter(Mandatory = $true)]
  [ValidatePattern('^[a-fA-F0-9]{24}$')]
  [string]$BranchId
)

$repoRoot = Split-Path -Parent $PSScriptRoot
$wrapper = Join-Path $repoRoot 'mvnw.cmd'
$arguments = "--branch-id=$BranchId"

Push-Location $repoRoot
try {
  & $wrapper '-Dspring-boot.run.main-class=com.dineaura.tools.ReportDemoSeedCli' `
    "-Dspring-boot.run.arguments=$arguments" 'spring-boot:run'
  if ($LASTEXITCODE -ne 0) {
    throw "Report demo seed failed with exit code $LASTEXITCODE."
  }
} finally {
  Pop-Location
}
