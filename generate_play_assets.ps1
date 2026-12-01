Add-Type -AssemblyName System.Drawing

function Draw-RoundedRectangle {
    param(
        [System.Drawing.Graphics]$g,
        [System.Drawing.Brush]$brush,
        [float]$x, [float]$y, [float]$w, [float]$h, [float]$radius
    )
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    $diameter = $radius * 2
    $path.AddArc($x, $y, $diameter, $diameter, 180, 90)
    $path.AddArc($x + $w - $diameter, $y, $diameter, $diameter, 270, 90)
    $path.AddArc($x + $w - $diameter, $y + $h - $diameter, $diameter, $diameter, 0, 90)
    $path.AddArc($x, $y + $h - $diameter, $diameter, $diameter, 90, 90)
    $path.CloseFigure()
    $g.FillPath($brush, $path)
    $path.Dispose()
}

# -------------------------------------------------------------
# 1. APP ICON: 512 x 512 px
# -------------------------------------------------------------
$iconWidth = 512
$iconHeight = 512
$iconBmp = New-Object System.Drawing.Bitmap $iconWidth, $iconHeight, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$g = [System.Drawing.Graphics]::FromImage($iconBmp)
$g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality

# Background gradient: Deep Academic Navy (#0A2540 to #061729)
$bgRect = New-Object System.Drawing.Rectangle 0, 0, $iconWidth, $iconHeight
$bgBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
    (New-Object System.Drawing.Point 0, 0),
    (New-Object System.Drawing.Point $iconWidth, $iconHeight),
    [System.Drawing.Color]::FromArgb(255, 14, 43, 74),
    [System.Drawing.Color]::FromArgb(255, 6, 23, 41)
)
$g.FillRectangle($bgBrush, $bgRect)
$bgBrush.Dispose()

# Ambient soft glow circle in the center behind the book
$glowBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(35, 46, 125, 91))
$g.FillEllipse($glowBrush, 86, 86, 340, 340)
$glowBrush.Dispose()

# Inner squircle container with subtle border
$cardBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
    (New-Object System.Drawing.Point 0, 80),
    (New-Object System.Drawing.Point 0, 432),
    [System.Drawing.Color]::FromArgb(255, 18, 54, 92),
    [System.Drawing.Color]::FromArgb(255, 10, 33, 58)
)
Draw-RoundedRectangle $g $cardBrush 76 76 360 360 64
$cardBrush.Dispose()

# Border around squircle
$borderPen = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(50, 255, 255, 255), 3)
$pathSquircle = New-Object System.Drawing.Drawing2D.GraphicsPath
$diam = 128
$pathSquircle.AddArc(76, 76, $diam, $diam, 180, 90)
$pathSquircle.AddArc(76 + 360 - $diam, 76, $diam, $diam, 270, 90)
$pathSquircle.AddArc(76 + 360 - $diam, 76 + 360 - $diam, $diam, $diam, 0, 90)
$pathSquircle.AddArc(76, 76 + 360 - $diam, $diam, $diam, 90, 90)
$pathSquircle.CloseFigure()
$g.DrawPath($borderPen, $pathSquircle)
$pathSquircle.Dispose()
$borderPen.Dispose()

# Open Academic Book Icon scaled nicely in center (target bounds: 256 x 256 centered)
# Original vector viewport was 48x48 inside 108x108.
# Left page: M4,10 c0,-2.21 1.79,-4 4,-4 h14 c1.1,0 2,0.9 2,2 v26 c0,1.1 -0.9,2 -2,2 H8 c-2.21,0 -4,1.79 -4,4 V10z
# Scale factor approx 5.5, offset X=136, Y=144
$scale = 5.2
$offsetX = 131
$offsetY = 142

