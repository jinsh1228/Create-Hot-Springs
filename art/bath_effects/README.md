# 入浴の効果のアイコン

入浴と飲泉で付く効果のアイコンです（[入浴と効能](../../docs/bathing.md)）。18×18の透過PNGで、`textures/mob_effect/` に置きます。

| ファイル | 効果 | 表すもの | 効果の色 |
| --- | --- | --- | --- |
| `afterglow.png` | 湯上がり（`japanese_hot_springs:afterglow`） | 温かいタオル | `#F2B06B` |
| `warmth.png` | 保温（`japanese_hot_springs:warmth`） | 炎 | `#E86A3A` |
| `refreshed.png` | 清涼（`japanese_hot_springs:refreshed`） | しずく | `#7CD6E0` |
| `overheated.png` | のぼせ（`japanese_hot_springs:overheated`） | 温度計 | `#D84A6A` |
| `lightness.png` | 軽快（`japanese_hot_springs:lightness`。[付く場面](../../docs/bathing.md#効果の一覧)） | 羽 | `#B8E07A` |
| `totonou.png` | ととのい（`japanese_hot_springs:totonou`。[サウナ](../../docs/sauna.md#ととのい効果)） | 静かな水の輪 | `#96E2EC` |
| `wet.png` | 濡れ（`japanese_hot_springs:wet`。[濡れと風邪](../../docs/bathing.md#湯上がりの濡れと風邪)） | 水のしずく | `#60AAE0` |
| `chill.png` | 風邪（`japanese_hot_springs:chill`） | 雪の結晶 | `#96C8EB` |
| `sweaty.png` | 汗だく（`japanese_hot_springs:sweaty`。[汗とかけ湯](../../docs/sauna.md#汗とかけ湯)） | 赤らんだ顔と汗のしずく | `#F29A7E` |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-19 | 仮アイコンを `tools/generate_textures.py` で作り、0.3.0で組込み。実画面で確認（`docs/images/bath-afterglow.png`） |
| 2026-12-20 | 軽快の仮アイコンを作り、0.5.0で組込み |
| 2026-12-21 | ととのいのアイコンを作り、0.6.93で組込み |
| 2026-12-24 | 0.6.167で「ほぐれ」を軽快に、「ひんやり」を清涼にまとめ、2つのアイコンを廃止 |
| 2026-12-22 | 濡れ・風邪のアイコンを作り、組込み |
| 2026-12-24 | 汗だくのアイコンを作り、0.6.172で組込み |
