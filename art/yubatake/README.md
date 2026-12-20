# 湯樋

湯を流して冷ます開いた木樋です。並べたものが湯畑で、硫黄泉では底に湯の花がたまります（[湯樋と湯の花](../../docs/extras.md#湯樋と湯の花)）。

## 仕様

| 項目 | 内容 |
| --- | --- |
| ID | `create_hot_springs:yubatake` |
| 素材の表現 | 白木の樋。底板に湯の花がたまると黄白色の結晶が増える（`deposit` 0〜3） |
| 形で伝えること | 両側に縁のある開いた溝。流れる向きに縁がない |
| 向き | `facing`（水平4方向）。正面へ流す。置いたとき、プレイヤーの向いている方へ流れる |
| 動き | 湯を描画し（`YubatakeRenderer`）、50 ℃以上の湯が流れている間は湯けむりのパーティクル |

## 寸法と接続面

| 部分 | 範囲（ピクセル。北向きのとき） | テクスチャ |
| --- | --- | --- |
| 底板 | (0, 0, 0)〜(16, 3, 16) | 上 `yubatake_floor`（`deposit` 1〜3 は `yubatake_floor_1`〜`_3`）、ほか `yubatake_wood` |
| 縁 | (0, 3, 0)〜(2, 8, 16)、(14, 3, 0)〜(16, 8, 16) | `yubatake_wood` |

| 面 | 接続 |
| --- | --- |
| 正面 | 流体の出口。正面の隣のブロック（湯樋・湯口・タンクなど）へ流す |
| 背面・側面・上 | 流体の入口 |
| 下 | 接続しない |

## ファイル

| ファイル | 内容 |
| --- | --- |
| `yubatake.model.json` | 仮モデル（`models/block/yubatake.json` の写し。`yubatake_1`〜`_3` は底板のテクスチャだけが違う） |
| `yubatake_wood.png`・`yubatake_floor.png`・`yubatake_floor_1.png`〜`_3.png` | 仮テクスチャ（`tools/generate_textures.py` で作る） |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-20 | 仮モデルと仮テクスチャを作り、0.5.0で組込み。実画面で確認（`docs/images/yubatake-goggles.png`・`docs/images/ponder-yubatake.png`） |
