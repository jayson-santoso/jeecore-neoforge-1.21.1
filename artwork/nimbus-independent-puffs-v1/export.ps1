$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.Drawing
$source=[System.Drawing.Bitmap]::new((Join-Path $PSScriptRoot 'generated-source.png'))
$left=$source.Width;$top=$source.Height;$right=0;$bottom=0
for($y=0;$y -lt $source.Height;$y+=2){for($x=0;$x -lt $source.Width;$x+=2){
    $p=$source.GetPixel($x,$y)
    if($p.A -gt 180 -and $p.R -gt 155 -and $p.G -gt 180 -and $p.B -gt 195){
        $left=[Math]::Min($left,$x);$right=[Math]::Max($right,$x);$top=[Math]::Min($top,$y);$bottom=[Math]::Max($bottom,$y)
    }
}}
$puff=[System.Drawing.Bitmap]::new(8,8,[System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$graphics=[System.Drawing.Graphics]::FromImage($puff)
try{
    $graphics.Clear([System.Drawing.Color]::Transparent)
    $graphics.InterpolationMode=[System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
    $graphics.PixelOffsetMode=[System.Drawing.Drawing2D.PixelOffsetMode]::Half
    $graphics.DrawImage($source,[System.Drawing.Rectangle]::new(1,2,6,4),
        [System.Drawing.Rectangle]::FromLTRB($left,$top,$right+1,$bottom+1),[System.Drawing.GraphicsUnit]::Pixel)
}finally{$graphics.Dispose();$source.Dispose()}
$palette=@('EAF7FF','D1E6F7','B7D4ED') | ForEach-Object{[System.Drawing.ColorTranslator]::FromHtml('#'+$_)}
for($y=0;$y -lt 8;$y++){for($x=0;$x -lt 8;$x++){
    $pixel=$puff.GetPixel($x,$y)
    if($pixel.A -lt 128){$puff.SetPixel($x,$y,[System.Drawing.Color]::Transparent);continue}
    $best=$palette[0];$distance=[double]::MaxValue
    foreach($color in $palette){
        $d=[Math]::Pow($pixel.R-$color.R,2)+[Math]::Pow($pixel.G-$color.G,2)+[Math]::Pow($pixel.B-$color.B,2)
        if($d -lt $distance){$distance=$d;$best=$color}
    }
    $puff.SetPixel($x,$y,$best)
}}
try{
    $puff.Save((Join-Path $PSScriptRoot 'nimbus-trail-puff.png'),[System.Drawing.Imaging.ImageFormat]::Png)
    $preview=[System.Drawing.Bitmap]::new(128,128)
    $graphics=[System.Drawing.Graphics]::FromImage($preview)
    try{
        $graphics.Clear([System.Drawing.Color]::FromArgb(36,44,48))
        $graphics.InterpolationMode=[System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
        $graphics.PixelOffsetMode=[System.Drawing.Drawing2D.PixelOffsetMode]::Half
        $graphics.DrawImage($puff,0,0,128,128)
        $preview.Save((Join-Path $PSScriptRoot 'puff-preview.png'),[System.Drawing.Imaging.ImageFormat]::Png)
    }finally{$graphics.Dispose();$preview.Dispose()}
}finally{$puff.Dispose()}
$trail=[System.Drawing.Bitmap]::new((Join-Path $PSScriptRoot 'trail-before.png'))
try{
    # Pure asset separation: retain every body pixel and remove only the formerly baked puffs.
    for($y=0;$y -lt $trail.Height;$y++){for($x=36;$x -lt $trail.Width;$x++){$trail.SetPixel($x,$y,[System.Drawing.Color]::Transparent)}}
    $trail.Save((Join-Path $PSScriptRoot 'nimbus-wind-trail.png'),[System.Drawing.Imaging.ImageFormat]::Png)
}finally{$trail.Dispose()}
