# 地獄谷の地面

[地獄谷](../../docs/hell-valley.md)の谷底と壁を作る4種のブロックです。広い面に並んでも格子に見えないよう、1種につき2枚の図柄を4方向へ回して使います。

![地獄谷](../../docs/images/hell-valley.png)

## 仕様

| ブロック | ID | 色の目安 | 素材の表現 |
| --- | --- | --- | --- |
| 噴気地の灰土 | `japanese_hot_springs:fumarole_ash` | `#b3afa6` | 噴気で白く崩れた細かい土 |
| 珪化岩 | `japanese_hot_springs:silica_rock` | `#d2cdc1` | 珪酸で固まった白い岩。細いひび |
| 変質粘土 | `japanese_hot_springs:altered_clay` | `#c7b48e` | 岩が変質した黄土色の粘土 |
| 鉄さび岩 | `japanese_hot_springs:rusty_rock` | `#a37555` | 鉄分で赤褐色に染まった岩。細いひび |

いずれも1ブロックの立方体で、当たり判定も1ブロック。接続面・向き・状態はない。

## ファイル

| ファイル | 内容 |
| --- | --- |
| `<名前>.model.json` | モデル（`tools/generate_valley_assets.py` で作る） |
| `<名前>.png`・`<名前>_1.png` | テクスチャ2枚（`tools/generate_textures.py` の `valley_ground`。端がつながる） |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-22 | 4種を追加。Ponder「地獄谷」を追加。実画面で確認 |