# Left Page (Emerald green)
$leftPageBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
    (New-Object System.Drawing.Point 140, 160),
    (New-Object System.Drawing.Point 256, 360),
    [System.Drawing.Color]::FromArgb(255, 46, 125, 91),
    [System.Drawing.Color]::FromArgb(255, 30, 86, 62)
)
$leftPagePath = New-Object System.Drawing.Drawing2D.GraphicsPath
# (x, y) = (4,10) to (8,6) to (22,6) to (24,8) to (24,34) to (22,36) to (8,36) to (4,40)
$lpPts = @(
    New-Object System.Drawing.PointF ($offsetX + 4 * $scale), ($offsetY + 10 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 8 * $scale), ($offsetY + 6 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 22 * $scale), ($offsetY + 6 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 24 * $scale), ($offsetY + 8 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 24 * $scale), ($offsetY + 34 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 22 * $scale), ($offsetY + 36 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 8 * $scale), ($offsetY + 36 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 4 * $scale), ($offsetY + 40 * $scale)
)
$leftPagePath.AddPolygon($lpPts)
$g.FillPath($leftPageBrush, $leftPagePath)
$leftPageBrush.Dispose()
$leftPagePath.Dispose()

# Right Page (Crisp White / Silver)
$rightPageBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
    (New-Object System.Drawing.Point 256, 160),
    (New-Object System.Drawing.Point 370, 360),
    [System.Drawing.Color]::FromArgb(255, 255, 255, 255),
    [System.Drawing.Color]::FromArgb(255, 226, 232, 240)
)
$rightPagePath = New-Object System.Drawing.Drawing2D.GraphicsPath
# (24,8) to (26,6) to (40,6) to (44,10) to (44,40) to (40,36) to (26,36) to (24,34)
$rpPts = @(
    New-Object System.Drawing.PointF ($offsetX + 24 * $scale), ($offsetY + 8 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 26 * $scale), ($offsetY + 6 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 40 * $scale), ($offsetY + 6 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 44 * $scale), ($offsetY + 10 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 44 * $scale), ($offsetY + 40 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 40 * $scale), ($offsetY + 36 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 26 * $scale), ($offsetY + 36 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 24 * $scale), ($offsetY + 34 * $scale)
)
$rightPagePath.AddPolygon($rpPts)
$g.FillPath($rightPageBrush, $rightPagePath)
$rightPageBrush.Dispose()
$rightPagePath.Dispose()

# Bookmark Ribbon in Center (Gold / Mint accent)
$ribbonBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 72, 187, 120))
$ribbonPath = New-Object System.Drawing.Drawing2D.GraphicsPath
$ribbonPts = @(
    New-Object System.Drawing.PointF ($offsetX + 21 * $scale), ($offsetY + 6 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 27 * $scale), ($offsetY + 6 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 27 * $scale), ($offsetY + 22 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 24 * $scale), ($offsetY + 20 * $scale)
    New-Object System.Drawing.PointF ($offsetX + 21 * $scale), ($offsetY + 22 * $scale)
)
$ribbonPath.AddPolygon($ribbonPts)
$g.FillPath($ribbonBrush, $ribbonPath)
$ribbonBrush.Dispose()
$ribbonPath.Dispose()

# Subtitle / Brand name inside icon at bottom
$brandFont = New-Object System.Drawing.Font("Segoe UI", 18, [System.Drawing.FontStyle]::Bold)
$brandBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(240, 255, 255, 255))
$strFormat = New-Object System.Drawing.StringFormat
$strFormat.Alignment = [System.Drawing.StringAlignment]::Center
$g.DrawString("LIBRISMART", $brandFont, $brandBrush, ($iconWidth / 2.0), 382, $strFormat)
$brandFont.Dispose()
$brandBrush.Dispose()

$g.Dispose()
$iconPath = "play-store-assets\app_icon_512x512.png"
$iconBmp.Save($iconPath, [System.Drawing.Imaging.ImageFormat]::Png)
$iconBmp.Dispose()
Write-Output "Generated: $iconPath (512 x 512)"


# -------------------------------------------------------------
# 2. FEATURE GRAPHIC: 1024 x 500 px
# -------------------------------------------------------------
$featWidth = 1024
$featHeight = 500
$featBmp = New-Object System.Drawing.Bitmap $featWidth, $featHeight, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$g2 = [System.Drawing.Graphics]::FromImage($featBmp)
$g2.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$g2.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$g2.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
$g2.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::ClearTypeGridFit

