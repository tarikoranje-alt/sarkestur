#!/bin/bash
# Sarkestur'u bu bilgisayara kurar: uygulama menusunde "Şarkestur" olarak cikar.
set -e
cd "$(dirname "$0")"
[ -f build/Sarkestur.jar ] || ./build.sh
APP=$HOME/.local/share/sarkestur-app
mkdir -p "$APP" "$HOME/.local/share/applications" "$HOME/.local/bin"
cp build/Sarkestur.jar sarkestur.py "$APP/"
chmod +x "$APP/sarkestur.py"
for s in 48 64 128 256 512; do
  d=$HOME/.local/share/icons/hicolor/${s}x${s}/apps; mkdir -p "$d"
  python3 -c "from PIL import Image; Image.open('web/icon.png').convert('RGBA').resize(($s,$s), Image.LANCZOS).save('$d/com.tarik.Sarkestur.png')"
done
cat > "$HOME/.local/share/applications/com.tarik.Sarkestur.desktop" <<D
[Desktop Entry]
Type=Application
Name=Şarkestur
GenericName=Müzik çalar
Comment=YouTube'dan şarkı ve podcast dinle, indir, listeler oluştur
Exec=python3 $APP/sarkestur.py
Icon=com.tarik.Sarkestur
Terminal=false
Categories=AudioVideo;Audio;Player;Music;
Keywords=müzik;şarkı;podcast;youtube;music;sarkestur;
StartupNotify=true
StartupWMClass=com.tarik.Sarkestur
D
printf '#!/bin/sh\nexec python3 %s/sarkestur.py "$@"\n' "$APP" > "$HOME/.local/bin/sarkestur"
chmod +x "$HOME/.local/bin/sarkestur"
update-desktop-database "$HOME/.local/share/applications" 2>/dev/null || true
# simge önbelleği tutma: eskiyince yeni simgeleri gizliyor
rm -f ~/.local/share/icons/hicolor/icon-theme.cache; touch ~/.local/share/icons/hicolor
echo "Kuruldu: uygulama menüsünde Şarkestur"
