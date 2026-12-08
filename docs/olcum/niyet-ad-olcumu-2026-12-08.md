# Niyet anlama ve ad eşleştirme ölçümü (M-2, 08.12.2026)

Hoca hafta-4 isteği: yeni özellik yok, temel ölçümler tamamlanacak. Bu ölçüm konuşma tanımadan **sonraki** iki halkayı ölçer: (1) metin → niyet (cihaz içi kural katmanı), (2) ad → rehberdeki kişi. Ayrıca gerçek ASR çıktılarıyla **zincir** ölçülür: konuşma tanıma hatası niyete nasıl yansıyor.

## Yöntem
- **Çalıştırıcı:** `core/src/test/kotlin/tr/yasliasistan/core/olcum/NiyetAdOlcumuTest.kt` (JVM testi; telefon yok, bulut yok, ürün kodu değişmedi). Uygulamadaki sırayla kurulur: sabit komutlar (Dur, Baştan anlat, Neden...) → onay/kip yanıtı (bağlama göre) → karar motoru (açıklama kuralları G-37, sonra "uygulama aç" kuralı). Dil modeli katmanı **kapalı** (bulut izni yokmuş gibi). Her komut yeni bir oturumda denenir.
- **Çalıştırma:** `NIYET_OLCUM_CIKTI=<klasör> gradlew :core:test --tests "tr.yasliasistan.core.olcum.*"`. Çıktı: `docs/olcum/sonuclar/niyet-ad-2026-12-08/` (`niyet-sonuclar.csv`, `ad-sonuclar.csv`, `ozet.csv`, `ozet.md`).
- **Doğru etiketler:** `docs/olcum/niyet-etiketleri.tsv`. 40 komutun (komut-listesi v1) her birine gerçek anlamı (`niyet`) ve bulut kapalıyken kural katmanından beklenen sonuç (`beklenen`) yazıldı; beklenen sonuç komut-listesindeki "Uygulama desteği" sütunundan türetildi. Desteklenmeyen 18 komutta doğru davranış "Bunu henüz yapamıyorum"dur. Belirsiz etiketler (k04 iki iş, k07 mesaj içeriği, k14 zil sesi, k31 soru mu kip yanıtı mı, k39 hayır = dur) `not` sütununda açıklandı.
- **Bağlam:** k38-k39 "Onaylıyor musunuz?" sorusunun yanıtı (ONAY), k31-k33 iş sürerken kip seçimi (KIP), diğerleri yeni komut.
- **Uydurma telefon:** 15 uygulamalı bir başlatıcı listesi (Ayarlar, WhatsApp, Kamera, Galeri, Hava Durumu, Mesajlar, bir banka...) ve 16 kayıtlı uydurma rehber (`docs/olcum/ad-rehber-uydurma.tsv`): aynı ad (iki Ayşe), benzer ad (Aysel), takma adlar (Kızım, Oğlum, Annem), iki "Teyze", ikinci ad olarak "Ali", unvanlar (Doktor, Hanım), aynı kişinin iki kaydı. Rehber izni verilmiş sayıldı.
- **ASR girdisi (gerçek çıktılar):** tur-1 TTS sesi Whisper tiny (temiz ve gürültülü, `kanit/asr-tur1-tts-2026-11-30/`), tur-2 öğrencinin sesi Whisper tiny/base/small (`docs/olcum/sonuclar/tur2-insan*/`) ve G-42 sonrası base tekrarı (`g42-sessizlik-base`). Tur-1 sistem tanıyıcısı metin üretmediği için alınmadı. Her kaynakta 40 komut klibi.
- **Ad sorguları:** (a) kişi içeren 8 komutun (k05-k09, k26, k27, k30) referans metni ve her ASR çıktısı; ad kelimeleri ürünün kendi ayıklayıcısıyla (`PersonIntent.personWords`) alınır; (b) 32 yazılı varyant (`docs/olcum/ad-sorgulari.tsv`): ASCII yazım, ünsüz yumuşaması, konuşma dili ("Memet"), rehberde olmayan 7 ad.

### Ölçütler
- **Doğru:** sonuç beklenenle aynı (gerekli soru da doğru sayılır: iki Ayşe için "hangisi?", mesajda "hangi uygulama?"; mesaj sorusu "normal mesaj" diye yanıtlanıp kişinin doğruluğu da kontrol edildi).
- **Soru sordu (açıklama oranı):** beklenmeyen bir soru sordu (güvenli). **Kaçırdı:** "yapamıyorum" dedi (güvenli). **Yanlış eylem:** başka bir işi yaptı ya da yapmayı önerdi; "doğrudan" (sormadan) ve "onay sorulu" ayrı sayılır. **Kritik:** sormadan telefonda bir şeyi değiştiren yanlış iş, yanlış "evet" ya da yanlış "sen yap".
- **Ad:** tek kişilik sorguda doğru kişi (top-1), belirsiz sorguda soru sorma, rehberde olmayan adda eşleşmeme; yanlış eşleşme oranı.
- **Hata nedeni:** doğru metinde de başarısızsa "anlama" (kişi yanlışsa "ad"); doğru metinde başarılı, tanınan metinde başarısızsa "ASR".

