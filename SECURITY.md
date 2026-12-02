# Güvenlik ve İzin Raporu

> Bu rapor kaynak kod ve `AndroidManifest.xml` incelemesine dayanır. Bağımsız bir güvenlik denetimi veya sızma testi **değildir**. Önem dereceleri geliştiricinin değerlendirmesidir.

## 1. Özet
- Hiçbir veri bulut sunucusuna gönderilmez; analiz, reklam ve hesap yoktur. Veri yalnızca **eşleştirilmiş** cihaza, TLS ile şifreli gider.
- Kamera, mikrofon, SMS, kişiler, arama kaydı ve geniş depolama izni **istenmez**. Dosya seçimi sistemin dosya seçicisiyle (SAF) yapılır.
- Eşleşme, cihazlara **geniş yetki** verir (fare/klavye benzeri kontrol, dosya yazma, pano). Yalnızca kendi cihazlarını eşleştir.
- Bilinen açıklar ve eksikler 5. bölümde, durumlarıyla listelenmiştir.

## 2. Güvenlik mimarisi
| Katman | Uygulama |
|---|---|
| Şifreleme | Karşılıklı TLS (mTLS), TLS 1.2 |
| Kimlik | Cihaz başına EC P-256 kendinden imzalı sertifika |
| Güven | İlk bağlantıda iki cihazda **aynı 6 haneli kod** onaylanır; sonra sertifika parmak izi sabitlenir (pinning) |
| Eşleşme kodu | Taahhüt-açma (commit-reveal): kod, iki parmak izine ve iki taraflı taahhüt edilmiş rastgele değere bağlıdır |
| Yetkiler | Her eşleşmiş cihaz için ayrı izin anahtarları; kapalı bir izin ilgili paketleri düşürür |
| Eşleşmemiş cihaz | Komut gönderemez (yalnızca HELLO ve eşleşme paketleri işlenir) |
| PC komutları | Beyaz liste: yalnızca `lock` ve `suspend` |
| Dosya adı | Yol bileşenleri temizlenir (path traversal engellenir), var olan dosyanın üstüne yazılmaz |
| Ekran paylaşımı | Her oturumda sistemin onay penceresi; kareler diske yazılmaz |
| Pano | Otomatik eşitleme varsayılan **kapalı** |

Bluetooth bağlantısı "insecure RFCOMM" kullanır; bağlantı katmanı şifresizdir ama içindeki trafik TLS ile korunur.

## 3. Android izinleri
### Normal / çalışma zamanı izinleri
| İzin | Ne için | Veri nereye gider | Risk | Reddedersen |
|---|---|---|---|---|
| `INTERNET` | LAN soketleri | Yalnızca eşleşmiş cihaz | Düşük | Çalışmaz |
| `ACCESS_NETWORK_STATE` | Hangi ağlar var | Gitmez | Düşük | Bulma yavaşlar |
| `CHANGE_WIFI_MULTICAST_STATE` | Çoklu yayınla cihaz bulma | Gitmez | Düşük | Yayınla bulma çalışmaz |
| `ACCESS_LOCAL_NETWORK` (Android 16+) | Yerel ağdaki PC ile konuşma | Gitmez | Düşük | Wi-Fi bağlantısı çalışmaz |
| `FOREGROUND_SERVICE` ve türleri (`CONNECTED_DEVICE`, `LOCATION`, `MEDIA_PROJECTION`) | Arka planda bağlantı, konum, ekran paylaşımı | Gitmez | Düşük | Bağlantı arka planda kapanır |
| `POST_NOTIFICATIONS` | Durum ve uyarı bildirimleri | Gitmez | Düşük | Bildirim görünmez |
| `ACCESS_FINE_LOCATION` | Telefon konumunu PC'ye göstermek | Eşleşmiş PC'ye; adres çözümü için sistem `Geocoder` servisi | **Orta (gizlilik)** | Konum özelliği çalışmaz |
| `BLUETOOTH_CONNECT` (`BLUETOOTH` ≤ Android 11) | Bluetooth ile bağlanma | Gitmez | Düşük | Bluetooth bağlantısı çalışmaz |
| `VIBRATE` | "Telefonu bul" | Gitmez | Düşük | Titreşim olmaz |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Arka planda kapanmaması | Gitmez | Düşük | Sistem uygulamayı uyutabilir |

### Özel erişimler (kullanıcı ayarlardan elle açar)
| Erişim | Ne için | Risk | Not |
|---|---|---|---|
| **Bildirim erişimi** | Bildirimleri PC'ye iletmek, medya oturumunu okumak | **Yüksek hassasiyet** | Tüm bildirimlerin içeriği (OTP kodları dahil) okunabilir; şu an uygulama bazlı filtre yok |
| **Erişilebilirlik** | PC'den telefona dokunma/kaydırma | **Yüksek hassasiyet** | Yalnızca dokunuş (`canPerformGestures`) kullanılması hedeflenir |
| **Ekran yakalama** (MediaProjection) | Ekranı PC'de göstermek | **Yüksek hassasiyet** | Her oturumda onay ister; `FLAG_SECURE` uygulamalar siyah görünür |
| **Paylaş menüsü** | "Paylaş → Jubatus" | Düşük | İçerik, kullanıcı "fırlat" demeden gönderilmez |

### İstenmeyen / kaldırılan
Kamera, mikrofon, SMS, kişiler, arama kaydı, telefon durumu, arka plan konumu, tüm depolama. (Arama özelliği kaldırıldığında `READ_PHONE_STATE`, `READ_CALL_LOG`, `ANSWER_PHONE_CALLS`, `READ_CONTACTS` da kaldırıldı.)

