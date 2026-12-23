# 温泉の水音

[実録音版の溢れ・着水・吐水口を聴く（MP3・20秒）](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/spills.mp3)

[3音が同時に鳴るゲーム内録音（ステレオMP3・8秒）](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/spills-game.mp3)

20秒版は各6秒、間に1秒の無音があります。冒頭は縁を越える湯、7秒から着地のしぶき、14秒から吐水口です。

[新しい水滴4種を聴く（MP3・4秒）](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/drips.mp3)

[天井の水滴が床に落ちる音3種を聴く（MP3）](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/drip-floor.mp3)

[水音を試聴する（MP3・29秒）](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/water.mp3)

- 0〜10秒　湯どいを流れる湯。流量を0.25、4、16 mB/tickの順に増やしています。
- 10〜15秒　滝の水が落ちる音
- 15〜20秒　打たせ湯のしぶき
- 20〜25秒　バイブラの泡
- 25〜29秒　4種類の水滴

試聴用に各音を並べ、音量を調整しています。ゲーム内では距離や落差も影響します。

[実ゲームでの録音（ステレオMP3・9秒）](https://raw.githubusercontent.com/jinsh1228/Japanese-Hot-Springs/main/docs/audio/in-game.mp3) は、湯どいから打たせ湯に湯を送り、浴槽の床でバイブラを運転したときの音です。Minecraftの出力を切り出し、音量を上げて両端にフェードをかけています。

## 音が変わる条件

- 湯どいでは5 tick分の通過量を1 tick当たりに直し、少量・中量・大流量の3音を滑らかに混ぜます。傾斜があると勢いのある音が強まり、ふたがあると控えめになります。
- 滝は分岐数に応じた流量と落差、打たせ湯は注ぎ口を通った流量と落差で着水音が変わります。2 mB/tick以下の落水では滴る音が不規則に混ざります。
- 浴槽や湯どいから溢れる湯は、縁を流れる音と下の床で弾ける音が別々に鳴ります。流量を縁の箇所数で分けて音量に反映し、落差が大きいほど強い着地音になります。段差がほぼない床には着地音が付きません。
- 辺用・角用の吐水口は注ぎ口と着水点の両方で鳴ります。流量が増すと注ぎ口の音が強くなります。
- 排水口は排水時もオーバーフロー時も無音です。
- バイブラは湯に浸かった運転中の噴出口で泡の音が鳴ります。
- 音量設定は「ブロック」です。16マス以内で音の種類ごとに聞こえやすい位置を4 tickごとに選び、音量を徐々に変えます。同じ録音を重ねず、連続音は合計9本までです。

- [天井の水滴](../bath.md#湿度と結露)は、湯に落ちると従来の水滴の音、床に落ちると低く短い音が鳴ります。

## Sound Physics Remastered

[Sound Physics Remastered](https://modrinth.com/mod/sound-physics-remastered) をクライアントに入れると、水滴や打たせ湯は着水点、バイブラは湯面、湯どいは勾配に合わせた位置から鳴ります。複数の設備の間で音の位置を切り替えるときも、間の壁の中に音源が移動しないようにしています。反響や壁越しの減衰は同MODの設定に従います。導入は任意です。

連続音を再生中も移動や壁の変化に合わせて再計算するには、Sound Physics Remasteredの設定で `update_moving_sounds=true` を指定します。NeoForge 1.21.1版1.5.5では初期値はfalse、更新間隔は5 tickです。設定ファイルは `config/sound_physics_remastered/soundphysics.properties` です。

## 音源と利用条件

溢れる湯、着地、吐水口の3種には、それぞれ異なる水流の録音を使いました。気泡などの合成音を加えず、原音の再生速度を保っています。流量と落差に応じて音量が変化します。

[Stream Sounds](https://opengameart.org/content/stream-sounds) by kurt（[CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)）。録音から使う部分を選び、モノラル化、サンプルレート変換、帯域調整、ループ加工を行いました。従来の湯どい、滝、打たせ湯、バイブラにはしぶき・泡などの合成音も重ねています。加工した連続音と試聴音源は同じCC BY 3.0で配布します。水滴4種はIndependent.nuの [Dripping Water Loop](https://opengameart.org/content/dripping-water-loop)（CC0）から別々の滴りを切り出し、低い環境音と音量を調整しました。天井の水滴が床に落ちる音3種は録音を使わず、`tools/generate_drip_sounds.py` で合成しました（CC0）。[各ファイルの対応と原音](../../src/main/resources/WATER-SOUNDS.txt)

上記の2ページからstream-waterfall.zipとatmosbasement.mp3_.flacを取得し、NumPy、SciPy、Ogg VorbisとMP3に対応したlibsndfileを用意すると、リポジトリ直下で次のコマンドからゲーム用音源と3本の試聴用MP3を生成できます。

```sh
python3 tools/generate_flow_sounds.py /path/to/stream-waterfall.zip /path/to/atmosbasement.mp3_.flac
python3 -B tools/generate_spill_sounds.py /path/to/stream-waterfall.zip
```

8秒版はCreate導入時のMinecraftの音声出力を録音し、音量をそろえて両端に短いフェードをかけたものです。使用音源は上記のkurt作「Stream Sounds」で、録音もCC BY 3.0で配布します。
