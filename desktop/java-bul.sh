#!/bin/bash
# Derlemek için JDK (17+) klasörünü yazar. Bilgisayarda yoksa Eclipse Temurin 21'i indirir.
set -e
uygun() { [ -x "$1/bin/javac" ] && [ -x "$1/bin/jar" ] && [ "$("$1/bin/javac" -version 2>&1 | sed -n 's/^javac \([0-9]*\).*/\1/p')" -ge 17 ] 2>/dev/null; }
INDI=${XDG_DATA_HOME:-$HOME/.local/share}/sarkestur-java
P=$(command -v javac || true); [ -n "$P" ] && P=$(dirname "$(dirname "$(readlink -f "$P")")")
for j in "$JDK" "$JAVA_HOME" "$P" "$HOME"/.local/opt/jdk-* /usr/lib/jvm/* "$INDI"; do
  if [ -n "$j" ] && uygun "$j"; then echo "$j"; exit 0; fi
done
case $(uname -m) in x86_64) A=x64;; aarch64) A=aarch64;; *) echo "Java 17 ya da yenisi (JDK) gerekli." >&2; exit 1;; esac
echo "» Java indiriliyor (yaklaşık 200 MB)" >&2
G=$(mktemp -d "${TMPDIR:-/var/tmp}/sarkestur-java.XXXXXX"); trap 'rm -rf "$G"' EXIT
python3 - "$A" "$G/jdk.tar.gz" <<'P'
import hashlib, json, sys, urllib.request
def ac(u): return urllib.request.urlopen(urllib.request.Request(u, headers={"User-Agent": "Sarkestur"}), timeout=60)
p = json.load(ac(f"https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture={sys.argv[1]}&image_type=jdk&os=linux&vendor=eclipse"))[0]["binary"]["package"]
h = hashlib.sha256()
with ac(p["link"]) as r, open(sys.argv[2], "wb") as f:
    while b := r.read(1 << 18): f.write(b); h.update(b)
if h.hexdigest() != p["checksum"]: sys.exit("Java indirmesi bozuk çıktı, yeniden dene.")
P
mkdir "$G/jdk"; tar xzf "$G/jdk.tar.gz" -C "$G/jdk" --strip-components=1
uygun "$G/jdk"; mkdir -p "$(dirname "$INDI")"; rm -rf "$INDI"; mv "$G/jdk" "$INDI"
echo "$INDI"
