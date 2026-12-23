# Maiji フルーツとMaiji コーヒー

[Maiji フルーツとMaiji コーヒー](../../docs/bathing.md#湯上がりの瓶入り牛乳)は、[瓶入り牛乳](../bottled_milk/README.md)と同じ形の瓶に入った、番頭だけが売る飲み物です。パロディの商品なので、実在の商品のロゴや文字は写しません。どちらも16×16の透過PNGで、モデルは `minecraft:item/generated`、設置面や接続面はありません。

- ![Maiji フルーツ](maiji_fruit.png) 淡い橙色の飲料。黄色い紙ぶたと、葉の付いた蜜柑のラベル。[モデル](maiji_fruit.model.json)
- ![Maiji コーヒー](maiji_coffee.png) 乳褐色の飲料。茶色い紙ぶたと、湯気の立つカップのラベル。[モデル](maiji_coffee.model.json)

編集元は [generate.py](generate.py) です。リポジトリのルートで `python3 art/maiji_drinks/generate.py`（Pillowが必要）を実行すると、ここの写しとゲーム用のファイルを同時に更新します。0.6.145で実装済みです。
