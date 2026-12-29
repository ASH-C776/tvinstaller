# 由 500x500 合规母图生成整套安卓启动图标（卡喵TV助手）
# 规范：logo\安卓图标输出规范.md §5 打包映射
# 只做「等比缩放 + 居中留白 + 圆形裁切」，不重绘、不描边、不改主体
param(
    [string]$Src = 'D:\Doubao\卡喵媒体库\logo\卡喵TV助手\卡喵TV助手-android-500.png',
    [string]$Res = 'D:\Doubao\adb\app\src\main\res'
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$master = [System.Drawing.Bitmap]::FromFile($Src)

# ---- 1. 取背景色（左上角）与主体外接框 ----
$bg = $master.GetPixel(2, 2)
$minX = $master.Width; $minY = $master.Height; $maxX = -1; $maxY = -1
for ($y = 0; $y -lt $master.Height; $y++) {
    for ($x = 0; $x -lt $master.Width; $x++) {
        $c = $master.GetPixel($x, $y)
        if (([Math]::Abs($c.R - $bg.R) + [Math]::Abs($c.G - $bg.G) + [Math]::Abs($c.B - $bg.B)) -gt 24) {
            if ($x -lt $minX) { $minX = $x }
            if ($x -gt $maxX) { $maxX = $x }
            if ($y -lt $minY) { $minY = $y }
            if ($y -gt $maxY) { $maxY = $y }
        }
    }
}
# 中心外接正方形（防止主体画面上有非对称外凸时偏心）
$side = [Math]::Max($maxX - $minX, $maxY - $minY) + 1
$cx = ($minX + $maxX) / 2.0
$cy = ($minY + $maxY) / 2.0
$bxs = [int][Math]::Round($cx - $side / 2.0)
$bys = [int][Math]::Round($cy - $side / 2.0)
"背景 #{0:X2}{1:X2}{2:X2}  主体框 {3},{4} 边长 {5}/{6}" -f $bg.R, $bg.G, $bg.B, $bxs, $bys, $side, $master.Width

# ---- 2. 单色剪影（主体不透明、背景透明），用于 monochrome 层 ----
# 判据用亮度：主体是深紫，背景与屏幕内框都是近白，缩到小尺寸也分得开
$mono500 = New-Object -TypeName System.Drawing.Bitmap -ArgumentList @(500, 500, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
for ($y = 0; $y -lt 500; $y++) {
    for ($x = 0; $x -lt 500; $x++) {
        $c = $master.GetPixel($x, $y)
        $lum = ($c.R + $c.G + $c.B) / 3.0
        if ($lum -lt 200) { $mono500.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(255, 255, 255, 255)) }
    }
}

function New-Canvas {
    param([int]$Size)
    return (New-Object -TypeName System.Drawing.Bitmap -ArgumentList @($Size, $Size, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb))
}

function Set-HQ { param($g)
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
}

# 自适应背景层：整张纯背景色
function New-Bg { param([int]$Size, [string]$Out)
    $bmp = New-Canvas $Size; $g = [System.Drawing.Graphics]::FromImage($bmp); $g.Clear($bg); $g.Dispose()
    $bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
}

# 自适应前景层：整张母图等比缩到该尺寸，主体正好占 50%
function New-Foreground { param([int]$Size, [string]$Out)
    $bmp = New-Canvas $Size; $g = [System.Drawing.Graphics]::FromImage($bmp); Set-HQ $g
    $g.DrawImage($master, (New-Object System.Drawing.Rectangle 0, 0, $Size, $Size))
    $g.Dispose(); $bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
}

# 单色层：主体剪影，等比缩到该尺寸
function New-Monochrome { param([int]$Size, [string]$Out)
    $bmp = New-Canvas $Size; $g = [System.Drawing.Graphics]::FromImage($bmp); Set-HQ $g
    $g.DrawImage($mono500, (New-Object System.Drawing.Rectangle 0, 0, $Size, $Size))
    $g.Dispose(); $bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
}

# 旧系统方形/圆形图标：主体按 Ratio 占画布，纯背景，圆形版做圆形裁切
function New-Legacy { param([int]$Size, [double]$Ratio, [string]$Out, [switch]$Round)
    $bmp = New-Canvas $Size; $g = [System.Drawing.Graphics]::FromImage($bmp); Set-HQ $g
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    if ($Round) { $path.AddEllipse(0, 0, $Size, $Size) } else { $path.AddRectangle((New-Object System.Drawing.Rectangle 0, 0, $Size, $Size)) }
    $state = $g.Save(); $g.SetClip($path); $g.Clear($bg)
    $content = [int][Math]::Round($Size * $Ratio / 0.5)   # 母图主体占 50%，这里换算成母图应铺的尺寸
    $off = [int][Math]::Round(($Size - $content) / 2.0)
    $g.DrawImage($master, (New-Object System.Drawing.Rectangle $off, $off, $content, $content))
    $g.Restore($state); $path.Dispose(); $g.Dispose()
    $bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
}

$densities = @(
    @('mdpi', 48, 108),
    @('hdpi', 72, 162),
    @('xhdpi', 96, 216),
    @('xxhdpi', 144, 324),
    @('xxxhdpi', 192, 432)
)
foreach ($d in $densities) {
    $name = $d[0]; $legacy = [int]$d[1]; $fg = [int]$d[2]
    New-Legacy -Size $legacy -Ratio 0.75 -Out (Join-Path $Res "mipmap-$name\ic_launcher.png")
    New-Legacy -Size $legacy -Ratio 0.70 -Out (Join-Path $Res "mipmap-$name\ic_launcher_round.png") -Round
    $fgDir = Join-Path $Res "drawable-$name"
    if (-not (Test-Path $fgDir)) { New-Item -ItemType Directory -Path $fgDir | Out-Null }
    New-Foreground -Size $fg -Out (Join-Path $fgDir 'ic_launcher_foreground.png')
    New-Bg -Size $fg -Out (Join-Path $fgDir 'ic_launcher_background.png')
    New-Monochrome -Size $fg -Out (Join-Path $fgDir 'ic_launcher_monochrome.png')
}

$mono500.Dispose(); $master.Dispose()
"done"
