$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (-not (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
    $jdk = Get-ChildItem "$HOME\.vscode\extensions\redhat.java-*\jre\*" -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Path "$($_.FullName)\bin\javac.exe" } | Select-Object -First 1
    if ($jdk) { $env:JAVA_HOME = $jdk.FullName }
}
if (Test-Path "$env:JAVA_HOME\bin\java.exe") { $env:Path="$env:JAVA_HOME\bin;$env:Path" }
$jar = 'target\krikbuzz-1.0.0.jar'
if (-not (Test-Path $jar)) { throw 'Build the app first with npm.cmd run build and mvn.cmd package.' }
$ai = $null
try {
    if (!$env:LLM_URL -and (Test-Path '.local\qwen.gguf')) {
        $ai = Start-Process -FilePath 'node.exe' -ArgumentList 'scripts/ai.mjs' -WindowStyle Hidden -PassThru
    }
    java -jar $jar
} finally {
    if ($ai -and !$ai.HasExited) { Stop-Process -Id $ai.Id }
}
