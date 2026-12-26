# 温泉水

温泉水は、配管・タンク・浴槽で扱う流体です。湯船や温泉の川から[バケツで汲んで](#bucket)運べます。まとまった量は、源泉の井戸頭からポンプで汲み上げます（[井戸](well.md)）。流体ブロックは温度と成分を持てないため、ワールドに置くことはできません。

自然の[温泉の川](hot-rivers.md)だけは、流れない専用のブロック（`japanese_hot_springs:hot_stream`）で表し、区間ごとの湯温と成分をチャンクに保存します。

## 流体

| ID | 表示名 | 用途 |
| --- | --- | --- |
| `japanese_hot_springs:hot_spring_water` | 温泉水 | 酸性泉以外の温泉水 |
| `japanese_hot_springs:acidic_hot_spring_water` | 酸性の温泉水 | pH 3未満の酸性泉 |

- どちらもCreateの配管・タンクで扱えます。このMODでは配管の腐食を計算しません。
- 現在の湯温は `japanese_hot_springs:temperature_k` に保存し、通信でも同期します。値がないときは源泉の泉温、普通の水は25 ℃です。
- 浴槽の排水口から出た温泉水と水は、`japanese_hot_springs:treatment`（加水・加温の割合、汚れ・細菌・残留塩素、出たときの湯温）も持ちます（[湯の劣化と手入れ](bath-care.md#掲示)）。値が違うスタックはタンクの中で合流しません。
- 浴槽では水量で重み付けして混ぜます。65 ℃の湯250 mBと25 ℃の水750 mBなら35 ℃です。加水では成分も薄まります。薄めずに冷ますには湯畑を使います。
- 冷鉱泉は[追い焚き](bath-care.md#熱のやり取り)で温めます。Createのパイプやタンクの中では、長さや時間にかかわらず湯温は下がりません。冷めるのは、[パイプの先](extras.md#パイプの先から落ちる湯create導入時)や吐水口から落ちる間だけです。
- 色は水のテクスチャに薄い青（酸性は薄い緑）を重ねたものです。泉質ごとの色（硫黄泉の白濁など）は後の段階で付けます。

<a id="bucket"></a>

## バケツで運ぶ

![温泉水入りバケツを手に持ち、湯船を見ている](images/hot-spring-bucket.png)

*湯船から汲んだ温泉水入りバケツ。*

空のバケツを湯に使うと、**温泉水入りバケツ**（`japanese_hot_springs:hot_spring_water_bucket`、1個までしか重ならない）になります。1杯は1000 mBです。湯温・成分のほか、加水や加温の割合、汚れ・細菌・残留塩素・湯の花の濁りも汲んだときのまま持ち、時間がたっても冷めません。アイテムの説明に泉質と湯温が出ます。

| 汲む所 | 動作 |
| --- | --- |
| 浴槽 | 湯面か湯口に使う。湯が1000 mB減り、湯の記録では排水に数える。1000 mBに足りないと汲めない。温泉水を含まない湯船からは、ふつうの水入りバケツになる |
| 野湯・温泉湖・洞窟の温泉・温泉街の湯船 | 浴槽と同じ。湧出口のある湯船では、減った分がすぐに湧いて戻る |
| [温泉の川](hot-rivers.md) | その区間の湯温と成分の湯を汲む。川は減らない。川から流れ出た浅い湯は汲めない |
| [川湯](kawayu.md) | 湯船の湯を汲む。スニークしながら使うと、水ブロックを汲み取る（中身はただの水）。温泉がまだ湧いて混ざっていない湯船と、湯が1000 mBに足りない湯船も、ただの水になる |
| [山肌の湧き水](springs.md#山肌の湧き水) | 湧き水か、流れ落ちる水に使う。涸れない |
| Createのタンクなど | バケツで流体を出し入れできる装置なら、汲むことも空けることもできる。1000 mB単位 |

井戸頭と湯どいからは直接汲めません。下に浴槽を置いて湯を受けてください。

| 温泉水入りバケツを使う所 | 動作 |
| --- | --- |
| 湯口・湯面 | 1000 mB注ぐ。入りきらない分は縁から溢れる |
| 湯どい | 1000 mB注ぐ。空きが足りないと注げない |
| ほかの場所 | 注げる所を知らせるだけで、湯は減らない。スニークしながら使うと湯を捨てる |

空になるとバケツが戻ります。浴槽から汲んだ湯は排水口から出した湯と同じ扱いなので、ほかの浴槽へ注ぐと[掲示](bath-care.md#掲示)の「循環」に数えます。

![バケツで湯船の湯を汲むPonderの場面](images/ponder-hot-spring-bucket.png)

*Ponder「湯をバケツで運ぶ」。温泉水入りバケツと湯口から開けます。*

## 川湯の見た目

川湯の湯船だけは、見た目の水にバニラの水ブロックを使います（[川湯](kawayu.md#囲う)）。

## 源泉のデータ（`japanese_hot_springs:spring`）

温泉水のスタックは、汲み上げた源泉の分析値をデータコンポーネントとして持ちます。

| 項目 | 内容 |
| --- | --- |
| `dimension`・`chunk_x`・`chunk_z` | 源泉のある次元とチャンク |
| `source_kelvin` | 井戸頭で湧き出たときの温度（K）。今の温度は temperature_k |
| `ph` | 湧出時のpH（0〜14） |
| `constituents` | 成分ごとの量。温泉水1 kgあたりのmg（ラドンだけBq） |

成分の名前（`constituents` のキー）：

| 区分 | キー |
| --- | --- |
| 陽イオン | `sodium`（Na⁺）、`potassium`（K⁺）、`calcium`（Ca²⁺）、`magnesium`（Mg²⁺）、`ferrous`（Fe²⁺）、`ferric`（Fe³⁺）、`aluminium`（Al³⁺）、`hydrogen`（H⁺） |
| 陰イオン | `chloride`（Cl⁻）、`hydrogen_carbonate`（HCO₃⁻）、`sulfate`（SO₄²⁻）、`iodide`（I⁻）、`hydrosulfide`（HS⁻）、`thiosulfate`（S₂O₃²⁻） |
| 非解離成分 | `metasilicic_acid`（H₂SiO₃）、`metaboric_acid`（HBO₂） |
| 溶存ガス | `carbon_dioxide`（遊離CO₂）、`hydrogen_sulfide`（遊離H₂S） |
| 放射性 | `radon`（Rn、Bq/kg） |

- 温度・pH・成分の量は、分析書と同じ0.01単位に丸めて持ちます。0の成分は載せません。そのため、同じ源泉・同じ温度の温泉水は必ず同じスタックになり、Createのタンクで合流します。違う源泉の温泉水は合流しません。
- 各イオンのモル質量と電荷も持ち、泉質名の判定（ミリバル比）に使います（[源泉と泉質](springs.md#泉質の判定と命名)）。

## 確認

GameTest `HotSpringWaterGameTests`（`./gradlew runGameTestServer`）で次を確かめています。

| テスト | 確かめること |
| --- | --- |
| `mixedWaterKeepsSourceAnalysis` | 加水後の湯温と元の源泉分析値 |
| `springDataKeepsTheAnalysisPrecisionAndSurvivesSavingAndTheNetwork` | 0.01単位の丸め、保存・通信で分析値が変わらないこと、同じ源泉のスタックが合流すること |

GameTest `HotSpringBucketGameTests` で、バケツについて次を確かめています。

| テスト | 確かめること |
| --- | --- |
| `aBucketCarriesBathWaterAndPoursItBack` | 湯面と湯口で汲む・注ぐ。湯温・成分・汚れ・加水の割合と物量の保存、1000 mB未満では汲めないこと、ただの水の湯船 |
| `theWaterIsThrownAwayOnlyOnPurpose` | スニークしたときだけ捨て、ワールドに水を置かないこと |
| `tanksFillAndEmptyTheBucket` | タンクとの出し入れで湯が増減しないこと、源泉のない湯は入らないこと |
| `aHotRiverFillsBucketsButWhatRanOutOfItDoesNot` | 川の湯温と成分、川が減らないこと、流れ出た湯は汲めないこと |
| `aBucketIsFilledAtAColdSpringAndPouredIntoAFlume` | 冷鉱泉の湧き水から汲み、湯どいへ全量を注ぐこと |
| `aRiverPoolGivesItsOwnWaterUnlessSneaking` | 川湯では湯船の湯を汲み、スニーク時は水ブロックを汲むこと |
