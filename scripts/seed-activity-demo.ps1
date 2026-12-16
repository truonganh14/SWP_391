param(
  [Parameter(Mandatory = $true)]
  [ValidatePattern('^[a-fA-F0-9]{24}$')]
  [string]$BranchId
)

$repoRoot = Split-Path -Parent $PSScriptRoot
$wrapper = Join-Path $repoRoot 'mvnw.cmd'
$classpathFile = 'target/activity-demo-classpath.txt'

Push-Location $repoRoot
try {
  & $wrapper "-Dmdep.outputFile=$classpathFile" 'dependency:build-classpath'
  if ($LASTEXITCODE -ne 0) {
    throw "Could not assemble runtime classpath (exit code $LASTEXITCODE)."
  }

  $dependencies = Get-Content -Raw $classpathFile
  $runtimeClasspath = 'target/classes;' + $dependencies
  & java -cp $runtimeClasspath 'com.dineaura.tools.ActivityDemoSeedCli' `
    '--spring.profiles.active=atlas' "--branch-id=$BranchId"
  if ($LASTEXITCODE -ne 0) {
    throw "Activity demo seed failed with exit code $LASTEXITCODE."
  }
} finally {
  Pop-Location
}
