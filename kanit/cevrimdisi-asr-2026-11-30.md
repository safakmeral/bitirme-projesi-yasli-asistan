# Çevrimdışı ses tanıma kanıtı (30.11.2026)

**Hoca isteği (hafta-3):** Çevrimdışı tanımanın gerçekten çevrimdışı olduğunu belgele.

**Cihazda test:** Galaxy A15 (Android 16, sdk=36) `adb shell cmd connectivity airplane-mode enable` ile uçak moduna alındı (`airplane_mode_on=1`, `Active default network: none`, `ping 8.8.8.8` → `Network is unreachable`). Bu durumda `WhisperDeviceTest` çalıştırıldı (`am instrument`; model `ggml-tiny.bin` test APK'sının içinde, sesler telefonun kendi Türkçe TTS'iyle üretildi, kişi kaydı yok). Sonuç: `OK (3 tests)`. Ardından uçak modu kapatıldı (`airplane_mode_on=0`).

| Beklenen | Telefonda tanınan (ağ yokken) | Çözme süresi |
|---|---|---|
| Ayarları aç | Ayarlıraht | 1873 ms |
| Kızıma mesaj gönder | Kızım amesaj göndersin. | 1737 ms |
| Ekranın parlaklığını biraz artır lütfen | Ekranın parlaklığını biraz artır lütfen. | 2006 ms |

(Doğruluk tiny modelin sınırı; buradaki amaç ağsız çalıştığını göstermek.)

**Ham çıktı:** test 16:36'da aynı yöntemle yeniden koşuldu ve adb çıktısı olduğu gibi kaydedildi: `kanit/cevrimdisi-asr-ham-2026-11-30.txt` (`airplane_mode_on=1`, `Active default network: none`, `Network is unreachable`, `OK (3 tests)`, logcat `G12Whisper` satırlarında beklenen/tanınan metin ve süreler: 2045/1880/1930 ms; sonra `airplane_mode_on=0`). Tanınan metinler yukarıdaki tabloyla aynı, süreler koşudan koşuya biraz değişir.

**Kod incelemesi:**
- Whisper yolu (`speech/src/main/java/tr/yasliasistan/speech/whisper/`) yerel whisper.cpp çağırır; ağ kodu yalnız model indirmede: `ListenSetupActivity.kt:52` → `HttpGateway`.
- Sistem tanıyıcı yalnız cihaz içi: `OnDeviceSystemEngine.kt:50` `createOnDeviceSpeechRecognizer`, `:106` `EXTRA_PREFER_OFFLINE=true`; çevrimiçi `createSpeechRecognizer` ana kodda yok.
- Tüm uygulama ağ erişimi `HttpGateway.kt:64,92` üzerinden `NetworkAllowlist` denetiminden geçer; izinli sunucular `NetworkAllowlist.kt:15-16` (huggingface.co, model indirme) + kullanıcının rızayla girdiği bulut vekil adresi (`CloudSettingsStore.kt:27,40`). Ses tanıma bu yolu kullanmaz.
- Sistem tanıyıcı uçak modunda cihazda ayrıca çalıştırılmadı (yalnız kod incelemesi).
