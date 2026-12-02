// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.shared

import java.util.Locale

object I18n {
    val langs = listOf("auto", "tr", "en", "de", "fr", "es", "ru")
    val names = mapOf("auto" to "Auto / Otomatik", "tr" to "Türkçe", "en" to "English", "de" to "Deutsch",
        "fr" to "Français", "es" to "Español", "ru" to "Русский")
    private val cols = listOf("tr", "en", "de", "fr", "es", "ru")
    @Volatile var current = "en"

    fun apply(setting: String) {
        current = if (setting == "auto") Locale.getDefault().language.takeIf { it in cols } ?: "en" else setting
    }

    private val table: Map<String, Map<String, String>> by lazy {
        val rows = DATA.trimIndent().lines().filter { it.count { c -> c == '|' } in listOf(2, 6) }.map { it.split("|") }
        cols.mapIndexed { i, l -> l to rows.associate { r ->
            val v = if (r.size == 7) r[i + 1] else if (i == 0) r[1] else r[2]
            r[0] to v.replace("\\n", "\n")
        } }.toMap()
    }
    fun get(k: String) = table[current]?.get(k) ?: table["en"]?.get(k) ?: k

    private const val DATA = """
nav_devices|Cihazlar|Devices|Geräte|Appareils|Dispositivos|Устройства
nav_phone|Telefon|Phone|Telefon|Téléphone|Teléfono|Телефон
nav_pc|PC|PC|PC|PC|PC|ПК
nav_files|Dosyalar|Files|Dateien|Fichiers|Archivos|Файлы
nav_screen|Ekran|Screen|Bildschirm|Écran|Pantalla|Экран
nav_notifs|Bildirimler|Notifications|Mitteilungen|Notifications|Notificaciones|Уведомления
nav_location|Konum|Location|Standort|Position|Ubicación|Локация
nav_settings|Ayarlar|Settings|Einstellungen|Paramètres|Ajustes|Настройки
connected|Bağlı cihazlar|Connected devices|Verbundene Geräte|Appareils connectés|Dispositivos conectados|Подключённые устройства
none_connected|Bağlı cihaz yok|No connected device|Kein Gerät verbunden|Aucun appareil connecté|Ningún dispositivo conectado|Нет подключённых устройств
status_on|Bağlı|Connected|Verbunden|Connecté|Conectado|Подключено
status_off|Bağlantı bekleniyor|Waiting for connection|Warte auf Verbindung|En attente de connexion|Esperando conexión|Ожидание подключения
disconnect|Bağlantıyı kes|Disconnect|Trennen|Déconnecter|Desconectar|Отключить
nearby|Yakındaki cihazlar|Nearby devices|Geräte in der Nähe|Appareils à proximité|Dispositivos cercanos|Устройства поблизости
connect|Bağlan|Connect|Verbinden|Connecter|Conectar|Подключить
nearby_hint|Aynı Wi-Fi ağındaki cihazlar otomatik görünür.|Devices on the same Wi-Fi appear automatically.|Geräte im selben WLAN erscheinen automatisch.|Les appareils du même Wi-Fi apparaissent automatiquement.|Los dispositivos de la misma Wi-Fi aparecen automáticamente.|Устройства в той же сети Wi-Fi появляются автоматически.
cable_bt|Kablo ve Bluetooth|Cable & Bluetooth|Kabel & Bluetooth|Câble et Bluetooth|Cable y Bluetooth|Кабель и Bluetooth
usb_prepare|USB kablo bağlantısını hazırla|Prepare USB cable connection|USB-Kabelverbindung vorbereiten|Préparer la connexion USB|Preparar conexión USB|Подготовить USB-подключение
usb_hint|Telefonda USB hata ayıklamayı aç, kabloyu tak, sonra düğmeye bas.|Enable USB debugging on the phone, plug the cable, then press the button.|USB-Debugging am Telefon aktivieren, Kabel anschließen, dann Taste drücken.|Activez le débogage USB, branchez le câble, puis appuyez sur le bouton.|Activa la depuración USB, conecta el cable y pulsa el botón.|Включите отладку по USB, подключите кабель и нажмите кнопку.
usb_connect|USB ile bağlan|Connect via USB|Über USB verbinden|Connecter via USB|Conectar por USB|Подключить по USB
ip_label|IP adresi (Bluetooth paylaşımı vb.)|IP address (Bluetooth tethering etc.)|IP-Adresse (Bluetooth-Tethering usw.)|Adresse IP (partage Bluetooth, etc.)|Dirección IP (anclaje Bluetooth, etc.)|IP-адрес (Bluetooth-модем и т.п.)
battery|Pil|Battery|Akku|Batterie|Batería|Батарея
charging|şarj oluyor|charging|lädt|en charge|cargando|заряжается
waiting|Bekleniyor…|Waiting…|Warten…|En attente…|Esperando…|Ожидание…
find_phone|Telefonumu bul|Find my phone|Mein Telefon finden|Trouver mon téléphone|Encontrar mi teléfono|Найти телефон
find_btn|Telefonu çaldır|Ring phone|Telefon klingeln lassen|Faire sonner|Hacer sonar|Позвонить на телефон
stop_sound|Sesi durdur|Stop sound|Ton stoppen|Arrêter le son|Detener sonido|Остановить звук
areyousure|Emin misiniz?|Are you sure?|Sind Sie sicher?|Êtes-vous sûr ?|¿Está seguro?|Вы уверены?
find_confirm_text|Telefon yüksek ama nazik bir sesle çalacak.|The phone will ring with a loud but gentle sound.|Das Telefon klingelt laut, aber sanft.|Le téléphone sonnera fort mais doucement.|El teléfono sonará alto pero suave.|Телефон зазвонит громко, но мягко.
yes|Evet|Yes|Ja|Oui|Sí|Да
no|Hayır|No|Nein|Non|No|Нет
call|Arama|Call|Anruf|Appel|Llamada|Звонок
ringing|Çalıyor|Ringing|Klingelt|Sonne|Sonando|Звонит
in_call|Görüşmede|In call|Im Gespräch|En communication|En llamada|Разговор
unknown_number|Bilinmeyen numara|Unknown number|Unbekannte Nummer|Numéro inconnu|Número desconocido|Неизвестный номер
answer|Cevapla|Answer|Annehmen|Répondre|Contestar|Ответить
reject|Reddet|Decline|Ablehnen|Refuser|Rechazar|Отклонить
hangup|Kapat|Hang up|Auflegen|Raccrocher|Colgar|Завершить
send_to_phone|Telefona dosya gönder|Send file to phone|Datei ans Telefon senden|Envoyer un fichier au téléphone|Enviar archivo al teléfono|Отправить файл на телефон
pick_send|Dosya seç ve gönder|Choose file and send|Datei wählen und senden|Choisir et envoyer|Elegir y enviar|Выбрать и отправить
received_dir|Gelen dosyalar klasörü|Received files folder|Ordner für empfangene Dateien|Dossier des fichiers reçus|Carpeta de recibidos|Папка полученных файлов
received|Alınanlar|Received|Empfangen|Reçus|Recibidos|Полученные
screen_title|Telefon ekranı|Phone screen|Telefonbildschirm|Écran du téléphone|Pantalla del teléfono|Экран телефона
start_apply|Başlat / uygula|Start / apply|Starten / anwenden|Démarrer / appliquer|Iniciar / aplicar|Запустить / применить
stop|Durdur|Stop|Stopp|Arrêter|Detener|Стоп
quality|Kalite|Quality|Qualität|Qualité|Calidad|Качество
resolution|Çözünürlük|Resolution|Auflösung|Résolution|Resolución|Разрешение
screen_hint|Fareyle tıkla veya sürükle: telefonda dokunuş olur (Erişilebilirlik izni gerekir).|Click or drag with the mouse to touch the phone (Accessibility permission required).|Mit der Maus klicken/ziehen, um das Telefon zu bedienen (Bedienungshilfen nötig).|Cliquez ou glissez pour toucher le téléphone (autorisation Accessibilité requise).|Haz clic o arrastra para tocar el teléfono (requiere permiso de Accesibilidad).|Кликайте или перетаскивайте мышью для управления телефоном (нужно разрешение «Специальные возможности»).
no_stream|Ekran akışı yok. “Başlat” düğmesine basın.|No screen stream. Press “Start”.|Kein Bildschirmstream. „Starten“ drücken.|Pas de flux d'écran. Appuyez sur « Démarrer ».|Sin transmisión. Pulsa «Iniciar».|Нет потока. Нажмите «Запустить».
notifs_empty|Henüz bildirim yok|No notifications yet|Noch keine Mitteilungen|Pas encore de notifications|Aún no hay notificaciones|Уведомлений пока нет
phone_where|Telefon nerede?|Where is the phone?|Wo ist das Telefon?|Où est le téléphone ?|¿Dónde está el teléfono?|Где телефон?
loc_waiting|Konum bekleniyor…|Waiting for location…|Warte auf Standort…|En attente de position…|Esperando ubicación…|Ожидание локации…
no_addr|Adres çözülemedi|Address unavailable|Adresse nicht verfügbar|Adresse indisponible|Dirección no disponible|Адрес недоступен
open_map|Haritada aç|Open in map|In Karte öffnen|Ouvrir sur la carte|Abrir en el mapa|Открыть на карте
pc_loc|Bu bilgisayarın konumu|This computer's location|Standort dieses Computers|Position de cet ordinateur|Ubicación de este equipo|Местоположение этого ПК
share_ip_loc|Yaklaşık konumu (IP tabanlı) telefona gönder|Send approximate (IP-based) location to phone|Ungefähren Standort (IP-basiert) ans Telefon senden|Envoyer la position approximative (IP) au téléphone|Enviar ubicación aproximada (IP) al teléfono|Отправлять примерное местоположение (по IP) на телефон
share_ip_hint|Açıkken ipwho.is servisine istek atılır. Varsayılan: kapalı.|When on, a request is sent to ipwho.is. Default: off.|Wenn aktiv, wird eine Anfrage an ipwho.is gesendet. Standard: aus.|Si activé, une requête est envoyée à ipwho.is. Par défaut : désactivé.|Al activarlo se consulta ipwho.is. Predeterminado: desactivado.|При включении отправляется запрос к ipwho.is. По умолчанию выключено.
pc_not_shared|PC konum paylaşmıyor.|PC is not sharing its location.|PC teilt seinen Standort nicht.|Le PC ne partage pas sa position.|El PC no comparte su ubicación.|ПК не передаёт местоположение.
this_phone|Bu telefon|This phone|Dieses Telefon|Ce téléphone|Este teléfono|Этот телефон
theme|Tema|Theme|Design|Thème|Tema|Тема
theme_system|Sistem|System|System|Système|Sistema|Система
theme_dark|Siyah|Dark|Dunkel|Sombre|Oscuro|Тёмная
theme_light|Beyaz|Light|Hell|Clair|Claro|Светлая
color_primary|Ana renk (vurgu)|Primary color (accent)|Hauptfarbe (Akzent)|Couleur principale (accent)|Color principal (acento)|Основной цвет (акцент)
color_secondary|İkinci renk|Secondary color|Zweitfarbe|Couleur secondaire|Color secundario|Второй цвет
color_tertiary|Üçüncü renk|Tertiary color|Dritte Farbe|Troisième couleur|Tercer color|Третий цвет
color_bg|Arka plan rengi|Background color|Hintergrundfarbe|Couleur d'arrière-plan|Color de fondo|Цвет фона
bg_pick|Arka plan resmi seç|Choose background image|Hintergrundbild wählen|Choisir une image de fond|Elegir imagen de fondo|Выбрать фоновое изображение
bg_clear|Resmi kaldır|Remove image|Bild entfernen|Retirer l'image|Quitar imagen|Убрать изображение
reset|Sıfırla|Reset|Zurücksetzen|Réinitialiser|Restablecer|Сбросить
reset_pairs|Tüm eşleşmeleri sıfırla|Reset all pairings|Alle Kopplungen zurücksetzen|Réinitialiser tous les appairages|Restablecer todos los emparejamientos|Сбросить все сопряжения
language|Dil|Language|Sprache|Langue|Idioma|Язык
pair_title|Eşleşme isteği|Pairing request|Kopplungsanfrage|Demande d'appairage|Solicitud de emparejamiento|Запрос сопряжения
pair_text|“%s” (%s) bağlanmak istiyor.\n\nİki cihazda da şu kod görünmeli:\n\n%s\n\nKodlar aynıysa onaylayın.|“%s” (%s) wants to connect.\n\nBoth devices must show this code:\n\n%s\n\nConfirm only if the codes match.|„%s“ (%s) möchte sich verbinden.\n\nBeide Geräte müssen diesen Code zeigen:\n\n%s\n\nNur bestätigen, wenn die Codes übereinstimmen.|« %s » (%s) veut se connecter.\n\nLes deux appareils doivent afficher ce code :\n\n%s\n\nConfirmez seulement si les codes sont identiques.|«%s» (%s) quiere conectarse.\n\nAmbos dispositivos deben mostrar este código:\n\n%s\n\nConfirma solo si los códigos coinciden.|«%s» (%s) хочет подключиться.\n\nНа обоих устройствах должен быть этот код:\n\n%s\n\nПодтвердите, только если коды совпадают.
pc_status|PC durumu|PC status|PC-Status|État du PC|Estado del PC|Состояние ПК
pc_volume|PC ses seviyesi|PC volume|PC-Lautstärke|Volume du PC|Volumen del PC|Громкость ПК
touchpad|Fare / dokunmatik yüzey|Mouse / touchpad|Maus / Touchpad|Souris / pavé tactile|Ratón / panel táctil|Мышь / тачпад
touchpad_hint|Parmağınla sürükle • dokun = sol tık|Drag with finger • tap = left click|Mit dem Finger ziehen • Tippen = Linksklick|Glissez le doigt • toucher = clic gauche|Arrastra con el dedo • tocar = clic izquierdo|Двигайте пальцем • касание = левый клик
left|Sol|Left|Links|Gauche|Izquierdo|Левая
right|Sağ|Right|Rechts|Droit|Derecho|Правая
file_power|Dosya ve güç|Files & power|Dateien & Energie|Fichiers et alimentation|Archivos y energía|Файлы и питание
send_pc_file|PC'ye dosya gönder|Send file to PC|Datei an PC senden|Envoyer un fichier au PC|Enviar archivo al PC|Отправить файл на ПК
lock|Kilitle|Lock|Sperren|Verrouiller|Bloquear|Заблокировать
sleep|Uyut|Sleep|Ruhezustand|Veille|Suspender|Спящий режим
pc_not_connected|PC bağlı değil.|PC not connected.|PC nicht verbunden.|PC non connecté.|PC no conectado.|ПК не подключён.
phone_not_connected|Telefon bağlı değil.|Phone not connected.|Telefon nicht verbunden.|Téléphone non connecté.|Teléfono no conectado.|Телефон не подключён.
uptime|Açık kalma|Uptime|Laufzeit|Disponibilité|Tiempo activo|Время работы
perms|İzinler|Permissions|Berechtigungen|Autorisations|Permisos|Разрешения
perm_basic|Bildirim, konum ve arama izinleri|Notification, location & call permissions|Mitteilungs-, Standort- und Anrufberechtigungen|Autorisations notifications, position et appels|Permisos de notificaciones, ubicación y llamadas|Разрешения: уведомления, локация, звонки
perm_notif_access|Bildirim erişimi (PC'ye bildirimler)|Notification access (notifications to PC)|Mitteilungszugriff (Mitteilungen an PC)|Accès aux notifications (vers le PC)|Acceso a notificaciones (al PC)|Доступ к уведомлениям (на ПК)
perm_a11y|Erişilebilirlik (PC'den dokunma)|Accessibility (touch from PC)|Bedienungshilfen (Touch vom PC)|Accessibilité (toucher depuis le PC)|Accesibilidad (toque desde el PC)|Спец. возможности (касания с ПК)
share_screen|Ekranı PC ile paylaş|Share screen with PC|Bildschirm mit PC teilen|Partager l'écran avec le PC|Compartir pantalla con el PC|Показать экран на ПК
find_ringing_title|Telefon aranıyor|Phone is being located|Telefon wird gesucht|Téléphone en recherche|Buscando el teléfono|Телефон ищут
find_ringing_text|Bilgisayardan çaldırılıyor.|Ringing from your computer.|Wird vom Computer aus ausgelöst.|Sonnerie depuis l'ordinateur.|Sonando desde el ordenador.|Звонок запущен с компьютера.
mute|Sesi kapat|Silence|Stumm|Couper|Silenciar|Выключить звук
downloads_note|Alınan dosyalar: %d (uygulamanın Downloads klasörü)|Received files: %d (app Downloads folder)|Empfangene Dateien: %d (Downloads-Ordner der App)|Fichiers reçus : %d (dossier Downloads de l'app)|Archivos recibidos: %d (carpeta Downloads de la app)|Получено файлов: %d (папка Downloads приложения)
file_received|Dosya alındı|File received|Datei empfangen|Fichier reçu|Archivo recibido|Файл получен
screen_req_title|PC ekranınızı görmek istiyor|PC wants to see your screen|PC möchte Ihren Bildschirm sehen|Le PC veut voir votre écran|El PC quiere ver tu pantalla|ПК хочет видеть ваш экран
screen_req_text|Başlatmak için dokunun|Tap to start|Zum Starten tippen|Touchez pour démarrer|Toca para iniciar|Нажмите, чтобы начать
running|Jubatus Remote çalışıyor|Jubatus Remote is running|Jubatus Remote läuft|Jubatus Remote est actif|Jubatus Remote en ejecución|Jubatus Remote работает
sharing|Ekran PC ile paylaşılıyor|Screen is shared with PC|Bildschirm wird mit PC geteilt|Écran partagé avec le PC|Pantalla compartida con el PC|Экран передаётся на ПК
theme_amoled|AMOLED (saf siyah)|AMOLED (pure black)|AMOLED (reines Schwarz)|AMOLED (noir pur)|AMOLED (negro puro)|AMOLED (чёрный)
glass|Liquid Glass (cam / damla efekti)|Liquid Glass (glass / droplet effect)|Liquid Glass (Glas-/Tropfeneffekt)|Liquid Glass (effet verre / goutte)|Liquid Glass (efecto cristal / gota)|Liquid Glass (эффект стекла / капли)
glass_hint|Saydam buğulu cam paneller, parlak kenarlar ve renkli akışkan zemin.|Translucent frosted panels, glossy edges and a fluid colorful backdrop.|Transparente Milchglas-Panels, glänzende Kanten und fließender Farbhintergrund.|Panneaux de verre dépoli translucides, bords brillants et fond coloré fluide.|Paneles de cristal esmerilado translúcido, bordes brillantes y fondo de color fluido.|Полупрозрачные матовые панели, глянцевые края и плавный цветной фон.
perm_restricted|Android 13+ kısıtlı ayarlar: Uygulama bilgisi → ⋮ → “Kısıtlanmış ayarlara izin ver”, sonra aşağıdaki izinleri aç.|Android 13+ restricted settings: App info → ⋮ → “Allow restricted settings”, then enable the permissions below.|Android 13+ eingeschränkte Einstellungen: App-Info → ⋮ → „Eingeschränkte Einstellungen zulassen“, dann Berechtigungen unten aktivieren.|Android 13+ paramètres restreints : Infos appli → ⋮ → « Autoriser les paramètres restreints », puis activez les autorisations ci-dessous.|Ajustes restringidos de Android 13+: Info de la app → ⋮ → «Permitir ajustes restringidos», luego activa los permisos de abajo.|Ограниченные настройки Android 13+: О приложении → ⋮ → «Разрешить ограниченные настройки», затем включите разрешения ниже.
perm_battery|Pil optimizasyonunu kapat (arka planda çalışsın)|Disable battery optimization (run in background)|Akku-Optimierung deaktivieren (Hintergrundbetrieb)|Désactiver l'optimisation batterie (arrière-plan)|Desactivar optimización de batería (segundo plano)|Отключить оптимизацию батареи (фоновая работа)
usb_tether_hint|USB bağlı. Otomatik bağlanmak için “USB ile internet paylaşımı”nı aç.|USB connected. Turn on “USB tethering” to connect automatically.|USB verbunden. „USB-Tethering“ aktivieren, um automatisch zu verbinden.|USB connecté. Activez le « partage de connexion USB » pour connecter automatiquement.|USB conectado. Activa la «conexión USB compartida» para conectar automáticamente.|USB подключён. Включите «USB-модем» для автоматического подключения.
usb_tether_btn|Paylaşım ayarlarını aç|Open tethering settings|Tethering-Einstellungen öffnen|Ouvrir les paramètres de partage|Abrir ajustes de conexión compartida|Открыть настройки модема
notice_a11y_off|Telefonda Erişilebilirlik izni kapalı: dokunuşlar uygulanamaz.|Accessibility is off on the phone: touches cannot be applied.|Bedienungshilfen sind am Telefon aus: Eingaben nicht möglich.|Accessibilité désactivée sur le téléphone : touches impossibles.|Accesibilidad desactivada en el teléfono: no se pueden aplicar toques.|Спец. возможности на телефоне выключены: касания невозможны.
q_auto|Otomatik|Auto|Auto|Auto|Auto|Авто
q_low|Düşük|Low|Niedrig|Faible|Baja|Низкое
q_med|Orta|Medium|Mittel|Moyenne|Media|Среднее
q_high|Yüksek|High|Hoch|Élevée|Alta|Высокое
cable_tip|Kablo: telefonda “USB ile internet paylaşımı”nı aç; otomatik bağlanır.|Cable: turn on “USB tethering” on the phone; it connects automatically.|Kabel: am Telefon „USB-Tethering“ aktivieren; Verbindung erfolgt automatisch.|Câble : activez le « partage USB » sur le téléphone ; connexion automatique.|Cable: activa la «conexión USB compartida» en el teléfono; se conecta solo.|Кабель: включите «USB-модем» на телефоне — подключение автоматическое.
bt_tip|Bluetooth: telefonla bir kez eşleştirin; sonra otomatik bağlanır.|Bluetooth: pair with the phone once; then it connects automatically.|Bluetooth: einmal mit dem Telefon koppeln; danach automatisch.|Bluetooth : appairez le téléphone une fois ; ensuite automatique.|Bluetooth: empareja el teléfono una vez; luego se conecta solo.|Bluetooth: один раз сопрягите с телефоном — дальше автоматически.
notice_find_ok|Telefon çalıyor|The phone is ringing|Das Telefon klingelt|Le téléphone sonne|El teléfono está sonando|Телефон звонит
notice_find_fail|Telefon ses çıkaramadı|The phone could not play a sound|Das Telefon konnte keinen Ton abspielen|Le téléphone n'a pas pu émettre de son|El teléfono no pudo reproducir sonido|Телефон не смог воспроизвести звук
call_incoming|Gelen arama|Incoming call|Eingehender Anruf|Appel entrant|Llamada entrante|Входящий звонок
call_audio|Konuşma sesi|Call audio|Gesprächsaudio|Audio de l'appel|Audio de la llamada|Звук разговора
call_on_phone|Telefonda|On phone|Am Telefon|Sur le téléphone|En el teléfono|На телефоне
call_on_pc|Bu PC'de|On this PC|An diesem PC|Sur ce PC|En este PC|На этом ПК
call_hint|PC'de konuşmak için telefonu bir kez Bluetooth ile eşleştirin ve “Telefon aramaları” profilini açın.|To talk on the PC, pair the phone once over Bluetooth and enable the “Phone calls” profile.|Zum Telefonieren am PC das Telefon einmal per Bluetooth koppeln und das Profil „Telefonanrufe“ aktivieren.|Pour parler sur le PC, appairez le téléphone en Bluetooth et activez le profil « Appels téléphoniques ».|Para hablar desde el PC, empareja el teléfono por Bluetooth y activa el perfil «Llamadas telefónicas».|Чтобы говорить с ПК, один раз сопрягите телефон по Bluetooth и включите профиль «Телефонные звонки».
call_minimize|Küçült|Minimize|Minimieren|Réduire|Minimizar|Свернуть
notice_bt_ok|Ses bu PC'ye aktarıldı|Audio routed to this PC|Audio an diesen PC geleitet|Audio dirigé vers ce PC|Audio enviado a este PC|Звук направлен на этот ПК
notice_bt_nodev|Eşleşmiş telefon Bluetooth cihazı bulunamadı|No paired phone found over Bluetooth|Kein gekoppeltes Telefon per Bluetooth gefunden|Aucun téléphone appairé en Bluetooth|No se encontró el teléfono emparejado por Bluetooth|Сопряжённый по Bluetooth телефон не найден
notice_bt_noprofile|Bluetooth bağlandı ama konuşma profili açılamadı|Bluetooth connected but the call profile could not be enabled|Bluetooth verbunden, aber Gesprächsprofil nicht aktivierbar|Bluetooth connecté mais profil d'appel indisponible|Bluetooth conectado pero no se pudo activar el perfil de llamadas|Bluetooth подключён, но профиль звонков включить не удалось
pc_addr_label|PC adresi (elle gir, en doğru sonuç)|PC address (enter manually, most accurate)|PC-Adresse (manuell eingeben, am genauesten)|Adresse du PC (saisie manuelle, la plus précise)|Dirección del PC (manual, más precisa)|Адрес ПК (вручную, самый точный)
pc_addr_save|Kaydet ve telefona gönder|Save and send to phone|Speichern und ans Telefon senden|Enregistrer et envoyer au téléphone|Guardar y enviar al teléfono|Сохранить и отправить на телефон
pc_addr_notfound|Adres bulunamadı|Address not found|Adresse nicht gefunden|Adresse introuvable|Dirección no encontrada|Адрес не найден
loc_approx|Yaklaşık (IP'ye göre, internet sağlayıcınızın konumu olabilir)|Approximate (IP-based, may be your ISP's location)|Ungefähr (IP-basiert, evtl. Standort des Providers)|Approximative (via IP, peut être la position du fournisseur)|Aproximada (por IP, puede ser la ubicación de tu proveedor)|Примерно (по IP, может быть расположение провайдера)
loc_manual|Elle girilen adres|Manually entered address|Manuell eingegebene Adresse|Adresse saisie manuellement|Dirección introducida manualmente|Адрес введён вручную
rescan|Şimdi ara|Search now|Jetzt suchen|Rechercher|Buscar ahora|Искать сейчас
perm_localnet|Yerel ağ / Yakındaki cihazlar izni|Local network / Nearby devices permission|Lokales Netzwerk / Geräte in der Nähe|Réseau local / Appareils à proximité|Red local / Dispositivos cercanos|Локальная сеть / Устройства поблизости
notice_call_ok|Arama komutu uygulandı|Call action done|Anrufaktion ausgeführt|Action d'appel effectuée|Acción de llamada realizada|Действие со звонком выполнено
notice_call_fail|Telefon aramayı yönetemedi (ayrıntı telefon günlüğünde)|The phone could not handle the call (details in the phone log)|Das Telefon konnte den Anruf nicht steuern (Details im Telefon-Log)|Le téléphone n'a pas pu gérer l'appel (détails dans le journal du téléphone)|El teléfono no pudo gestionar la llamada (detalles en el registro del teléfono)|Телефон не смог управлять звонком (подробности в журнале телефона)
notice_call_none|Telefonda aktif arama bulunamadı|No active call found on the phone|Kein aktiver Anruf auf dem Telefon gefunden|Aucun appel actif sur le téléphone|No se encontró ninguna llamada activa en el teléfono|На телефоне нет активного звонка
notice_bt_noconnect|Telefona Bluetooth ile bağlanılamadı (telefonda Bluetooth açık ve PC ile eşleşmiş olmalı)|Could not connect to the phone over Bluetooth (Bluetooth must be on and paired with this PC)|Bluetooth-Verbindung zum Telefon fehlgeschlagen (Bluetooth an und mit dem PC gekoppelt)|Connexion Bluetooth au téléphone impossible (Bluetooth activé et appairé avec ce PC)|No se pudo conectar al teléfono por Bluetooth (debe estar activado y emparejado con este PC)|Не удалось подключиться к телефону по Bluetooth (он должен быть включён и сопряжён с этим ПК)
bt_connecting|Bluetooth bağlanıyor…|Connecting Bluetooth…|Bluetooth verbindet…|Connexion Bluetooth…|Conectando Bluetooth…|Подключение Bluetooth…
call_hint|Konuşma Bluetooth üzerinden gider (Jubatus Wi-Fi veya kabloyla bağlı olsa da). Telefonda PC'nin Bluetooth ayarlarında “Telefon aramaları” açık olmalı. Normal arama, WhatsApp ve görüntülü aramalarda çalışır.|Call audio goes over Bluetooth (even when Jubatus is connected via Wi-Fi or cable). On the phone, “Phone calls” must be enabled in this PC's Bluetooth settings. Works for normal calls, WhatsApp and video calls.|Gesprächsaudio läuft über Bluetooth (auch wenn Jubatus per WLAN oder Kabel verbunden ist). Am Telefon muss „Telefonanrufe“ in den Bluetooth-Einstellungen dieses PCs aktiv sein. Funktioniert bei normalen Anrufen, WhatsApp und Videoanrufen.|L'audio passe par Bluetooth (même si Jubatus est connecté en Wi-Fi ou par câble). Sur le téléphone, « Appels téléphoniques » doit être activé dans les réglages Bluetooth de ce PC. Fonctionne pour les appels classiques, WhatsApp et la vidéo.|El audio va por Bluetooth (aunque Jubatus esté conectado por Wi-Fi o cable). En el teléfono, «Llamadas telefónicas» debe estar activado en los ajustes Bluetooth de este PC. Funciona con llamadas normales, WhatsApp y videollamadas.|Звук идёт по Bluetooth (даже если Jubatus подключён по Wi-Fi или кабелю). На телефоне в настройках Bluetooth этого ПК должно быть включено «Телефонные звонки». Работает для обычных звонков, WhatsApp и видеозвонков.
fling_btn|Fırlat (kaydırarak gönder)|Fling (swipe to send)|Schleudern (wischen zum Senden)|Lancer (glisser pour envoyer)|Lanzar (desliza para enviar)|Бросить (смахните для отправки)
fling_hint|Kartı yukarı fırlat. PC'de belirir, tıklayınca yakalarsın.|Flick the card upward. It shows up on your PC, click it to catch.|Wische die Karte nach oben. Sie erscheint am PC, klicke zum Auffangen.|Lancez la carte vers le haut. Elle apparaît sur le PC, cliquez pour l'attraper.|Lanza la tarjeta hacia arriba. Aparece en el PC, haz clic para atraparla.|Смахните карточку вверх. Она появится на ПК, нажмите, чтобы поймать.
fling_send|Gönder|Send|Senden|Envoyer|Enviar|Отправить
fling_no_pc|PC bağlı değil|PC not connected|PC nicht verbunden|PC non connecté|PC no conectado|ПК не подключён
fling_sending|Gönderiliyor…|Sending…|Wird gesendet…|Envoi…|Enviando…|Отправка…
fling_sent|PC'ye gönderildi|Sent to PC|An PC gesendet|Envoyé au PC|Enviado al PC|Отправлено на ПК
fling_failed|Gönderilemedi|Could not send|Senden fehlgeschlagen|Échec de l'envoi|No se pudo enviar|Не удалось отправить
fling_incoming|Telefondan dosya geliyor|File incoming from phone|Datei vom Telefon unterwegs|Fichier du téléphone en route|Archivo del teléfono en camino|Файл идёт с телефона
fling_click|Yakalamak için tıkla|Click to catch|Zum Auffangen klicken|Cliquez pour attraper|Haz clic para atrapar|Нажмите, чтобы поймать
fling_caught|Dosya kaydedildi|File saved|Datei gespeichert|Fichier enregistré|Archivo guardado|Файл сохранён
clip_title|Pano|Clipboard|Zwischenablage|Presse-papiers|Portapapeles|Буфер обмена
clip_to_pc|Panoyu PC'ye gönder|Send clipboard to PC|Zwischenablage an PC senden|Envoyer le presse-papiers au PC|Enviar portapapeles al PC|Отправить буфер на ПК
clip_to_phone|Panoyu telefona gönder|Send clipboard to phone|Zwischenablage ans Telefon senden|Envoyer le presse-papiers au téléphone|Enviar portapapeles al teléfono|Отправить буфер на телефон
clip_auto|Panoyu otomatik eşitle|Sync clipboard automatically|Zwischenablage automatisch abgleichen|Synchroniser automatiquement|Sincronizar automáticamente|Синхронизировать автоматически
clip_auto_hint|Dikkat: kopyaladığın her şey (parolalar dahil) telefona gider. Varsayılan: kapalı.|Careful: everything you copy (passwords included) goes to the phone. Default: off.|Achtung: alles Kopierte (auch Passwörter) geht ans Telefon. Standard: aus.|Attention : tout ce que vous copiez (mots de passe inclus) part vers le téléphone. Par défaut : désactivé.|Cuidado: todo lo que copies (contraseñas incluidas) va al teléfono. Predeterminado: desactivado.|Осторожно: всё скопированное (включая пароли) уходит на телефон. По умолчанию выключено.
clip_copy|Kopyala|Copy|Kopieren|Copier|Copiar|Копировать
clip_empty|Pano boş|Clipboard is empty|Zwischenablage ist leer|Presse-papiers vide|Portapapeles vacío|Буфер пуст
clip_sent|Pano PC'ye gönderildi|Clipboard sent to PC|Zwischenablage an PC gesendet|Presse-papiers envoyé au PC|Portapapeles enviado al PC|Буфер отправлен на ПК
clip_from_pc|PC panosu geldi|Clipboard from PC|Zwischenablage vom PC|Presse-papiers du PC|Portapapeles del PC|Буфер с ПК
clip_from_phone|Telefondan pano geldi|Clipboard from phone|Zwischenablage vom Telefon|Presse-papiers du téléphone|Portapapeles del teléfono|Буфер с телефона
nav_media|Medya|Media|Medien|Médias|Multimedia|Медиа
media_pc|PC'de çalan|Playing on PC|Auf dem PC|Sur le PC|En el PC|На ПК
media_phone|Telefonda çalan|Playing on phone|Auf dem Telefon|Sur le téléphone|En el teléfono|На телефоне
media_nothing|Şu an çalan bir şey yok|Nothing is playing|Es wird nichts abgespielt|Rien n'est en lecture|No hay nada en reproducción|Сейчас ничего не играет
media_need_playerctl|PC'de müzik kontrolü için kur: sudo apt install playerctl|For PC media control install: sudo apt install playerctl|Für PC-Mediensteuerung installieren: sudo apt install playerctl|Pour le contrôle média du PC installez : sudo apt install playerctl|Para controlar el multimedia del PC instala: sudo apt install playerctl|Для управления медиа на ПК установите: sudo apt install playerctl
media_island|Dinamik ada|Dynamic island|Dynamic Island|Dynamic Island|Isla dinámica|Динамический остров
media_island_show|Telefondaki müzik değişince ekranın üstünde göster|Show at the top of the screen when phone music changes|Oben am Bildschirm zeigen, wenn die Telefonmusik wechselt|Afficher en haut de l'écran quand la musique du téléphone change|Mostrar arriba en pantalla cuando cambie la música del teléfono|Показывать вверху экрана при смене музыки на телефоне
media_island_pin|Her zaman açık tut|Keep always visible|Immer sichtbar halten|Toujours afficher|Mantener siempre visible|Всегда показывать
media_phone_vol|Telefon medya sesi|Phone media volume|Medienlautstärke des Telefons|Volume média du téléphone|Volumen multimedia del teléfono|Громкость медиа телефона
xfer_sending|Gönderiliyor|Sending|Wird gesendet|Envoi|Enviando|Отправка
xfer_receiving|Alınıyor|Receiving|Wird empfangen|Réception|Recibiendo|Получение
xfer_verifying|Karşı taraf doğruluyor…|Waiting for confirmation…|Warte auf Bestätigung…|En attente de confirmation…|Esperando confirmación…|Ожидание подтверждения…
xfer_done|Tamamlandı|Completed|Abgeschlossen|Terminé|Completado|Готово
xfer_failed|Hata|Error|Fehler|Erreur|Error|Ошибка
ob_guide|Kurulum rehberi|Setup guide
ob_skip|Atla|Skip
ob_next|İleri|Next
ob_back|Geri|Back
ob_done|Başla|Get started
ob_copied|Kopyalandı ✓|Copied ✓
ob_link_copy|Linki kopyala|Copy link
ob_link_open|Sayfayı aç|Open page
ob_cmd_copy|Komutu kopyala|Copy command
ob_pc1_title|1. Telefonuna uygulamayı kur|1. Install the app on your phone
ob_pc1_a|Telefonunun kamerasını QR koda tut ve çıkan bağlantıya dokun.|Point your phone's camera at the QR code and tap the link that appears.
ob_pc1_b|İnen JubatusRemote.apk dosyasına dokun. “Bilinmeyen kaynaklardan yükleme” izni sorarsa izin ver.|Tap the downloaded JubatusRemote.apk. If asked to allow “install unknown apps”, allow it.
ob_pc1_c|Kur, sonra uygulamayı aç.|Install it, then open the app.
ob_pc1_note|QR çalışmazsa bu bağlantıyı telefonun tarayıcısına yaz:|If the QR does not work, type this link into your phone's browser:
ob_ph1_title|1. Bilgisayarına uygulamayı kur|1. Install the app on your computer
ob_ph1_a|Bu bağlantıyı bilgisayarına gönder (kendine e-posta veya mesaj at) ve orada aç.|Send this link to your computer (email or message yourself) and open it there.
ob_ph1_b|Ya da bilgisayarda terminali açıp aşağıdaki komutlardan birini yapıştır.|Or open a terminal on your computer and paste one of the commands below.
ob_share|Linki bilgisayara gönder|Send link to computer
ob_deb|Debian, Ubuntu, Mint (.deb)|Debian, Ubuntu, Mint (.deb)
ob_appimage|Diğer dağıtımlar (AppImage)|Other distributions (AppImage)
ob_s2_title|2. Aynı ağda ol|2. Get them on the same network
ob_s2_wifi|Wi-Fi|Wi-Fi
ob_s2_wifi_t|İki cihaz aynı Wi-Fi'a bağlansın. En kolayı budur.|Connect both devices to the same Wi-Fi. This is the easiest way.
ob_s2_usb|Kablo|Cable
ob_s2_usb_t|Telefonu kabloyla tak ve telefonda “USB ile internet paylaşımı”nı aç.|Plug the phone in with a cable and turn on “USB tethering” on the phone.
ob_s2_bt|Bluetooth|Bluetooth
ob_s2_bt_t|Telefonu bilgisayarla Bluetooth'tan bir kez eşleştir.|Pair the phone with the computer over Bluetooth once.
ob_s2_note|Cihazlar birbirini kendiliğinden bulur, bir şey yazman gerekmez.|The devices find each other automatically; you don't need to type anything.
ob_s3_title|3. Eşleş (bir kez)|3. Pair (one time)
ob_s3_a|İki cihazda da aynı 6 haneli kod görünür.|Both devices show the same 6-digit code.
ob_s3_b|Kodlar aynıysa ikisinde de “Evet”e bas. Farklıysa “Hayır”a bas.|If the codes match, tap “Yes” on both. If not, tap “No”.
ob_s3_c|Bundan sonra cihazlar birbirini tanır, tekrar sormaz.|After that the devices remember each other and won't ask again.
ob_s4_title|4. Telefonda izinleri ver|4. Give the permissions on the phone
ob_s4_notif|Bildirim erişimi|Notification access
ob_s4_notif_t|Telefon bildirimleri ve müzik bilgisi bilgisayara gelsin.|Send phone notifications and music info to the computer.
ob_s4_a11y|Erişilebilirlik|Accessibility
ob_s4_a11y_t|Bilgisayardan telefon ekranına dokunabilmek için.|To touch the phone screen from the computer.
ob_s4_batt|Pil optimizasyonu|Battery optimization
ob_s4_batt_t|Uygulama arka planda kapanmasın diye kapat.|Turn it off so the app isn't stopped in the background.
ob_s4_restricted|Android 13 ve üstü: Uygulama bilgisi → ⋮ → “Kısıtlanmış ayarlara izin ver”.|Android 13 and up: App info → ⋮ → “Allow restricted settings”.
ob_open_phone_tab|İzinleri aç|Open permissions
perm_files|Dosya alma|Receive files
perm_clip|Pano|Clipboard
perm_notif|Bildirimler|Notifications
perm_input|Fare ve dokunma kontrolü|Mouse and touch control
perm_volume|Ses seviyesi|Volume
perm_power|Kilitle ve uyut|Lock and sleep
perm_screen|Ekran paylaşımı|Screen sharing
perm_find|Telefonu çaldırma|Ring phone
perm_media|Medya kontrolü|Media control
perm_loc|Konum|Location
notice_denied|Karşı cihaz bu işleme izin vermiyor|The other device does not allow this
dev_title|Eşleşmiş cihazlar|Paired devices
dev_none|Henüz eşleşmiş cihaz yok|No paired devices yet
dev_connected|Bağlı|Connected
dev_offline|Çevrimdışı|Offline
dev_since|Eşleşme|Paired
dev_allow|Bu cihaz bende şunları yapabilir:|This device may do the following on mine:
dev_forget|Cihazı kaldır|Remove device
dev_forget_q|Bu cihazı kaldırmak istiyor musun? Tekrar bağlanmak için yeniden eşleşmek gerekir.|Remove this device? You will have to pair again to reconnect.
dev_blocked_note|Kaldırılan cihaz, sen elle “Bağlan”a basana kadar (ya da uygulama yeniden başlayana kadar) eşleşme isteği gönderemez.|A removed device cannot send pairing requests until you tap “Connect” yourself (or restart the app).
"""
}

fun L(k: String) = I18n.get(k)
