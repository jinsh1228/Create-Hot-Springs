# 温泉水入りバケツ

湯船や温泉の川から[汲んだ湯](../../docs/hot-spring-water.md#bucket)を運ぶアイテムです。

| 項目 | 内容 |
| --- | --- |
| ID | `japanese_hot_springs:hot_spring_water_bucket` |
| 見た目 | 鉄のバケツに薄く青い湯。口から立つ2筋の湯気で、水入りバケツと見分ける |
| モデル | [hot_spring_water_bucket.model.json](hot_spring_water_bucket.model.json)。`minecraft:item/generated`（テクスチャ1枚）で、設置面や接続面はない |

| ファイル | 内容 |
| --- | --- |
| ![温泉水入りバケツ](hot_spring_water_bucket.png) `hot_spring_water_bucket.png` | 16×16の透過PNG |
| [generate.py](generate.py) | 編集元。リポジトリのルートで `python3 art/hot_spring_water_bucket/generate.py`（Pillowが必要）を実行すると、ここの写しとゲーム用のファイルを同時に更新する |

0.6.203で実装済みです。
