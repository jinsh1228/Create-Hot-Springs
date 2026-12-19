# Create: Hot Springs

Create: Kombinat（旧 Create: Refinery 'n' Reactors／RnR）のアドオンです。温泉を掘り当てて汲み上げ、湯温を整えて湯船に張り、入浴して効能を得られます。

Minecraft **1.21.1**、NeoForge、Java **21**。

> **開発開始段階です。** まだゲームで遊べるJARはありません。下の「主な機能」は[設計](DESIGN.md)で決めた予定の内容です。実装した版から順に[文書案内](#文書)へ現行仕様を移します。

## 依存MOD

- **必須（予定）**：Minecraft 1.21.1、NeoForge 21.1系、Create 6.0.10以上、Create: Kombinat（mod ID `create_kombinat`）。
- **Kombinatが必要とするMOD**：Create: Electro Energetics、Create Diesel Generators。Kombinatと一緒に入れてください。
- **任意（予定）**：JEI（レシピと泉質の表示）。

対応版の下限は実装時点の各MODの最新版に合わせ、上限は付けません（[開発規約](AGENTS.md)）。

| 目的 | 入口 |
| --- | --- |
| 設計方針・泉質・温度・衛生の仕組み | [DESIGN.md](DESIGN.md) |
| 開発の進め方・版の管理 | [AGENTS.md](AGENTS.md) |
| 今後の開発 | [ロードマップ](DESIGN.md#roadmap) |

## 主な機能（予定）

- **源泉を探す**。温泉が出るチャンクは、バイオームごとに出る確率が違います。火山のような山岳ほど高温で出やすく、海辺では塩化物泉、平野では単純温泉が多くなります。地熱探査計と地表の湯けむりで候補を絞ります。[源泉の分布](DESIGN.md#sources)
- **掘って汲み上げる**。岩盤まで縦穴を掘り、岩盤の上から地表までCreateの配管を垂直に積みます。その上に専用の井戸頭を置き、井戸頭からCreateのポンプで汲み上げます。汲みすぎると湯温と湧出量が下がります。[採取設備](DESIGN.md#well)
- **湯温を整える**。源泉の温度はチャンクごとに違います。Kombinatの温度の仕組みをそのまま使い、熱交換器・ラジエーター・加水で冷まし、熱交換器やブレイズバーナーで温めます。[温度の調整](DESIGN.md#temperature)
- **実在の泉質と効能**。環境省の鉱泉分析法指針の10泉質（単純温泉・塩化物泉・炭酸水素塩泉・硫酸塩泉・二酸化炭素泉・含鉄泉・酸性泉・含よう素泉・硫黄泉・放射能泉）を成分の値から判定し、泉質名も実際の命名規則で付けます。泉質ごとに独自の入浴効果があります。[泉質と効能](DESIGN.md#spring-types)
- **湯を保つ**。放っておくと湯は冷め、汚れて細菌が増え、やがて腐ります。換水・かけ流し・塩素消毒（Kombinatの次亜塩素酸ナトリウム溶液）・加熱で衛生を保ちます。加水・加温・循環・消毒の有無はゴーグルで「源泉かけ流し」などと表示します。[劣化と衛生](DESIGN.md#hygiene)

入浴の効果はゲーム上の表現です。実際の温泉の医学的な効果を示すものではありません。

## 文書

現行仕様は実装開始時に `docs/README.md` から機能別の文書へ分けます。それまでは[DESIGN.md](DESIGN.md)が仕様の正本です。

## ビルド（予定）

Kombinatのソース（[chemicreate-sub](https://github.com/Chemi-Create-Team/chemicreate-sub)）を隣の `../chemicreate-sub` に置き、複合ビルドで取り込みます。使用コミットは `gradle.properties` の `kombinat_ref` を正本にします。

```bash
./gradlew build
./gradlew runGameTestServer
```

開発時は [AGENTS.md](AGENTS.md) と [DESIGN.md](DESIGN.md) を読んでから始めます。
