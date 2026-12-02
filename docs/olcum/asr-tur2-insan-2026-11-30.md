# Tanıma doğruluğu ölçümü, tur 2 (30.11.2026)

**Veri: öğrencinin kendi sesi (genç yetişkin, tek konuşmacı); yaşlı sesi temsil etmez, kullanıcı çalışması değildir.** Komut seti `komut-listesi.md` v1 (k01-k40) + 5 sessiz klip. Kayıt: bilgisayar mikrofonu, sessiz oda, `tools/ses-kaydi.py` (16 kHz mono WAV). Cihaz Galaxy A15 (Android 16). Araç: `tools/asr-olcum.ps1 -Motorlar tiny -Veri klasor -Calistirma tur2-insan`. Ham çıktı: `docs/olcum/sonuclar/tur2-insan/` (`sonuclar.csv`, `ozet.md`). Kayıtlar depoda yok; telefondan betikçe silindi. Bilgisayarda (`C:\kayitlar`, depo dışı) öğrencinin kendi açık kararıyla (30.11.2026) saklanır: kayıtlar geliştiricinin kendi sesidir, katılımcı verisi değildir. V-15'teki 7 gün silme kuralı katılımcı kayıtları için aynen geçerlidir.

| Motor | Koşul | WER (Türkçe) | CER | Komut doğru (tam eşleşme) | Ort. süre |
|---|---|---|---|---|---|
| Whisper tiny | temiz | %55,7 | %18,1 | 8/40 (%20) | 2,25 sn (RTF 0,91) |
| Whisper tiny | sessiz | - | - | - | halüsinasyon 5/5 |

Tur 1 (TTS) ile karşılaştırma: WER %52,7 → %55,7, tam doğru 10/40 → 8/40; insan sesi sentetik sese yakın sonuç verdi. Kayıt kontrolü: en yüksek CER'li 8 klipte de tanınan metin referansa benziyor (ör. k27 "Rehberde Zeynep'i bul" → "Rıra'yı par de zeyine bir bul"); yanlış okunan kayıt yok, hatalar modelden.

Okuma: tiny model kısa komutlarda (k40 "Dur" → "Buz", k33 "Sen yap" → "Saniye yap") zayıf; sessizlikte metin uyduruyor (VAD/sessizlik eşiği gerekli). Sonraki: base/small modelle aynı kayıtlar ve sistem tanıyıcı için canlı mikrofon yolu (A2-5b).
