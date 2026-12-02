# UD-4: KT-3 kilometre taşı denetimi

> **Not (01.12.2026, danışman görüşmesi):** etik kurul başvurusu ve 65+ kullanıcı çalışması iptal edildi (Yol A uygulanmayacak); değerlendirme sistem düzeyinde sürer, danışman onay verince okuldan rızalı öğrencilerle kullanılabilirlik testi yapılır. Bu rapor o tarihten önceki durumu anlatır; bkz. `docs/SAPMALAR.md`.

> **Not (güncel test sayısı):** aşağıdaki "1791 koşu, 1471 farklı" 01.12.2026 öğleden önceki ara koşudur. Güncel sayı: `kanit/test-sayilari-2026-12-01.txt` (1810 koşu, 0 hata, 1486 farklı).
>
> **Not (kapanış):** orta bulgular O-1..O-6 01.12.2026'da kapatıldı; kararlar `docs/SAPMALAR.md` içindeki 01.12.2026 satırlarındadır (O-1: G-38 bulut yol sorusu; O-2..O-4: rehber hafızası; O-5: release APK; O-6: G-41 dokunuş izleme).

Kapsam: `git diff --stat hafta-4..HEAD` (165 dosya), 01.12 tam test koşusu (1791 koşu, 0 hata, 1471 farklı). Kaynak sırası: hoca > öğrenci > makale. Cihazda denenmedi; yalnız kod, belge ve derleme çıktısı okundu.

Özet: yüksek 0, orta 6, düşük 8. Gizli anahtar bulunmadı. Bulut kapısı, maskeleme, onay akışı ve yalnız-debug yoklar tasarım olarak doğru; bulgular çoğunlukla rıza/saklama/şeffaflık ve belge tutarlılığı.

## Orta

**O-1 | NFG-57, NFG-81 | app/src/main/res/values/strings.xml:212 (`privacy_d_data_cloud`), :176; PhoneInfo.kt; core/.../guide/SettingsRoute.kt:17 | Aydınlatma metni buluta giden cihaz satırını söylemiyor.** Yol sorusunda "marka model, Android sürümü, One UI sürümü" buluta gidiyor (`PromptExtras.routeDevice`, maskelemeden ve denetim kapısından geçmeden eklenir). NFG-81 "aktarılan veri (yalnız maskeli metin)" der; metin yalnız komut, düğme özeti, işlem listesi ve uygulama adını sayıyor. Kimlik değil (IMEI/seri yok, `PhoneInfo` kontrol edildi), ama aktarılan veri kategorisi eksik anlatılmış.
Çözüm: `privacy_d_data_cloud` ve `privacy_cloud_body` metnine "telefonunuzun markası, modeli, Android ve One UI sürümü (kişisel bilgi değil)" ekle; SAPMALAR'a G-38/38b/U-4 satırı yaz (bkz. O-6); `PhoneInfo` yalnız dört alan döndürür diye mevcut testin yanına bir sabitleme testi ekle.

**O-2 | NFG-78, KVKK m.7, V-15 | app/.../device/GuideMemory.kt:56,74; core/.../consent/ConsentManager.kt:48 | "Tarif kaydı" rızası geri çekilince kayıtlı yollar silinmiyor.** `revoke` yalnız kaydı "hayır" yapar; `routes.load/save` rıza yoksa null/çıkış döner, ama SharedPreferences içindeki `route_*` satırları diskte kalır ve rıza yeniden verilince geri gelir. Rıza geri çekmek verinin silinmesini de gerektirir (yalnız "Tüm verilerimi sil" siliyor).
Çözüm: `AppConsents` dinleyicisinde RECIPE_MEMORY "hayır"a dönünce `GuideMemory` yol kayıtlarını (`route_` önekli anahtarlar) sil; birim testi: rıza ver, kaydet, geri çek, anahtar yok.

