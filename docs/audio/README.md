# 温泉の水音と設備の効果音

試聴用に音を重ねたり、操作の間隔を短くしたりしています。ゲームでは位置や流量、操作のタイミングで聞こえ方が変わります。追加のリソースパックは不要です。

| 試聴（MP3） | 聞きどころ |
| --- | --- |
| [浴槽・18秒](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/bath.mp3) | 吐水口、縁を越える湯、着水のしぶき、バイブラの泡、打たせ湯 |
| [湯どいと滝・24秒](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/flow.mp3) | 0秒から流量の変化、14秒から落差の変化 |
| [水滴・18秒](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/drops-bath.mp3) | 湯面と床の違い、浴室の水音の中での聞こえ方。試聴用に反響を付けています。 |
| [サウナと庭・15秒](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/onsen.mp3) | ひしゃく、ロウリュ、熱波、7.2秒から湯もみ、10.7秒から鹿威し |
| [湯と蒸気・21秒](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/water-tools.mp3) | 噴気孔、6.6秒から川湯、10.6秒から井戸、13秒から蛇口、19.2秒から採水 |
| [設備と道具・19秒](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/tools.mp3) | 電気風呂と噴出口、5.2秒から蒸籠、7.8秒からロッカー・タオル・ゆず、13.7秒からへらと湯どい |

## 音が変わる条件

- 湯どいでは5 tick分の通過量を1 tick当たりに直し、少量・中量・大流量の3音を滑らかに混ぜます。傾斜があると勢いのある音が強まり、ふたがあると控えめになります。
- 滝は分岐数に応じた流量と落差、打たせ湯は注ぎ口を通った流量と落差で着水音が変わります。2 mB/tick以下の落水では滴る音が不規則に混ざります。
- 浴槽や湯どいから溢れる湯は、縁を流れる音と下の床で弾ける音が別々に鳴ります。流量を縁の箇所数で分けて音量に反映し、落差が大きいほど強い着地音になります。段差がほぼない床には着地音が付きません。
- 辺用・角用の吐水口は注ぎ口と着水点の両方で鳴ります。流量が増すと注ぎ口の音が強くなります。
- 排水口は排水時もオーバーフロー時も無音です。
- バイブラは湯に浸かった運転中の噴出口で泡の音が鳴ります。
- 上記の連続する水音は「ブロック」で音量を調整できます。16マス以内で、同じ種類の音を最大4か所から同時に鳴らします。例えば左右に滝があると、両方の方向から水音が聞こえます。片方が止まっても、もう片方の音はその場で続きます。
- 4 tickごとに距離と水の勢いから聞こえやすい場所を選びます。音量が近いときは再生中の音を優先し、入れ替わるときは古い音を4 tickかけて消します。音が重なるときは再生速度をわずかにずらし、全体の音量を抑えます。
- [天井の水滴](../bath.md#湿度と結露)は湯面に落ちたときは4種類、床に落ちたときは3種類から選びます。
- 熱波・湯もみ・井戸のハンドルにはそれぞれ2種類の音があり、操作ごとにどちらかが鳴ります。鹿威しは竹が傾くと水が流れ、8 tick後に竹が石を打ちます。
- 蛇口は押す音、流水、止まる音が別々です。5秒以内に閉めても、その蛇口の流水音が止まります。
- 洞窟の噴気孔は前兆の2秒と噴出の4秒で音が変わります。真上を塞ぐと音も止まります。地獄谷の間欠泉とは別の音です。
- 電気風呂は強さを切り替えてから3秒後に通電します。同じ蒸籠で同時に複数の食材が蒸し上がったときは、完成音が1回だけ鳴ります。

## Sound Physics Remastered

[Sound Physics Remastered](https://modrinth.com/mod/sound-physics-remastered) をクライアントに入れると、水滴や打たせ湯は着水点、バイブラは湯面、湯どいは勾配に合わせた位置から鳴ります。各設備の音はそれぞれの発生場所から鳴り、設備同士を隔てる壁の中へ音源が移動することはありません。反響や壁越しの減衰は同MODの設定に従います。導入は任意です。

連続音を再生中も移動や壁の変化に合わせて再計算するには、Sound Physics Remasteredの設定で `update_moving_sounds=true` を指定します。NeoForge 1.21.1版1.5.5では初期値はfalse、更新間隔は5 tickです。設定ファイルは `config/sound_physics_remastered/soundphysics.properties` です。

## 音源

OpenAI Sound で生成した音を編集し、44.1 kHz・モノラルの Ogg Vorbis で収録しています。[49個の音源](../../src/main/resources/assets/japanese_hot_springs/sounds)と[41件のサウンドイベント](../../src/main/resources/assets/japanese_hot_springs/sounds.json)が本体に含まれます。

旧版の試聴ファイル（water、in-game、spills、spills-game、drips、drip-floor）の[原音・加工内容と利用条件](legacy-credits.txt)を残しています。旧版用の `tools/generate_*_sounds.py` の出力先は `build/legacy-audio/` です。
