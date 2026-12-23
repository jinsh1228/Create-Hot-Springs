# ミネラルウォーターとひんやり

[ミネラルウォーター](../../docs/bathing.md#冷たい飲み物)は、青みのある瓶に山の絵のラベルを貼った、よく冷えた水です。「ひんやり」は氷の雫で、Cold Sweatを入れているときの効果のアイコンです。

- ![ミネラルウォーター](mineral_water.png) 16×16の透過PNG。[モデル](mineral_water.model.json)は `minecraft:item/generated` で、設置面や接続面はない
- ![ひんやり](cooled.png) 18×18の透過PNG

編集元は [generate.py](generate.py) です。リポジトリのルートで `python3 art/mineral_water/generate.py`（Pillowが必要）を実行すると、ここの写しとゲーム用のファイルを同時に更新します。0.6.145で実装済みです。
