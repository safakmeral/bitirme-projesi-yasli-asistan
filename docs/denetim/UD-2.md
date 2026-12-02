# UD-2: KT-1 uyum denetimi (30.11.2026)

> **Not (test sayıları):** bu rapordaki 1468/1184 ve 1476/1188 30.11.2026 ve öncesine ait koşulardır. Güncel sayı (01.12.2026): `kanit/test-sayilari-2026-12-01.txt` (1810 koşu, 0 hata, 1486 farklı).

> **Not (01.12.2026, danışman görüşmesi):** etik kurul başvurusu ve 65+ kullanıcı çalışması iptal edildi (Yol A uygulanmayacak); değerlendirme sistem düzeyinde sürer, danışman onay verince okuldan rızalı öğrencilerle kullanılabilirlik testi yapılır. Bu rapor o tarihten önceki durumu anlatır; bkz. `docs/SAPMALAR.md`.

Kapsam: `git diff 3991889..HEAD`, README.md, kanit/, docs/olcum/. Kaynak: `hoca-geribildirim-hafta3.txt` (Hoca-H3), GEREKSINIMLER.md.

## Hoca istekleri tablosu

Durum: TAMAM / KISMEN / YOK. Yalnız bu repodaki kanıta bakıldı; rapor belgesi (Tablo 6, karar cümlesi, AI beyanı metni) bu repoda değil.

| İstek (Hoca-H3 kontrol listesi) | Durum | Kanıt yolu |
|---|---|---|
| Kod deposu bağlantısı belgeye eklensin; hocaya erişim | KISMEN | `git remote` = github.com/safakmeral/x.git; README'de bağlantı yok, erişim/gizlilik doğrulanamadı |
| README: derleme, test komutu, Android sürümü, test cihazı | TAMAM | `README.md` 14-27 |
| Tam test turunun değiştirilmemiş, tarihli çıktısı | KISMEN | `kanit/test-ciktisi-2026-11-30.txt` var ama içinde test sayısı yok (bkz. B-01) |
| "1468 otomatik test" iddiasını gösteren çıktı | YOK | Ham dosyada yalnız `BUILD SUCCESSFUL`, "102 executed"; 1468/1184 hiçbir ham dosyada geçmiyor |
| Depoda anahtar/kişisel veri/rehber/fotoğraf yok kontrolü | KISMEN | README 35 gitleaks diyor; tarama çıktısı kanıt olarak depoda yok; test çıktısında yerel kullanıcı adı var (B-04) |
| Her teslim için sürüm etiketi (hafta-4) | YOK | `git tag` boş; görev listesi hâlâ açık yazıyor |
| Yapay zekâ beyanı kodu/testleri kapsasın (araç, iş, kararlar, denetim) | KISMEN | README 37-38 var; "hangi kararlar öğrenciye ait (risk dereceleri, güvenlik kuralları)" ve ayrı beyan belgesi yok; rapordaki beyan bu repoda yok |
| Ara sunumda güvenlik katmanını kod üzerinden anlatmaya hazırlık | KISMEN | `kanit/kritik-testler.md` 5 test dosyasını gösteriyor; sunum hazırlığı kanıtı yok |
| Katılımcı kanalı adı + kurum yazılı izni | YOK | görev listesinde "yapılacak" |
| Oturum yeri | YOK | repoda yok |
| Etik başvuru taslakları (onam, bilgilendirme, protokol, ses saklama/silme) | YOK | repoda yok (görev listesinde açık) |
| Karar cümlesi "Yol A ve Yol B eş zamanlı" | YOK (repoda) | rapor belgesi repoda değil; doğrulanamadı |
| Tablo 6 yeniden düzeni + Bahar 1. hafta karar noktası | YOK (repoda) | doğrulanamadı |
| Sabit komut seti + ilk tanıma doğruluğu ölçümü | KISMEN | `docs/olcum/komut-listesi.md` v1, `docs/olcum/asr-tur1-tts-2026-11-30.md`, `kanit/asr-tur1-tts-2026-11-30/`; yalnız TTS, yalnız Whisper tiny; sistem tanıyıcı (asıl motor) ölçülemedi |
| Hata günlüğü (ASR mi, ad eşleştirme mi) | KISMEN | `docs/olcum/hata-gunlugu.md`; yalnız ASR türü, anlama/eylem satırı yok (doküman açıkça söylüyor) |
| Sarı halka ile balon çakışması giderilsin | KISMEN | `CaptionGeometry.kt` + `CaptionGeometryTest.kt` (birim test); cihazda görsel doğrulama yok, görev listesi "KT sonu denenecek" diyor |
| Çevrimdışı tanımanın gerçekten çevrimdışı olduğunu bir cümleyle doğrula | KISMEN | `kanit/cevrimdisi-asr-2026-11-30.md`; yalnız Whisper yolu cihazda doğrulandı, sistem tanıyıcı yalnız kod incelemesi, ham cihaz çıktısı yok (B-02, B-03) |
| Video dosya adlarında boşluk/Türkçe karakter tutarlılığı | DOĞRULANAMADI | videolar bu diff'te yok |
| Pilot dahil insan katılımcı yok | TAMAM | tur 1 TTS; tur 2 "öğrencinin kendi sesi", açıkça katılımcı değil |