## Sonuçlar: niyet (40 komut)

| Kaynak | Doğru | Soru sordu | Kaçırdı | Yanlış eylem (tümü doğrudan) | Kritik | Desteklenen 22 komutta doğru |
|---|---|---|---|---|---|---|
| Referans metin | 35 (%87,5) | 1 | 4 | 0 | 0 | 18 (%81,8) |
| Tur-1 TTS tiny temiz | 24 (%60,0) | 0 | 16 | 0 | 0 | 6 (%27,3) |
| Tur-1 TTS tiny gürültülü | 21 (%52,5) | 0 | 18 | 1 | 0 | 3 (%13,6) |
| Tur-2 insan tiny | 22 (%55,0) | 5 | 13 | 0 | 0 | 7 (%31,8) |
| Tur-2 insan base | 27 (%67,5) | 3 | 9 | 1 | 0 | 11 (%50,0) |
| Tur-2 insan small | 29 (%72,5) | 2 | 8 | 1 | 0 | 12 (%54,5) |
| G-42 tekrar base | 27 (%67,5) | 3 | 9 | 1 | 0 | 11 (%50,0) |

"Desteklenen" = destekli + kısmen + yanıt + sabit komutlar (22). Desteklenmeyen 18 komutta "yapamıyorum" doğru sayıldığından, bozuk bir ASR metni de çoğu zaman "doğru" çıkar; asıl gösterge son sütundur.

**Hata nedeni (doğru olmayan satırlar):** referans 5 anlama; tiny temiz 12 ASR + 4 anlama; tiny gürültülü 16 + 3; insan tiny 13 + 5; base 8 + 5; small 6 + 5. "Ad" nedeni hiç çıkmadı: kişi hataları hep ASR'nin adı bozmasından. Ayrıntı: `docs/olcum/hata-gunlugu.md` ve `ozet.md` bölüm 3 (komut x kaynak tablosu).

**Öne çıkanlar**
- **Yanlış eylem çok az, kritik yok.** 280 satırda tek yanlış türü: "Sesi kız/biz" → yön anlaşılmadı, ses paneli soru sormadan gösterildi (4 kez; ses değişmez). Yanlış kişi aranması, yanlış uygulama açılması, yanlış "evet" hiç olmadı. Kural katmanı emin değilken "yapamıyorum" demeyi seçiyor; bedeli yüksek kaçırma oranı.
- **Kaçırmanın ana nedeni ASR.** Bozulan uygulama adları ("Hayalları aç", "Amriyaç"), fiiller ("mesaj yönder"), bölünen sözcükler ("Vat sapta"), "havan nasıl".
- **"Dur" (k40) tur-2'de hiçbir modelde tanınmadı** ("Buz", "Duz", "Düz"). Sabit komutlar kısa sözcüklerde benzerlik kabul etmiyor (yanlışlıkla durdurmamak için). Durdurmanın asıl yolu ekrandaki Dur düğmesi olarak kalmalı; sesli "Dur" bu verilerle güvenilir değil.
- **Doğru metinde de olan 5 açık:** k04 ve k07 komut-listesinde "kısmen" yazıyor ama kural katmanı yapmıyor; k31/k32 kip yanıtı olarak tanınmıyor; k24 numarayı ad sanıp soru soruyor (güvenli).
- **Model sırası:** small > base > tiny; gürültü tiny'yi ciddi düşürüyor (desteklenen komutlarda %27 → %14).

## Sonuçlar: ad eşleştirme

| Kaynak | Tek kişi doğru (top-1) | Belirsizde soru | Rehberde yok: eşleşmedi | Yanlış eşleşme | Kaçırma |
|---|---|---|---|---|---|
| Referans komut metni (8) | 7/7 | 1/1 | - | 0 | 0 |
| Tur-1 TTS tiny temiz | 5/7 | 0/1 | - | 0 | 3 |
| Tur-1 TTS tiny gürültülü | 0/7 | 0/1 | - | 0 | 8 |
| Tur-2 insan tiny | 2/7 | 0/1 | - | 0 | 6 |
| Tur-2 insan base | 4/7 | 1/1 | - | 0 | 3 |
| Tur-2 insan small | 6/7 | 1/1 | - | 0 | 1 |
| G-42 tekrar base | 4/7 | 1/1 | - | 0 | 3 |
| Yazılı varyantlar (32) | 23/23 | 1/2 | 5/7 | 2 (%6,3) | 1 |

