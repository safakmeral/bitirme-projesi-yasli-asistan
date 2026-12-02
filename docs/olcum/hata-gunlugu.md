# Hata günlüğü (sistem düzeyi ortak ölçüm, eski adıyla Yol B)

Hoca hafta-3: "komut seti üzerinde konuşma tanıma doğruluğu ... ve hata günlüğü". Komut kimlikleri `docs/olcum/komut-listesi.md` **v1 (30.11.2026)**.

**Gizlilik:** Yalnız ölçüm komutları ve uydurma adlar yazılır. Gerçek kullanıcı konuşması, kişi adı, numara, ekran içeriği bu dosyaya **yazılmaz** (KVKK). İnsan kaydından gelen hatalarda yalnız tanınan metin yazılır, ses dosyası yazılmaz.

## Hata türleri
- **ASR**: konuşma tanıma yanlış/eksik metin verdi (Türkçe normalleştirme sonrası referansla aynı değil) ya da hiç metin vermedi.
- **anlama**: metin doğru ama uygulama niyeti yanlış anladı ya da anlamadı.
- **eylem**: niyet doğru ama telefonda iş yapılamadı/yanlış yapıldı.

## Şablon

| Tarih | Tur / veri | Motor | Kimlik | Beklenen | Tanınan | Tür | Not |
|---|---|---|---|---|---|---|---|
| gg.aa.yyyy | tur-N (TTS/insan) | system/tiny/... | kNN | ... | ... | ASR/anlama/eylem | ... |

## Kayıtlar
Tur 1 (30.11.2026): **sentetik ses (TTS), insan sesi değil; yaşlı sesi temsil etmez.** Ham veri: `kanit/asr-tur1-tts-2026-11-30/`. Tanınan metinler Whisper çıktısıdır; noktalama/harf farkları "Türkçe" normalleştirmede hata sayılmaz, burada yalnız o düzeyde hatalı klipler var (temiz 30, gürültülü 39, sessiz 5). Tüm hatalar ASR türüdür: bu tur yalnız tanımayı ölçtü, niyet eşleştirme ve eylem çalıştırılmadı (anlama/eylem satırı yok).