## Bulgular

### YÜKSEK

**B-01 | README.md:27, kanit/kritik-testler.md:7-8, kanit/test-ciktisi-2026-11-30.txt:149-150 | "1468 test, 0 hata; 1184 farklı test; 900/166/118; 166×2+118×2+900" sayıları ham çıktıdan doğrulanamıyor.** Ham çıktı yalnız görev listesi ve `BUILD SUCCESSFUL in 1m 3s / 102 actionable tasks: 102 executed` içeriyor; hiçbir yerde test sayısı yok. Hoca tam bu sayıyı gösteren çıktıyı istedi. Test sonuç XML'leri de `kanit/` altında yok. Çıktıdaki `BUILD SUCCESSFUL` 0 hata ile tutarlı ama 1468'i kanıtlamaz. Düzeltme: Gradle XML raporlarından (`*/build/test-results/**/*.xml`) sayım betiğiyle toplam üretip betiği + özet dosyasını `kanit/` altına koy, ya da `--info`/test günlüğü ile `tests completed` satırlarını ham çıktıya al; sayıyı o dosyaya bağla.

**B-02 | README.md:32 | "Ses tanıma telefonda, çevrimdışı yapılır" genel cümlesi doğrulanan kapsamdan geniş.** Doğrulanan: yalnız Whisper tiny, test APK'sı içinde, TTS sesiyle, A15'te uçak modunda. Uygulamanın asıl (varsayılan) motoru sistem tanıyıcı (S-03/G-15) ve uçak modunda hiç çalıştırılmadı (`kanit/cevrimdisi-asr-2026-11-30.md:19`). README 32 kodda "yalnız cihaz içi" diyor ama bu, hocanın istediği "nasıl denetlediniz" cevabını cihaz kanıtı olmadan vermiş oluyor; Android'in cihaz içi tanıyıcısının ağa gitmediği Samsung/Google bileşeni için kod incelemesiyle kanıtlanamaz (`EXTRA_PREFER_OFFLINE` bir ipucu, bağlayıcı değil). Düzeltme: README'ye "sistem tanıyıcı uçak modunda cihazda doğrulanmadı" ekle; mümkünse mikrofonla uçak modu denemesi (canlı) yap ya da paket başına ağ trafiği (ör. `dumpsys netstats`/`tcpdump` benzeri) ölç; etik başvuruda "doğrulanmış kısım / doğrulanmamış kısım" ayrı yaz.

**B-03 | kanit/cevrimdisi-asr-2026-11-30.md:5-11 | Uçak modu testinin ham kanıtı depoda yok.** `airplane_mode_on=1`, `ping ... unreachable`, `OK (3 tests)`, tanınan metinler ve süreler (1873/1737/2006 ms) yalnız özet md'de; adb çıktısı/logcat dosyası `kanit/` altında yok (aranan metinler yalnız bu md, hata-gunlugu ve SAPMALAR'da geçiyor). Hoca "değiştirilmemiş çıktı" mantığını bu tür iddialara da uyguluyor. Düzeltme: `adb shell settings get global airplane_mode_on`, `ping`, `am instrument` çıktısını olduğu gibi `kanit/cevrimdisi-asr-2026-11-30/` altına kaydet.

### ORTA

**B-04 | kanit/test-ciktisi-2026-11-30.txt:88-127 (ör. satır 88, 89, 109, 124) | Yerel Windows kullanıcı adı (`C:/Users/%USERNAME%/Desktop/<proje klasörü>/...`) ham çıktıda.** Gerçek kimlikle ilişkilenebilen kişisel veri; depo halka açılırsa/hocaya verilirse sızar. Hoca "kişisel veri yok" kontrolü istedi. Düzeltme: yol önekini `<PROJE>/` ile değiştir ve README/kanıt notuna "yol öneki maskelendi, başka değişiklik yok" yaz (aksi hâlde "değiştirilmemiş" iddiası zayıflar), ya da temiz bir dizinde yeniden koş.

**B-05 | kanit/test-ciktisi-2026-11-30.txt:~43 (G-30 UYARI) + README.md:31-35 | KVKK: aydınlatma metninde veri sorumlusu ad/iletişim yer tutucusu hâlâ dolu (`[VERI_SORUMLUSU_AD, ILETISIM]`).** Ham çıktıdaki uyarı NFG-81/SS-13'e göre aydınlatma metni "tamamlandı" sayılamaz; README "Gizlilik (KVKK)" bölümü bunu belirtmiyor. Kanıt dosyası bu açığı gösterirken README olumlu tablo çiziyor. Düzeltme: README'ye "G-30 açık: veri sorumlusu bilgisi öğrenciden bekleniyor" notu; öğrenciden ad/iletişim alıp `app/veri-sorumlusu.properties` doldur.

