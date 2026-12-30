$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.Speech
$s=[System.Speech.Synthesis.SpeechSynthesizer]::new()
$s.SelectVoice('Microsoft Irina Desktop')
$s.Rate=-1
$lines=Get-Content -Raw -Encoding utf8 ../the-presence/work/alllines.json | ConvertFrom-Json
$dest=(Resolve-Path work/v9).Path
for($i=73;$i -lt $lines.Count;$i++){
 $s.SetOutputToWaveFile("$dest\$i.wav")
 $s.Speak($lines[$i])
 $s.SetOutputToNull()
}
$s.Dispose()
Write-Output $lines.Count
