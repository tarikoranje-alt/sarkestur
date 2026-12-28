# Şarkestur

Telefon ve bilgisayar için sade bir müzik ve podcast çalar. YouTube'daki sesleri arar, çalar ve listeler.

- Kendi listelerin, kaydedilenler ve indirilenler
- Zamanı gelince ilerleyen şarkı sözleri (LRCLIB)
- Ekolayzer, uyku zamanlayıcısı, çalma hızı, sıradakiler ve benzer şarkılarla devam
- Çocuk modu: yalnızca ilahi ve çocuk şarkıları; kapatmak o cihaza özel şifre ister
- Açık ve koyu tema

## Bölümler

| Klasör | Ne |
| --- | --- |
| `app/` | Android uygulaması (Android 7 ve üstü) |
| `yonetici/` | Çocuk modu şifrelerini gösteren ayrı Android uygulaması |
| `kidcode/` | İkisinin ortak kullandığı çocuk modu kuralları |
| `desktop/` | Bilgisayar sürümü: Java sunucu, web arayüzü, GTK penceresi |

## Derleme

Android, JDK 21 ve Android SDK 35 ile:

```
gradle assembleDebug
```

İki Android sürümü çıkar, tek farkları çocuk modunun ilk kurulumda nasıl geldiğidir: `acik` sürümünde kapalı, `kilitli` sürümünde açık. Birini ötekinin üstüne kurunca telefondaki ayar değişmez.

Bilgisayar (Linux), JDK yolu `JDK` değişkeniyle verilir:

```
cd desktop
JDK=/usr/lib/jvm/java-21 ./build.sh
./install.sh
```

## Çocuk modu anahtarı

Şifreler gizli bir anahtardan hesaplanır ve o anahtar bu depoda yoktur. Kendi sürümünü dağıtacaksan `kidcode/ornek` klasörünü `kidcode/gizli` adıyla kopyala ve içine kendi rastgele anahtarını yaz. Bunu yapmazsan herkesin bildiği örnek anahtar kullanılır.

## Kullandıkları

YouTube bağlantısı [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) ile kurulur (GPL-3.0). `desktop/lib` klasöründe onun ve ihtiyaç duyduğu kitaplıkların hazır halleri bulunur.
