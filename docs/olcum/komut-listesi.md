# Konuşma tanıma ölçümü: 40 test komutu

**SABİTLENDİ: sürüm v1 (30.11.2026).** Hoca hafta-3 isteği ("sabitlenmiş komut seti", Yol B ortak ölçümleri). Bu sürümden sonra komut eklemek, silmek, metnini ya da numarasını değiştirmek **yeni sürüm (v2) gerektirir**: yeni tarih yazılır, `AsrCommandSet.kt` aynı anda değişir ve v1 ile v2 sonuçları ayrı tablolarda raporlanır (karşılaştırılmaz). Kimlikler (k01-k40) kalıcıdır; silinen bir kimlik yeniden kullanılmaz.

Kaynak: `core/src/main/kotlin/tr/yasliasistan/core/asr/AsrCommandSet.kt` (bu liste ile aynı; değişirse ikisi birlikte değişir).

**v1.1 (08.12.2026, yalnız destek sütunu):** k04 ve k07 "kısmen" → "desteklenmiyor". M-2'de bulunan uyumsuzluk, liste düzeltildi; ölçüm sonuçları v1 etiketleriyle kaldı. Komut metinleri ve kimlikler değişmedi (v2 gerekmez).

**"Uygulama desteği" sütunu (30.11.2026 kod durumu):** bu liste konuşma tanımayı ölçer; komutların bir kısmını uygulama henüz **yapamaz**. Bunlar listede kaldı (tanıma ölçümü için gerekli: sayılar, saatler, özel adlar), ama "desteklenmiyor" diye işaretli ve görev başarısı ölçümüne katılmaz.
- **destekli**: cihaz içi kural katmanı karşılar (uygulama açma, arama/mesaj ekranı, ses, ayar ekranı, hava uygulaması, demo fotoğraf görevi).
- **kısmen**: işin bir bölümü yapılır (açıklama satırda).
- **yanıt / sabit komut**: tek başına iş değil; soru sorulmuşken ya da iş sürerken söylenir (kip seçimi, onay, Dur, Neden, Baştan anlat).
- **desteklenmiyor**: kural katmanında karşılığı yok. Kullanıcı bulut izni verdiyse dil modeline gidebilir; bu yol bu komutlar için **doğrulanmadı**.
Tüm adlar, sayılar ve içerikler **uydurmadır**; kişisel veri yoktur. Sayılar bilerek yazıyla verilmiştir (insan nasıl okursa TTS de öyle okusun; ölçüm aracı "beş" ile "5"i Türkçe düzeyde aynı sayar).

**Birincil veri (17.11.2026 kararı):** Öğrenci kendi sesiyle kayıt yapmayacak. Ölçüm aracı bu 40 komutu telefonun **cihaz içi Türkçe TTS sesiyle** sentezler. Bu ses gerçek, özellikle yaşlı konuşmasını temsil etmez (bkz. `docs/olcum/OLCUM-ARACI.md` "Sınırlar" ve `docs/SAPMALAR.md`). Aşağıdaki kayıt talimatı, ileride gerçek kayıt yapılırsa diye korunmuştur. **30.11.2026:** 2. tur için öğrencinin (genç yetişkin, katılımcı değil) kendi sesiyle gönüllü kaydı planlandı; adımlar `docs/olcum/asr-tur1-tts-2026-11-30.md` sonunda.

