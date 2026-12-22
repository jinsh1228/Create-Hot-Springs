"""Update the diffuser translations without rewriting unrelated entries."""
import json
from pathlib import Path

folder = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/japanese_hot_springs/lang'
for lang, name, steps in [
    ('ja_jp', 'バイブラ', ['バイブラの穴が上を向くように、湯船の床に埋め込む。', '運転中は半径2.5マスの円内で不規則に微細な気泡が密に渦を巻いて立ち上がり、水面が乳白色の泡で激しく波立つ。', '素手でバイブラを右クリックすると、運転と停止を切り替えられる。']),
    ('en_us', 'Bubble Jet', ['Set the bubble jet into the bath floor with its holes facing up.', 'One active jet sends dense, tiny bubbles swirling in a circle up to 2.5 blocks from its center, churning the surface into milky white foam.', 'Right-click the jet with an empty hand to switch it off or on.'])]:
    file = folder / (lang + '.json')
    data = json.loads(file.read_text())
    data['block.japanese_hot_springs.vibra'] = name
    data['japanese_hot_springs.ponder.vibra.header'] = name
    for i, step in enumerate(steps, 1):
        data[f'japanese_hot_springs.ponder.vibra.text_{i}'] = step
    file.write_text(json.dumps(data, indent=2, ensure_ascii=False) + '\n')