- Eşleştirici yazılı varyantlarda güçlü: ASCII yazım, "Ayşe Örnek'i", "örneği", "Mehmede", "Zeynebe", "Memet", "kızıma/oğlumu", ilk ad önceliği (Ali ≠ Veli Ali), aynı kişinin iki kaydı (soru sormadan) doğru. "teyzemi ara" iki teyzeyi sordu.
- **ASR çıktılarında hiç yanlış kişi seçilmedi**; bozulan ad hep "bulunamadı" ile sonuçlandı (güvenli taraf).
- **Yanlış eşleşme riski:** rehberde olmayan "Ayşen" → Aysel, "Selin" → Doktor Selim (bir harf farkı affı). Bu eşleşmeler "yaklaşık" işaretli olduğundan uygulama önce "en yakın ... arayayım mı?" diye soruyor; yine de kullanıcı dikkatsizce "evet" derse yanlış kişi aranabilir.
- "Aişe" (4 harf) yakın eşleşme sınırının (5 harf) altında kaldığından bulunamadı.

## Bulunan hatalar / tutarsızlıklar (bu kartta düzeltilmedi)
1. **k04** "Galeriyi aç ve son fotoğrafı göster": komut-listesi "kısmen: galeri açılır" diyor; kod "yapamıyorum" diyor (uygulama adı kuralı ad dışında sözcük kabul etmiyor).
2. **k07** "Kızıma mesaj yaz, akşam yemeğe geliyorum de": liste "mesaj ekranı açılır" diyor; kod mesaj metnini fazla sözcük sayıp dil modeline bırakıyor, bulut yokken "yapamıyorum".
3. **k31/k32** kip yanıtları ("Bu nasıl yapılır, bana göster", "Ben yapayım, sen bana yol göster") `GuideCommands` listesinde yok; iş sürerken söylenince "ben yapayım" olarak anlaşılmıyor.
4. **Sesli "Dur"** ASR'de bozuluyor ve tanınmıyor (güvenlik: ekrandaki Dur düğmesi esas).
5. **Bir harf affı** rehberde olmayan adı başka kişiye bağlayabiliyor (onay sorusuyla korunuyor).

## Sonradan düzeltilenler (M-2b, 08.12.2026)
Yeni özellik değil, yukarıdaki hataların düzeltmesi. Ölçüm sonuç dosyaları yeniden üretilmedi; yukarıdaki sayılar düzeltme öncesi kodu gösterir.
1. **k31/k32:** "Bu nasıl yapılır, bana göster" ve "Ben yapayım, sen bana yol göster" (ve "bana yol göster") iş sürerken "Ben yapayım" kipi olarak tanınıyor (`GuideCommands`).
2. **Sesli "Dur":** ASR'nin verdiği "Buz", "Duz", "Düz" yalnız sözcenin tamamı tek bu sözcükse Dur sayılıyor (durdurmak güvenli eylem); cümle içindeki "düz" vb. hiçbir şeyi durdurmaz. Ekrandaki Dur düğmesi asıl durdurma yolu olarak kalır.
3. **"Sesi kız/biz":** ses sözcüğü + anlaşılmayan sözcük artık paneli doğrudan göstermiyor; tek soru soruluyor: "Sesi açayım mı, kısayım mı?" Yalnız "ses" / "ses ayarı" yine soru sormadan paneli gösterir.
4. **k04/k07:** kod değişmedi; `komut-listesi.md` destek sütunu kodun gerçek davranışına göre "desteklenmiyor" yapıldı (v1.1). Ölçüm v1 etiketleriyle kaldı.
5. Bir harf affı (madde 5) değişmedi: onay sorusuyla korunuyor.
Testler: `core/src/test/kotlin/tr/yasliasistan/core/clarify/M2bFixesTest.kt`.

## Sınırlar (dürüst)
- **Ses yaşlı sesi değil:** tur-1 TTS sentetik ses, tur-2 öğrencinin kendi sesi (genç yetişkin, tek konuşmacı, katılımcı değil). Yaşlı konuşmasında ASR hatası daha yüksek olabilir.
- **Yalnız kural katmanı:** bulut/dil modeli kapalı. Desteklenmeyen komutlar izin verilirse dil modeline gider; o yol ölçülmedi.
- **Uydurma rehber ve uygulama listesi:** sonuçlar bu tasarıma bağlı (ör. iki Ayşe olduğu için k05'te soru doğru davranış). Gerçek rehberler daha büyük ve dağınıktır.
- **Küçük örnek:** 40 komut, kaynak başına bir kayıt; yüzdeler kaba göstergedir, istatistiksel anlamlılık iddia edilmez.
- **Eylem ölçülmedi:** telefonda işin gerçekten yapılıp yapılmadığı bu ölçümde yok (telefon bağlı değildi).
- **Etiketler tek kişinin:** belirsiz komutların etiketi notlarda gerekçelendirildi; başka biri farklı etiketleyebilir.
- **Gizlilik:** yalnız ölçüm komutları ve uydurma adlar kullanıldı; komut-listesindeki adlar (Ayşe, Mehmet, Fatma, Ali, Zeynep, Hasan) soyadsız yaygın adlardır, gerçek kişi değildir. Ses dosyası yok, yalnız tanınan metin.
