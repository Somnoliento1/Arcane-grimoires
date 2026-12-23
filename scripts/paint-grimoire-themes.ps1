param([string]$dir=(Join-Path $PSScriptRoot "../src/main/resources/assets/arcane_grimoires/textures/entity/grimoire"))
Add-Type -AssemblyName System.Drawing
$source=[Drawing.Bitmap]::new((Join-Path $dir 'grimoire_base.png'))
# Keep the UV paint generator tied to the same twelve palette definitions as Java.
$themePath=Join-Path $PSScriptRoot '../src/main/java/com/arcanegrimoires/client/vfx/GrimoireVisualTheme.java'
$themeText=Get-Content -LiteralPath $themePath -Raw
$palettes=@()
foreach($m in [regex]::Matches($themeText,'entry\("([^"]+)",0x([0-9A-Fa-f]+),0x([0-9A-Fa-f]+),0x([0-9A-Fa-f]+),0x([0-9A-Fa-f]+),0x([0-9A-Fa-f]+)\)')){
    $palette=@($m.Groups[1].Value)
    for($i=2;$i -le 6;$i++){$palette+=[Convert]::ToInt32($m.Groups[$i].Value,16)}
    $palettes+=,$palette
}
if($palettes.Count -ne 12){throw "Expected 12 registered palettes; got $($palettes.Count)"}
function Shade($hex,$delta,$alpha=255) {
  $r=[Math]::Clamp((($hex -shr 16) -band 255)+$delta,0,255);$g=[Math]::Clamp((($hex -shr 8) -band 255)+$delta,0,255);$b=[Math]::Clamp(($hex -band 255)+$delta,0,255)
  [Drawing.Color]::FromArgb($alpha,$r,$g,$b)
}
foreach($p in $palettes){
  $img=[Drawing.Bitmap]::new(128,128,[Drawing.Imaging.PixelFormat]::Format32bppArgb)
  $glow=[Drawing.Bitmap]::new(128,128,[Drawing.Imaging.PixelFormat]::Format32bppArgb)
  for($y=0;$y -lt 64;$y++){for($x=0;$x -lt 68;$x++){
    $src=$source.GetPixel($x,$y);if($src.A -eq 0){continue}
    $noise=(($x*13+$y*17+$x*$y*7)%13)-6;$em=$false
    if($y -lt 27 -and $x -lt 48) {
      $color=$p[1];$dx=$x%24;$dy=$y-11
      $delta=$noise-1
      if($dy -ge 0 -and ($dx -lt 11 -or ($dx -ge 12 -and $dx -le 22))){
        $u=if($dx -lt 11){$dx}else{$dx-12}
        if($u -eq 0 -or $u -eq 10 -or $dy -eq 0 -or $dy -eq 15){$delta=-9}
        elseif($u -eq 1 -or $u -eq 9 -or $dy -eq 1 -or $dy -eq 14){$delta=14}
        elseif(($u -eq 2 -or $u -eq 8) -and ($dy -in 3,12)){$color=$p[2];$delta=-37}
      }
    }elseif($y -lt 27 -and $x -ge 48){
      if($y -lt 18){$color=$p[1];$delta=8+$noise;if(($x-48)%3 -eq 0){$delta+=8}}
      else{$color=$p[2];$delta=if(($y-18)%3 -eq 0){20}else{-9+$noise}}
    }elseif($y -ge 27 -and $y -lt 51){
      $color=$p[3];$du=$x%22;$dv=$y-27
      $delta=$noise-4
      if($dv -ge 10){
        if($du -eq 10 -or $du -eq 21){$delta=if($dv%2 -eq 0){-29}else{-8}}
        elseif(($dv -in 13,15,17,19,21) -and ($du%11 -ge 2) -and ($du%11 -le 7)){
          # Sparse etched ink lines; no words are baked into the pages.
          $delta=-30-(($du+$dv)%3)*9
        }
      }elseif($dv%3 -eq 0){$delta=-15}
    }elseif($y -ge 51){
      $color=$p[2];$delta=$noise+8
      if($x -lt 12 -and $y -lt 61){$color=$p[4];$delta=if(($x+$y)%4 -eq 0){-32}else{5};$em=$true}
      elseif($x -ge 36 -and $x -lt 44 -and $y -lt 57){$color=$p[5];$delta=if(($x+$y)%3 -eq 0){20}else{-7};$em=$true}
      elseif(($x+$y)%4 -eq 0){$delta=-19}
    }else{$color=$p[1];$delta=$noise}
    $main=Shade $color $delta $src.A;$img.SetPixel($x,$y,$main)
    if($em){$glow.SetPixel($x,$y,(Shade $color 5 225))}
  }}
  $img.Save((Join-Path $dir ($p[0]+'.png')),[Drawing.Imaging.ImageFormat]::Png);$glow.Save((Join-Path $dir ($p[0]+'_glow.png')),[Drawing.Imaging.ImageFormat]::Png)
  $img.Dispose();$glow.Dispose()
}
$source.Dispose()

