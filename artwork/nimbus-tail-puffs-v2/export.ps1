$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
Add-Type -ReferencedAssemblies System.Drawing.Common,System.Drawing.Primitives,System.Collections,System.Runtime -TypeDefinition @'
using System;
using System.Drawing;
using System.Collections.Generic;
public static class TrailPuffRegions {
    public static bool Cloud(Color p) { return p.A>=180 && p.R>=155 && p.G>=180 && p.B>=195; }
    public static List<Rectangle> Find(Bitmap bitmap, int frame) {
        bool[,] visited=new bool[64,16];
        var found=new List<Tuple<int,Rectangle>>();
        for(int y=3;y<=13;y++) for(int x=36;x<64;x++) {
            if(visited[x,y] || !Cloud(bitmap.GetPixel(x,frame*16+y))) continue;
            var queue=new Queue<Point>(); queue.Enqueue(new Point(x,y)); visited[x,y]=true;
            int minX=x,maxX=x,minY=y,maxY=y,count=0;
            while(queue.Count>0) {
                var p=queue.Dequeue(); count++;
                minX=Math.Min(minX,p.X);maxX=Math.Max(maxX,p.X);minY=Math.Min(minY,p.Y);maxY=Math.Max(maxY,p.Y);
                for(int dy=-1;dy<=1;dy++) for(int dx=-1;dx<=1;dx++) {
                    int xx=p.X+dx,yy=p.Y+dy;
                    if(xx<36||xx>=64||yy<3||yy>13||visited[xx,yy]) continue;
                    if(Cloud(bitmap.GetPixel(xx,frame*16+yy))) {visited[xx,yy]=true;queue.Enqueue(new Point(xx,yy));}
                }
            }
            if(count>=2 && minX>=38 && maxX-minX<9 && maxY-minY<7)
                found.Add(Tuple.Create(count,Rectangle.FromLTRB(minX,minY,maxX+1,maxY+1)));
        }
        found.Sort((a,b)=>b.Item1.CompareTo(a.Item1));
        var result=new List<Rectangle>();
        for(int i=0;i<Math.Min(2,found.Count);i++) result.Add(found[i].Item2);
        result.Sort((a,b)=>a.X.CompareTo(b.X));
        return result;
    }
}
'@
$source=[System.Drawing.Bitmap]::new((Join-Path $PSScriptRoot 'generated-source.png'))
$draft=[System.Drawing.Bitmap]::new(64,112,[System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$graphics=[System.Drawing.Graphics]::FromImage($draft)
try {
    $graphics.InterpolationMode=[System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
    $graphics.PixelOffsetMode=[System.Drawing.Drawing2D.PixelOffsetMode]::Half
    $graphics.DrawImage($source,0,0,64,112)
} finally { $graphics.Dispose();$source.Dispose() }
$trail=[System.Drawing.Bitmap]::new((Join-Path $PSScriptRoot 'trail-original.png'))
$palette=@('EAF7FF','D1E6F7','B7D4ED') | ForEach-Object { [System.Drawing.ColorTranslator]::FromHtml('#'+$_) }
try {
    for($frame=0;$frame -lt 7;$frame++) {
        $regions=[TrailPuffRegions]::Find($draft,$frame)
        if($regions.Count -lt 1) {throw "No usable generated cloud puff in frame $frame"}
        for($y=0;$y -lt 16;$y++) {for($x=36;$x -lt 64;$x++) {$trail.SetPixel($x,$frame*16+$y,[System.Drawing.Color]::Transparent)}}
        $phase=$frame*2*[Math]::PI/7
        for($puff=0;$puff -lt 2;$puff++) {
            $region=$regions[[Math]::Min($puff,$regions.Count-1)]
            $width=if($puff -eq 0){4}else{3};$height=if($puff -eq 0){3}else{2}
            $left=if($puff -eq 0){37+[int][Math]::Round(.5+.5*[Math]::Sin($phase))}else{43+[int][Math]::Round(.5+.5*[Math]::Sin($phase))}
            $top=7+[int][Math]::Round([Math]::Sin($phase+.5))
            $alpha=if($puff -eq 0){235}else{[int](165+20*[Math]::Cos($phase))}
            for($y=0;$y -lt $height;$y++) {for($x=0;$x -lt $width;$x++) {
                $sx=$region.X+[int][Math]::Floor(($x+.5)*$region.Width/$width)
                $sy=$region.Y+[int][Math]::Floor(($y+.5)*$region.Height/$height)
                $pixel=$draft.GetPixel($sx,$frame*16+$sy)
                if(-not [TrailPuffRegions]::Cloud($pixel)){continue}
                $best=$palette[0];$distance=[double]::MaxValue
                foreach($color in $palette){
                    $d=[Math]::Pow($pixel.R-$color.R,2)+[Math]::Pow($pixel.G-$color.G,2)+[Math]::Pow($pixel.B-$color.B,2)
                    if($d -lt $distance){$distance=$d;$best=$color}
                }
                $trail.SetPixel($left+$x,$frame*16+$top+$y,[System.Drawing.Color]::FromArgb($alpha,$best))
            }}
        }
    }
    $trail.Save((Join-Path $PSScriptRoot 'nimbus-wind-trail.png'),[System.Drawing.Imaging.ImageFormat]::Png)
    $preview=[System.Drawing.Bitmap]::new(320,560)
    $graphics=[System.Drawing.Graphics]::FromImage($preview)
    try{
        $graphics.Clear([System.Drawing.Color]::FromArgb(36,44,48))
        $graphics.InterpolationMode=[System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
        $graphics.PixelOffsetMode=[System.Drawing.Drawing2D.PixelOffsetMode]::Half
        $graphics.DrawImage($trail,0,0,320,560)
        $preview.Save((Join-Path $PSScriptRoot 'contact-sheet.png'),[System.Drawing.Imaging.ImageFormat]::Png)
    }finally{$graphics.Dispose();$preview.Dispose()}
} finally {$draft.Dispose();$trail.Dispose()}
