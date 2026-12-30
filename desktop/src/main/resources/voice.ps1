# Speaks for ComputerVoice.kt. It gets one line for each text: a letter for how, and the text as base64.
# This file must not contain double quotes, because it is handed over as one argument.
$ErrorActionPreference = 'Stop'
$language = $env:TABIJI_LANGUAGE
$mode = $null

# The newer voices, which is where Windows puts what one adds in the settings.
try {
    Add-Type -AssemblyName System.Runtime.WindowsRuntime
    $null = [Windows.Media.SpeechSynthesis.SpeechSynthesizer, Windows.Media.SpeechSynthesis, ContentType = WindowsRuntime]
    $found = [Windows.Media.SpeechSynthesis.SpeechSynthesizer]::AllVoices | Where-Object { $_.Language -eq $language } | Select-Object -First 1
    if ($found) {
        $new = New-Object Windows.Media.SpeechSynthesis.SpeechSynthesizer
        $new.Voice = $found
        $wait = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
        $wait = $wait.MakeGenericMethod([Windows.Media.SpeechSynthesis.SpeechSynthesisStream])
        $mode = 'new'
    }
} catch { $mode = $null }

# The older ones, which some computers have instead.
if (-not $mode) {
    try {
        Add-Type -AssemblyName System.Speech
        $old = New-Object System.Speech.Synthesis.SpeechSynthesizer
        $found = $old.GetInstalledVoices() | Where-Object { $_.Enabled -and $_.VoiceInfo.Culture.Name -eq $language } | Select-Object -First 1
        if ($found) { $old.SelectVoice($found.VoiceInfo.Name); $mode = 'old' }
    } catch { $mode = $null }
}

if (-not $mode) { [Console]::Out.WriteLine('none'); exit 0 }

function Sound($text, $slow) {
    if ($mode -eq 'new') {
        try { $new.Options.SpeakingRate = $(if ($slow) { 0.6 } else { 0.9 }) } catch { }
        $task = $wait.Invoke($null, @($new.SynthesizeTextToStreamAsync($text)))
        $null = $task.Wait(10000)
        $from = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($task.Result)
        $into = New-Object System.IO.MemoryStream
        $from.CopyTo($into)
    } else {
        $old.Rate = $(if ($slow) { -5 } else { -1 })
        $into = New-Object System.IO.MemoryStream
        $old.SetOutputToWaveStream($into)
        $old.Speak($text)
        $old.SetOutputToNull()
    }
    $into.Position = 0
    return , $into
}

$player = New-Object System.Media.SoundPlayer
[Console]::Out.WriteLine('ready')
while ($null -ne ($line = [Console]::In.ReadLine())) {
    try {
        $player.Stop()
        if ($line.Length -lt 3) { continue }
        $text = [System.Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($line.Substring(2)))
        $sound = Sound $text ($line[0] -eq 's')
        if ($line[0] -eq 't') { [Console]::Out.WriteLine($sound.Length); continue }
        $player.Stream = $sound
        $player.Load()
        $player.Play()
    } catch {
        if ($line[0] -eq 't') { [Console]::Out.WriteLine('0') }
    }
}
