# サウナ温度計

サウナ室の壁に掛ける、木の板に付いたガラスの温度計です（[サウナ](../../docs/sauna.md#サウナ温度計)）。

## 仕様

| 項目 | 内容 |
| --- | --- |
| ID | `japanese_hot_springs:sauna_thermometer` |
| 素材の表現 | トウヒの板、ガラスの管、赤い水銀、黒い目盛り |
| 形で伝えること | 壁掛けの棒温度計。水銀の高さが部屋の温度 |
| 向き | 水平4方向（部屋に向く面）。`level` 0〜8が水銀の高さ（20 ℃以下〜100 ℃以上） |
| 操作 | 右クリックで温度と湿度を表示 |

## 寸法（北向き、ピクセル）

| 部分 | 範囲 | テクスチャ |
| --- | --- | --- |
| 板 | (3, 1, 14)〜(13, 15, 16) | `minecraft:block/spruce_planks` |
| 管 | (7, 3, 13.4)〜(9, 13.5, 14) | `minecraft:block/glass` |
| 水銀 | (7.6, 3.5, 13.6)〜(8.4, 3.5+1.25×level, 14)、球 (7, 2, 13.4)〜(9, 3.5, 14) | `minecraft:block/red_concrete` |
| 目盛り | 3本 (9.5, 5/8/11, 13.7)〜(11.5, +0.5, 14) | `minecraft:block/black_concrete` |

## ファイル

| ファイル | 内容 |
| --- | --- |
| モデル | `tools/generate_sauna_models.py` が `models/block/sauna_thermometer_0〜8.json` を作る（専用のPNGはなく、バニラのテクスチャを使う） |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-21 | 仮モデルを作り、実画面で確認（`docs/images/sauna-inside.png`） |