# Background gradient: Deep Premium Navy with Emerald diagonal tint
$featBgBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
    (New-Object System.Drawing.Point 0, 0),
    (New-Object System.Drawing.Point $featWidth, $featHeight),
    [System.Drawing.Color]::FromArgb(255, 10, 37, 64),
    [System.Drawing.Color]::FromArgb(255, 4, 18, 32)
)
$g2.FillRectangle($featBgBrush, 0, 0, $featWidth, $featHeight)
$featBgBrush.Dispose()

# Atmospheric lighting rings
$glow1 = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(20, 46, 125, 91))
$g2.FillEllipse($glow1, -80, 50, 480, 480)
$glow1.Dispose()

$glow2 = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(15, 30, 86, 150))
$g2.FillEllipse($glow2, 700, -100, 450, 450)
$glow2.Dispose()

# Left Badge (Icon emblem representation on feature graphic)
$emblemX = 140
$emblemY = 110
$emblemSize = 280

$emblemBg = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
    (New-Object System.Drawing.Point $emblemX, $emblemY),
    (New-Object System.Drawing.Point ($emblemX + $emblemSize), ($emblemY + $emblemSize)),
    [System.Drawing.Color]::FromArgb(255, 16, 48, 82),
    [System.Drawing.Color]::FromArgb(255, 8, 26, 46)
)
Draw-RoundedRectangle $g2 $emblemBg $emblemX $emblemY $emblemSize $emblemSize 48
$emblemBg.Dispose()

$emblemBorder = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(60, 255, 255, 255), 2.5)
$pEmblem = New-Object System.Drawing.Drawing2D.GraphicsPath
$dEmblem = 96
$pEmblem.AddArc($emblemX, $emblemY, $dEmblem, $dEmblem, 180, 90)
$pEmblem.AddArc($emblemX + $emblemSize - $dEmblem, $emblemY, $dEmblem, $dEmblem, 270, 90)
$pEmblem.AddArc($emblemX + $emblemSize - $dEmblem, $emblemY + $emblemSize - $dEmblem, $dEmblem, $dEmblem, 0, 90)
$pEmblem.AddArc($emblemX, $emblemY + $emblemSize - $dEmblem, $dEmblem, $dEmblem, 90, 90)
$pEmblem.CloseFigure()
$g2.DrawPath($emblemBorder, $pEmblem)
$pEmblem.Dispose()
$emblemBorder.Dispose()

# Book icon inside emblem
$fScale = 3.8
$fOffX = $emblemX + 50
$fOffY = $emblemY + 54

# Left page
$fLpBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
    (New-Object System.Drawing.Point $fOffX, $fOffY),
    (New-Object System.Drawing.Point ($fOffX + 150), ($fOffY + 150)),
    [System.Drawing.Color]::FromArgb(255, 46, 125, 91),
    [System.Drawing.Color]::FromArgb(255, 30, 86, 62)
)
$fLpPath = New-Object System.Drawing.Drawing2D.GraphicsPath
$fLpPts = @(
    New-Object System.Drawing.PointF ($fOffX + 4 * $fScale), ($fOffY + 10 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 8 * $fScale), ($fOffY + 6 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 22 * $fScale), ($fOffY + 6 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 24 * $fScale), ($fOffY + 8 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 24 * $fScale), ($fOffY + 34 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 22 * $fScale), ($fOffY + 36 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 8 * $fScale), ($fOffY + 36 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 4 * $fScale), ($fOffY + 40 * $fScale)
)
$fLpPath.AddPolygon($fLpPts)
$g2.FillPath($fLpBrush, $fLpPath)
$fLpBrush.Dispose()
$fLpPath.Dispose()

