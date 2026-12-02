# Yaşlı Telefon Asistanı (BST401 Bitirme Projesi)

Yaşlı kullanıcıların akıllı telefonu kullanmasına yardım eden Android uygulaması. Ekranda yüzen bir daireye dokunup derdini sesle söyleyen kullanıcıya iki kipte yardım eder:
- **Sen yap:** uygulama adımları kendisi yapar, her dokunuşu ekranda gösterir ve sesli anlatır.
- **Ben yapayım (rehber):** uygulama ekrana dokunmaz, kullanıcıyı adım adım sesle ve sarı halkayla yönlendirir.

## Depo düzeni
- `core/`: Android'den bağımsız iş mantığı (maskeleme, risk ve onay kuralları, görev hafızası, diyalog).
- `speech/`: çevrimdışı Türkçe konuşma tanıma (whisper.cpp) ve ağ izin listesi.
- `app/`: Android uygulaması (erişilebilirlik servisi, yüzen daire, arayüz).
- `proxy/`: bulut yapay zekâ için Cloudflare Workers vekil sunucusu (anahtarlar depoda değil).
- `docs/`: gereksinimler, plan, sapmalar, maskeleme, ölçüm ve denetim belgeleri. Ölçüm özeti: `docs/olcum/ozet-2026-12-01.md`. `kanit/`: test çıktısı.
- Kullanıcı çalışması: danışman kararıyla (01.12.2026) etik kurul başvurusu ve 65+ çalışması yapılmaz; danışman onay verince okuldan rızalı öğrencilerle kullanılabilirlik testi yapılacaktır (`docs/SAPMALAR.md`).

## Gereksinimler
- Windows/macOS/Linux, Android Studio (içindeki JBR 21 ile), Android SDK 36, NDK (konuşma tanıma için).
- Telefon: Android 10 (API 29) veya üstü kurulur; Android'in cihaz içi sistem tanıyıcısı Android 12 (API 31) ve üstünde kullanılır, altında yalnız Whisper çalışır. Geliştirme ve deneme cihazı yalnız Samsung Galaxy A15, Android 16; başka sürümlerde denenmedi.
- Ayrıntılı kurulum: `docs/KURULUM.md`. Bulut vekili ve anahtarlar: `docs/KURULUM-SON.md` (isteğe bağlı; uygulama bulutsuz da çalışır).

## Derleme ve test
```
gradlew assembleDebug                 # APK: app/build/outputs/apk/debug/
gradlew installDebug                  # USB ile bağlı telefona kurar
gradlew test                          # bütün birim testleri
gradlew :core:test                    # yalnız core modülü
```
Önbelleksiz, kanıt amaçlı tam koşu: `gradlew test --rerun-tasks --no-build-cache`.
Son sonuç (01.12.2026, önbelleksiz): 1810 test koşusu, 0 hata; 1486 farklı test (`app` ve `speech` testleri debug ve release için iki kez koşar). Sayılar: `kanit/test-sayilari-2026-12-01.txt` (JUnit XML raporlarından), ham konsol çıktısı: `kanit/test-ciktisi-2026-12-01.txt`, kritik testler: `kanit/kritik-testler.md`. Kanıt dosyalarında yalnız bilgisayarın kullanıcı klasörü yolu maskelendi (01.12 dosyalarında kullanıcı adı yerine `%USERNAME%`, 30.11 dosyalarında kullanıcı klasörü yerine `%USERPROFILE%`); başka değişiklik yapılmadı. Bu koşudan sonra kodda ve testlerde içerik değişikliği olmadı (bazı dosyalarda yalnız satır sonu biçimi değişti); yalnız iki derleme ayar dosyası (`app/build.gradle.kts`, `speech/src/main/cpp/whisper/CMakeLists.txt`) yerel klasör yollarının derlenen kütüphaneye yazılmaması için değiştirildi. Önceki koşular (ayrı tarihli sayılarla): `kanit/test-*-2026-11-30.txt` ve `kanit/kritik-testler.md` (30.11.2026: 1476 koşu, 1188 farklı test).

## İmzalı release APK derleme
APK teslim klasöründe ve depoda yoktur; aşağıdaki adımlarla derlenir. Gösterim için **release** APK kullanılır: R8 ile küçültülmüştür, içerik günlüğü (`SafeLog.content`) derlemeden çıkarılır, adb ile başlatılan deneme ekranları (yoklamalar) içinde yoktur. Debug APK yalnız geliştirme içindir.