**O-3 | NFG-81, V-15, NFG-43 | GuideMemory.kt:36-47 (`launcherMap`), :92-97 (`guideSuccesses`); FolderMemory.kt:8-11; core/.../guide/LauncherMap.kt:33 | Ana ekran haritası ve klasör hafızası rızasız, süresiz ve metinde yok.** Kod kendisi "yüklü uygulamalar listesi kişisel veridir" diyor (`LauncherMap.kt:33`) ve uygulama adları, klasör adları (kullanıcının yazdığı metin), paket adları kalıcı yazılıyor; `FolderMemory.kt:9` ise "kişisel veri yok" diyor (yanlış). Hepsi cihazda ve buluta gitmiyor (kontrol edildi), ama RECIPE_MEMORY kapısı yalnız yol tarifine uygulanmış; harita/klasör/görev sayaçları kapısız, `privacy_d_retention` (strings.xml:224) bunları saymıyor, süre sınırı yok.
Çözüm: üçünü de RECIPE_MEMORY kapısına bağla (rıza yoksa yalnız bellekte tut) ya da aydınlatmaya "ana ekran düzeni" maddesi + süre (ör. 180 gün) ekle; `FolderMemory` yorumunu düzelt; O-2'deki silme bunları da kapsasın.

**O-4 | V-15, NFG-59 | GuideMemory.kt:57-62 | 180 günlük otomatik silme yalnız aynı yol tekrar okunursa çalışıyor.** `RECIPE_UNUSED_MS` kontrolü `load` içinde; hiç yeniden kullanılmayan kayıt süresiz kalır. Metin "180 gün kullanılmazsa kendiliğinden silinir" diyor (strings.xml:224). Hoca-H3 "veri saklama ve silme planı" ister; iddia koddan daha güçlü.
Çözüm: `GuideMemory.init` sırasında tüm `route_` satırlarını tara, 180 günü geçeni sil; sahte saatle test (181 gün sonra init, anahtar yok).

**O-5 | NFG-47 (Play'de yayımlanacakmış gibi), PLAN G-ürün-paketi (satır 518-521) | README.md:21; app/src/debug/AndroidManifest.xml:10-60; app/build/outputs/apk/release/app-release-unsigned.apk | Hocaya gidecek APK büyük olasılıkla debug; debug yapıda içerik günlüğü açık ve 6 dışa açık yoklama etkinliği var.** Doğrulananlar: release birleşik manifestte `Probe`, `ExecutorDemo`, `MetricsExport` yok (0 eşleşme; yalnız MainActivity ve androidx alıcısı dışa açık); release `mapping.txt` içinde `SafeLog.content` 0; `SafeLog.event` çağrıları (yeni 30'a yakın satır) içerik taşımıyor (`ReplyError`/`StepProblem` enum). Sorun: release APK imzasız (kurulamaz), README yalnız `assembleDebug/installDebug` anlatıyor; debug APK'da `SafeLog.content` açık (komut metni, rota etiketleri logcat'e düşer) ve `TypedProbeActivity`/`SecurityProbeActivity`/`ExecutorDemoActivity` `exported=true`: telefondaki herhangi bir uygulama bu asistana yazılı komut verebilir. PLAN'daki "release APK'da içerik günlüğü yok" testi de yazılmamış.
Çözüm: (a) ücretsiz yerel anahtar deposuyla (depo dışı, `local.properties`'ten okunan) imzalı release üret, hocaya onu ver, README'ye yaz; (b) debug yoklara `android:permission="android.permission.DUMP"` ekle (yalnız adb kabuğu başlatabilir); (c) birim testi: release birleşik manifestte etkinlik adlarında `Probe|Demo|Export` yok.

**O-6 | NFG-53, NFG-81 (erişilebilirlik açıklaması), SAPMALAR G-19 | app/src/main/res/xml/accessibility_service_config.xml (typeViewClicked), AssistantAccessibilityService.kt:385-401; strings.xml:17,19,163 | G-41 `typeViewClicked` olayı SAPMALAR'da yok, açıklama metniyle çelişiyor.** Servis rehber açıkken kullanıcının dokunduğu ögenin yerini, adını ve kimliğini alıyor (bellekte, günlüğe yazılmıyor, rehber yokken yok sayılıyor; kod doğru). SAPMALAR yalnız `flagReportViewIds`'i (30.11 satırı) kaydeder; `typeViewClicked` ve G-38/38b/U-4 bulut yol sorusu, `trustedOnlyPhrases`, radyo durumu, yeniden plan sınırı 3→5 için satır yok. İzin ekranı "Siz istemedikçe ekranınıza bakmam" der; dokunuş izleme anılmıyor. Play erişilebilirlik politikası görünür açıklama ister.
Çözüm: SAPMALAR'a tek satır ekle (neden, risk, alınan önlem, ilgili ID: NFG-53, FG-30, FG-34, NFG-81); `a11y_disclosure_reads` metnine "'Ben yapayım' açıkken dokunduğunuz düğmenin adına bakarım, kaydetmem" cümlesi ekle.

## Düşük

**D-1 | hoca-H3 madde 1 (depoda anahtar yok) | testapp/src/main/java/tr/yasliasistan/testapp/Ekranlar.kt:186; .gitleaksignore | Gitleaks `FAKE_PASSWORD = "Sahte-Parola-2026"` için 1 bulgu veriyor (kural `generic-api-key`), `.gitleaksignore`'da yok.** Gerçek sır değil. Tarama sonucu: tam geçmiş (31 kayıt) + HEAD ağacı + `kanit/`: 3 bulgu, üçü de sahte (`proxy/.dev.vars.example:5`, `proxy/test/helpers.js:6` ignore'da; testapp değil). Gemini/Groq/erişim kodu dizesi depoda ve `kanit/`'te yok; gizli ad/değer karışıklığından iz yok.
Çözüm: satıra `// gitleaks:allow` ve parmak izini `.gitleaksignore`'a ekle; taramayı tarihli çıktıyla `kanit/gizli-veri-taramasi-2026-12-01.txt`'e koy (mevcut olan 30.11 tarihli).

