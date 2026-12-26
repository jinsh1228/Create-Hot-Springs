# 売店の店主の衣装

`python3 art/shopkeeper/generate.py` で `shopkeeper.png` と、ゲーム用の `textures/entity/villager/profession/shopkeeper.png` を書き出します。ゾンビ村人用の `shopkeeper_zombie.png` と `textures/entity/zombie_villager/profession/shopkeeper.png` も同時に書き出します。胴の配置は村人と同じで、腕は村人の8画素より長い12画素なので、袖だけを描き直しています。番頭（`art/banto/`）も同じ作りで、衣装は同じ配置です。紅色の法被に生成りの前掛けとポケットを付けています。64×64の村人用テクスチャです。状態：完成。職業ブロックの売り台は `art/bath_furnishings/generate.py` にあります。
