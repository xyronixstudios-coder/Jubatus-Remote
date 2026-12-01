# Jubatus Remote

Android telefon ile Linux bilgisayarı birbirine bağlayan, tamamen Kotlin ile yazılmış açık kaynaklı bir ekosistem uygulaması (KDE Connect benzeri).

**Lisans:** GPL-3.0-or-later (bkz. `LICENSE`)

## İndir
[Son sürüm (Releases)](https://github.com/xyronixstudios-coder/Jubatus-Remote/releases/latest)

| Platform | Dosya |
|---|---|
| Android | `JubatusRemote.apk` |
| Debian / Ubuntu / Mint | `jubatus-remote_amd64.deb` |
| Diğer Linux | `JubatusRemote-x86_64.AppImage` |

İlk açılışta uygulama kendi içinde bağlantı ve eşleşme adımlarını resimli olarak gösterir.

## Özellikler
Dosya gönderme ve alma (fırlatma hareketiyle, ilerleme yüzdesiyle), telefon ekranını PC'de görme ve fareyle dokunma, telefondan PC fare ve ses kontrolü, bildirimleri PC'de görme, telefonu bul, pil ve konum bilgisi, pano ve Paylaş menüsü, medya kontrolü ve dinamik ada, tema ve dil seçenekleri (Liquid Glass dahil).

Bağlantı: Wi-Fi, USB kablo (internet paylaşımı), Bluetooth.

## Güvenlik
Karşılıklı TLS 1.2, cihaz başına EC P-256 sertifika, ilk bağlantıda iki cihazda aynı 6 haneli kodun onaylanması ve sertifika parmak izi sabitleme. Eşleşmemiş cihaz komut gönderemez.

## Derleme
Gerekenler: JDK 17, Android SDK, Gradle 8.10, `appimagetool`, `dpkg`, `fakeroot`.

    ./setup.sh && ./build-all.sh      # çıktı: dist/

## Katkı
Hata bildirimleri ve çeviriler (`shared/.../I18n.kt`) memnuniyetle karşılanır.
