# 鉄・石灰・明礬・珪酸の湯の花ブロックと塊

温泉の湧く所に、泉質に合わせて付く[湯の花](../../docs/springs.md#湯の花ブロックと湯の花の塊)です。硫黄の[ブロック](../yunohana_block/README.md)・[塊](../yunohana_cluster/README.md)と同じ形と性質で、色と塊の輪郭が違います。

![左から硫黄・鉄・石灰・明礬・珪酸](../../docs/images/yunohana-kinds.png)

## 仕様

| 種類 | ブロック | 塊の輪郭 |
| --- | --- | --- |
| 鉄（`iron_`） | 赤褐色の錆の殻 | 低く崩れた薄片の山 |
| 石灰（`lime_`） | 白茶けた石灰の殻 | 先の丸い、太く短い柱 |
| 明礬（`alum_`） | 淡い緑の殻 | 細い針の束 |
| 珪酸（`silica_`） | 青白い殻 | 丸い粒の重なり |

- ブロックは (0, 0, 0)〜(16, 16, 16) の立方体。並べたときに繰り返しが見えないよう、3種の絵柄×4方向を位置ごとに混ぜます。
- 塊は交差した2枚の板（`minecraft:block/cross`）で、4段階・6方向。当たり判定は硫黄の塊と同じです。
- `*_yunohana_crust.png` は湯どいの板にたまる湯の花の絵です。
- 接続面はありません。

## 編集元

テクスチャは `tools/generate_textures.py`（`mineral_tones`・`mineral_crust`・`mineral_cluster`）、モデル・ブロックステート・ドロップは `tools/generate_yunohana_assets.py` です。

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-25 | 仮モデルと仮テクスチャを作り、0.6.184で組込み。実画面で確認（`docs/shots/yunohana-kinds.json`） |
