# 温泉MOD専用の空間音響

[水音の設定と試聴](README.md#spatial-audio)・[設計方針](../../DESIGN.md#onsen-audio)

## 対象と再生の順序

[SpringAudio](../../src/main/java/net/createhotsprings/client/SpringAudio.java) が、再生するイベントの名前空間が `japanese_hot_springs` の位置付き効果音だけを選ぶ。相対音、音楽、レコード、Ponderの画面、実際のクライアントワールドがない状態を除く。本MODが付ける普通の滝の音は対象。`minecraft:*` は本MODから鳴らした音でも対象外。設定 `audio.acoustics` の既定値は `true`。Sound Physics Remasteredが読み込まれていれば内蔵処理を休止する。

```text
Minecraftの音源と音量設定
  └ 発音点から耳までの経路
       ├ 直接音 → 音量と高域の減衰 ────────────────────┐
       └ 反射音 → 同じ遮蔽と音の種類による調整 → 部屋の残響 ┴ 出力
```

- [WaterfallSounds](../../src/main/java/net/createhotsprings/client/WaterfallSounds.java) は自然の滝を最大5か所、[WaterAudio](../../src/main/java/net/createhotsprings/client/WaterAudio.java) は設備の音を種類ごとに最大4か所選ぶ。聞こえやすさの順位には遮蔽を入れ、合計音量の制限には遮蔽前の値を使う。壁の裏の音が弱まっても別の滝を増幅しない。
- 連続音では [FallAcoustics.carry](../../src/main/java/net/createhotsprings/flow/FallAcoustics.java) が距離減衰を一度だけ計算する。発音点は設備の識別に使うブロックの中心に丸めない。蛇口の下、噴気孔の上、鹿威しや蒸籠などの上面で鳴る音は、設備自身に遮られないよう発音位置を補正する。
- 同じ地点の音は経路を共有する。[LoopSound](../../src/main/java/net/createhotsprings/client/LoopSound.java) の共有再生速度と [WaterLoopOffsets](../../src/main/java/net/createhotsprings/client/WaterLoopOffsets.java) の開始位置分散を保つ。反射音用のループを複製せず、壁や部屋が変わっても鳴らし直さない。

## 壁と開口部

[AcousticTrace](../../src/main/java/net/createhotsprings/flow/AcousticTrace.java) が発音点とカメラ位置を結ぶ直線をブロックの境界ごとにたどる。読み込み済みのチャンクを使い、地形が分からない場合は打ち切る。衝突形状を直方体に分け、その中を通過する長さを足す。のれんは輪郭の形、水は水面の高さを使う。ガラスや開いた扉も、線が実際に当たる部分だけを数える。

| 材質 | 表面の損失（dB） | 厚み1ブロック当たりの損失（dB） | 高域の係数（dB） | 反射の重み |
| --- | ---: | ---: | ---: | ---: |
| 石・タイルなど | 4 | 10 | 18 | 0.91 |
| 木 | 3 | 5 | 11 | 0.48 |
| ガラス | 4 | 3 | 10 | 0.86 |
| 羊毛 | 2 | 6 | 24 | 0.12 |
| のれん | 1 | 1 | 5 | 0.22 |
| 水 | 0 | 0.6 | 2 | 0.55 |
| 草・砂利・砂・雪 | 3 | 8 | 15 | 0.35 |

ゲーム用の係数であり、実物の測定値ではない。全帯域の損失は交差したブロックごとに「表面＋厚み×損失」、高域の追加損失は「（厚み＋0.35）×係数」（水だけ厚み×係数）を加える。各合計を最大72 dBで振幅倍率に直す。滝の低い轟きには高域の減衰量を半分だけ適用する。変化時は毎tick差の42%ずつ近づける。

- 幅のある滝が遮られたら、別の実在する水柱からの経路も調べ、強さの二乗を使って混ぜる。
- 32ブロック以内で固体に遮られたときは、障害物の近くを通る折れ線を最大8通り、複数tickに分けて探す。両区間が通る場合だけ、余分な距離と曲がり方で弱めた音を候補にする。直接音と回り込む音のうち強い方を採用し、定位は元の音源に保つ。複数の角を曲がる経路や別室固有の残響は計算しない。

## 部屋の響き

[SpringRoom](../../src/main/java/net/createhotsprings/client/SpringRoom.java) が聞き手の周囲を水平・斜め上・斜め下の各8方向、最大32ブロックまで調べる。壁がある方向の割合と横の開け方で閉鎖度を決める。近い面までの距離で初期反射の遅れ（4〜60 ms）、壁までの平均距離と反射の重みで残響時間（最大3秒）と高域の残り方を決める。屋外では残響への送りが0になることがある。

水滴と鹿威しは0.9、連続する水音は0.32、その他は0.58を音源ごとの送りの倍率とする。壁越しでは残響にも同じ音量・高域の減衰を掛ける。部屋の響きは共有し、16 tickかけて切り替える。

## 再生処理と負荷の上限

- [SoundEngineMixin](../../src/main/java/net/createhotsprings/mixin/SoundEngineMixin.java) がチャンネルの音量と位置の初期化後、バッファの再生前に初回の調整を予約する。ワールドを読むのはクライアントのゲームスレッドだけ。再生ハンドルごとに数値を渡し、解放済みのチャンネルへの更新は破棄される。
- [SpringEffects](../../src/main/java/net/createhotsprings/client/SpringEffects.java) が音声スレッドでOpenAL EFXのローパスと残響を扱う。送りが2つあれば新旧の残響を混ぜ、1つなら音量を絞ってから切り替える。残響の確保に失敗すれば直接音だけ、フィルターも使えなければチャンネルのゲーム音量に遮蔽倍率だけを掛ける。出力機器の変更や全停止時は元の環境を破棄する前に解放し、次の再生時に利用可否を調べ直す。[OpenAL Softの使用例](https://github.com/kcat/openal-soft/blob/master/examples/alreverb.c)と[LWJGLのEFX定義](https://javadoc.lwjgl.org/org/lwjgl/openal/EXTEfx.html)を参照。
- 1 tickの上限は全体で24本・1,024セル。部屋は最大4本ずつ更新し、通常の直接音の調査では単発音用に4本・80セルを目安に残す。余力を回り込みに使う。発音を計算待ちにしない。経路不明のまま20 tickを超えた場合は遮蔽を解除する。
- 通過したチャンクセクションを覚え、ブロック変更・チャンク読み込み・解放で該当する結果を無効にする。耳が0.2ブロック以上動いた場合は近くの音を最短2 tick、32ブロックより遠くは最短10 tickで再調査する。部屋は1ブロックを超えて動いたら調べ直す。32ブロックを超える瞬間移動とワールド切替では前の空間を破棄する。専用サーバーの処理、通信、ワールドの保存項目は増えない。

## 確認方法

[空間音響の検査](../shots/spring-audio.json)で左右の滝のうち片側だけを遮り、開口部を作る。鹿威しは屋外、檜の部屋、モザイクタイルの部屋、広い石室で鳴らす。[水音の検査](../shots/water-audio.json)では位置、再生速度、開始回数を調べる。実行手順は[実機撮影](../screenshots.md)を参照。