**D-2 | V-15, SAPMALAR 17.11 (G-13) | docs/olcum/asr-tur2-insan-2026-11-30.md; tools/ses-kaydi.py:5 | Öğrencinin kendi ses kayıtları `C:\kayitlar`'da süresiz, V-15 sapması kayıtlı değil, betik başlığı ters yönde.** SAPMALAR 17.11 "öğrenci kendi sesiyle kaydetmeyecek" der; 30.11 kararı bunu değiştirdi ama SAPMALAR'a yazılmadı. `ses-kaydi.py` "7 gün içinde silinmeli (V-15)" der; ölçüm belgesi "7 gün kuralı katılımcı kayıtları için geçerli" diyerek kendi kayıtlarını dışarıda bırakıyor. Katılımcı verisi olmadığı için hukuken sorun değil; çelişki jürinin ilk okuyuşunda sorulur. Kayıtlar depoda yok (`.gitignore` + `git ls-files` kontrol edildi); telefona gidenler betikle siliniyor; canlı mikrofon testi ses kaydetmiyor (`SystemLiveMicTest` yalnız metin ve süre yazar).
Çözüm: SAPMALAR'a satır: "öğrencinin kendi sesi, ölçümün tekrarı için depo dışında, bitiş tarihi X, katılımcı verisi değil, V-15 yalnız katılımcı kaydı"; `ses-kaydi.py` başlığını buna göre düzelt. A2-5b belgesinde "telefonu tutan kişi: yalnız öğrenci" yaz (hoca-H3: onay gelene dek başka insanla deneme yok).

**D-3 | hoca-H3 madde 1 (tarihli, değiştirilmemiş çıktı) | kanit/test-*-2026-12-02.txt, g29-*-2026-12-02.md, g38-*-2026-12-02.md; README.md:27 | Kanıt dosyaları 02.12 adlı, kayıt ve sistem saati 01.12.** Son commit 01.12 12:40 +0300; G-29 dosyasının içinde "Tarih: 2026-12-01 11:31", adı 12-02. README test sayıları hâlâ 30.11 (1476/1188), yeni koşu 1791/1471. Yol öneki `%USERNAME%` ile maskelenmiş (UD-2 B-04 kapalı) ama maskeleme notu README'de bulunamadı.
Çözüm: dosya adlarını gerçek koşu tarihine göre düzelt ya da neden 02.12 olduğunu bir satırla yaz; README sayılarını ve bağlantıları güncelle; "yol öneki maskelendi, başka değişiklik yok" notunu ekle.

