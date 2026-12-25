# にごり湯の湯の花（4種）

浴槽の湯に入れて濁らせる[湯の花](../../docs/bath.md#cloudy)です。硫黄の[湯の花](../yunohana/README.md)と見分けられるよう、鉱物ごとに粒の形と色を変えています。

## 仕様

| ID | 素材の表現 | 絵 |
| --- | --- | --- |
| `iron_yunohana` | 赤褐色の錆の薄片 | ![鉄](iron_yunohana.png) |
| `lime_yunohana` | 白茶けた石灰のかたまり | ![石灰](lime_yunohana.png) |
| `alum_yunohana` | 淡い緑の針状の結晶 | ![明礬](alum_yunohana.png) |
| `silica_yunohana` | 青白く丸い珪酸の粒 | ![珪酸](silica_yunohana.png) |

16×16の透過PNG（`textures/item/<ID>.png`）です。モデル（同じ名前のJSON）は `minecraft:item/generated` で、設置面や接続面はありません。編集元は `tools/generate_textures.py` の `CLOUDY_MINERALS` です。

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-25 | 仮テクスチャを作り、0.6.183で組込み |
