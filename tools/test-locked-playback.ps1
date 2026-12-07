# Test the installed build with a parked, connected, locked Android phone.
# Records only Amazon playback metadata. Each case must replace the preceding track.
param(
    [string]$Adb = 'adb',
    [Parameter(Mandatory = $true)][string]$Report
)
$ErrorActionPreference='Stop'
$app='io.github.sinefromabove.musicbridge'
function Get-AmazonState {
 $dump=(& $adb shell dumpsys media_session) -join "`n"
 $block=[regex]::Match($dump,'(?ms)^      package=com\.amazon\.mp3\s*\n.*?(?=^    \S|\z)').Value
 $desc=[regex]::Match($block,'(?m)^      metadata: size=\d+, description=(.+)$').Groups[1].Value.Trim()
 $state=[regex]::Match($block,'state=PlaybackState \{state=([A-Z_]+)').Groups[1].Value
 return @{description=$desc;state=$state}
}
function IsLocked { return [bool]((& $adb shell dumpsys trust | Select-String '\(current\).*deviceLocked=1')) }
$cases=@(
 @("I'm So Sorry live Imagine Dragons","^I['’]m So Sorry.*live.*, Imagine Dragons,"),
 @('Billie Jean Michael Jackson','^Billie Jean(?: \[Explicit\])?, Michael Jackson,'),
 @('La solitudine di Laura Pausini','^La solitudine, Laura Pausini,'),
 @('Alors on danse de Stromae','^Alors on danse(?: \(Radio Edit\))?(?: \[Explicit\])?, Stromae,'),
 @('bad guy by Billie Eilish','^bad guy, Billie Eilish,'),
 @('Take On Me degli a-ha','^Take On Me(?: \([^)]*Remaster[^)]*\))?, a-ha,'),
 @('Enjoy the Silence dei Depeche Mode','^Enjoy the Silence(?: \([^)]*Remaster[^)]*\))?, Depeche Mode,'),
 @('Blinding Lights','^Blinding Lights, The Weeknd,'),
 @('Back to Black di Amy Winehouse','^Back to Black(?: \[Explicit\])?, Amy Winehouse,'),
 @('Someone Like You Adele','^Someone Like You, Adele,'),
 @('Voyage voyage de Desireless','^Voyage[, ]+voyage, D[eé]sireless,'),
 @('Hotel California live degli Eagles','^Hotel California.*live.*, Eagles,'),
 @("Che guaio l'amore di Seltz Men","^Che Guaio L['’]Amore, Seltsam,"),
 @("L'amore non mi basta live di Emma","^L['’]Amore Non Mi Basta.*live.*Amazon Music Original.*, Emma,"),
 @("I'm So Sorry Imagine Dragons","^I['’]m So Sorry, Imagine Dragons,"),
 @("I'm So Sorry live Imagine Dragons","^I['’]m So Sorry.*live.*, Imagine Dragons,"),
 @('Rolling in the Deep di Adele','^Rolling in the Deep(?: \[Explicit\])?, Adele,'),
 @('Yellow Coldplay','^Yellow, Coldplay,'),
 @('Hotel California live degli Eagles','^Hotel California.*live.*, Eagles,')
)
$results=@()
foreach ($c in $cases) {
 if ($c[0] -eq 'La solitudine di Laura Pausini') { & $adb shell cmd media_session dispatch pause; Start-Sleep -Seconds 2 }
 if(!(IsLocked)){throw 'Keyguard is not locked'}
 $quoted="'"+$c[0].Replace("'","'\''")+"'"
 $before=Get-AmazonState
 $sent=& $adb shell "am start -a android.media.action.MEDIA_PLAY_FROM_SEARCH -n $app/.MainActivity --es query $quoted" 2>&1
 if ($LASTEXITCODE -ne 0 -or ($sent -join ' ') -match 'Error:|Exception') { throw "Android rejected the test intent for $($c[0])" }
 if (!$results.Count) {
   # Reproduce the empty second command observed when the real controller connected.
   & $adb shell "am start -a android.media.action.MEDIA_PLAY_FROM_SEARCH -n $app/.MainActivity --es query ''" | Out-Null
 }
 $watch=[Diagnostics.Stopwatch]::StartNew()
 $observations=@()
 $consecutive=0
 do {
  Start-Sleep -Seconds 2
  $s=Get-AmazonState
  if (!$observations.Count -or $observations[-1].description -ne $s.description -or $observations[-1].state -ne $s.state) { $observations+=@{sec=[int]$watch.Elapsed.TotalSeconds;description=$s.description;state=$s.state} }
  if($s.state -eq 'PLAYING' -and $s.description -match $c[1] -and $s.description -ne $before.description){$consecutive++}else{$consecutive=0}
 }while($consecutive -lt 2 -and $watch.Elapsed.TotalSeconds -lt 38)
 $locked=IsLocked
 $result=[ordered]@{request=$c[0];confirmed=($consecutive -ge 2 -and $locked);locked=$locked;elapsed=[int]$watch.Elapsed.TotalSeconds;amazon=$s.description;state=$s.state;observations=$observations}
 $results += $result
 $results | ConvertTo-Json -Depth 6 | Set-Content -Encoding utf8 $report
 "$($result.confirmed) | $($result.request) | $($result.amazon) | $($result.state) | $($result.elapsed)s"
}
& $adb shell input keyevent 127
if ($results.confirmed -contains $false) { exit 1 }
