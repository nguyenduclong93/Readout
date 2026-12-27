"""Tạo mẫu nghe VieNeu bằng audiocpp_cli (chạy trong GitHub Actions).
Dùng đúng bộ giọng turbo_voices.bin mà app dùng; chữ -> âm vị bằng gói vieneu chính chủ."""
import os
import re
import struct
import subprocess
import sys

from vieneu_utils.phonemize_text import phonemize_text_with_emotions as g2p

cli, model, voices_bin, out = sys.argv[1:5]
want = sys.argv[5].split(',')
text = open(os.path.join(os.path.dirname(__file__), 'mau-truyen.txt'), encoding='utf-8').read().strip()

b = open(voices_bin, 'rb').read()
o = 0
n, = struct.unpack_from('<i', b, o); o += 4
voices = {}
for _ in range(n):
    l, = struct.unpack_from('<i', b, o); o += 4
    vid = b[o:o + l].decode(); o += l
    spk = struct.unpack_from('<192f', b, o); o += 192 * 4
    t, = struct.unpack_from('<i', b, o); o += 4
    codes = struct.unpack_from(f'<{t * 16}h', b, o); o += t * 32
    voices[vid] = (','.join(f'{x:.6f}' for x in spk), ' '.join(str(x) for x in codes))

os.makedirs(out, exist_ok=True)
# Mỗi lượt một câu, như app
sents = [s.strip() for s in re.split(r'(?<=[.!?…])\s+', text) if s.strip()]
for vid in want:
    spk, codes = voices[vid]
    parts = []
    for i, s in enumerate(sents):
        ph = g2p(s).strip()
        wav = f'{out}/{vid}-{i:02d}.wav'
        subprocess.run([cli, '--family', 'vieneu_v3_turbo', '--model', model, '--backend', 'cpu', '--task', 'tts',
                        '--text', ph,
                        '--request-option', f'speaker_embedding={spk}',
                        '--request-option', f'reference_codes={codes}',
                        '--request-option', 'temperature=0.75', '--request-option', 'top_k=25',
                        '--request-option', 'top_p=0.95', '--request-option', 'repetition_penalty=1.2',
                        '--out', wav], check=True)
        parts.append(wav)
    lst = f'{out}/{vid}.txt'
    open(lst, 'w').write(''.join(f"file '{os.path.abspath(p)}'\n" for p in parts))
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'concat', '-safe', '0', '-i', lst,
                    '-ac', '1', '-b:a', '96k', f'{out}/vieneu-{vid}.mp3'], check=True)
    print('xong', vid)