**D-4 | NFG-79, FG-79 | core/.../masking/ScreenUiLexicon.kt:20-36, ScreenTextClassifier.kt:51 | "Aydınlık"/"Karanlık" Ayarlar'da açık bırakılması: tasarım güvenli, test eksik.** Değerlendirme: yalnız tam eşleşme ve yalnız güvenilir paketlerde (Ayarlar, saat, kamera, hava durumu); başka uygulamada (WhatsApp mesaj gövdesi) maskeli kalır. Radyo durumu: yalnız boolean (`PromptTemplate.kt:118`), anahtarlarla aynı mekanizma, Ayarlar kapsamıyla sınırlı; etiket sızdırmıyor, güvenli. Kalan risk: Ayarlar'da Wi-Fi/Bluetooth cihaz adı ya da hesap adı tam "Karanlık"/"Aydınlık" ise (ikisi de Türkçe soyadı) maskesiz gider; çok düşük olasılık. Dış paketlerde maskeli kalmayı sabitleyen test yok (`trustedOnly`/`isUiPhrase` testlerde geçmiyor).
Çözüm: `ScreenMaskingTest`'e iki vaka ekle (WhatsApp'ta "Karanlık" -> `[METIN_n]`; Ayarlar'da RADIO rolü ile açık kalır, rolsüz satır kalmaz); istenirse yalnız `ElementRole.RADIO` öğelerine uygula.

**D-5 | NFG-18, FG-73 | core/.../risk/StepConfirmFlow.kt:100-104,120-121; StepConfirmFlowTest.kt:64 | UD-3 5. düşük satır kısmen açık: ara metin "evet" yine `unclear` sayacını artırıyor.** Güvenlik yönü doğru ve doğrulandı: ara metin onaylamaz, sessizlik/zaman aşımı "hayır" (`StepConfirmer` `Silence -> Declined`), "dur" hayır, "tamam/olur" onaylamaz, mikrofon yalnız soru söylenip bitince açılır (`spoken` işareti), ikinci Yüksek evet 2 sn bekler. Kullanılabilirlik: bir ara metin "Evet mi, hayır mı?" sorusunu açar, ikincisi "hayır" sayar. Test bunu sabitliyor.
Çözüm: `partialOnly` yanıtı durumu değiştirmeden yok say; testi güncelle; cihazda gerçek sesli "evet" kullanıcı (öğrenci) tarafından denenince SAPMALAR (5) kapanışı.

**D-6 | SAPMALAR G-26 (5) | docs/SAPMALAR.md:65 | Metin eski: "mikrofon kapalı, sesli yanıt kodu hazır ama bağlı değil."** Kod artık bağlı (`AssistantSession.listenForStepAnswer`, `AssistantAccessibilityService.kt:176-181`; G-38 kabulü bir deneme kaydetti). Belge ile kod çelişiyor; cihazda sesli "evet" onayı henüz denenmedi (DURUM).
Çözüm: satırı "bağlandı 01.12, cihazda sessizlik/ara metin davranışı denendi, açık 'evet' denemesi bekliyor" olarak güncelle; deneme sonrası kapat.

