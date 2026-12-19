Add-Type -AssemblyName System.Drawing
function Resize-Pixels([string]$path, [int]$width, [int]$height) {
    $inputImage = [System.Drawing.Bitmap]::new($path)
    $outputImage = [System.Drawing.Bitmap]::new($width, $height, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $graphics = [System.Drawing.Graphics]::FromImage($outputImage)
    try {
        $graphics.Clear([System.Drawing.Color]::Transparent)
        $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
        $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
        $graphics.DrawImage($inputImage, 0, 0, $width, $height)
    } finally { $graphics.Dispose(); $inputImage.Dispose() }
    return $outputImage
}
function Is-Cloud([System.Drawing.Color]$pixel) {
    return $pixel.A -ge 180 -and $pixel.R -ge 155 -and $pixel.G -ge 180 -and $pixel.B -ge 195
}
function Nearest-Cloud([System.Drawing.Color]$pixel, $palette) {
    $best = $palette[0]; $distance = [double]::MaxValue
    foreach ($color in $palette) {
        $d = [Math]::Pow($pixel.R-$color.R,2) + [Math]::Pow($pixel.G-$color.G,2) + [Math]::Pow($pixel.B-$color.B,2)
        if ($d -lt $distance) { $distance = $d; $best = $color }
    }
    return $best
}
function Save-Preview($sprite, [string]$filename, [int]$scale) {
    $preview = [System.Drawing.Bitmap]::new($sprite.Width*$scale, $sprite.Height*$scale)
    $graphics = [System.Drawing.Graphics]::FromImage($preview)
    try {
        $graphics.Clear([System.Drawing.Color]::FromArgb(36,44,48))
        $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
        $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
        $graphics.DrawImage($sprite, 0, 0, $preview.Width, $preview.Height)
        $preview.Save((Join-Path $PSScriptRoot $filename), [System.Drawing.Imaging.ImageFormat]::Png)
    } finally { $graphics.Dispose(); $preview.Dispose() }
}
$trail = [System.Drawing.Bitmap]::new((Join-Path $PSScriptRoot 'trail-original.png'))
$trailGenerated = Resize-Pixels (Join-Path $PSScriptRoot 'trail-generated.png') 64 112
$trailPalette = @('EAF7FF','D1E6F7','B7D4ED') | ForEach-Object { [System.Drawing.ColorTranslator]::FromHtml('#'+$_) }
try {
    for ($frame=0; $frame -lt 7; $frame++) {
        $originalSum=0; $originalCount=0; $generatedSum=0; $generatedCount=0
        for ($y=2; $y -lt 14; $y++) {
            for ($x=26; $x -le 31; $x++) {
                if ($trail.GetPixel($x,$frame*16+$y).A -gt 128) { $originalSum+=$y; $originalCount++ }
                if (Is-Cloud $trailGenerated.GetPixel($x,$frame*16+$y)) { $generatedSum+=$y; $generatedCount++ }
            }
        }
        $shift = if ($originalCount -gt 0 -and $generatedCount -gt 0) { [int][Math]::Round($generatedSum/$generatedCount-$originalSum/$originalCount) } else { 0 }
        for ($y=0; $y -lt 16; $y++) {
            for ($x=30; $x -lt 64; $x++) {
                $color = [System.Drawing.Color]::Transparent
                if ($x -le 46 -and $y -ge 4 -and $y -le 12) {
                    $sampleY = [int][Math]::Clamp($y+$shift,0,15)
                    $pixel = $trailGenerated.GetPixel($x,$frame*16+$sampleY)
                    if (Is-Cloud $pixel) { $color = Nearest-Cloud $pixel $trailPalette }
                }
                $trail.SetPixel($x,$frame*16+$y,$color)
            }
        }
    }
    $trail.Save((Join-Path $PSScriptRoot 'nimbus-wind-trail.png'), [System.Drawing.Imaging.ImageFormat]::Png)
    Save-Preview $trail 'trail-contact-sheet.png' 5
} finally { $trail.Dispose(); $trailGenerated.Dispose() }
$burst = [System.Drawing.Bitmap]::new((Join-Path $PSScriptRoot 'cloudburst-original.png'))
$burstGenerated = Resize-Pixels (Join-Path $PSScriptRoot 'cloudburst-generated.png') 64 256
$burstPalette = @('F0FAFF','D8ECF9','BFDAF0','A8CBE3') | ForEach-Object { [System.Drawing.ColorTranslator]::FromHtml('#'+$_) }
try {
    for ($y=0; $y -lt 256; $y++) {
        for ($x=0; $x -lt 64; $x++) {
            $original = $burst.GetPixel($x,$y)
            if ($original.A -eq 0) { continue }
            $generated = $burstGenerated.GetPixel($x,$y)
            # Reuse only the generated shading; preserve the original silhouette/alpha exactly.
            $color = if (Is-Cloud $generated) { Nearest-Cloud $generated $burstPalette } else { $original }
            $burst.SetPixel($x,$y,[System.Drawing.Color]::FromArgb($original.A,$color))
        }
    }
    $burst.Save((Join-Path $PSScriptRoot 'nimbus-cloudburst.png'), [System.Drawing.Imaging.ImageFormat]::Png)
    Save-Preview $burst 'cloudburst-contact-sheet.png' 4
} finally { $burst.Dispose(); $burstGenerated.Dispose() }
