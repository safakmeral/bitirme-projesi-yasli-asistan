# Test kanıtı (30.11.2026)

> **Not:** bu dosyadaki sayılar 30.11.2026 koşusudur. Güncel sayı (01.12.2026): `kanit/test-sayilari-2026-12-01.txt` (1810 koşu, 0 hata, 1486 farklı test). Beş kritik test grubu güncel koşuda da geçti.

Komut: `gradlew test --continue --rerun-tasks --no-build-cache` (önbellek kapalı, bütün görevler yeniden çalıştı: "102 executed").
Ham konsol çıktısı: `kanit/test-ciktisi-2026-11-30.txt` → `BUILD SUCCESSFUL`. Sayılar JUnit XML raporlarından: `kanit/test-sayilari-2026-11-30.txt` (her test sınıfı tek satır).

## Sayılar (commit e3bd46e kodu)
- Koşan test: 1476, hata 0, atlanan 0.
- Farklı test: 1188 (core 900, app 170, speech 118). `app` ve `speech` testleri debug ve release derlemesi için iki kez koşar (170×2 + 118×2 + 900 = 1476).
- Hafta-3 bildirimindeki "1468" 18.11.2026 koşusuydu (o zaman app 166 test); fark A2-3'te eklenen 4 yerleşim testi.

## Beş kritik güvenlik testi (hepsi geçti)
1. Maskeleme sızıntısı: `core/.../masking/MaskingLeakTest.kt` (4) + `ScreenLeakTest.kt` (3): buluta giden komut ve ekran metninde gerçek ad/numara kalmıyor.
2. Riskli işlem onayı: `core/.../dialog/DialogConfirmSafetyTest.kt` (12): orta/yüksek riskte belirsiz "evet" onay sayılmıyor.
3. Parola alanı: `core/.../screen/SecretFieldTest.kt` (2): parola türü alanlar gizli sayılıyor, okunmuyor.
4. Banka/ödeme engeli ve izinli uygulama kapısı: `core/.../action/ActionExecutorTest.kt` (31): banka paketinde dokunma/açma reddediliyor (`PACKAGE_NOT_ALLOWED`).
5. Ağ izin listesi ve rıza: `speech/.../net/NetworkAllowlistTest.kt` (3) + `core/.../consent/ConsentManagerTest.kt` (12): yalnız izinli adreslere bağlanılıyor; rıza olmadan bulut yok.
