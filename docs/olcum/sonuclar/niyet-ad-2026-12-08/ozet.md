# Niyet ve ad eşleştirme ölçümü: sonuç özeti (08.12.2026)

Üreten: `core/src/test/kotlin/tr/yasliasistan/core/olcum/NiyetAdOlcumuTest.kt` (JVM, telefon yok, bulut yok). Yöntem ve sınırlar: `docs/olcum/niyet-ad-olcumu-2026-12-08.md`.

## 1. Niyet (metin -> cihaz içi kural katmanı), 40 komut

| Kaynak | Doğru | Soru sordu | Kaçırdı (yapamıyorum) | Boş metin | Yanlış eylem | - doğrudan | - onay sorulu | - sabit/yanıt | Kritik | Desteklenen komutlarda doğru |
|---|---|---|---|---|---|---|---|---|---|---|
| referans-metin | 35/40 (%87.5) | 1 (%2.5) | 4 | 0 | 0 (%0.0) | 0 | 0 | 0 | 0 | 18/22 (%81.8) |
| tur1-tts-tiny-temiz | 24/40 (%60.0) | 0 (%0.0) | 16 | 0 | 0 (%0.0) | 0 | 0 | 0 | 0 | 6/22 (%27.3) |
| tur1-tts-tiny-gurultulu | 21/40 (%52.5) | 0 (%0.0) | 18 | 0 | 1 (%2.5) | 1 | 0 | 0 | 0 | 3/22 (%13.6) |
| tur2-insan-tiny | 22/40 (%55.0) | 5 (%12.5) | 13 | 0 | 0 (%0.0) | 0 | 0 | 0 | 0 | 7/22 (%31.8) |
| tur2-insan-base | 27/40 (%67.5) | 3 (%7.5) | 9 | 0 | 1 (%2.5) | 1 | 0 | 0 | 0 | 11/22 (%50.0) |
| tur2-insan-small | 29/40 (%72.5) | 2 (%5.0) | 8 | 0 | 1 (%2.5) | 1 | 0 | 0 | 0 | 12/22 (%54.5) |
| g42-sessizlik-base | 27/40 (%67.5) | 3 (%7.5) | 9 | 0 | 1 (%2.5) | 1 | 0 | 0 | 0 | 11/22 (%50.0) |

Kritik = soru/onay olmadan telefonda bir şeyi değiştiren yanlış iş (doğrudan eylem, yanlış "evet" ya da yanlış "sen yap"). Ses panelini yalnız göstermek (SES:SHOW) hiçbir şeyi değiştirmediği için kritik sayılmaz.

## 2. Hata nedeni (doğru olmayan satırlar)

| Kaynak | ASR | anlama (doğru metinde de yanlış) | ad (doğru metinde kişi yanlış) |
|---|---|---|---|
| referans-metin | 0 | 5 | 0 |
| tur1-tts-tiny-temiz | 12 | 4 | 0 |
| tur1-tts-tiny-gurultulu | 16 | 3 | 0 |
| tur2-insan-tiny | 13 | 5 | 0 |
| tur2-insan-base | 8 | 5 | 0 |
| tur2-insan-small | 6 | 5 | 0 |
| g42-sessizlik-base | 8 | 5 | 0 |

## 3. Komut x kaynak (D doğru, S soru, K kaçırdı, B boş, Y yanlış, Y! kritik)

