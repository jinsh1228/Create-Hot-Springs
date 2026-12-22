# 湯の花の塊

アメジストのように、湯の花ブロックの面から生える硫黄の結晶です。芽から大きな塊まで4段階（`age` 0〜3）があり、段階ごとに大きさと当たり判定が変わります（[湯の花ブロックと湯の花の塊](../../docs/springs.md#湯の花ブロックと湯の花の塊)）。

![4段階の湯の花の塊](../../docs/images/yunohana-cluster.png)

## 仕様

| 項目 | 内容 |
| --- | --- |
| ID | `japanese_hot_springs:yunohana_cluster` |
| 素材の表現 | 淡い黄と白の硫黄の結晶。明るい面と暗い面、根元の濃い黄土色、途中の黄土色の筋 |
| 形で伝えること | 段階が進むほど本数が増えて高くなる（芽は1本5 px、大は5本・最大14 px）。結晶が先に向かって細くなる |
| 向き | 6方向（`facing`）。付いている面と反対向きに伸びる。ブロックステートで `x`・`y` に回す |
| 水没 | 可（`waterlogged`） |
| 硬さ・音 | 1.0、鍾乳石ブロック（ドリップストーン）の音。つるはしで壊す |
| 落とすもの | 大（age 3）は湯の花2〜4個（幸運で増える）。ほかの段階は何も落とさない。シルクタッチは塊そのもの |

## 寸法と接続面

交差した2枚の板で描く十字のモデル（`minecraft:block/cross`）です。当たり判定は付いた面からの高さ（age 0〜3で3・4・5・7 px）と、側面からの余白（4・3・3・3 px）で作った箱です。接続面はありません。付いている面が固くなくなると壊れます。

## ファイル

| ファイル | 内容 |
| --- | --- |
| `yunohana_cluster_0.model.json`〜`yunohana_cluster_3.model.json` | 仮モデル（`models/block/yunohana_cluster_N.json` の写し） |
| `yunohana_cluster_0.png`〜`yunohana_cluster_3.png` | 仮テクスチャ（`tools/generate_textures.py` の `yunohana_cluster` で作る）。アイテムの絵は `yunohana_cluster_3.png` |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-21 | 仮モデルと仮テクスチャを作り、0.6.10で組込み。実画面で確認（`docs/shots/extras.json`）。Ponderでは暗めに描かれる（原因は未調査） |
