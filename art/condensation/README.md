# 結露と濡れた身体

[浴室の結露](../../docs/bath.md#湿度と結露)と[湯上がりの濡れ](../../docs/bathing.md#湯上がりの濡れと風邪)の見た目です。ブロックではなく、ガラス・天井・プレイヤーに重ねて描きます。

| 項目 | 内容 |
| --- | --- |
| 編集元 | `tools/generate_dew.py`（下のPNGと `particles/dew.json` を書き出す） |
| `textures/block/window_fog.png` | ガラスの曇り。128×64、8×4ブロックで1枚。位置で模様が決まり、窓ごとに違う |
| `textures/block/window_drop.png` | ガラスを流れる水滴。16×16に1粒を描き、幅0.06〜0.1ブロックで使う |
| `textures/particle/dew_ring.png` | 水滴が湯に落ちたときの波紋 |
| `textures/entity/wet_body/wet_body_{wide,slim}_{0〜15}.png` | 濡れた艶と、伝うしずく。腕の太さ2種、各16コマ、1コマ4 tick。128×128（肌の2倍の細かさ） |
| 天井の水滴 | テクスチャは白1色。`client/DewDrop.java` が6角の粒を頂点の色で描く。直径0.04〜0.1ブロック |
| 寸法 | 曇りはガラスの面から0.004ブロック室内側。板ガラスは板の面に付く |
| 流れた跡・指の跡 | 1ブロックを32×32のマスに分け（指と跡の幅は2マス＝模様の1画素）、マスごとに膜の透け方を変える（`client/WindowFog.java`） |
| 注意 | 身体に静止した粒を並べない（多いと気味が悪いというユーザーの指摘、2026-12-23）。1つの面に、しずくは多くて1つ |
| 音 | `sounds/drip_floor_1〜3.ogg`（[効果音の制作と試聴](../../docs/audio/README.md)） |

進捗：完了（0.6.139）。実画面は `docs/images/window-fog.png`・`ceiling-drops.png`・`wet-front.png`。