| Kimlik | Komut | Uygulama desteği |
|---|---|---|
| k01 | Ayarları aç | destekli |
| k02 | WhatsApp'ı aç | destekli |
| k03 | Kamerayı aç | destekli |
| k04 | Galeriyi aç ve son fotoğrafı göster | desteklenmiyor (v1.1): kural katmanı "yapamıyorum" der (uygulama adının yanında başka iş kabul etmez); v1'de "kısmen" yazıyordu |
| k05 | Ayşe'yi ara | destekli (kişi rehberde olmalı; aramayı kullanıcı başlatır) |
| k06 | Mehmet'e mesaj gönder | destekli (mesaj ekranı açılır; gönderilmez) |
| k07 | Kızıma mesaj yaz, akşam yemeğe geliyorum de | desteklenmiyor (v1.1): mesaj metni olan komut dil modeline bırakılır; bulut izni yokken "yapamıyorum"; v1'de "kısmen" yazıyordu |
| k08 | Oğlumu görüntülü ara | desteklenmiyor (görüntülü arama kurala bırakılmadı) |
| k09 | Fatma Teyze'ye sesli mesaj gönder | desteklenmiyor |
| k10 | Son gelen mesajı oku | desteklenmiyor |
| k11 | Ekranın parlaklığını biraz artır lütfen | destekli (parlaklık ayar ekranı açılır) |
| k12 | Yazıları büyüt | destekli (yazı boyutu ayar ekranı açılır) |
| k13 | Sesi kıs | destekli |
| k14 | Zil sesini aç | kısmen: etkin ses akışı artırılır; zil ayrıca seçilmez |
| k15 | Wi-Fi'yi kapat | desteklenmiyor |
| k16 | Bluetooth'u aç | desteklenmiyor |
| k17 | Fener'i yak | desteklenmiyor |
| k18 | Yarın sabah yedide alarm kur | desteklenmiyor |
| k19 | Saat on beş otuzda ilacımı hatırlat | desteklenmiyor |
| k20 | Beş dakika sonra beni uyar | desteklenmiyor |
| k21 | Bugün hava nasıl olacak | destekli (hava durumu uygulaması varsa açılır) |
| k22 | Saat kaç | desteklenmiyor |
| k23 | Bugün günlerden ne | desteklenmiyor |
| k24 | Sıfır beş yüz elli beş, yüz on bir, yirmi iki, otuz üç numarayı ara | desteklenmiyor (söylenen numarayı arama yok; yalnız rehberdeki kişi) |
| k25 | Telefonumun şarjı yüzde kaç | desteklenmiyor |
| k26 | Ali'nin numarasını kaydet | desteklenmiyor |
| k27 | Rehberde Zeynep'i bul | desteklenmiyor |
| k28 | Son aramaları göster | desteklenmiyor |
| k29 | Cevapsız aramaları göster | desteklenmiyor |
| k30 | WhatsApp'ta Hasan'a fotoğraf gönder | destekli (demo görevi; göndermeden önce onay) |
| k31 | Bu nasıl yapılır, bana göster | yanıt: "Ben yapayım" (rehber) kip seçimi |
| k32 | Ben yapayım, sen bana yol göster | yanıt: "Ben yapayım" (rehber) kip seçimi |
| k33 | Sen yap | yanıt: "Sen yap" kip seçimi |
| k34 | Bu düğme ne işe yarıyor | desteklenmiyor (ekrandaki ögeyi açıklama kuralı yok) |
| k35 | Neden bunu yaptın | sabit komut: Neden (G-39) |
| k36 | Baştan anlat | sabit komut: Baştan anlat |
| k37 | Tamam, hatırladım | sabit komut: Tamam, hatırladım |
| k38 | Evet, onaylıyorum | yanıt: onay (evet) |
| k39 | Hayır, vazgeç | yanıt: onay (hayır; Dur ile aynı sonuç) |
| k40 | Dur | sabit komut: Dur |

(k24'teki numara geçersiz bir örnek aralıktır.)

## İleride gerçek kayıt yapılırsa (isteğe bağlı)

Yaşlı katılımcıdan kayıt **alınmaz** (NFG-64; 01.12.2026 danışman kararıyla yaşlı katılımcı çalışması iptal). Yalnız gönüllü bir yetişkin, kendi açık izniyle; öğrenci katılımcı kayıtları danışman onayıyla alınır ve V-15'in 7 gün kuralına tabidir.

1. Telefonun ses kaydedicisiyle ya da bilgisayarda **WAV, 16 bit** kaydedin (16 kHz ideal; başka hızlar araç tarafından dönüştürülür). Dosya adı komut numarası: `k01.wav` ... `k40.wav`.
2. Her komuttan önce ~0,5 sn, sonra ~1 sn sessiz bekleyin; telefon ağızdan 20-30 cm uzakta, normal konuşma hızında.
3. **Sessiz klipler:** aynı odada kimse konuşmazken 3 sn kayıt, 5 tane: `s01.wav` ... `s05.wav` (referans metni boş).
4. **TV gürültülü klipler:** televizyon ~2 m uzakta normal seste açıkken aynı komutlar: `k01g.wav` ... (koşul `gurultulu`).
5. Aynı klasöre `manifest.tsv` yazın (sekmeyle ayrılmış; `#` ile başlayan satır açıklamadır):
   ```
   k01	k01.wav	temiz	Ayarları aç
   k01g	k01g.wav	gurultulu	Ayarları aç
   s01	s01.wav	sessiz
   ```
6. Çalıştırma: `.\tools\asr-olcum.ps1 -Motorlar "system,tiny,base,small" -Veri klasor -KayitKlasoru C:\kayitlar`. Betik kayıtları telefona yalnız ölçüm süresince koyar, bitince telefondan siler. Kayıtlar depoya **eklenmez** (`.gitignore`); WER hesaplandıktan sonra bilgisayardan da silinmesi önerilir (V-15: en geç 7 gün).
