# 温泉水

温泉水は、配管・タンク・浴槽で扱う流体です。バケツはなく、ワールドに置くこともできません（流体ブロックは温度と成分を持てないため）。源泉の井戸頭からポンプで汲み上げます（[井戸](well.md)）。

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