## 4. Verinin gittiği yerler
| Veri | Hedef | Not |
|---|---|---|
| Dosya, pano, bildirim, medya, pil, konum, ekran | Eşleşmiş cihaz (TLS) | Bulut yok |
| Adres → koordinat (PC'de elle girilen adres) | `nominatim.openstreetmap.org` (HTTPS) | Yalnızca kullanıcı adres girip kaydedince |
| IP tabanlı yaklaşık konum | `ipwho.is` | Yalnızca kullanıcı **açarsa**; IP adresin sunucuya görünür |
| Koordinat → adres (telefon) | Android sistem `Geocoder` servisi | İşletim sistemi / Google tarafından yönetilir |
| Cihaz bulma yayını | Yerel ağ (UDP) | Cihaz adı ve modeli **açık metin** yayınlanır |

## 5. Bulgular
Durumlar: **Çözüldü**, **Yol haritası** (henüz yapılmadı), **Bilgi**.

| # | Önem | Bulgu | Durum |
|---|---|---|---|
| F1 | **Yüksek** | İlk sürümde yayınlanan APK `debug` derlemesidir (debuggable). Fiziksel/ADB erişimi olan biri uygulama verisini (özel anahtar dahil) okuyabilir | Çözüm: imzalı release derlemesi (bkz. README / `build-all.sh`) |
| F2 | Orta | Eşleşme kodu (6 hane) taahhüt içermiyordu; aynı ağdaki aktif saldırgan iki taraf için aynı kodu veren sertifikaları önceden üretebilirdi | **Çözüldü (protokol v2):** taahhüt-açma (commit-reveal). Kod, iki tarafın önceden taahhüt ettiği rastgele değerlere bağlıdır; her deneme ≈ 1/1.000.000 şansla tutar ve kullanıcı onayı gerekir. Resmî olarak doğrulanmadı |
| F3 | Orta | Uzaktan dokunma, ekran paylaşımı kapalıyken de (erişilebilirlik açıksa) kabul ediliyordu | Çözüldü: yalnızca ekran paylaşımı aktifken |
| F4 | Orta | Erişilebilirlik hizmeti, gerekmediği halde pencere içeriğini okuma yetkisi (`canRetrieveWindowContent`) istiyordu | Çözüldü: yalnızca dokunuş yetkisi kaldı |
| F5 | Orta | PC'de kimlik dosyası (`identity-ec.p12`, sabit parolalı) varsayılan izinlerle saklanıyordu | Çözüldü: yapılandırma klasörü `0700` |
| F6 | Orta | Android otomatik yedeği özel anahtarı yedeğe alabiliyordu | Çözüldü: `allowBackup="false"` |
| F7 | Orta | Eşleşme = geniş yetki; cihaz başına yetki ayrımı ve tek tek cihaz silme yoktu | **Çözüldü:** her cihaz için izin anahtarları (dosya, pano, bildirim, fare/dokunma, ses, güç, ekran, bul, medya, konum) ve tek tek kaldırma. Varsayılan: tüm izinler açık; kaldırılan cihaz, elle bağlanılana kadar yeniden eşleşme isteyemez (engel listesi bellekte) |
| F8 | Orta (gizlilik) | Tüm bildirim içerikleri PC'ye gider; uygulama bazlı filtre ve "içeriği gizle" yok | Yol haritası |
| F9 | Düşük | Konum güncellemeleri, PC bağlı olmasa da izin varken sürer (pil ve gizlilik) | Yol haritası: yalnızca bağlıyken |
| F10 | Düşük | Her 1,5 sn cihaz adıyla UDP yayını ve boşta alt ağ taraması (TCP) yapılır; halka açık Wi-Fi'da gürültü/gizlilik sorunu | Yol haritası: "genel ağ modu" |
| F11 | Düşük | Eşleşme öncesi arayüz: hız sınırı yok, aynı ağdaki biri eşleşme penceresini tekrar tekrar açtırabilir | Yol haritası |
| F12 | Düşük | Kullanılmayan izinler (`RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `CHANGE_WIFI_STATE`, `CHANGE_NETWORK_STATE`) | Çözüldü |
| F13 | Bilgi | Kimlik parolası sabit (`jubatus`); koruma dosya izinlerine dayanır, Android Keystore kullanılmıyor | Yol haritası |
| F14 | Bilgi | Eşleşmeden önce JSON "HELLO" paketi ayrıştırılır (en çok 1 MB) | Kabul edilmiş risk |
| F15 | Bilgi | Alınan dosyaların boyutu sınırlı değil (disk doldurma, yalnızca eşleşmiş cihazdan) | Yol haritası |

## 6. Kullanıcı önerileri
- Yalnızca **kendi** cihazlarını eşleştir. İlk eşleşmeyi güvendiğin bir ağda yap (halka açık Wi-Fi'da yapma).
- Eşleşme kodunu iki ekranda da **gerçekten** karşılaştır.
- Kullanmadığın özel erişimleri (bildirim, erişilebilirlik) kapat.
- Telefonu veya PC'yi kaybedersen: diğer cihazda "Tüm eşleşmeleri sıfırla".
- Ekranda parola ya da banka bilgisi varken ekran paylaşımını durdur.

## 7. Açık bildirme
Güvenlik açığı bulursan lütfen herkese açık issue açma. GitHub → **Security → Report a vulnerability** (Private vulnerability reporting) ile özel olarak bildir. Gerçek bir sürüm yayınlanmadan önce raporlanan sorunlar öncelikli ele alınır.
