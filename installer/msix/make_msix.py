"""Pacchetto MSIX per il Microsoft Store: python make_msix.py <BuzClient-Installer.exe> <versione> <uscita.msix>.

Lo Store firma il pacchetto quando lo pubblica, quindi qui non si firma nulla. L'identità viene dal Partner Center
(Product identity) e deve restare uguale a ogni invio.
"""
import os
import shutil
import subprocess
import sys
import tempfile
from PIL import Image

NAME = "NotGrown.BuzClient"
PUBLISHER = "CN=FB532C87-CF25-4E78-9B7E-58BFF2F05D55"
PUBLISHER_NAME = "NotGrown"
MAKEAPPX = r"C:\Program Files (x86)\Windows Kits\10\bin\10.0.26100.0\x64\makeappx.exe"
HERE = os.path.dirname(os.path.abspath(__file__))
LOGO = os.path.join(HERE, "..", "..", "branding", "logo-1024.png")

MANIFEST = """<?xml version="1.0" encoding="utf-8"?>
<Package xmlns="http://schemas.microsoft.com/appx/manifest/foundation/windows10"
  xmlns:uap="http://schemas.microsoft.com/appx/manifest/uap/windows10"
  xmlns:rescap="http://schemas.microsoft.com/appx/manifest/foundation/windows10/restrictedcapabilities"
  IgnorableNamespaces="uap rescap">
  <Identity Name="{name}" Publisher="{publisher}" Version="{version}" ProcessorArchitecture="x64" />
  <Properties>
    <DisplayName>BuzClient</DisplayName>
    <PublisherDisplayName>{publisher_name}</PublisherDisplayName>
    <Logo>Assets\\StoreLogo.png</Logo>
  </Properties>
  <Dependencies>
    <TargetDeviceFamily Name="Windows.Desktop" MinVersion="10.0.17763.0" MaxVersionTested="10.0.26100.0" />
  </Dependencies>
  <Resources>
    <Resource Language="it-IT" />
    <Resource Language="en-US" />
  </Resources>
  <Applications>
    <Application Id="BuzClient" Executable="BuzClient.exe" EntryPoint="Windows.FullTrustApplication">
      <uap:VisualElements DisplayName="BuzClient" Description="Launcher non ufficiale per Minecraft con BuzClient"
        BackgroundColor="transparent" Square150x150Logo="Assets\\Square150x150Logo.png" Square44x44Logo="Assets\\Square44x44Logo.png">
        <uap:DefaultTile Wide310x150Logo="Assets\\Wide310x150Logo.png" />
      </uap:VisualElements>
    </Application>
  </Applications>
  <Capabilities>
    <Capability Name="internetClient" />
    <rescap:Capability Name="runFullTrust" />
  </Capabilities>
</Package>
"""


def icon(src, size, path, canvas=None):
    w, h = canvas or (size, size)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    logo = src.resize((size, size), Image.LANCZOS)
    img.paste(logo, ((w - size) // 2, (h - size) // 2), logo)
    img.save(path)


def main():
    exe, version, out = sys.argv[1], sys.argv[2], sys.argv[3]
    parts = (version.split(".") + ["0", "0", "0"])[:3]
    full = ".".join(parts) + ".0"  # lo Store vuole l'ultima cifra a 0
    src = Image.open(LOGO).convert("RGBA")
    with tempfile.TemporaryDirectory() as root:
        assets = os.path.join(root, "Assets")
        os.makedirs(assets)
        shutil.copy(exe, os.path.join(root, "BuzClient.exe"))
        icon(src, 50, os.path.join(assets, "StoreLogo.png"))
        icon(src, 44, os.path.join(assets, "Square44x44Logo.png"))
        icon(src, 120, os.path.join(assets, "Square150x150Logo.png"), (150, 150))
        icon(src, 120, os.path.join(assets, "Wide310x150Logo.png"), (310, 150))
        with open(os.path.join(root, "AppxManifest.xml"), "w", encoding="utf-8") as f:
            f.write(MANIFEST.format(name=NAME, publisher=PUBLISHER, publisher_name=PUBLISHER_NAME, version=full))
        if os.path.exists(out):
            os.remove(out)
        subprocess.run([MAKEAPPX, "pack", "/d", root, "/p", out, "/o"], check=True)
    print(out, full)


if __name__ == "__main__":
    main()
