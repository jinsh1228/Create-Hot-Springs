# 循環ろ過器

浴槽から抜いた湯の汚れを砂で取るブロックです。背面で湯を受け、正面にろ過した湯をためます（[循環ろ過器](../../docs/extras.md#循環ろ過器)）。

## 仕様

| 項目 | 内容 |
| --- | --- |
| ID | `japanese_hot_springs:bath_filter` |
| 素材の表現 | 銅の胴に、砂の層が見える覗き窓。背面に入口のフランジ、正面に出口のフランジ |
| 形で伝えること | 入口と出口の向きが分かる前後の面。上面は点検口 |
| 向き | `facing`（水平4方向）。正面が出口。置いたとき正面がプレイヤーを向く |

## 寸法と接続面

| 部分 | 範囲（ピクセル） | テクスチャ |
| --- | --- | --- |
| 全体 | (0, 0, 0)〜(16, 16, 16) | 正面 `bath_filter_outlet`、背面 `bath_filter_inlet`、側面 `bath_filter_side`、上下 `bath_filter_top` |

| 面 | 接続 |
| --- | --- |
| 背面 | 流体の入口（ろ過して受ける）。Createの配管がつながる |
| 正面 | 流体の出口（1000 mBまでためる）。ポンプで汲む |
| 側面・上下 | 接続しない |

## ファイル

| ファイル | 内容 |
| --- | --- |
| `bath_filter.model.json` | 仮モデル（`models/block/bath_filter.json` の写し。北が正面） |
| `bath_filter_side.png`・`bath_filter_top.png`・`bath_filter_inlet.png`・`bath_filter_outlet.png` | 仮テクスチャ（`tools/generate_textures.py` で作る） |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-20 | 仮モデルと仮テクスチャを作り、0.5.0で組込み。Ponderで確認（`docs/images/ponder-bath-filter.png`） |
