# Cattura il contenuto della finestra di Minecraft con BuzClient (anche se è dietro altre finestre).
# Uso: powershell -File tools/capture_window.ps1 -Out percorso.png
param([Parameter(Mandatory = $true)][string]$Out, [string]$TitleLike = '*BuzClient*')
Add-Type -AssemblyName System.Drawing
Add-Type @'
using System; using System.Runtime.InteropServices;
public class BuzWin { [DllImport("user32.dll")] public static extern bool GetClientRect(IntPtr h, out RECT r);
[DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr h, IntPtr hdc, uint f);
public struct RECT { public int L, T, R, B; } }
'@
$p = Get-Process java, javaw -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowTitle -like $TitleLike } | Select-Object -First 1
if (-not $p) { Write-Output 'finestra non trovata'; exit 1 }
$r = New-Object BuzWin+RECT
[BuzWin]::GetClientRect($p.MainWindowHandle, [ref]$r) | Out-Null
$bmp = New-Object System.Drawing.Bitmap ($r.R), ($r.B)
$g = [System.Drawing.Graphics]::FromImage($bmp)
$hdc = $g.GetHdc()
[BuzWin]::PrintWindow($p.MainWindowHandle, $hdc, 3) | Out-Null
$g.ReleaseHdc($hdc)
$bmp.Save($Out)
Write-Output "salvato $Out ($($r.R)x$($r.B))"
