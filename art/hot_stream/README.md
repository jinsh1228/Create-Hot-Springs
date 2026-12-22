# 温泉の川の湯

温泉湖や山の源泉から流れ出す川と滝の湯です（[温泉の川と温泉滝](../../docs/hot-rivers.md)）。ワールド生成だけが置き、アイテムはありません。

![鉄分で赤茶色に染まった川岸と川床](../../docs/images/hot-river-minerals.png)

## 仕様

| 項目 | 内容 |
| --- | --- |
| ID | `create_hot_springs:hot_stream` |
| 素材の表現 | 流れる湯。水のテクスチャに泉質の色を重ね、浅い流れは空の色を映して少し白く、滝は空気を含んでさらに白くする |
| 形で伝えること | 流れの向き（水面の模様の向き）、滝（縦に落ちる模様と飛沫）、熱さ（湯気の濃さ）、成分（岩に付いた色） |
| ブロックの状態 | `direction` 0〜7（45度刻みの流れの向き）と8（よどみ）、`falling`、`amount` 5〜8（水面の高さ） |

## 寸法と接続面

| 部分 | 範囲 | テクスチャ |
| --- | --- | --- |
| 水面 | 流体の描画。高さは `amount` に応じて約9〜14ピクセル、滝は1ブロック | `minecraft:block/water_still`・`water_flow` |
| 岸の析出 | 水際から岸の上へ10〜13ピクセルの帯。水面より高い岸では壁の下から同じ幅。水中の壁は上から約11ピクセル | `mineral_film_1`〜`3` |
| 川床の析出 | 数ブロックごとのまだら。1面全体 | 同上 |
| 滝の裏の析出 | 滝に接する壁の全面 | 同上 |

- 色と不透明度：水は `BathWaterColor` の色を、流れで35%、滝で70%だけ `#E4F6FA` へ寄せる。不透明度の下限は流れ160、滝200（255中）。合流点では3ブロックの範囲でなじませる。
- 析出の色は `MineralDeposit`、模様は浴槽や湯どいと共通の `tools/generate_mineral_masks.py` のマスク。岩の面から0.006ブロック浮かせ、チャンクのメッシュに含めて描く。

## 編集元

| 内容 | 編集元 |
| --- | --- |
| 川の水の色・湯気・飛沫・音 | `client/HotStreamClient.java` |
| 岩の析出 | `client/StreamFilm.java`、`bath/MineralDeposit.java` |
| 川床と岸の石の選び方 | `river/HotRivers.java` |
| ブロックステート | `blockstates/hot_stream.json`（流体として描くため、モデルは空気） |
| Ponderの構造 | `tools/make_ponder_structures.py` の `hot_river` |

固有のモデルとPNGはありません。バニラの水と析出のマスクを使います。

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-22 | 川・滝・析出・湯気・飛沫を組み込み、実画面とPonderで確認（`docs/shots/hot-river.json`） |