1. Bir kez, ücretsiz `keytool` (Android Studio'nun `jbr\bin` klasöründe) ile depo dışında anahtar deposu üretin:
   `keytool -genkeypair -keystore %USERPROFILE%\.yasli-asistan\release.jks -storetype PKCS12 -alias yasli-asistan -keyalg RSA -keysize 2048 -validity 10000`
2. Depo kökünde `signing.properties` oluşturun (git'e girmez, `.gitignore`'da): `storeFile=`, `storePassword=`, `keyAlias=yasli-asistan`, `keyPassword=` satırları. Anahtar deposu ya da parola asla depoya konmaz; anahtar kaybolursa yeni anahtarla yeniden kurulum gerekir.
3. Derleyin: `gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk` (`signing.properties` yoksa APK imzasız çıkar ve kurulamaz).
4. Kurun: `adb install app/build/outputs/apk/release/app-release.apk` ya da APK'yı telefona kopyalayıp açın ("bilinmeyen kaynaklardan kurulum" izni istenir). Telefonda debug sürüm kuruluysa imzalar farklı olduğu için önce onu kaldırmak gerekir (kaldırınca izinler ve ayarlar silinir).
5. İlk açılışta erişilebilirlik iznini ve gizlilik seçimlerini telefonda verin; bulut yardımı için `docs/KURULUM-SON.md`.
6. Ön koşullar: Android 10 ve üstü; ilk açılışta konuşma modeli internetten indirilir (APK'da gömülü değil); bulut yardımı sunucu adresi ve erişim kodu girilip açık rıza verilmedikçe kapalıdır.

Konuşma tanıma modelleri (Whisper) ve gömme modeli depoda yoktur; nasıl indirildikleri `THIRD_PARTY_NOTICES.md` ve `docs/KURULUM.md` içinde yazılıdır.

## Gizlilik (KVKK)
- Ses tanıma telefonda yapılır, ses buluta gönderilmez. Doğrulama (30.11.2026): Galaxy A15 uçak modundayken (ağ yok) Whisper tiny motoru üç Türkçe TTS cümlesini telefonda yazıya çevirdi (ham çıktı: `kanit/cevrimdisi-asr-ham-2026-11-30.txt`). Android'in sistem tanıyıcısı kodda cihaz içi tanıyıcıya ve `EXTRA_PREFER_OFFLINE` ayarına zorlanmıştır (kod incelemesi); uçak modunda cihaz denemesi canlı mikrofon ölçümüyle birlikte planlıdır, henüz yapılmadı (`kanit/cevrimdisi-asr-2026-11-30.md`).
- Buluta yalnız açık rıza ile ve maskelenmiş metin gider; adlar ve numaralar `[KISI_1]`, `[TEL_1]` gibi yer tutuculara çevrilir (`docs/MASKELEME.md`).
- Banka/ödeme uygulamalarında işlem yapılmaz; parola alanları okunmaz; gönder/sil gibi riskli işlemler sesli onay ister.
- Depoda API anahtarı yoktur. Depoda gerçek rehber, fotoğraf, ses kaydı ya da kullanıcı verisi yoktur; yalnız uygulama içi aydınlatma metni için veri sorumlusunun (öğrencinin) adı ve iletişim adresi bulunur (`app/veri-sorumlusu.properties`). Testlerdeki numara ve e-postalar uydurmadır (`0500 000 00 01`, `@example.com`). Tarama: `gitleaks`, bu teslim deposunun kendisinde (git geçmişi ve klasör, 02.12.2026; gerçek bulgu yok; çıktı `kanit/gizli-veri-taramasi-2026-12-01.txt`; örnek/test değerleri `.gitleaksignore` içinde).
- Ses kayıtları: ölçümlerde yalnız geliştiricinin kendi sesi kullanıldı; kayıtlar depoda yoktur ve teslim edilmez (depo dışında tutulur). Gelecekte öğrenci katılımcı kaydı alınırsa 7 gün içinde silinir (V-15). Ölçüm betikleri `docs/olcum/OLCUM-ARACI.md` ile kendi kayıtlarla yeniden çalıştırılır.
- Uygulama içi aydınlatma metnindeki veri sorumlusu bilgisi `app/veri-sorumlusu.properties` dosyasından gelir (`docs/KURULUM-SON.md` §1).

## Yapay zekâ kullanım beyanı
- **Araç:** Claude Code (Anthropic; Claude model ailesi). Yalnız geliştirme sırasında kullanıldı, uygulama çalışırken kullanılmaz.
- **Araca yaptırılan işler:** kod üretimi, birim test yazımı, hata ayıklama, ölçüm betikleri ve belge taslakları. Kodun, testlerin ve belgelerin önemli bir bölümü bu yolla, öğrencinin yönlendirmesi ve denetimiyle yazılmıştır.
- **Öğrenciye ait kararlar:** mimari (cihaz içi kural katmanı + görev hafızası + rızaya bağlı bulut planlama), risk seviyeleri ve onay kuralları, güvenlik kuralları (banka/ödeme engeli, parola ve kod alanlarını okumama, maskeleme, ağ izin listesi), gereksinim seçimleri ve kaynak seçimi. Kararlar ve gerekçeleri `docs/SAPMALAR.md` içindedir.
- **Doğrulama:** her değişiklik derlendi ve otomatik birim testleriyle sınandı (`kanit/`); cihaz davranışı Samsung Galaxy A15 (Android 16) üzerinde denendi (`docs/olcum/`, `kanit/g29-*`, `kanit/g38-*`); kilometre taşlarındaki gereksinim/KVKK uyum denetim raporları (`docs/denetim/`) ve test raporları da Claude Code ile hazırlandı; öğrenci inceledi, kararları öğrenci verdi.

## Commit geçmişi
Bu teslim deposunun geçmişi tek commit'e indirgenmiştir. Belgelerde geçen eski commit kimlikleri (ör. `e3bd46e`, `31c6daf`) ve `.gitleaksignore` içindeki parmak izleri geliştirme sırasındaki çalışma deposuna aittir; bu depoda çözülmez.

## Lisanslar
Üçüncü taraf bileşenler ve lisansları: `THIRD_PARTY_NOTICES.md`.
