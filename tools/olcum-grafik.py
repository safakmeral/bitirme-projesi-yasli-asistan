"""Tur 2 Whisper model karşılaştırması grafikleri (docs/olcum/grafik/).

Veri kaynağı: docs/olcum/sonuclar/tur2-insan{,-base,-small}/sonuclar.csv
(temiz koşul, 40 komut). Sayılar CSV'den hesaplanır, elle yazılmaz.
Çalıştırma: python tools/olcum-grafik.py
"""
import csv
import os

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt

KOK = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SONUC = os.path.join(KOK, "docs", "olcum", "sonuclar")
CIKTI = os.path.join(KOK, "docs", "olcum", "grafik")
MODELLER = [("tiny", "tur2-insan"), ("base", "tur2-insan-base"), ("small", "tur2-insan-small")]
RENK = "#2f6fbf"
YAZI = "#222222"
IZGARA = "#dddddd"


def oku(klasor):
    with open(os.path.join(SONUC, klasor, "sonuclar.csv"), encoding="utf-8") as f:
        satirlar = [s for s in csv.DictReader(f) if s["condition"] == "temiz"]
    hata = sum(int(s["err_turkce"]) for s in satirlar)
    kelime = sum(int(s["n_turkce"]) for s in satirlar)
    tam = sum(1 for s in satirlar if int(s["err_turkce"]) == 0)
    sure = sum(int(s["process_ms"]) for s in satirlar) / len(satirlar) / 1000.0
    return 100.0 * hata / kelime, tam, len(satirlar), sure


def eksen(ax, baslik):
    ax.set_title(baslik, fontsize=11, color=YAZI, loc="left")
    for k in ("top", "right"):
        ax.spines[k].set_visible(False)
    ax.spines["left"].set_color(IZGARA)
    ax.spines["bottom"].set_color("#999999")
    ax.yaxis.grid(True, color=IZGARA, linewidth=0.8)
    ax.set_axisbelow(True)
    ax.tick_params(colors=YAZI)


def cubuk(ax, adlar, degerler, etiket):
    b = ax.bar(adlar, degerler, width=0.5, color=RENK)
    for r, d in zip(b, degerler):
        ax.text(r.get_x() + r.get_width() / 2, r.get_height(), etiket(d),
                ha="center", va="bottom", fontsize=10, color=YAZI)


def main():
    os.makedirs(CIKTI, exist_ok=True)
    veri = [(ad,) + oku(k) for ad, k in MODELLER]
    adlar = [v[0] for v in veri]
    for v in veri:
        print("%s WER=%.1f tam=%d/%d sure=%.2f" % v)

    fig, (a1, a2) = plt.subplots(1, 2, figsize=(9, 3.8))
    cubuk(a1, adlar, [v[1] for v in veri], lambda d: "%%%.1f" % d)
    eksen(a1, "Kelime hata oranı (WER, Türkçe) - düşük iyi")
    a1.set_ylim(0, 70)
    cubuk(a2, adlar, [v[2] for v in veri], lambda d: "%d" % d)
    eksen(a2, "Tam doğru komut (40 komuttan) - yüksek iyi")
    a2.set_ylim(0, 40)
    fig.suptitle("Whisper modelleri, tur 2 (tek konuşmacı, Galaxy A15)", fontsize=12, color=YAZI)
    fig.tight_layout()
    fig.savefig(os.path.join(CIKTI, "wer-tam-dogru-model.png"), dpi=150)
    plt.close(fig)

    fig, ax = plt.subplots(figsize=(6, 3.8))
    cubuk(ax, adlar, [v[4] for v in veri], lambda d: "%.2f sn" % d)
    eksen(ax, "Komut başına ortalama çözme süresi (sn) - düşük iyi")
    ax.set_ylim(0, 17)
    fig.tight_layout()
    fig.savefig(os.path.join(CIKTI, "sure-model.png"), dpi=150)
    plt.close(fig)


if __name__ == "__main__":
    main()