**B-06 | docs/olcum/asr-tur1-tts-2026-11-30.md:10 vs kanit/asr-tur1-tts-2026-11-30/ozet.md:3-4 | "Android cihaz içi: ölçülemedi" ile ozet.md'de sistem tanıyıcı için "WER %100 / CER %100" satırları çelişkili sunuluyor.** Ham tablo (`ozet.md`, `ozet.csv`) sistem motoru için %100 yazıyor (boş hipotez); yorum dosyası doğru biçimde "ölçülemedi" diyor, ama ham tabloyu tek başına okuyan (jüri) sistem tanıyıcıyı %100 hatalı sanabilir. Düzeltme: `kanit/asr-tur1-tts-2026-11-30/` içine "system satırları geçersiz: ölçüm yolu çalışmadı, WER değil" uyarısı olan bir README/ilk satır ekle (ham csv'ye dokunmadan).

**B-07 | README.md:16 | "Android 10 (API 29) veya üstü" desteği ile sistem tanıyıcı gereksinimi çelişiyor.** `OnDeviceSystemEngine.kt:45` ve `OnDeviceSupport.kt:27` API 31 (S) altında sistem motorunu kullanılamaz sayar; yalnız A15/Android 16 ve Whisper tiny test edildi. Daha eski cihazlar yalnız Whisper'a (tiny, temiz %52,7 WER, 25% tam komut) düşer. README bu kalite farkını söylemiyor. Düzeltme: README'ye "test edilen sürüm: Android 16; API 29-30 yalnız Whisper, doğruluğu düşük".

### DÜŞÜK

**B-08 | docs/olcum/asr-tur1-tts-2026-11-30.md:3 ve :7 | Sentetik/İnsan ayrımı doğru işaretlenmiş (TTS, "yaşlı sesi temsil etmez").** Sorun yok; yalnız tablo sütununda "Komut doğru" yüzdeleri tek modelin (tiny) sonucu olduğu için başka yerde (görev listesi: "WER %52,7") motor adı olmadan anılıyor. Düzeltme: görev listesine "Whisper tiny, TTS" ekle.

**B-09 | README.md:35 | "gitleaks: gerçek bulgu yok" iddiasının çıktısı depoda yok; `.gitleaksignore` iki sahte anahtar dosyasını commit hash'iyle istisna ediyor (3991889).** İstisnalar makul görünüyor (`proxy/.dev.vars.example`, `proxy/test/helpers.js`), ancak taramanın ham çıktısı yok. Düzeltme: `gitleaks detect` çıktısını `kanit/` altına koy.

**B-10 | docs/olcum/hata-gunlugu.md:11-12 | Sayılar tutarlı.** Doğrulandı: temiz 30 / gürültülü 39 hatalı klip (komut-basina-tiny.csv: 10/40 ve 1/40 doğru), 26 no_match + 10 error_5 (logcat), Whisper metinleri ("Ayarlıraht", "Vatsa bıhaç") `sonuclar.csv` ile uyumlu. (Not: csv'deki Türkçe karakterler bazı araçlarda bozuk görünüyor; kodlama UTF-8 BOM kontrolü.) Sorun değil, bilgi.

## Dürüstlük özeti
- Doğrulanan rakamlar: WER/CER/RTF/bellek/süre (ozet.csv ile asr md eşleşiyor), 10/40 ve 1/40 tam eşleşme, 85 klip, 26 no_match/10 error_5, 6+4 hata satırı.
- Doğrulanamayan: 1468/1184/900/166/118 (B-01), uçak modu test çıktıları ve süreleri (B-03), "2/13, 5/9, 3/18" destek grubu kırılımı (komut-listesi grupları ile bu denetimde çapraz kontrol edilmedi).
- Aşırı iddia: README:32 çevrimdışı genellemesi (B-02). İnsan/yaşlı verisi olarak sunulan ölçüm yok; TTS her yerde açıkça işaretli.
- Başka kişisel veri: telefon numarası/e-posta/gerçek ad aranan dosyalarda yok (sahte `0500 000 00 01`, `@example.com`); yalnız B-04.

## Çözüm (30.11.2026)
- B-01: kanit/test-sayilari-2026-11-30.txt (JUnit XML'den suite başına sayı); tam test e3bd46e kodunda önbelleksiz yeniden koşuldu: 1476 koşu / 0 hata, 1188 farklı test. README ve kritik-testler.md güncellendi.
- B-02, B-07: README çevrimdışı ve Android sürümü cümleleri doğrulanan kapsama daraltıldı.
- B-03: uçak modu testi yeniden koşuldu, ham adb+logcat çıktısı kanit/cevrimdisi-asr-ham-2026-11-30.txt.
- B-04: kanit/ içinde yerel kullanıcı yolu %USERPROFILE% ile değiştirildi.
- B-05: README "Bilinen eksik" maddesi; doldurma kullanıcıya (veri sorumlusu = öğrenci kararı).
- B-06: asr-tur1 özetine sistem tanıyıcı satırlarının ölçüm olmadığı notu.
- B-09: kanit/gizli-veri-taramasi-2026-11-30.txt (gitleaks git+dir, no leaks).
- Etiket (hafta-4) yerel olarak atıldı; push ve depo bağlantısı kullanıcıda. Etik kurul belgeleri bildirim sorularında.