**D-7 | FG-81, NFG-07 | core/.../screen/ScreenAlerts.kt:44-46; TaskRunner.kt:164-166 | Dolandırıcılık ifadeleri tüm ekran metnine bakıyor, gerçek aile mesajını da durdurur.** "bu yeni numaram", "acil para lazım" gerçek bir kızın WhatsApp sohbetinde görünürse "Sen yap" görevi reddedilir. Güvenli yön, aşırı ret. FG-81 "uyarı verilir" der (Olabilir); `GuideExecutor` uyarıyor, `TaskRunner` reddediyor. G-29 kanıtı: sahte veri, gerçek marka taklidi yok (kontrol edildi: "Örnek Banka", `0500 000 00 01`, `TR00…`, `example.com`; testapp yalnız adb ile başlatılan ayrı APK, ana APK'ya girmiyor).
Çözüm: davranışı SAPMALAR'a yaz ("sohbet gövdesindeki bu ifade de durdurur"), demo komut dizisinde bu ifadeyi içeren sohbet kullanma; istenirse ifadeleri yalnız etiketsiz/gelen-mesaj olmayan ögelerde ara.

**D-8 | hoca-H3 (kod incelemesi) | tools/__pycache__/ses-kaydi.cpython-312.pyc (izlenen dosya); depo kökü (`.gitattributes` yok) | Derlenmiş Python dosyası depoda; ayrıca satır sonu karmaşası farkı şişiriyor.** `hafta-4..HEAD`: 5887 silme, ama boşluk farkı yok sayılınca 321; yaklaşık 30 dosya CRLF -> LF olarak baştan sona yeniden yazılmış (ör. `ScreenUiLexicon.kt`, `PromptTemplate.kt`). Hoca "ne değişti" diye bakınca gerçek değişiklik görünmez. `.pyc` içinde yerel yol ya da kullanıcı adı bulunmadı.
Çözüm: `git rm --cached tools/__pycache__/*.pyc`, `.gitignore`'a `__pycache__/` ekle; `.gitattributes` (`* text=auto eol=lf`) ekle ve tek "satır sonu" commit'iyle normalleştir (işlevsel commit'lerden ayrı).

## Kontrol edilip sorun bulunmayanlar

- Bulut kapısı: `CloudClient.precheck` (yapılandırma, sonra rıza) maskelemeden önce çağrılıyor; gönderim öncesi rıza ikinci kez denetleniyor; rıza yoksa `CloudRouteAsker.route/next` ekran okumaz, maskelemez, göndermez. Maskeli/yasaklı ekran ve parola/kod ekranı `null` döner. Model yanıtı: eleman gönderilmiş olmak zorunda, `secret` ya da Ayarlar dışı paket reddedilir, etiket canlı ekrandan okunur. İstem v4 ekran metnini veri sayar, `<`/`>`/satır sonu etkisizleştirilir.
- Doğrulama kodu: `ScreenCompressor` kod ekranında rakamları derleme anında maskeler (`redactCodes`); `ScreenAlerts` hem `TaskRunner` hem `GuideExecutor` hem `RiskClassifier`'da uygulanıyor.
- Sesli evet/hayır: tabloda D-5'te.
- Yalnız-debug yoklar: kaynaklar `app/src/debug/`'da, release birleşik manifestte ve `mapping.txt`'te yok; `SafeLog.content` release'te R8 ile siliniyor (`proguard-rules.pro:5`), çalışma zamanında da `allowContent = BuildConfig.DEBUG`.
- Sessizlik süzgeci (`SilenceGate`): saf Kotlin, ses saklamaz, günlüğe yazmaz. ASR ölçümlerinde ham ses depoda yok; `docs/olcum/**/*.wav` ve `kayitlar/` `.gitignore`'da. CSV'lerde yalnız komut metni ve tanıma çıktısı (kurgusal komutlar).
- Yeni izin yok (`ManifestPermissionTest`), `allowBackup=false`.
- Tarif saklama: RECIPE_MEMORY kapısı `routes.load/save`'de var; "Tüm verilerimi sil" `GuideMemory.clearAll()` ve `FolderMemory.clearAll()`'u çağırıyor; 180 gün sayacı kullanımla yenileniyor (yalnız O-2..O-4 eksikleri).

## Hoca geri bildirimi durumu

Hafta-3 (24.11):
- Kod deposu + README + tarihli test çıktısı + etiket: kapalı (README, `kanit/`, `hafta-4`); `hafta-5` etiketi KT-3 sonunda; README sayıları güncel değil (D-3). Depoda anahtar yok: doğrulandı (D-1).
- Yapay zekâ beyanı kodu kapsıyor mu: README'de "Yapay zekâ kullanım beyanı" var, kapalı; öğrenci belgesindeki beyan ayrıca kontrol edilmeli (bu denetimde belge yok).
- Etik kurul (Yol A/B): açık, kullanıcı işi (Aralık 1. hafta başvuru). Onay gelene kadar insan katılımcı yok: uyuluyor (tüm ölçümler öğrencinin kendi sesi; canlı mikrofon testi A2-5b "tek konuşmacı öğrenci", D-2'deki nota eklenmeli).
- Arayüz balon/halka çakışması: yazı varsayılan kapalı, sıkı biçim (SAPMALAR 30.11 U-1c): kapalı.
- İlk deneme hata günlüğü: ölçüm belgeleri var (ASR, G-38 hata kök nedenleri); AS1 için ayrı günlük görülmedi: açık, düşük öncelik.
- Çevrimdışı mod denetimi (ses sunucuya gitmiyor): README gizlilik bölümü ve `kanit/cevrimdisi-asr-*`: kapalı.
- Video dosya adları: bu depoda değil, belge işi: kapsam dışı.

Hafta-2'den kalan: etik yol seçimi hafta-3'te kapandı (iki yol eş zamanlı); AS1-AS3 sistem düzeyi ölçümleri sürüyor (G-29 tamam, ASR tur 2 tamam, A2-5b kullanıcı bekliyor).
