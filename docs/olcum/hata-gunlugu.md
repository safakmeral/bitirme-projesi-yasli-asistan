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

## Niyet ve ad zinciri (08.12.2026, M-2)
Ölçüm: `docs/olcum/niyet-ad-olcumu-2026-12-08.md`; satır satır veri: `docs/olcum/sonuclar/niyet-ad-2026-12-08/niyet-sonuclar.csv` (sütun `neden`). Bu kez **anlama** türü de ölçüldü (kural katmanı, bulut kapalı). Neden kuralı: doğru metinde de başarısızsa "anlama" (kişi yanlışsa "ad"); doğru metinde başarılı ama tanınan metinde başarısızsa "ASR". **eylem** türü ölçülmedi (telefon yok).

| Kaynak | Doğru olmayan | ASR | anlama | ad |
|---|---|---|---|---|
| referans metin | 5 | 0 | 5 | 0 |
| tur-1 TTS tiny temiz | 16 | 12 | 4 | 0 |
| tur-1 TTS tiny gürültülü | 19 | 16 | 3 | 0 |
| tur-2 insan tiny | 18 | 13 | 5 | 0 |
| tur-2 insan base | 13 | 8 | 5 | 0 |
| tur-2 insan small | 11 | 6 | 5 | 0 |
| G-42 tekrar base | 13 | 8 | 5 | 0 |

Anlama türü (doğru metinde de olan), komut bazında:

| Tarih | Tur / veri | Motor | Kimlik | Beklenen | Tanınan | Tür | Not |
|---|---|---|---|---|---|---|---|
| 08.12.2026 | referans metin | - | k04 | galeri açılsın (kısmen) | Galeriyi aç ve son fotoğrafı göster | anlama | "yapamıyorum"; uygulama adı kuralı fazladan sözcük kabul etmiyor. komut-listesi "kısmen: galeri açılır" diyor, kod yapmıyor |
| 08.12.2026 | referans metin | - | k07 | Kızım'a mesaj ekranı (kısmen) | Kızıma mesaj yaz, akşam yemeğe geliyorum de | anlama | mesaj metni "fazla sözcük" sayılıp dil modeline bırakılıyor; bulut yokken "yapamıyorum". Liste "kısmen: mesaj ekranı açılır" diyor |
| 08.12.2026 | referans metin | - | k24 | yapamıyorum | Sıfır beş yüz elli beş ... numarayı ara | anlama | numara kişi adı sanılıyor, "bulamadım, kim?" sorusu soruluyor (güvenli) |
| 08.12.2026 | referans metin | - | k31 | kip: Ben yapayım | Bu nasıl yapılır, bana göster | anlama | kip sözcük listesinde yok; yeni komut sayılıp "yapamıyorum" |
| 08.12.2026 | referans metin | - | k32 | kip: Ben yapayım | Ben yapayım, sen bana yol göster | anlama | listede yalnız "ben yapayım sen göster" var; "bana yol" eklenince tanınmıyor |

ASR kaynaklı ve güvenlik açısından önemli örnekler (tamamı CSV'de):

| Tarih | Tur / veri | Motor | Kimlik | Beklenen | Tanınan | Tür | Not |
|---|---|---|---|---|---|---|---|
| 08.12.2026 | tur-2 insan | whisper tiny/base/small | k40 | Dur | Buz. / Duz. / Düz. | ASR | "Dur" hiçbir modelde tanınmadı; kısa sözcüklerde benzerlik kabul edilmiyor. Ekrandaki Dur düğmesi asıl yol olarak kalmalı |
| 08.12.2026 | tur-2 insan | whisper base/small | k13 | Sesi kıs | Sesi kız. | ASR | yön anlaşılmadı, ses paneli soru sormadan gösterildi (bir şey değiştirmez) |
| 08.12.2026 | tur-2 insan | whisper base/small | k06 | Mehmet'e mesaj gönder | Mehmet'e mesaj yönder/yondar | ASR | fiil bozuldu, "yapamıyorum" (kişi doğru duyulduğu hâlde) |
| 08.12.2026 | tur-2 insan | whisper tiny | k30 | WhatsApp'ta Hasan'a fotoğraf gönder | Vat sapta Hasan'a fotoğraf gönder. | ASR | "WhatsApp" iki parçaya bölündü, "yapamıyorum" |
| 08.12.2026 | tur-2 insan | whisper small | k21 | Bugün hava nasıl olacak | Bugün havan nasıl olacak? | ASR | "havan" hava sayılmıyor |
| 08.12.2026 | tur-2 insan | whisper tiny/base/small | k01 | Ayarları aç | Hayalları aç. / Bayarlı Rats. / Hayallere aç. | ASR | uygulama adı bozuldu; yanlış uygulama açılmadı, "yapamıyorum" |

## Sistem tanıyıcı, canlı mikrofon, uçak modu (08.12.2026, M-1)
Ölçüm: `docs/olcum/asr-canli-mikrofon.md`; veri: `docs/olcum/sonuclar/tur2-canli-sistem-ucak/sonuclar.csv`. 40 komutta 9 farklı çıktı; çoğu biçim farkı (saat/numara rakamla, "artır"→"arttır", "Dur"→"dur dur"). Gerçek tanıma hataları aşağıda. Ses kaydedilmediği için okuma hatası ayırt edilemiyor.

| Tarih | Kaynak | Motor | Komut | Beklenen | Çıktı | Tür | Not |
|---|---|---|---|---|---|---|---|
| 08.12.2026 | canlı mikrofon, uçak modu | sistem (cihaz içi) | k19 | Saat on beş otuzda ilacımı hatırlat | saat 15.30'da eleciğimi hatırlat | ASR | ilaç sözcüğü bozuldu; hatırlatma içeriği yanlış olur |
| 08.12.2026 | canlı mikrofon, uçak modu | sistem (cihaz içi) | k34 | Bu düğme ne işe yarıyor | bu dövme ne işe yarıyor | ASR | soru yine "ne işe yarıyor" olarak anlaşılabilir |
| 08.12.2026 | canlı mikrofon, uçak modu | sistem (cihaz içi) | k28 | Son aramaları göster | son aradığımı aramaları göster | ASR/okuma | fazladan sözcük; okuma hatası olabilir |
