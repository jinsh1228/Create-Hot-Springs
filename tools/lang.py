"""Update the diffuser translations without rewriting unrelated entries."""
import json
from pathlib import Path

folder = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_hot_springs/lang'
for lang, name, steps in [
    ('ja_jp', 'バイブラ', ['バイブラの穴が上を向くように、湯船の床に埋め込む。', '湯を張ると、1台で周囲3×3マスに泡が立ち、水面で弾ける。', '素手でバイブラを右クリックすると、運転と停止を切り替えられる。']),
    ('en_us', 'Bubble Jet', ['Set the bubble jet into the bath floor with its holes facing up.', 'One submerged jet fills a 3×3 area with bubbles that pop at the surface.', 'Right-click the jet with an empty hand to switch it off or on.'])]:
    file = folder / (lang + '.json')
    data = json.loads(file.read_text())
    data['block.create_hot_springs.vibra'] = name
    data['create_hot_springs.ponder.vibra.header'] = name
    for i, step in enumerate(steps, 1):
        data[f'create_hot_springs.ponder.vibra.text_{i}'] = step
    file.write_text(json.dumps(data, indent=2, ensure_ascii=False) + '\n')
