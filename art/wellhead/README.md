# 井戸頭

岩盤から縦に積んだCreateの配管の上に置き、側面から温泉水を出すブロックです（[井戸](../../docs/well.md)）。

![ゴーグルで見た井戸頭](../../docs/images/wellhead-goggles.png)

## 仕様

| 項目 | 内容 |
| --- | --- |
| ID | `create_hot_springs:wellhead` |
| 素材の表現 | 銅の胴（Createの銅の配管・ケーシングに合わせる）、鋼のフランジと帯、上面に赤い仕切弁のハンドル |
| 形で伝えること | 下は縦の配管を受けるフランジ、4方向の側面は配管をつなぐ口、上は弁 |
| 向き | なし（どの面から見ても同じ） |

## 寸法と接続面

| 部分 | 範囲（ピクセル、16で1ブロック） | テクスチャ |
| --- | --- | --- |
| フランジ | (2, 0, 2)〜(14, 3, 14) | `wellhead_flange` |
| 胴 | (4, 3, 4)〜(12, 13, 12) | `wellhead_side` |
| 頭（弁） | (3, 13, 3)〜(13, 16, 13)、上面 `wellhead_top` | `wellhead_flange` |
| 南北の口 | (5, 5, 0)〜(11, 11, 16)、端面 `wellhead_outlet` | `wellhead_side` |
| 東西の口 | (0, 5, 5)〜(16, 11, 11)、端面 `wellhead_outlet` | `wellhead_side` |

| 面 | 接続 |
| --- | --- |
| 下 | 縦の配管の最上部。流体はやり取りしない（配管の上端は井戸頭の中へ入る見た目になる） |
| 北・南・東・西 | 流体の出口。Createの配管が口の端（ブロックの境界）でつながる。口は6×6ピクセルで、Createの配管の太さに合わせている |
| 上 | 流体の出口（配管をつなげる）。見た目は弁 |

当たり判定は上の5つの直方体の和です。

## ファイル

| ファイル | 内容 |
| --- | --- |
| `wellhead.model.json` | 仮モデル（`models/block/wellhead.json` の写し） |
| `wellhead_side.png`・`wellhead_flange.png`・`wellhead_top.png`・`wellhead_outlet.png` | 仮テクスチャ（`tools/generate_textures.py` で作る） |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-19 | 仮モデルと仮テクスチャを作り、0.2.0で組込み。実画面で確認（`docs/shots/wellhead.json`） |