# Right page
$fRpBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
    (New-Object System.Drawing.Point ($fOffX + 100), $fOffY),
    (New-Object System.Drawing.Point ($fOffX + 200), ($fOffY + 150)),
    [System.Drawing.Color]::FromArgb(255, 255, 255, 255),
    [System.Drawing.Color]::FromArgb(255, 226, 232, 240)
)
$fRpPath = New-Object System.Drawing.Drawing2D.GraphicsPath
$fRpPts = @(
    New-Object System.Drawing.PointF ($fOffX + 24 * $fScale), ($fOffY + 8 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 26 * $fScale), ($fOffY + 6 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 40 * $fScale), ($fOffY + 6 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 44 * $fScale), ($fOffY + 10 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 44 * $fScale), ($fOffY + 40 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 40 * $fScale), ($fOffY + 36 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 26 * $fScale), ($fOffY + 36 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 24 * $fScale), ($fOffY + 34 * $fScale)
)
$fRpPath.AddPolygon($fRpPts)
$g2.FillPath($fRpBrush, $fRpPath)
$fRpBrush.Dispose()
$fRpPath.Dispose()

# Ribbon
$fRibBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 72, 187, 120))
$fRibPath = New-Object System.Drawing.Drawing2D.GraphicsPath
$fRibPts = @(
    New-Object System.Drawing.PointF ($fOffX + 21 * $fScale), ($fOffY + 6 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 27 * $fScale), ($fOffY + 6 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 27 * $fScale), ($fOffY + 22 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 24 * $fScale), ($fOffY + 20 * $fScale)
    New-Object System.Drawing.PointF ($fOffX + 21 * $fScale), ($fOffY + 22 * $fScale)
)
$fRibPath.AddPolygon($fRibPts)
$g2.FillPath($fRibBrush, $fRibPath)
$fRibBrush.Dispose()
$fRibPath.Dispose()

# Right side: Typography and Badges
$textX = 470
$titleFont = New-Object System.Drawing.Font("Segoe UI", 48, [System.Drawing.FontStyle]::Bold)
$titleBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 255, 255, 255))
$g2.DrawString("LibriSmart", $titleFont, $titleBrush, $textX, 115)
$titleFont.Dispose()
$titleBrush.Dispose()

$subFont = New-Object System.Drawing.Font("Segoe UI", 20, [System.Drawing.FontStyle]::Regular)
$subBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 72, 187, 120))
$g2.DrawString("Smart Academic Library System", $subFont, $subBrush, ($textX + 4), 205)
$subFont.Dispose()
$subBrush.Dispose()

# Description line
$descFont = New-Object System.Drawing.Font("Segoe UI", 13, [System.Drawing.FontStyle]::Regular)
$descBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(220, 203, 213, 225))
$g2.DrawString("Digital Catalogue  •  QR Seat Booking  •  Student Digital ID", $descFont, $descBrush, ($textX + 4), 255)
$descFont.Dispose()
$descBrush.Dispose()

# Feature Badges
$pillFont = New-Object System.Drawing.Font("Segoe UI", 11, [System.Drawing.FontStyle]::Bold)
$pillTextBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 255, 255, 255))
$pillBgBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(60, 255, 255, 255))

$pills = @(
    @{ Text = "Book Loans & Fines"; X = $textX; W = 165 },
    @{ Text = "Live Occupancy"; X = ($textX + 175); W = 135 },
    @{ Text = "Instant QR Check-in"; X = ($textX + 320); W = 165 }
)

foreach ($pill in $pills) {
    Draw-RoundedRectangle $g2 $pillBgBrush $pill.X 305 $pill.W 36 12
    $fmt = New-Object System.Drawing.StringFormat
    $fmt.Alignment = [System.Drawing.StringAlignment]::Center
    $fmt.LineAlignment = [System.Drawing.StringAlignment]::Center
    $pillRect = New-Object System.Drawing.RectangleF $pill.X, 305, $pill.W, 36
    $g2.DrawString($pill.Text, $pillFont, $pillTextBrush, $pillRect, $fmt)
    $fmt.Dispose()
}

$pillFont.Dispose()
$pillTextBrush.Dispose()
$pillBgBrush.Dispose()

$g2.Dispose()
$featPath = "play-store-assets\feature_graphic_1024x500.png"
$featBmp.Save($featPath, [System.Drawing.Imaging.ImageFormat]::Png)
$featBmp.Dispose()
Write-Output "Generated: $featPath (1024 x 500)"
