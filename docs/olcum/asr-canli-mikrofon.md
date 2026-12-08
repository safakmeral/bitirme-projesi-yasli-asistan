# Sistem tanıyıcı, canlı mikrofon ölçümü (A2-5b) — yapıldı (08.12.2026)

**Neden ayrı:** Telefonun kendi (cihaz içi) tanıyıcısı A15'te dosyadan ses almadı (tur 1, `asr-tur1-tts-2026-11-30.md`). Bu yüzden Whisper ile aynı kayıtlarla ölçülemez; aynı 40 komut (`komut-listesi.md` v1) canlı mikrofonla, telefonu tutan kişi okuyarak ölçülür.

**Durum (08.12.2026):** koşuldu (uçak modu açık). Sonuçlar `docs/olcum/sonuclar/tur2-canli-sistem-ucak/` altında; karşılaştırma tablosu `asr-tur2-model-karsilastirma-2026-12-01.md` içinde. (01.12.2026'da araç hazırdı, koşulmamıştı.)

## Ne yapar
- Yalnız test APK'sında (`speech/src/androidTest/.../asr/SystemLiveMicTest.kt`, `LivePromptActivity.kt`); kullanıcıya giden uygulamada yoktur. Mikrofon izni yalnız test APK'sına verilir.
- Telefon ekranında komutlar tek tek çıkar: gri "Hazırlanın" → **yeşil "ŞİMDİ SÖYLEYİN"** (mikrofon açık) → okuyun, susun; tanıyıcı cümle bitince kendisi kapanır. 40 komuttan sonra 5 kez **kahverengi "SESSİZ KALIN"** (halüsinasyon denetimi).
- Yalnız `createOnDeviceSpeechRecognizer` kullanılır (çevrimiçi tanıyıcı yok, NFG-16/17).
- **Ses kaydedilmez.** Yalnız tanınan metin (uydurma komutlar) ve süreler telefonda `Android/data/tr.yasliasistan.speech.test/files/asr-olcum/<çalıştırma>/` içine yazılır; betik bunları `adb pull` ile çeker ve telefondan siler.

## Nasıl yapılır (öğrenci, ~6-7 dakika)
1. Sessiz oda, telefon USB ile bağlı, ekran kilidi açık, telefonu 20-30 cm uzakta tutun (tur 2 kayıtlarına yakın koşul).
2. Proje klasöründe PowerShell: `.\tools\asr-canli-olcum.ps1 -Limit 3 -Sessiz 1` (kısa deneme), sonra `.\tools\asr-canli-olcum.ps1 -Calistirma tur2-canli-sistem`.
3. Yeşil ekranda cümleyi normal sesle bir kez okuyun. Yanlış okursanız devam edin (not alın); yarıda kalırsa `-Baslangic 21 -Limit 20 -Calistirma tur2-canli-sistem-b` ile kalan kısım.

## Ölçütler ve sınırlar
- WER/CER/tam eşleşme ve halüsinasyon: Whisper tablosuyla aynı hesap (`AsrSummary`).
- **Süre** = tanıyıcının "konuşma bitti" olayından son metne kadar (kullanıcının sustuktan sonra beklediği süre). Whisper'ın "çözme süresi"yle aynı şey değildir; Whisper'da buna VAD'nin sessizlik beklemesi eklenir. **RTF** burada konuşma başı-sonu olaylarından tahmin edilen süreye göredir, kabadır.
- Kayıtlar dosyadan değil canlı okumadan gelir: aynı kişi, aynı komutlar ama aynı ses dalgası değil. Karşılaştırma bu farkla okunmalı.
- Telefonu tutan ve konuşan kişi: yalnız öğrenci (genç yetişkin); yaşlı sesini temsil etmez. Başka insanla deneme yalnız danışman onay verince, okuldan rızalı öğrencilerle yapılır (01.12.2026 danışman kararı; etik kurul başvurusu yok; hoca-H3, UD-4 D-2).

## Sonuçlar (08.12.2026)

**Koşular:** `tur2-canli-sistem-ucak` (sistem tanıyıcı, canlı telefon mikrofonu, 40 komut + 5 sessiz; Galaxy A15, Android 16; uçak modu açık, adb ile açıldı ve aktif ağ yoktu). Karşılaştırma: `tur2-ayni-oturum-base`, aynı öğrenci aynı 40 komutu hemen ardından PC mikrofonuna okudu; Whisper base telefonda dosyadan çözdü (`ggml-base.bin`, `ctx=0 th=4 beam=1`, VAD açık). Uçak modu bilgisi yalnız görev notunda var; `bilgi.txt` içinde kayıtlı değil.

| Ölçüt | Sistem tanıyıcı (canlı, telefon mikrofonu) | Whisper base (aynı oturum, PC mikrofonu, dosya) |
|---|---|---|
| WER Türkçe | %6,9 (9/131 kelime) | %44,3 (58/131) |
| WER ham / noktalama | %46,9 (67/143) / %17,4 (25/144) | %72,0 (103/143) / %51,4 (74/144) |
| CER Türkçe | %3,4 | %14,9 |
| Tam eşleşme (Türkçe) | 31/40 | 9/40 |
| Sessizlikte halüsinasyon | 0/5 (5 klip de boş çıktı) | 0/5 (5 klip de boş çıktı) |
| Ortalama süre | 0,006 sn (medyan 0,003); güvenilmez, aşağıya bak | 4,52 sn (medyan 4,54) |

- CER, `ozet.csv`deki toplu değerdir. `sonuclar.csv`deki klip ortalamasından (%5,8 / %18,8) farklı bir toplama yöntemi kullanır; rapora `ozet.csv` değeri yazıldı.
- **Süre karşılaştırılmaz.** Sistem süresi "konuşma sonu olayından son metne" ölçülür; tanıyıcı metni olay anında hazır verdiği için ~3 ms çıkıyor. Bu, olay zamanlamasının sonucudur, sustuktan sonraki gerçek bekleme değildir. Whisper süresi dosyadan çözme süresidir ve VAD beklemesini içermez. İki süre aynı ölçüt değildir; yan yana okunmaz. Sistem RTF'si (0,0024) de aynı nedenle anlamsızdır.
- Sessizlik: iki motor da 5 sessiz klipte boş çıktı verdi. Bu koşuda Whisper base'in önceki sessiz kalıp uydurmasının (tur 2 tablosu, 5/5) tekrarı görülmedi.

**Sistem tanıyıcının hata satırları** (`sonuclar.csv`, 9 klip, Türkçe hata > 0):
- Biçim farkı (anlam aynı): k18 "yedide" → "7.00'de"; k19 "on beş otuzda" → "15.30'da" (saat yazımı); k24 sayılar → "055 111 22 33" (rakam yazımı); k11 "artır" → "arttır"; k07 "akşam yemeğe" → "akşama yemeğe" (ek); k31 "Bu" → "bunu" (ek).
- Gerçek tanıma hatası: k19 "ilacımı" → "eleciğimi"; k34 "düğme" → "dövme"; k28 "Son aramaları" → "son aradığımı aramaları" (fazla kelime).
- k40 "Dur" → "dur dur" (tekrar). Kısa komutta tekrar üretiyor. Uygulamada "Dur" eşlemesi bu çıktıya dayanıyorsa kontrol edilmeli.
- Okuma ihtimali: k28, k31 ve k40 gibi farklar öğrencinin okumasından da gelmiş olabilir; ses kaydedilmediği (gizlilik) için ayırt edilemiyor. Öğrenci WhatsApp cümlesini yanlış okumuş olabileceğini söyledi; sonuçta k02 "whatsapp'ı aç" doğru tanındı.

**Uçak modunda çalıştığı:** sistem tanıyıcı 40 komutu ağ olmadan tanıdı. Test kodu yalnız `createOnDeviceSpeechRecognizer` kullanır (çevrimiçi tanıyıcı yok). Bu, cihaz içi çalıştığının kanıtıdır; uçak modunun açık olduğu kaydı `bilgi.txt` içinde değil, görev notunda.

**Ek:** `canli-20261208-212702` (3 komut, internet açık): 3/3 tam eşleşme, sessiz klip boş. Çok küçük örnek; tabloya girmez.

**Rapora yazılacak cümle (hoca m3):** "Sistem tanıyıcı canlı telefon mikrofonuyla, Whisper base ise dosyadan ve ayrı bir mikrofonla ölçüldüğü için doğrudan karşılaştırma değildir; aynı oturumda aynı komutlar okunarak yan yana ölçüldü: Türkçe WER sistem tanıyıcıda %6,9, Whisper base'de %44,3."

**Sınırlılıklar:**
- İki motor farklı mikrofon ve farklı okumayla ölçüldü; aynı ses dalgası değil. Doğrudan karşılaştırma değildir.
- Tek konuşmacı, genç yetişkin öğrenci; yaşlı sesini temsil etmez.
- Öğrenci bir cümleyi yanlış okumuş olabilir (yukarıya bak).
- Her motor için tek koşu; tekrar yok.

**Ek doğrulama (08.12.2026):** Uçak modu ölçümden hemen önce `adb shell cmd connectivity airplane-mode enable` ile açıldı; `settings get global airplane_mode_on` = 1 ve `dumpsys connectivity` "Active default network: none" verdi. Ölçümden sonra kapatıldı. Base'in sessiz kliplerde bu koşuda 0/5 uydurması, önceki 5/5 ile çelişmez: arada G-42 sessizlik önlemi (`SilenceGate`) devreye girdi (bkz. `sessizlik-onlemi.md`).
