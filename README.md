# Create: Hot Springs

Create: Kombinat（旧 Create: Refinery 'n' Reactors／RnR）のアドオンです。温泉を掘り当てて汲み上げ、湯温を整えて湯船に張り、入浴して効能を得られます。

Minecraft **1.21.1**、NeoForge、Java **21**。

> **開発中（0.2.0）です。** 源泉を探して井戸を掘り、温泉水を汲み上げて泉質を分析するところ（P1）まで遊べます。浴槽・入浴の効能・湯の劣化と衛生はまだありません（P2・P3）。実装済みの内容は[文書案内](docs/README.md)、予定の内容は[設計](DESIGN.md)にあります。

![井戸頭の横にメカニカルポンプと流体タンクをつないで温泉を汲み上げている](docs/images/wellhead-overview.png)

## 依存MOD

- **必須**：Minecraft 1.21.1、NeoForge 21.1.268以上、Create 6.0.10以上、Create: Kombinat 0.63.0以上（mod ID `create_kombinat`）。
- **Kombinatが必要とするMOD**：Create: Electro Energetics、Create Diesel Generators。Kombinatと一緒に入れてください。
- **任意（予定）**：JEI（レシピと泉質の表示）。

言語は日本語と英語です。

対応版の下限は実装時点の各MODの最新版に合わせ、上限は付けません（[開発規約](AGENTS.md)）。

| 目的 | 入口 |
| --- | --- |
| 実装済みの機能・数値 | [文書案内](docs/README.md) |
| 設計方針・泉質・温度・衛生の仕組み | [DESIGN.md](DESIGN.md) |
| 変更された機能 | [変更履歴](CHANGELOG.md) |
| 開発の進め方・版の管理 | [AGENTS.md](AGENTS.md) |
| 今後の開発 | [ロードマップ](DESIGN.md#roadmap) |

## 主な機能

- **源泉を探す**（0.2.0）。温泉が出るチャンクは、バイオームごとに出る確率が違います。火山のような山岳ほど高温で出やすく、海辺では塩化物泉、平野では単純温泉が多くなります。地熱探査計と地表の湯けむりで候補を絞ります。[源泉と泉質](docs/springs.md)・[探査と分析](docs/survey.md)
- **掘って汲み上げる**（0.2.0）。岩盤まで縦穴を掘り、岩盤の上から地表までCreateの配管を垂直に積みます。その上に専用の井戸頭を置き、井戸頭からCreateのポンプで汲み上げます。汲みすぎると湯温と湧出量が下がります。[井戸](docs/well.md)
- **湯温を整える**（温泉水は0.1.0からKombinatの熱交換器で冷やせます）。源泉の温度はチャンクごとに違います。Kombinatの温度の仕組みをそのまま使い、熱交換器・ラジエーター・加水で冷まし、熱交換器やブレイズバーナーで温めます。[温度の調整](DESIGN.md#temperature)
- **実在の泉質と効能**。環境省の鉱泉分析法指針の10泉質（単純温泉・塩化物泉・炭酸水素塩泉・硫酸塩泉・二酸化炭素泉・含鉄泉・酸性泉・含よう素泉・硫黄泉・放射能泉）を成分の値から判定し、泉質名も実際の命名規則で付けます（0.2.0、温泉分析書）。泉質ごとの入浴効果はP2で入ります。[泉質と効能](DESIGN.md#spring-types)
- **湯を保つ**（予定）。放っておくと湯は冷め、汚れて細菌が増え、やがて腐ります。換水・かけ流し・塩素消毒（Kombinatの次亜塩素酸ナトリウム溶液）・加熱で衛生を保ちます。加水・加温・循環・消毒の有無はゴーグルで「源泉かけ流し」などと表示します。[劣化と衛生](DESIGN.md#hygiene)

入浴の効果はゲーム上の表現です。実際の温泉の医学的な効果を示すものではありません。

## ビルド

Kombinatのソース（[chemicreate-sub](https://github.com/Chemi-Create-Team/chemicreate-sub)）を隣の `../chemicreate-sub` に置き、複合ビルドで取り込みます。使用コミットは `gradle.properties` の `kombinat_ref` を正本にします。

```bash
./gradlew build
./gradlew runGameTestServer
```

ビルドするとKombinatも同時にビルドされます。開発時は [AGENTS.md](AGENTS.md) と [DESIGN.md](DESIGN.md) を読んでから始めます。
