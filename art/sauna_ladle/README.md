# ひしゃく

熱い石に水をかけるひしゃくです（[サウナ](../../docs/sauna.md#ひしゃく)）。

## 仕様

| 項目 | 内容 |
| --- | --- |
| ID | `japanese_hot_springs:sauna_ladle` |
| 素材の表現 | 檜の椀に銅のたが、細い木の柄 |
| 形で伝えること | 水が入っているかどうか（空は暗い椀の中、入っていれば青い水面） |
| 寸法 | 16×16のアイテム絵。手に持つと道具と同じ角度。置いたブロックは幅6×長さ14×高さ4ピクセルで、柄が置いた人の側を向く |
| 接続面 | 下面がブロックの上に接する。当たり判定はない |
| 状態 | モデルの条件 `japanese_hot_springs:filled`（0 空、1 水あり） |
| 操作 | 水・大釜で汲み、サウナストーブにかける。ブロックの上に置け、素手で拾う |

## ファイル

| ファイル | 内容 |
| --- | --- |
| `sauna_ladle.png` `sauna_ladle_filled.png` | `tools/generate_textures.py` が作る |
| モデル | `tools/generate_sauna_models.py` が `models/item/sauna_ladle(_filled).json` を作る |
| `models/` | 置いたときのブロックのモデル。[`art/yuoke/generate.py`](../yuoke/generate.py)が作る |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-23 | 絵を作り、ホットバーの表示を実画面で確認（`docs/images/sauna-gauge.png`） |
| 2026-12-24 | 置けるブロックのモデルを作り、0.6.172で組込み（`docs/images/kakeyu.png`） |