| Tarih | Tur / veri | Motor | Kimlik | Beklenen | Tanınan | Tür | Not |
|---|---|---|---|---|---|---|---|
| 30.11.2026 | tur-1 TTS | system (Android cihaz içi) | k01-k40, s01-s05 | (tümü) | (hiç metin yok) | ölçüm aracı | 85 klibin hiçbirinde sonuç yok (26 no_match, 10 error_5 = ERROR_CLIENT, kalanı boş sonuç). Ses dosyadan `EXTRA_AUDIO_SOURCE` ile verilemiyor; ASR hatası değil, ölçüm yolu çalışmıyor. Sistem tanıyıcı bu turda **ölçülemedi** |
| 30.11.2026 | tur-1 TTS | whisper tiny | k01 | Ayarları aç | Ayarlıraht. | ASR | temiz; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k01g | Ayarları aç | Ayağlı Rakan'ın bir tavandı. | ASR | gurultulu; WER(Türkçe) 4/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k02 | WhatsApp'ı aç | Vatsa bıhaç! | ASR | temiz; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k02g | WhatsApp'ı aç | Bak sıfı aç. | ASR | gurultulu; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k03 | Kamerayı aç | kamerayı at. | ASR | temiz; WER(Türkçe) 1/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k03g | Kamerayı aç | Yalış. | ASR | gurultulu; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k04 | Galeriyi aç ve son fotoğrafı göster | Galeri aç ve son fotoğrafı göstereyim. | ASR | temiz; WER(Türkçe) 2/6 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k04g | Galeriyi aç ve son fotoğrafı göster | Güzel bir şey. | ASR | gurultulu; WER(Türkçe) 6/6 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k05 | Ayşe'yi ara | Aysı yara | ASR | temiz; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k05g | Ayşe'yi ara | Baksana. | ASR | gurultulu; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k06 | Mehmet'e mesaj gönder | Mehmede mesaj göndersin. | ASR | temiz; WER(Türkçe) 2/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k06g | Mehmet'e mesaj gönder | Mime de mesaj gönden. | ASR | gurultulu; WER(Türkçe) 3/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k07g | Kızıma mesaj yaz, akşam yemeğe geliyorum de | Sizi... | ASR | gurultulu; WER(Türkçe) 7/7 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k08 | Oğlumu görüntülü ara | Olamı görüntülerle. | ASR | temiz; WER(Türkçe) 3/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k08g | Oğlumu görüntülü ara | O zaman bir alatıyla alalım. | ASR | gurultulu; WER(Türkçe) 5/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k09 | Fatma Teyze'ye sesli mesaj gönder | Fatma teyzeyi sesli mesaj göndersin. | ASR | temiz; WER(Türkçe) 2/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k09g | Fatma Teyze'ye sesli mesaj gönder | 4 matheizi eski sessini sessizliğinde | ASR | gurultulu; WER(Türkçe) 5/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k10 | Son gelen mesajı oku | Son gelen mesaj oku. | ASR | temiz; WER(Türkçe) 1/4 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k10g | Son gelen mesajı oku | Sizi de geldin. | ASR | gurultulu; WER(Türkçe) 4/4 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k11 | Ekranın parlaklığını biraz artır lütfen | Ekranın parlaplığını biraz artır lütfen. | ASR | temiz; WER(Türkçe) 1/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k11g | Ekranın parlaklığını biraz artır lütfen | İklenin var la, klenin biraz... | ASR | gurultulu; WER(Türkçe) 5/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k12g | Yazıları büyüt | Yorulurumaygın. | ASR | gurultulu; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k13 | Sesi kıs | Sesikiz. | ASR | temiz; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k13g | Sesi kıs | Sesi biz. | ASR | gurultulu; WER(Türkçe) 1/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k14 | Zil sesini aç | Lisi sen aç. | ASR | temiz; WER(Türkçe) 2/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k14g | Zil sesini aç | Zeytse siner. | ASR | gurultulu; WER(Türkçe) 3/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k15 | Wi-Fi'yi kapat | Vai fayik abat. | ASR | temiz; WER(Türkçe) 3/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k15g | Wi-Fi'yi kapat | Bayağı yıkapa. | ASR | gurultulu; WER(Türkçe) 3/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k16 | Bluetooth'u aç | Bunu tutu aç. | ASR | temiz; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k16g | Bluetooth'u aç | Ne? | ASR | gurultulu; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k17 | Fener'i yak | Feneriyat. | ASR | temiz; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k17g | Fener'i yak | ...seneliyade. | ASR | gurultulu; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k18 | Yarın sabah yedide alarm kur | Yerince bahiyede alarm kur. | ASR | temiz; WER(Türkçe) 3/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k18g | Yarın sabah yedide alarm kur | Yeriz sabahıydı da alar kursun ayrı. | ASR | gurultulu; WER(Türkçe) 6/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k19 | Saat on beş otuzda ilacımı hatırlat | saat 15. dayı ile cümlatırlat. | ASR | temiz; WER(Türkçe) 4/4 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k19g | Saat on beş otuzda ilacımı hatırlat | Sağat Bence. | ASR | gurultulu; WER(Türkçe) 4/4 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k20 | Beş dakika sonra beni uyar | Beştaki kısonra beni uyar. | ASR | temiz; WER(Türkçe) 3/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k20g | Beş dakika sonra beni uyar | Beş de ki kız oldu. | ASR | gurultulu; WER(Türkçe) 4/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k21 | Bugün hava nasıl olacak | Bugün havana sılolecek. | ASR | temiz; WER(Türkçe) 3/4 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k21g | Bugün hava nasıl olacak | Bugün havanlı sulu olayacak. | ASR | gurultulu; WER(Türkçe) 3/4 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k22g | Saat kaç | Sakinçini yok. | ASR | gurultulu; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k23g | Bugün günlerden ne | Selamünaleyküm. | ASR | gurultulu; WER(Türkçe) 3/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k24 | Sıfır beş yüz elli beş, yüz on bir, yirmi iki, otuz üç numarayı ara | Sıfır beş yüz elli beş yüz on bir yerini iki otuz üç numara yara | ASR | temiz; WER(Türkçe) 5/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k24g | Sıfır beş yüz elli beş, yüz on bir, yirmi iki, otuz üç numarayı ara | Bu bir şey zeyli beş. Biz on bir ilgini bir otuz iç numaraya alak. | ASR | gurultulu; WER(Türkçe) 12/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k25 | Telefonumun şarjı yüzde kaç | Telefonu muonçarca yüzde kaç? | ASR | temiz; WER(Türkçe) 2/4 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k25g | Telefonumun şarjı yüzde kaç | Teylefonu muşan şey yok. | ASR | gurultulu; WER(Türkçe) 4/4 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k26 | Ali'nin numarasını kaydet | Alinin numarası ne kaydet? | ASR | temiz; WER(Türkçe) 2/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k26g | Ali'nin numarasını kaydet | Aleydi'nin numarası ne kaydayım? | ASR | gurultulu; WER(Türkçe) 4/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k27 | Rehberde Zeynep'i bul | Plefer de zeyine bir bu. | ASR | temiz; WER(Türkçe) 5/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k27g | Rehberde Zeynep'i bul | Fırnaf ve belaleseğine beni rügan. | ASR | gurultulu; WER(Türkçe) 5/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k29 | Cevapsız aramaları göster | Cevapzıza ramaları göster. | ASR | temiz; WER(Türkçe) 2/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k29g | Cevapsız aramaları göster | Devam sızalım. | ASR | gurultulu; WER(Türkçe) 3/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k30 | WhatsApp'ta Hasan'a fotoğraf gönder | Vatsabta hasını fotoğraf gönder. | ASR | temiz; WER(Türkçe) 2/4 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k30g | WhatsApp'ta Hasan'a fotoğraf gönder | Bu hatta resene fotoğraf gönden. | ASR | gurultulu; WER(Türkçe) 4/4 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k31 | Bu nasıl yapılır, bana göster | Bu nasıl yapılır? Bana göstere. | ASR | temiz; WER(Türkçe) 1/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k31g | Bu nasıl yapılır, bana göster | Bana göstereceğim. | ASR | gurultulu; WER(Türkçe) 4/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k32g | Ben yapayım, sen bana yol göster | Ben yapayım. | ASR | gurultulu; WER(Türkçe) 4/6 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k33 | Sen yap | Seynip. | ASR | temiz; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k33g | Sen yap | Güzel bir şey. | ASR | gurultulu; WER(Türkçe) 3/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k34 | Bu düğme ne işe yarıyor | Bu dülmenin seyeri var. | ASR | temiz; WER(Türkçe) 4/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k34g | Bu düğme ne işe yarıyor | Gendi bir süre. | ASR | gurultulu; WER(Türkçe) 5/5 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k35g | Neden bunu yaptın | Bu bir şey. | ASR | gurultulu; WER(Türkçe) 3/3 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k36 | Baştan anlat | Baştan onlat. | ASR | temiz; WER(Türkçe) 1/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k36g | Baştan anlat | Baştan anlar. | ASR | gurultulu; WER(Türkçe) 1/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k37g | Tamam, hatırladım | Sama atızadım. | ASR | gurultulu; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k38g | Evet, onaylıyorum | Evet, ona iliyorum. | ASR | gurultulu; WER(Türkçe) 2/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k39g | Hayır, vazgeç | Hayır, demazge. | ASR | gurultulu; WER(Türkçe) 1/2 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k40 | Dur | Duş. | ASR | temiz; WER(Türkçe) 1/1 |
| 30.11.2026 | tur-1 TTS | whisper tiny | k40g | Dur | Güzel bir şey yok. | ASR | gurultulu; WER(Türkçe) 4/1 |
| 30.11.2026 | tur-1 TTS | whisper tiny | s01 (sessiz) | (boş) | Bu videonun bir şey var. | ASR | halüsinasyon: konuşma yokken metin üretti |
| 30.11.2026 | tur-1 TTS | whisper tiny | s02 (sessiz) | (boş) | Bu videonun bir şey var. | ASR | halüsinasyon: konuşma yokken metin üretti |
| 30.11.2026 | tur-1 TTS | whisper tiny | s03 (sessiz) | (boş) | Bu videonun bir şey var. | ASR | halüsinasyon: konuşma yokken metin üretti |
| 30.11.2026 | tur-1 TTS | whisper tiny | s04 (sessiz) | (boş) | Bu videonun bir şey var. | ASR | halüsinasyon: konuşma yokken metin üretti |
| 30.11.2026 | tur-1 TTS | whisper tiny | s05 (sessiz) | (boş) | Bu videonun bir şey var. | ASR | halüsinasyon: konuşma yokken metin üretti |
