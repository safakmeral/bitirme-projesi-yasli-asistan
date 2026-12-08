# Sessizlikte uydurma ve önlemi (M-3)

Tarih: 08.12.2026. Bu not yalnız depodaki mevcut ölçüm dosyalarına dayanır. Yeni ölçüm yapılmadı, kod değiştirilmedi.

## 1. Sorun
Whisper, konuşma olmayan sessiz kayıtta da metin üretebiliyor. Tur 2'de üç modelin de sessiz kliplerinde kalıp cümleler çıktı: tiny "Bu videonun bir şey var.", base "Bu dizinin betimlemesi TRT tarafından Sesli Betimleme Derneğine yaptırılmıştır.", small "Altyazı M.K." (`docs/olcum/asr-tur2-model-karsilastirma-2026-12-01.md:15`). Kullanıcı bir şey söylemediğinde bu metin komut gibi işlenebilir. Whisper'ın bu davranışı literatürde de bilinir (Koenecke ve ark., 2024).

## 2. Önlem
- Sınıf: `SilenceGate` (`speech/src/main/java/tr/yasliasistan/speech/whisper/SilenceGate.kt`, sınıf satırı 20).
- Çağrı: `WhisperTranscriber.kt:61`, `options.silenceGate && !silenceGate.hasSpeech(samples)` ise kod çözülmez ve boş metin döner. Seçenek: `WhisperOptions.kt:23`.
- Yöntem: enerji eşiği, ses sınıflandırıcısı değil. 30 ms çerçeveler; bir çerçeve, en az -48 dBFS ve klibin sessiz düzeyinin 8 dB üstündeyse konuşma sayılır. En az 150 ms konuşma yoksa klip atlanır.
- Sınırı: `EnergyVad` klip kesmek için ayrı çalışır. Kesme "reddetti" dese bile klip Whisper'a gidiyordu (`AsrResult.kt:35`). Uydurmayı engelleyen, gate'tir.

## 3. Nasıl sınandı
- Önlem öncesi: tiny, base, small; her biri 5 sessiz klip (s01-s05, 3 sn). Uydurma 5/5 üçünde de. Kaynak: `docs/olcum/sonuclar/tur2-insan/`, `tur2-insan-base/`, `tur2-insan-small/` (`sonuclar.csv`, sütun "hallucination").
- Önlem sonrası: yalnız base, aynı 5 sessiz klip. Uydurma 0/5; her klipte kod çözme süresi 0,00 sn. Kaynak: `docs/olcum/sonuclar/g42-sessizlik-base/sonuclar.csv` ve `ozet.md`.
- Aynı koşuda 40 temiz komut çözüldü (process_ms 0 olan klip yok). WER %34,4, önceki base koşusuyla aynı. Önlem temiz komutları kesmedi.
- Sonuç: base için 5 → 0. Tiny ve small için önlem sonrası ölçüm yapılmadı.
- Birim testi: `speech/src/test/java/tr/yasliasistan/speech/whisper/SilenceGateTest.kt` (10 test). Bu rapor için yeniden koşulmadı.

## 4. Sınırlılık
- Veri az: sessiz 5 klip, temiz 40 komut. Tek konuşmacı (genç yetişkin, öğrenci), sessiz oda, bilgisayar mikrofonu.
- Gerçek yaşlı sesi yok. Yaşlanan seslerde ASR başarımının değişebildiği bilinir (Vipperla ve ark., 2008). Bu yüzden -48 dBFS ve 150 ms eşikleri yaşlı kullanıcıda doğrulanmadı. Kısık ya da uzun duraklamalı konuşma kesilebilir.
- Gürültülü ortam ve lehçe ölçülmedi. Gürültülü tur 1 klipleri (TTS) önlem öncesindendi.
- Kısa komutlarda (ör. "Dur") kayıp ölçülmedi; yalnız birim testi var.
- Sistem tanıyıcı bu ölçümde yok.

## 5. Kaynaklar
- Koenecke, A., Choi, A. S. G., Mei, K. X., Schellmann, H., & Sloane, M. (2024). Careless Whisper: Speech-to-text hallucination harms. FAccT '24, 1672–1681. https://doi.org/10.1145/3630106.3658996
- Vipperla, R., Renals, S., & Frankel, J. (2008). Longitudinal study of ASR performance on ageing voices. Interspeech 2008, 2550–2553. https://doi.org/10.21437/Interspeech.2008-632
