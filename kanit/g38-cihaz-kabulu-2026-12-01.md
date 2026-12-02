# G-38 cihaz kabulü: bulut planlı "Sen yap" görevleri

- Cihaz: Galaxy A15 (Android 16), debug APK, komut `TypedProbeActivity` ile yazılı verildi. Okunan geri bildirime "evet" yazıyla verildi (yaklaşık 2 sn sonra).
- Ölçüm: süreler cihaz günlüğündeki zaman damgalarından alındı. Ekran metni ve kişisel veri yok.
- "Model çağrısı" = buluta giden istek sayısı (ilk plan + yeniden planlar). Model her seferinde tek sayfa planlıyor, son çağrı yalnızca "bitti" diyor.
- Bu görevlerin hiçbiri kural ya da tarif katmanında yok, hepsi dil modeliyle planlandı.

## Son sürümle sonuçlar (01.12.2026, tüm düzeltmelerden sonra)

| Görev | Hedefe ulaştı mı | Model çağrısı | Toplam sn (komut→bitti) | "Evet"ten sonra sn | Yeniden plan |
|---|---|---|---|---|---|
| Wi-Fi'yi aç | evet | 4 | 25,0 | 10,2 | 3 (her sayfa için bir) |
| Wi-Fi'yi kapat | evet | 4 | 17,6 | 8,0 | 3 |
| Bluetooth'u kapat | evet | 4 | 18,7 | 8,3 | 3 |
| Bluetooth'u aç | evet | 4 | 18,4 | 8,9 | 3 |
| Karanlık modu aç | evet | 4 | 19,2 | 9,1 | 3 |
| Karanlık modu kapat | evet (ama fazladan adım var) | 6 | 35,0 | 19,0 | 5 (sınırda bitti) |

Toplam süreye geri okuma cümlesi (yaklaşık 5-7 sn) ve "evet"in beklenmesi dahil.

## Bulunan ve düzeltilen hatalar (kök nedenleriyle)

1. **Bluetooth'u kapat başarısız oldu (ilk deneme):** Bağlantılar'a dokunulduktan sonra Samsung yeni pencereyi 1,5 saniyeden geç açtı. Bekleme süresi dolduğunda okunan ekranda hiç uygulama penceresi yoktu, adım "beklenmeyen sayfa" sayıldı ve geri alındı. Düzeltme: bu pencere boşluğu sürerken bekleme bir kez daha uzatılıyor (`ActionExecutor.settle`).
2. **Aynı denemede ekran kayarken plan yapıldı:** Sayfa kayarak açılırken iki okuma aynı çıktı ve "durdu" sanıldı. Oysa öğeler hâlâ ekranın dışındaydı (x=1943, ekran genişliği 1080). Düzeltme: `StableScreen`, uygulama öğelerinin çoğu ekranın içine girmeden ekranı durmuş saymıyor.
3. **Yeniden plan sınırı fazla dardı:** Bluetooth'u kapatırken Samsung'un çıkardığı "Kapat" penceresiyle beş çağrı gerekti. Sınır 3 olduğu için hedefe ulaşıldığı halde "adım sınırı aşıldı" denerek bitti. Düzeltme: `LLM_MAX_REPLANS` 3'ten 5'e çıkarıldı (adım bütçesi 10 aynı kaldı).
4. **Karanlık mod seçenekleri maskeleniyordu:** "Aydınlık" ve "Karanlık" yazıları içerik sanılıp [METIN] olarak gönderiliyordu. Model seçenekleri ayırt edemedi ve hedefe ulaştıktan sonra adı olmayan bir radyo düğmesine dokunmak istedi. Bu adım orta risk sayıldığı için soruldu, cevap gelmeyince yapılmadı. Düzeltme: bu iki sözcük yalnız güvenilir Ayarlar uygulamasında arayüz metni sayılıyor, sohbetlerde maskelenmeye devam ediyor (test eklendi).
5. **Seçenek satırı seçili olup olmadığını göstermiyordu:** Durum, satırın içindeki adsız radyo düğmesinde duruyordu. Düzeltme: tıklanabilir satır artık içindeki düğmenin açık/kapalı durumunu da taşıyor. Ayrıca istem kuralına "istenen seçenek zaten açıksa yeniden dokunma, done ver" eklendi (istem sürümü 4).

## Açık kalan

- "Karanlık modu kapat": hedefe ilk dokunuşta ulaşılıyor, ama model "Aydınlık"a 3 kez daha dokunuyor ve yeniden plan sınırına gelince bitiriyor. Bu dokunuşlar zararsız (aynı seçenek), ancak süre ve çağrı sayısı boşa gidiyor. Ters yönde ("aç") model doğru biçimde "bitti" diyor. Bu davranış istemle ya da modelle ilgili.

## Diğer cihaz gözlemleri

- **Bulut beklemesi:** "Bakıyorum…" cümlesi işlem başladıktan 5,2 sn sonra söylendi. Okunan geri bildirimden sonra 10 saniyelik cevap süresi cümle bittikten sonra başladı: cümle 10:25:22,92'de bitti, sessizlik "hayır" olarak 10:25:32,93'te sayıldı.
- **Sesli "evet/hayır" ile adım onayı:** Orta riskli bir adım sorusunda mikrofon soru söylendikten sonra açıldı ve sessizlikte bir kez daha açıldı. Açık bir "evet" duyulmadığı için adım yapılmadı. Bu deneme sırasında kimse konuşmadı. Sesle verilen "evet"in onayladığı birim testlerle gösterildi, cihazda konuşarak denenmedi.