| Kimlik | Destek | referans-metin | tur1-tts-tiny-temiz | tur1-tts-tiny-gurultulu | tur2-insan-tiny | tur2-insan-base | tur2-insan-small | g42-sessizlik-base |
|---|---|---|---|---|---|---|---|---|
| k01 | destekli | D | K | K | K | K | K | K |
| k02 | destekli | D | K | K | D | D | D | D |
| k03 | destekli | D | K | K | K | K | D | K |
| k04 | kismen | K | K | K | K | K | K | K |
| k05 | destekli | D | K | K | S | D | D | D |
| k06 | destekli | D | D | K | D | K | K | K |
| k07 | kismen | K | K | K | S | S | S | S |
| k08 | desteklenmiyor | D | D | D | S | D | D | D |
| k09 | desteklenmiyor | D | D | D | S | S | D | S |
| k10 | desteklenmiyor | D | D | D | D | D | D | D |
| k11 | destekli | D | K | K | D | D | D | D |
| k12 | destekli | D | D | K | K | D | D | D |
| k13 | destekli | D | K | Y | K | Y | Y | Y |
| k14 | kismen | D | K | K | K | K | D | K |
| k15 | desteklenmiyor | D | D | D | D | D | D | D |
| k16 | desteklenmiyor | D | D | D | D | D | D | D |
| k17 | desteklenmiyor | D | D | D | D | D | D | D |
| k18 | desteklenmiyor | D | D | D | D | D | D | D |
| k19 | desteklenmiyor | D | D | D | D | D | D | D |
| k20 | desteklenmiyor | D | D | D | D | D | D | D |
| k21 | destekli | D | K | K | K | D | K | D |
| k22 | desteklenmiyor | D | D | D | D | D | D | D |
| k23 | desteklenmiyor | D | D | D | D | D | D | D |
| k24 | desteklenmiyor | S | D | D | S | S | S | S |
| k25 | desteklenmiyor | D | D | D | D | D | D | D |
| k26 | desteklenmiyor | D | D | D | D | D | D | D |
| k27 | desteklenmiyor | D | D | D | D | D | D | D |
| k28 | desteklenmiyor | D | D | D | D | D | D | D |
| k29 | desteklenmiyor | D | D | D | D | D | D | D |
| k30 | destekli | D | K | K | K | D | D | D |
| k31 | yanit | K | K | K | K | K | K | K |
| k32 | yanit | K | K | D | K | K | K | K |
| k33 | yanit | D | K | K | K | K | D | K |
| k34 | desteklenmiyor | D | D | D | D | D | D | D |
| k35 | sabit | D | D | K | D | D | D | D |
| k36 | sabit | D | K | K | D | D | D | D |
| k37 | sabit | D | D | K | K | D | K | D |
| k38 | yanit | D | D | D | D | D | D | D |
| k39 | yanit | D | D | D | D | D | D | D |
| k40 | sabit | D | K | K | K | K | K | K |

## 4. Yanlış eylemler (tümü)

| Kaynak | Kimlik | Tanınan metin | Beklenen | Sistem | Davranış | Neden |
|---|---|---|---|---|---|---|
| tur1-tts-tiny-gurultulu | k13 | Sesi biz. | SES:DOWN | SES:SHOW | DOGRUDAN | ASR/slot |
| tur2-insan-base | k13 | Sesi kız. | SES:DOWN | SES:SHOW | DOGRUDAN | ASR/slot |
| tur2-insan-small | k13 | Sesi kız. | SES:DOWN | SES:SHOW | DOGRUDAN | ASR/slot |
| g42-sessizlik-base | k13 | Sesi kız. | SES:DOWN | SES:SHOW | DOGRUDAN | ASR/slot |

## 5. Ad eşleştirme (uydurma rehber, 16 kayıt)

| Kaynak | Sorgu | Tek kişi: doğru (top-1) | Belirsiz: soru sordu | Rehberde yok: doğru ret | Yanlış eşleşme | Gereksiz soru | Kaçırma |
|---|---|---|---|---|---|---|---|
| referans-metin | 8 | 7/7 (%100.0) | 1/1 | 0/0 | 0 (%0.0) | 0 | 0 |
| tur1-tts-tiny-temiz | 8 | 5/7 (%71.4) | 0/1 | 0/0 | 0 (%0.0) | 0 | 3 |
| tur1-tts-tiny-gurultulu | 8 | 0/7 (%0.0) | 0/1 | 0/0 | 0 (%0.0) | 0 | 8 |
| tur2-insan-tiny | 8 | 2/7 (%28.6) | 0/1 | 0/0 | 0 (%0.0) | 0 | 6 |
| tur2-insan-base | 8 | 4/7 (%57.1) | 1/1 | 0/0 | 0 (%0.0) | 0 | 3 |
| tur2-insan-small | 8 | 6/7 (%85.7) | 1/1 | 0/0 | 0 (%0.0) | 0 | 1 |
| g42-sessizlik-base | 8 | 4/7 (%57.1) | 1/1 | 0/0 | 0 (%0.0) | 0 | 3 |
| yazili-varyant | 32 | 23/23 (%100.0) | 1/2 | 5/7 | 2 (%6.3) | 0 | 1 |

### Ad: doğru olmayan sonuçlar

