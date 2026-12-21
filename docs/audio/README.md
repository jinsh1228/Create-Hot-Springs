# 温泉の水音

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
- 滝は分岐数に応じた流量と落差、打たせ湯は注ぎ口を通った流量と落差で着水音が変わります。溢れた湯にも小さな落水音が付きます。2 mB/tick以下の落水では滴る音が不規則に混ざります。
- バイブラは湯に浸かった運転中の噴出口で泡の音が鳴ります。
- 音量設定は「ブロック」です。16マス以内で音の種類ごとに聞こえやすい位置を4 tickごとに選び、位置と音量を徐々に変えます。同じ録音を重ねず、連続音は合計6本までです。

## 音源と利用条件

[Stream Sounds](https://opengameart.org/content/stream-sounds) by kurt（[CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)）。録音から使う部分を選び、モノラル化、サンプルレート変換、帯域調整、ループ加工を行い、しぶき・泡などの合成音を重ねています。加工した連続音と試聴音源は同じCC BY 3.0で配布します。水滴4種は独自合成です。[各ファイルの対応と原音](../../src/main/resources/WATER-SOUNDS.txt)

原音のZIPを取得し、NumPy、SciPy、Ogg VorbisとMP3に対応したlibsndfileを用意すると、リポジトリ直下で次のコマンドからゲーム用音源と29秒の試聴用MP3を生成できます。

```sh
python3 tools/generate_flow_sounds.py /path/to/stream-waterfall.zip
```
