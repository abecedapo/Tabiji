# Lets an unpacked game update itself on a real Windows, starts it again and looks whether it is the new version:
#   tools/windows_update.ps1 -Update "--try-update" -Folder 0.13.1 -Shows 0.13.1
# Folder is where the new jars have to be, and Shows is the number that the new version says about itself.
# It ends with 2 if GitHub did not answer, which says nothing about the game.
param([string] $Update, [string] $Folder, [string] $Shows, [int] $Tries = 1)
$ErrorActionPreference = "Stop"
$exe = ".\Tabiji\Tabiji.exe"

foreach ($try in 1..$Tries) {
    if ($try -gt 1) { Start-Sleep -Seconds 90 }
    $run = Start-Process $exe -ArgumentList "`"$Update`"" -PassThru -Wait -RedirectStandardOutput update.txt
    Get-Content update.txt
    if ($run.ExitCode -ne 2) { break }
}
if ($run.ExitCode -eq 2) { exit 2 }
if ($run.ExitCode -ne 0) { throw "The update ended with $($run.ExitCode)" }

$window = Start-Process $exe -PassThru
Start-Sleep -Seconds 20
$window.Refresh()
if ($window.HasExited) { throw "The new version closed by itself with $($window.ExitCode)" }
Stop-Process -Id $window.Id -Force

if (Get-ChildItem "Tabiji\app\*.jar") { throw "The old jars are still there" }
if (-not (Get-ChildItem "Tabiji\app\$Folder\*.jar")) { throw "The new jars are missing" }
$run = Start-Process $exe -ArgumentList "--smoke" -PassThru -Wait -RedirectStandardOutput smoke.txt
Get-Content smoke.txt
if ($run.ExitCode -ne 0) { throw "The drawing test of the new version ended with $($run.ExitCode)" }
if (-not (Select-String -Path smoke.txt -SimpleMatch "Tabiji $Shows draws")) { throw "This is not version $Shows" }
exit 0
