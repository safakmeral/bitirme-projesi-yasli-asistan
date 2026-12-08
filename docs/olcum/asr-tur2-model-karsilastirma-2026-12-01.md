# Tanıma ölçümü tur 2: Whisper tiny / base / small karşılaştırması (01.12.2026)

**Veri:** tur 2 ile aynı kayıtlar (öğrencinin kendi sesi, genç yetişkin, tek konuşmacı; yaşlı sesini temsil etmez, kullanıcı çalışması değildir): `komut-listesi.md` v1, k01-k40 + 5 sessiz klip. Kayıtlar depoda yok (`C:\kayitlar`, öğrencinin 30.11.2026 kararı); telefona gönderilen kopyalar her koşudan sonra betikçe silindi (V-15).
**Cihaz ve koşul:** Galaxy A15 (SM-A155F, Android 16, 8 çekirdek, 3,6 GB RAM), tur 2 ile aynı ayarlar: `ctx=0 th=4 beam=1`, VAD açık, tek model belleğe bir kez yüklenir. Modeller resmî whisper.cpp deposundan (huggingface.co/ggerganov/whisper.cpp, MIT), çok dilli, ggml; git dışı (`models/whisper/`).
**Komut:** `.\tools\asr-olcum.ps1 -Motorlar <base|small> -Veri klasor -KayitKlasoru C:\kayitlar -ModelKlasoru models\whisper -Calistirma tur2-insan-<model>`. Ham çıktı: `sonuclar/tur2-insan/` (tiny, 30.11), `sonuclar/tur2-insan-base/`, `sonuclar/tur2-insan-small/`.

| Model | Dosya | WER (Türkçe) | CER | Tam doğru /40 | Ort. süre / komut | RTF | Model yükleme | Tepe bellek (PSS) | Sessizlikte uydurma /5 |
|---|---|---|---|---|---|---|---|---|---|
| tiny | 74 MB | %55,7 | %18,1 | 8 | 2,25 sn | 0,91 | 0,55 sn | 301 MB | 5 |
| base | 141 MB | %34,4 | %12,4 | 16 | 4,25 sn | 1,71 | 0,62 sn | 412 MB | 5 |
| small | 465 MB | %16,8 | %5,5 | 23 | 14,95 sn | 6,02 | 1,82 sn | 935 MB | 5 |
| sistem tanıyıcı, canlı telefon mikrofonu (08.12.2026, uçak modu) | — | %6,9 | %3,4 | 31 | 0,006 sn (ölçüt farklı, güvenilmez) | — | — | — | 0 |
| base, aynı oturum, PC mikrofonu, dosya (08.12.2026) | 141 MB | %44,3 | %14,9 | 9 | 4,52 sn | 1,95 | 0,68 sn | 425 MB | 0 |

"Tam doğru" = Türkçe normalleştirmeden sonra hiç kelime hatası yok. "Süre" = ses verildikten metin çıkana dek çözme süresi; canlı kullanımda buna konuşma sonu (VAD) beklemesi eklenir. Sessiz kliplerde süre daha uzun (tiny 2,1 / base 4,7 / small 22,7 sn). Ölçüm sırasında kullanıcı telefonu iki kez kısa süre kullandı; base koşusu bu yüzden tekrarlandı, iki koşu aynı sonucu verdi (4,26 / 4,25 sn).

*08.12.2026 satırları (son iki satır) ayrı bir oturumdan: aynı öğrenci, aynı 40 komut, ama farklı kayıt. Base satırı tur 2 tablosundaki base ile aynı ses değildir; WER farkı (%34,4 ↔ %44,3) kayıt farkından gelir. Sistem satırı doğrudan karşılaştırılmaz; ayrıntı ve sınırlar: `asr-canli-mikrofon.md`.*

Örnekler: k33 "Sen yap" → tiny "Saniye yap", base "Saniyap", small "Sen yap" (doğru). k40 "Dur" → üçü de yanlış ("Buz", "Duz", "Düz"). Sessizlikte üç model de altyazı kalıbı uyduruyor (base: "Bu dizinin betimlemesi TRT tarafından...", small: "Altyazı M.K."); bu, Whisper'ın bilinen davranışı. Uygulamada sessizlik eşiği/VAD ve bu kalıpların süzülmesi gerekir (tur 2 notu geçerli).

**Okuma ve öneri.** Doğruluk modelle düzenli artıyor (WER %56 → %34 → %17), ama hız tersine: small bir komutu ~15 sn'de çözüyor (RTF 6) ve ~0,9 GB bellek alıyor; 3,6 GB RAM'li A15'te "anında tepki" hedefiyle (5-10 sn bekleme yok) bağdaşmaz, small varsayılan olamaz. base 4,25 sn ile hedefin sınırında ama tiny'ye göre hatayı üçte bir azaltıp tam doğruyu ikiye katlıyor; tiny hızlı ama her iki komuttan biri bozuk. **Öneri: Whisper kullanılacaksa A15 sınıfı telefonda base doğru varsayılan; uygulamadaki ayar zaten budur** (`EnginePolicy`: 3 GB üstü RAM → base, altı → tiny), **değiştirilmedi.** Birincil motor, kullanılabildiği yerde telefonun cihaz içi tanıyıcısı olarak kalır; onun aynı komutlarla doğruluğu canlı mikrofon ölçümüyle (A2-5b, `asr-canli-mikrofon.md`) bu tabloya eklenecek. base'in süresini kısaltmak için sonraki denenecekler: `audioCtx` küçültme ve nicelenmiş `base-q5_1` (araç ikisini de destekliyor), kısa komutlarda konuşma biter bitmez çözme.

**Sınırlar:** tek konuşmacı, sessiz oda, bilgisayar mikrofonu; yaşlı konuşması, gürültü ve lehçe bu veriyle ölçülmedi (NFG-19 karşılanmaz). Sistem tanıyıcı bu tabloda yok (dosyadan ses almıyor).
