# 硫黄結晶

洞窟の温泉の周りに生え、淡く光る硫黄の結晶です（[仕様](../../docs/cave-springs.md#硫黄結晶)）。

![段階0](sulfur_crystal_0.png) ![段階1](sulfur_crystal_1.png) ![段階2](sulfur_crystal_2.png) ![段階3](sulfur_crystal_3.png)

## 仕様

| 項目 | 内容 |
| --- | --- |
| ID | `japanese_hot_springs:sulfur_crystal` |
| 素材の表現 | 鮮やかな黄の結晶。明るい面と濃い山吹色の影 |
| 形で伝えること | 段階が進むほど本数が増えて高くなり、明るくなる |
| 向き・水没 | 6方向（`facing`）、水没可（`waterlogged`） |
| 明るさ | `age` 0〜3で7・9・11・13 |
| 硬さ・音 | 1.0、アメジストの塊の音。つるはしで壊す |
| 落とすもの | `age` 3は湯の花2〜4個、2は1〜2個。シルクタッチは段階を保った結晶 |

## 寸法と接続面

交差した2枚の板で描く十字のモデル（`minecraft:block/cross`）です。付いている面が固くなくなると壊れます。接続面はありません。

## ファイル

| ファイル | 内容 |
| --- | --- |
| `*.model.json` | 仮モデル（`tools/generate_cave_assets.py` で作る。`models/block/` の写し） |
| `*.png` | 16×16の仮テクスチャ（`tools/generate_textures.py` で作る） |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-22 | 仮モデルと仮テクスチャを作り、0.6.113で組込み。自然生成とPonderを実画面で確認（`docs/shots/cave.json`） |
