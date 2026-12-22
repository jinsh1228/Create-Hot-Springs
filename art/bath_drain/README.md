# 排水口

浴槽の床に置き、湯を配管へ出すブロックです。上面のValue Settingsで「閉」「排水」「かけ流し」を切り替えます（[浴槽](../../docs/bath.md#排水口)）。

## 仕様

| 項目 | 内容 |
| --- | --- |
| ID | `japanese_hot_springs:bath_drain` |
| 素材の表現 | 床の石に、鋼の格子をはめた上面。側面の下寄りに中を通る配管を表す銅の帯 |
| 形で伝えること | 上が湯船に面した格子、下・横が配管をつなぐ面 |
| 向き | なし |

## 寸法と接続面

| 部分 | 範囲（ピクセル） | テクスチャ |
| --- | --- | --- |
| 全体 | (0, 0, 0)〜(16, 16, 16)（`cube_bottom_top`） | 上 `bath_drain_top`、下と側面 `bath_drain_side` |

| 面 | 接続 |
| --- | --- |
| 上 | 湯船の床。流体はやり取りしない。Value Settingsの枠が出る |
| 下・北・南・東・西 | 流体の出口。Createの配管がつながる |

## ファイル

| ファイル | 内容 |
| --- | --- |
| `bath_drain.model.json` | 仮モデル（`models/block/bath_drain.json` の写し） |
| `bath_drain_top.png`・`bath_drain_side.png` | 仮テクスチャ（`tools/generate_textures.py` で作る） |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-19 | 仮モデルと仮テクスチャを作り、0.3.0で組込み。実画面で確認（`docs/shots/bath.json`） |