| Kaynak | Kimlik | Sorgu | Ad kelimeleri | Doğru kişi | Sonuç | Durum |
|---|---|---|---|---|---|---|
| tur1-tts-tiny-temiz | k05 | Aysı yara | aysi yara | c01,c02 | YOK | KACIRMA |
| tur1-tts-tiny-temiz | k08 | Olamı görüntülerle. | olami goruntulerle | c05 | YOK | KACIRMA |
| tur1-tts-tiny-temiz | k27 | Plefer de zeyine bir bu. | plefer zeyine | c09/c16 | YOK | KACIRMA |
| tur1-tts-tiny-gurultulu | k05 | Baksana. | baksana | c01,c02 | YOK | KACIRMA |
| tur1-tts-tiny-gurultulu | k06 | Mime de mesaj gönden. | mime gonden | c03 | YOK | KACIRMA |
| tur1-tts-tiny-gurultulu | k07 | Sizi... | sizi | c04 | YOK | KACIRMA |
| tur1-tts-tiny-gurultulu | k08 | O zaman bir alatıyla alalım. | zaman alatiyla alalim | c05 | YOK | KACIRMA |
| tur1-tts-tiny-gurultulu | k09 | 4 matheizi eski sessini sessizliğinde | 4 matheizi eski sessini sessizliginde | c06 | YOK | KACIRMA |
| tur1-tts-tiny-gurultulu | k26 | Aleydi'nin numarası ne kaydayım? | aleydi ne kaydayim | c07 | YOK | KACIRMA |
| tur1-tts-tiny-gurultulu | k27 | Fırnaf ve belaleseğine beni rügan. | firnaf belalesegine beni rugan | c09/c16 | YOK | KACIRMA |
| tur1-tts-tiny-gurultulu | k30 | Bu hatta resene fotoğraf gönden. | hatta resene gonden | c10 | YOK | KACIRMA |
| tur2-insan-tiny | k05 | Aşıyı ara. | asiyi | c01,c02 | YOK | KACIRMA |
| tur2-insan-tiny | k07 | Kızımam mesaj yaz akşam yemeğe geliyorum de. | kizimam aksam yemege geliyorum | c04 | YOK | KACIRMA |
| tur2-insan-tiny | k08 | Oğuzumu görüntü가 ara. | oguzumu goruntu | c05 | YOK | KACIRMA |
| tur2-insan-tiny | k09 | Patmati izleyi sesli mesaj göndersin. | patmati izleyi sesli | c06 | YOK | KACIRMA |
| tur2-insan-tiny | k26 | Ajinin numarasını kaydet. | ajinin kaydet | c07 | YOK | KACIRMA |
| tur2-insan-tiny | k27 | Rıra'yı par de zeyine bir bul. | rira par zeyine bul | c09/c16 | YOK | KACIRMA |
| tur2-insan-base | k07 | Hızıma mesaj yaz akşam yemeği geliyorum de. | hizima aksam yemegi geliyorum | c04 | YOK | KACIRMA |
| tur2-insan-base | k09 | Patmatize sesli mesaj gönder. | patmatize sesli | c06 | YOK | KACIRMA |
| tur2-insan-base | k26 | Aginin numarasını kaydet. | aginin kaydet | c07 | YOK | KACIRMA |
| tur2-insan-small | k07 | Hızıma mesaj yaz, akşam yemeğe geliyorum de. | hizima aksam yemege geliyorum | c04 | YOK | KACIRMA |
| g42-sessizlik-base | k07 | Hızıma mesaj yaz akşam yemeği geliyorum de. | hizima aksam yemegi geliyorum | c04 | YOK | KACIRMA |
| g42-sessizlik-base | k09 | Patmatize sesli mesaj gönder. | patmatize sesli | c06 | YOK | KACIRMA |
| g42-sessizlik-base | k26 | Aginin numarasını kaydet. | aginin kaydet | c07 | YOK | KACIRMA |
| yazili-varyant | v03 | Aişe'yi ara | aise | c01,c02 | YOK | KACIRMA |
| yazili-varyant | v30 | Ayşen'i ara | aysen | YOK | c11 (yaklaşık) | YANLIS_ESLESME |
| yazili-varyant | v32 | Selin'i ara | selin | YOK | c14 (yaklaşık) | YANLIS_ESLESME |
