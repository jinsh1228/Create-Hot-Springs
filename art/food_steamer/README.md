# 蒸籠と蒸した食べ物

リポジトリのルートで `python3 art/food_steamer/generate.py` を実行します（Pillowが必要）。`art/japanese_materials/generate.py` と `art/bath_furnishings/generate.py` の後に実行してください。図柄、モデル、レシピ、ドロップ、タグ、名前をここから書き出します。

| 項目 | 仕様 |
| --- | --- |
| 蒸籠 | 1×1×1ブロック。外形は14×11×14画素、角を落とした2段重ね。下面の板を蒸気の上に載せる |
| 食べ物を載せる面 | 高さ8.2画素の竹のすのこ。2×2に4個を描画する（`FoodSteamerRenderer`） |
| 側面 `steamer_band.png` | 曲げた薄板を横に重ねた帯と、籐で綴じた継ぎ目 |
| すのこ `steamer_slats.png` | 割り竹と、蒸気の通る隙間 |
| アイテム6種 | 16×16。まんじゅうには温泉マークの焼き印、卵には竹籠、プリンにはカラメルの層 |

状態：モデル・図柄・ゲーム内の表示まで完成。`models/` は確認用の写しです。
