"""Guided recorder for ASR measurement round 2 (student's own voice).

Shows each command of docs/olcum/komut-listesi.md v1, records it from the PC microphone
as 16 kHz mono 16-bit WAV, and writes manifest.tsv for tools/asr-olcum.ps1.
Recordings stay outside the repo (default C:\\kayitlar). They are the student's own voice, not
participant data: kept for repeating the measurement until the project hand-in (31.01.2027 at the
latest), then deleted (docs/SAPMALAR.md 01.12.2026, UD-4 D-2). V-15's 7-day rule is for participant
recordings; do not record anyone else with this tool before the ethics approval (hoca-H3).

Usage: python tools/ses-kaydi.py [output_dir]
"""
import os
import re
import sys
import threading
import wave

import numpy as np
import sounddevice as sd

RATE = 16000
SILENCE_SECONDS = 3
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LIST_FILE = os.path.join(ROOT, "docs", "olcum", "komut-listesi.md")


def load_commands():
    rows = []
    with open(LIST_FILE, encoding="utf-8") as f:
        for line in f:
            m = re.match(r"^\|\s*(k\d\d)\s*\|\s*([^|]+?)\s*\|", line)
            if m:
                rows.append((m.group(1), m.group(2)))
    if len(rows) != 40:
        sys.exit(f"Komut listesinde 40 komut bekleniyordu, {len(rows)} bulundu: {LIST_FILE}")
    return rows


def save(path, audio):
    data = np.clip(audio, -1.0, 1.0)
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes((data * 32767).astype(np.int16).tobytes())


def record_until_enter():
    chunks = []
    stop = threading.Event()

    def callback(indata, frames, time, status):
        chunks.append(indata[:, 0].copy())

    with sd.InputStream(samplerate=RATE, channels=1, dtype="float32", callback=callback):
        input()  # second Enter stops
    return np.concatenate(chunks) if chunks else np.zeros(0, dtype=np.float32)


def record_fixed(seconds):
    audio = sd.rec(int(seconds * RATE), samplerate=RATE, channels=1, dtype="float32")
    sd.wait()
    return audio[:, 0]


def level_note(audio):
    if audio.size == 0:
        return "BOŞ kayıt"
    peak = float(np.max(np.abs(audio)))
    if peak < 0.02:
        return "çok sessiz (mikrofona yaklaşın ya da daha yüksek sesle söyleyin)"
    if peak > 0.98:
        return "çok yüksek, ses bozulmuş olabilir (biraz uzaklaşın)"
    return "ses seviyesi iyi"


def ask_keep():
    ans = input("   Enter = kaydet ve devam, t = tekrar kaydet: ").strip().lower()
    return ans != "t"


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else r"C:\kayitlar"
    os.makedirs(out, exist_ok=True)
    commands = load_commands()
    print(f"Kayıtlar şuraya yazılacak: {out}")
    print("Her cümlede: Enter'a basın, yarım saniye bekleyin, cümleyi normal sesinizle söyleyin,")
    print("bir saniye bekleyin, tekrar Enter'a basın. Gerçek kişi adı ya da numara söylemeyin.")
    print("Programı yarıda bırakırsanız tekrar açınca kayıtlı olanları atlar.\n")

    for i, (cid, text) in enumerate(commands, 1):
        path = os.path.join(out, f"{cid}.wav")
        if os.path.exists(path):
            continue
        while True:
            print(f"[{i}/40]  {cid}:  \"{text}\"")
            input("   Hazır olunca Enter (kayıt başlar)...")
            print("   KAYIT... söyleyin, bitince Enter")
            audio = record_until_enter()
            print(f"   {len(audio) / RATE:.1f} sn, {level_note(audio)}")
            if ask_keep():
                save(path, audio)
                break

    print("\nŞimdi 5 sessizlik kaydı: her biri 3 saniye, kimse konuşmasın.")
    for n in range(1, 6):
        path = os.path.join(out, f"s0{n}.wav")
        if os.path.exists(path):
            continue
        input(f"[sessiz {n}/5]  Enter'a basın ve 3 saniye sessiz kalın...")
        save(path, record_fixed(SILENCE_SECONDS))
        print("   tamam")

    with open(os.path.join(out, "manifest.tsv"), "w", encoding="utf-8", newline="\n") as f:
        f.write("# kimlik\tdosya\tkosul\tmetin  (ogrencinin kendi sesi, tur 2)\n")
        for cid, text in commands:
            f.write(f"{cid}\t{cid}.wav\ttemiz\t{text}\n")
        for n in range(1, 6):
            f.write(f"s0{n}\ts0{n}.wav\tsessiz\t\n")
    print(f"\nBitti. 45 dosya ve manifest.tsv hazır: {out}")
    print("Kayıt bitti; ölçüm betiğini çalıştırabilirsiniz.")


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        print("\nDurduruldu. Tekrar açınca kaldığınız yerden devam eder.")
