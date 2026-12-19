# 変更履歴

## 0.1.0

P0（基盤）。まだ遊べる機能はありません。

- Create: Kombinat 0.63.0を隣の `../chemicreate-sub` から取り込む複合ビルドを作成しました。NeoForge 21.1.268、Create 6.0.10に対応します。
- 流体「温泉水」（`hot_spring_water`）と「酸性の温泉水」（`acidic_hot_spring_water`）を追加しました。配管・タンク専用で、流体ブロックとバケツはありません。Kombinatへ密度・比熱と腐食の分類（酸性の温泉水は酸）を登録したので、Kombinatの熱交換器で冷やせ、酸性の温泉水は酸に耐える配管が必要です。[温泉水](docs/hot-spring-water.md)
- 源泉の分析値（次元とチャンク、湧出温度、pH、成分19種）を持つデータコンポーネント `create_hot_springs:spring` を追加しました。
- GameTestを3件追加しました（Kombinatへの登録、分析値の保存と通信、熱交換器で冷えて分析値が残ること）。
