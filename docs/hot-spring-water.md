# 温泉水

温泉水は、配管・タンク・浴槽の中だけにある流体です。ワールドに置く流体ブロックとバケツはありません（ワールドの流体ブロックは温度と成分を持てないため）。源泉の井戸頭からポンプで汲み上げます（[井戸](well.md)）。

## 流体

| ID | 表示名 | 腐食の分類（Kombinat） | 用途 |
| --- | --- | --- | --- |
| `create_hot_springs:hot_spring_water` | 温泉水 | なし | 酸性泉以外の温泉水 |
| `create_hot_springs:acidic_hot_spring_water` | 酸性の温泉水 | 酸 | pH 3未満の酸性泉 |

- どちらも密度1.0 kg/L、比熱4180 J/(kg·K)で、Kombinatへ登録しています（`FluidStates.registerThermal`。温度・圧力の情報がない温泉水は20 ℃・1気圧）。
- 腐食の分類は `FluidStates.registerTransport` で登録しています。酸性の温泉水はCreateの銅管・流体タンクを傷めるので、Kombinatのステンレス鋼管など酸に耐える配管とタンクで運びます。温泉水（酸性でないもの）は、85 ℃でもCreateの銅管で運べます。
- 浴槽の排水口から出た温泉水と水は、`create_hot_springs:treatment`（加水・加温の割合、汚れ・細菌・残留塩素、出たときの湯温）も持ちます（[湯の劣化と手入れ](bath-care.md#掲示)）。値が違うスタックはタンクの中で合流しません。
- 温泉水の温度・圧力はKombinatの `create_kombinat:temperature_k`・`pressure_pa` に持ちます。Kombinatの熱交換器やラジエーターで冷やすと、温度が下がり、源泉のデータはそのまま残ります。湯温は、浴槽へ注ぐ前にこうして整えます（[入浴と効能](bathing.md#湯温)）。
- 相変化の物性（沸点・蒸発熱）は登録していないので、Kombinatの中で温泉水は沸騰しません。源泉は最高98 ℃です（[源泉の分布](../DESIGN.md#sources)）。
- 色は水のテクスチャに薄い青（酸性は薄い緑）を重ねたものです。泉質ごとの色（硫黄泉の白濁など）は後の段階で付けます。

## 源泉のデータ（`create_hot_springs:spring`）

温泉水のスタックは、汲み上げた源泉の分析値をデータコンポーネントとして持ちます。

| 項目 | 内容 |
| --- | --- |
| `dimension`・`chunk_x`・`chunk_z` | 源泉のある次元とチャンク |
| `source_kelvin` | 井戸頭で湧き出たときの温度（K）。今の温度はKombinatの温度の方 |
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
| `hotSpringWaterTakesKombinatsThermalAndTransportProperties` | 標準の温度、熱容量（1000 mBで4180 J/K）、腐食の分類、銅管とステンレス鋼管で運べるか |
| `springDataKeepsTheAnalysisPrecisionAndSurvivesSavingAndTheNetwork` | 0.01単位の丸め、保存・通信で分析値が変わらないこと、同じ源泉のスタックが合流すること |
| `hotSpringWaterCoolsInAKombinatHeatExchangerAndKeepsItsSpring` | 85 ℃の温泉水8 mBを、Kombinatの熱交換器（長さ12）で20 ℃の水8 mBと熱交換すると、10 ℃以上冷えて出口に出て、源泉のデータが残ること |
| `kombinatsRadiatorTransferKeepsTheSpring` | Kombinatのラジエーターと同じ温度の移し方（`PhaseChange.transfer`）で温泉水を40 ℃にすると、源泉のデータが残ること |
