# サウナストーブ

サウナ室を熱するストーブです（[サウナ](../../docs/sauna.md#サウナストーブ)）。

## 仕様

| 項目 | 内容 |
| --- | --- |
| ID | `japanese_hot_springs:sauna_stove` |
| 素材の表現 | 鉄板の胴と、上に積んだ丸い石。火が入ると扉の窓が橙色に光り、石が赤く焼ける |
| 形で伝えること | 薪ストーブ（胴・石の山・煙突） |
| 向き | 水平4方向（扉が前面）。`lit` で明暗 |
| 操作 | 燃料・水入り瓶・水入りバケツを右クリック、素手で状態表示 |

## 寸法（北向き、ピクセル）

| 部分 | 範囲 | テクスチャ |
| --- | --- | --- |
| 胴 | (2, 0, 3)〜(14, 9, 13)。前面は扉 | `sauna_stove_side.png`、扉 `sauna_stove_door(_lit).png` |
| 石の台 | (2, 9, 3)〜(14, 10, 13) | `sauna_stove_side.png` |
| 石 | (3, 10, 4)〜(13, 13, 12) | `sauna_stones(_hot).png` |
| 煙突 | (10, 13, 9)〜(12, 16, 11) | `sauna_stove_side.png` |

当たり判定は1ブロックの箱です。

## ファイル

| ファイル | 内容 |
| --- | --- |
| `sauna_stove_side.png` `sauna_stove_door.png` `sauna_stove_door_lit.png` `sauna_stones.png` `sauna_stones_hot.png` | 仮テクスチャ（`tools/generate_textures.py` が作る） |
| モデル | `tools/generate_sauna_models.py` が `models/block/sauna_stove(_lit).json` を作る |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-21 | 仮モデルとテクスチャを作り、実画面で確認（`docs/images/sauna-inside.png`） |
