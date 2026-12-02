# Sistem tanıyıcı, canlı mikrofon ölçümü (A2-5b) — hazır, henüz yapılmadı

**Neden ayrı:** Telefonun kendi (cihaz içi) tanıyıcısı A15'te dosyadan ses almadı (tur 1, `asr-tur1-tts-2026-11-30.md`). Bu yüzden Whisper ile aynı kayıtlarla ölçülemez; aynı 40 komut (`komut-listesi.md` v1) canlı mikrofonla, telefonu tutan kişi okuyarak ölçülür.

**Durum (01.12.2026):** araç hazır ve derleniyor; telefonda kullanıcıyla **koşulmadı**. Sonuçlar gelince `docs/olcum/sonuclar/tur2-canli-sistem/` altına düşer, yorum bu belgeye ve `asr-tur2-model-karsilastirma-2026-12-01.md` tablosuna eklenir.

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
