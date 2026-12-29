# Cuts and encodes the CC0 recordings used by the Ash Supernova, the End of Space and the ruined coliseum.
# Sources and authors: src/main/resources/assets/arcane_grimoires/sounds/credits.txt
#   powershell -File scripts/sounds.ps1 -ffmpeg <ffmpeg.exe> -from <folder with freesound/ and kenney/> -to <sounds folder>
param([string]$ffmpeg, [string]$from, [string]$to)

function Get-Peak([string]$file) {
    $log = cmd /c "`"$ffmpeg`" -hide_banner -i `"$file`" -af volumedetect -f null - 2>&1"
    [double]::Parse([regex]::Match(($log -join "`n"), 'max_volume: (-?[\d.]+) dB').Groups[1].Value, [cultureinfo]::InvariantCulture)
}

# Positional sounds must be mono. Every file ends up peaking at -2 dB.
function Convert-Sound([string]$name, [string[]]$sources, [string]$graph) {
    $out = Join-Path $to "$name.ogg"
    New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null
    $inputs = @(); foreach ($s in $sources) { $inputs += '-i', (Get-ChildItem (Join-Path $from $s))[0].FullName }
    $raw = Join-Path $env:TEMP 'grimoire-sound.wav'
    & $ffmpeg -hide_banner -y -loglevel error @inputs -filter_complex $graph -ac 1 -ar 44100 -c:a pcm_f32le $raw
    $gain = (-2 - (Get-Peak $raw)).ToString([cultureinfo]::InvariantCulture)
    & $ffmpeg -hide_banner -y -loglevel error -i $raw -af "volume=${gain}dB" -map_metadata -1 -c:a libvorbis -q:a 4 $out
    Remove-Item $raw
}

$mono = 'aformat=channel_layouts=mono,aresample=44100'
$attack = 'silenceremove=start_periods=1:start_threshold=-30dB'

# The build-up is slowed so that it breaks at the end of the 6 s charge, over a bed of lava.
Convert-Sound 'supernova/charge' 'freesound/886827_*', 'freesound/474850_*' `
    "[0]$mono,asetrate=32600,aresample=44100,atrim=0:6.2[a];[1]$mono,atrim=0:6.2,afade=t=in:d=2,volume=1.4[b];[a][b]amix=inputs=2:normalize=0,afade=t=out:st=5.95:d=0.25"
Convert-Sound 'supernova/launch' 'freesound/683179_*' "[0]$mono,$attack,afade=t=out:st=1.1:d=0.3"
Convert-Sound 'supernova/pressure' 'freesound/608429_*' "[0]$mono,atrim=0:4.7,afade=t=out:st=3.4:d=1.3"
Convert-Sound 'supernova/burst' 'freesound/186932_*', 'kenney/scifi/Audio/explosionCrunch_000.ogg' `
    "[0]$mono,atrim=1.35:4.2,asetpts=PTS-STARTPTS,afade=t=in:d=0.02[a];[1]$mono,volume=1.3[b];[a][b]amix=inputs=2:normalize=0,alimiter=limit=0.9"
Convert-Sound 'supernova/blast' 'freesound/259300_*', 'kenney/scifi/Audio/lowFrequency_explosion_000.ogg' `
    "[0]$mono,atrim=0:8.4[a];[1]$mono,volume=1.2[b];[a][b]amix=inputs=2:normalize=0,alimiter=limit=0.9,afade=t=out:st=6.9:d=1.5"

Convert-Sound 'big_bang/ring' 'freesound/202003_*' "[0]$mono,$attack,atrim=0:5,afade=t=out:st=2.5:d=2.5"
Convert-Sound 'big_bang/surge' 'freesound/814053_*' "[0]$mono,atrim=0:3.5,afade=t=out:st=1.4:d=2.1"
Convert-Sound 'big_bang/open' 'freesound/647712_*' "[0]$mono,atrim=0:6,afade=t=out:st=4:d=2"
# The last second of the reversed cymbal: it peaks as the explosion starts, 20 ticks later.
Convert-Sound 'big_bang/collapse' 'freesound/110218_*' "[0]$mono,atrim=2.05:3.05,asetpts=PTS-STARTPTS,afade=t=in:d=0.1,afade=t=out:st=0.97:d=0.03"

Convert-Sound 'coliseum/horn' 'freesound/539956_*' "[0]$mono,atrim=0:4.3,afade=t=out:st=3.3:d=1"
Convert-Sound 'coliseum/gate' 'freesound/637583_*' "[0]$mono,atrim=0.35:4.8,asetpts=PTS-STARTPTS,afade=t=in:d=0.05,afade=t=out:st=3.4:d=1"
Convert-Sound 'coliseum/crowd' 'freesound/365132_*' "[0]$mono,atrim=0:12.8,acompressor=threshold=0.08:ratio=3:attack=20:release=300,afade=t=in:d=0.3,afade=t=out:st=9.3:d=3.5"
Convert-Sound 'coliseum/champion_roar' 'freesound/344903_*' "[0]$mono,atrim=0.15:2.2,asetpts=PTS-STARTPTS,afade=t=out:st=1.75:d=0.3"
Convert-Sound 'coliseum/champion_sweep' 'freesound/475135_*' "[0]$mono,atrim=0.08:0.75,asetpts=PTS-STARTPTS,afade=t=out:st=0.55:d=0.12"
Convert-Sound 'coliseum/net_throw' 'freesound/473583_*' "[0]$mono,atrim=0.06:0.43,asetpts=PTS-STARTPTS"
Convert-Sound 'coliseum/net_catch' 'freesound/368995_*' "[0]$mono,atrim=0.55:1.9,asetpts=PTS-STARTPTS,acompressor=threshold=0.1:ratio=3,afade=t=out:st=0.95:d=0.4"
Convert-Sound 'coliseum/altar' 'kenney/impact/Audio/impactBell_heavy_000.ogg' "[0]$mono"
