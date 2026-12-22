# 浴場の建材

リポジトリのルートで `python3 art/japanese_materials/generate.py`、`python3 art/bath_furnishings/generate.py` の順に実行します（Pillowが必要）。木・紙・瓦などの図柄と色は[和の建材と調度](../japanese_materials/README.md)と共通です。0.6.110で見た目を描き直しました。のれんは[noren](../noren/README.md)にあります。形状、色、16×16の図柄、レシピはこのスクリプトに定義しています。ここに確認用モデル（`models/`）、画像、一覧を、src/main/resources にゲーム用のモデル、ブロック状態、テクスチャ、レシピ、ドロップ、採掘タグ、翻訳を書き出します。

街の配置は `python3 tools/generate_town.py`、Ponder用の配置は `python3 tools/make_ponder_structures.py` で生成します。
