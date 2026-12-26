# Japanese Hot Springs 開発規約

Japanese Hot Springs（CHS）はNeoForge単体で動く温泉MODです。Createは任意連携です。機能の変更前に本書と[DESIGN.md](DESIGN.md)を読みます。

本書の構成は Create: Frontier Science（CFS）の `AGENTS.md` に合わせています。

## 正本と作業範囲

| 項目 | 正本・方針 |
| --- | --- |
| 設計・仕様 | [DESIGN.md](DESIGN.md)。実装を始めたら、実装済みの操作・数値は `docs/README.md` から機能別の文書へ移し、DESIGN.md には方針と未実装の計画を残す |
| 今後の計画 | [DESIGN.mdのロードマップ](DESIGN.md#roadmap)。規模が大きくなったら `ROADMAP.md` へ分ける |
| 履歴・引き継ぎ | `CHANGELOG.md`（最初の機能追加で作成）、`docs/archive/`。当時の未実装・旧数値を現行仕様と混同しない |
| ID・版 | `gradle.properties` と `CreateHotSprings.MOD_ID`。mod ID `japanese_hot_springs`、Java `net.createhotsprings`、作者 jin、ライセンスMIT（MOD IDは0.6.135で変更）。[版の管理](#版の管理) |
| 登録・整形 | `registry/HS*`。通常の整形、1文1行、波括弧を省略しない。親の詰めた書き方へ合わせない |
| 生成物 | GameTestの構造（`data/japanese_hot_springs/structure/*.nbt`）は `tools/make_test_structure.py`、Ponderの構造（`assets/japanese_hot_springs/ponder/*.nbt`）は `tools/make_ponder_structures.py`、温泉街の建物（`data/japanese_hot_springs/structure/town/*.nbt`）は `tools/generate_town.py`、湯どいの支持台のモデルは `tools/generate_flume_support.py`、サウナストーブ・サウナベンチ・ひしゃく・サウナ温度計・外気浴の椅子のモデルは `tools/generate_sauna_models.py`、洞窟の温泉のブロック3種のモデル・ドロップは `tools/generate_cave_assets.py`、地獄谷の地面4種のモデル・ドロップは `tools/generate_valley_assets.py`、井戸頭・井戸のハンドルのモデルは `tools/generate_well_models.py`、テクスチャ（`textures/**/*.png` と `art/*/` の写し）は `tools/generate_textures.py`、素材ごとのざらつきの種類と強さは `tools/roughness.py`（各生成スクリプトが使う。新しいブロックのテクスチャもここへ加える）、和の建材・浴場の建材のモデル・図柄・レシピ・ドロップ・タグ・名前は `art/japanese_materials/generate.py` と `art/bath_furnishings/generate.py`、のれんは `art/noren/generate.py`（浴場の建材の後に実行）、蒸籠と蒸した食べ物は `art/food_steamer/generate.py`（この順に実行）、クリエイティブタブの帯は `art/creative_banners/generate.py`、村人とゾンビ村人の衣装は `art/banto/generate.py`・`art/shopkeeper/generate.py`、吐水口・岩の湯口は `art/bath_outlet/generate.py`、埋め込み配管は `art/embedded_pipe/generate.py`、湯もみ板・座り湯・電気風呂・ジェットバス・岩盤浴は `art/bath_attractions/generate.py`（和の建材の後に実行）、冷鉱泉の湧き水は `art/cold_spring/generate.py`、ミネラルウォーターは `art/mineral_water/generate.py`、温泉水入りバケツは `art/hot_spring_water_bucket/generate.py`、四ツ矢サイダーと「爽快」は `art/yotsuya_cider/generate.py`、Maiji フルーツ・コーヒーは `art/maiji_drinks/generate.py`、タオルは `art/towel/generate.py`、浴衣は `art/yukata/generate.py`、下駄は `art/geta/generate.py`、湯桶と置いたひしゃくは `art/yuoke/generate.py`、溢れる湯のテクスチャ（`overflow_*.png`）は `tools/generate_overflow.py`、析出の模様（`mineral_*.png`）は `tools/generate_mineral_masks.py`、高い滝の塊・水滴・霧（`fall_*.png`）は `tools/generate_falls.py`、影MOD用の湯気（`textures/effect/vapour.png`）は `tools/generate_vapour.py`、湯の花ブロックと塊（5種）のモデル・ドロップは `tools/generate_yunohana_assets.py`（模様は `tools/yunohana_crust.py`）、窓の曇り・天井の水滴の波紋・濡れた身体のテクスチャは `tools/generate_dew.py`、天井の水滴が床に落ちる音は `tools/generate_drip_sounds.py`、大きな滝の轟き（`sounds/waterfall_roar.ogg`）は `tools/generate_roar_sound.py`、川湯のブロック・進捗・生成のJSONは `tools/generate_kawayu_assets.py`、文書の画像は `docs/shots/*.json` と `tools/doc_shots.py` が正本。言語ファイルは今は `assets/japanese_hot_springs/lang/*.json` を直接編集し、ブロック・アイテムが増えたら `tools/generate_assets.py` と `tools/lang.py` を作って正本を移す。生成済みのリソースを手で直さない |

ユーザーの継続指定（CFSと同じ運用）により、必要な確認後にコミットし、**特に理由がない限り `main` へプッシュします**（理由があって別ブランチにする場合は、その理由を明記する。作業ブランチで作業した場合も、`origin/main` を取り込んでから `main` へ反映する）。毎回の確認やPR作成は不要です。プッシュ前にリモート更新を確認し、強制プッシュしません。大きな仕様変更はユーザーへ確認します。計画・文書整理だけの依頼でゲームの機能を追加しません。

**全MOD共通（ユーザー指定、2026-12）：作業完了後は、特に指示がない限りビルドをしてGitHubへプッシュする。**

**全MOD共通（ユーザー指定、2026-12-22）：可能な限り最適化した状態でプッシュする。**機能・見た目・計算結果を保ったまま、次の無駄を残しません。

- 毎tick・毎フレームに、変わっていない値を計算し直さない。ブロックの探索・当たり判定の形・描画の頂点は、覚えておいて使い回す。覚えた値は、元が変わったら必ず捨てる。
- クライアントへは、見えるものが変わったときだけ送る。大きくて変わらないデータ（浴槽の形など）は、チャンクの送信時と変わったときだけに含める。
- ワールド生成では、安い判定（シードの乱数など）で先に候補を落とし、標高やバイオームの計算は残った候補だけにする。
- 重い所は推測せず、JFRや `tick sprint` で測ってから直す。省いた計算が元の計算と同じ結果になることは、GameTest（`ShortcutGameTests` など）で確かめる。
- 軽くするために、機能を減らしたり簡略化したりしない。テストと撮影だけに使うクラスは、配布JARに入れない（`build.gradle` の `jar`）。

**全MOD共通（ユーザー指定、2026-12）：依存Mod（CMSなど）は作業時点の最新版に合わせてビルドし、依存範囲はその版以上・上限なしにする。**

**不具合の修正（ユーザー指定、2026-12-22）：作業中に不具合を見つけたら、受けた指示に直接関係のないものでも、許可を待たずに積極的に修正する。**直した内容は `CHANGELOG.md` に書き、完了の報告で伝えます。

**全MOD共通（ユーザー指定、2026-12）：表示や描画が変わる変更（画面・GUI・HUD・ブロックやエンティティの見た目・Ponder・LCDやディスプレイの画面・JEIの表示など）をしたときは、同じ変更で関連する文書のスクリーンショットを撮り直す。撮影手順は `docs/shots/*.json` に残し、実際のゲームで撮る。新しい機能には、分かりやすさに役立つ画像を足す。**

今後の動作確認・文書用の撮影では、時間がかかるRay（温泉対応版を含む）の検証を省きます（ユーザー指定、2026-12-26）。

## 版の管理

ユーザーが版を指定した場合はその指定を使います。指定がない場合は、ゲーム内の機能・挙動・表示などを変更するコミットごとに `gradle.properties` の `mod_version` のパッチ番号を1増やします。最初の機能追加を `0.1.0` とします（マイナー・メジャーはユーザーが指定したときだけ上げる）。ゲーム内に変更を伴わない文書・計画書だけの更新では版を据え置きます。**全MOD共通（ユーザー指定、2026-12-21）：更新のたびに、ビルドしたJAR（`build/libs/`）を `dist/` へ置き、同じコミットでプッシュする。過去の版のJARは削除し、`dist/` には最新版のJARと `SHA256SUMS` だけを置く（`.gitignore` の `*.jar` は `!dist/*.jar` で除外）。**配布物のマニフェスト・ハッシュは同じコミットに入れます。公開済みのタグや履歴は書き換えません。

`CHANGELOG.md` は1つの版につき1項目です。版を据え置く更新を記録する場合は、同じ版の既存項目にまとめます。操作手順・製法は機能別文書、詳しい検証と当時の判断は `docs/archive/` に記録します。

## 維持する設計

詳細と根拠は [DESIGN.md](DESIGN.md) です。ここには、実装の都合で崩してはいけない要点だけを挙げます。

- 井戸・浴槽は複数ブロックを組み合わせ、ワールド内で操作します。Createへの参照は任意連携のクラスに分離します。通常構成と `-Pstandalone` の両方でGameTestを実行します。
- 源泉は世界のシードとチャンク座標から決まる値で、同じワールドなら何度読み込んでも同じ結果になる。チャンク生成時に置くのは、地表に湧く源泉の野湯（湯だまりと湧出口）、まれな噴き上がる野湯（底の上向きの湧出口が湯を噴き上げる。自噴井戸は廃止。ユーザー指定 2026-12-24）、野湯・温泉湖などの周りの泉質に合った湯の花ブロック・湯の花の塊（ユーザー指定 2026-12-21・2026-12-25）などの自然生成物で、置き方はチャンク内に限らない（ユーザー指定 2026-12-21で、2026-12-20の「チャンクの中に収める」規定を置き換えた）。ただし、ワールド生成のスレッドが書き込める範囲と、まだ生成されていない隣のチャンクを読み込まない・生成を連鎖させないことは守る。ワールドの全面探索を行わない。ワールド生成のスレッドからはレベルの保存データに触れず、`SpringSources.generated` で源泉を計算し直す。採取した源泉の状態（過剰揚湯による水位など）だけを保存する。[源泉の分布](DESIGN.md#sources)
- 海食洞の湯は川湯と同じ「熱い地面」（`RiverSprings`・`SeaCaves`）にし、完成した湯船を洞の中に点々と置かない。熱い地面は、水面が空の開けた海か川まで続く洞だけに作る（`OpenWater`）。水没洞窟には、深さやつながりによらず、洞窟の野湯・温泉湖も作らない。水のない洞窟の温泉は変えない（ユーザー指定 2026-12-23）。[海食洞](docs/cave-springs.md#海食洞)
- 洞窟の温泉は、生成済みの3×3チャンクの地形だけを見て場所を決める。区画の端のバイオームや、9チャンク以上離れた構造物の開始位置を読むと生成が止まるので、`CaveSpring` の余白と `STARTS_REACH` を保つ。[洞窟と海食洞の温泉](docs/cave-springs.md)
- 地獄谷は、周囲を山に囲まれた谷にだけ作り、隣り合わせない。どの谷にも縁より高い温泉湖と、そこから谷底へ落ちる滝と川を必ず作る（ユーザー指定 2026-12-22）。谷を探す計算は、要塞の位置決めなど広い範囲のバイオームの検索から呼ばれないようにする（`HellValleyBiomes.DEEPEST`）。谷の中心から352ブロックの正方形の中では、ふつうの温泉湖と川の計画（`HotRivers.region`・`AlpinePool.site`）を使わず、`HotRivers.valley` の計画だけを使う。[地獄谷](docs/hell-valley.md)
- 温泉の川は、シードと地形ノイズだけから区画（24×24チャンク）ごとに計画し、各チャンクは自分の範囲だけを掘る。川の湯そのものは流れない静的なブロックで、湯温・成分はチャンクの付属データに区間単位で持つ。毎tickの流体計算をしない。川岸や川底が掘られた所からだけ、普通の水と同じ規則で湯を流し出す（ユーザー指定 2026-12-24。`StreamSpill`・`SpillChunk`）。流れ出た湯は、ブロックが変わったときだけ計算し、水源（バケツで汲める水）にしない。温泉街は川の計画を先に読んで避け（`TownStream`）、川は街の構造物を残して掘る（`TownRiver`）。街が後から川の経路を変えない。地獄谷にかかる場所には温泉街を作らない。[温泉の川](docs/hot-rivers.md)
- 温泉の湯はバケツで汲める（ユーザー指定 2026-12-26）。湯温・成分・汚れなどをアイテムに持ち、浴槽から汲んだ量は湯の記録に残す。湯どいからも汲め、湯を地面に置ける（ユーザー指定 2026-12-26）。置いた湯はブロックごとに湯温・成分・汚れをチャンクに記録し（`SpillChunk`）、増えず、汲み戻すと元の湯に戻る。湯どいから汲んだ分は後から来る湯で埋め合わせる。川から流れ出た湯は汲めないままにする。[バケツで運ぶ](docs/hot-spring-water.md#bucket)
- 普通の水の動きは変えない。不自然な場所で止まる水は、クライアントの表示だけを補う（ユーザー指定 2026-12-24。`OrdinaryFalls`・`StoppedWater`）。普通の水の見た目を変える処理は、すべて `WaterLook.natural()` で切り替えられるようにし、初期設定は無効にする（ユーザー指定 2026-12-24）。温泉の湯の見た目はこの設定で変えない。例外として、温泉の川と出会う所から5ブロックまでの普通の水は、設定によらず湯の色を混ぜて境界線を消す（ユーザー指定 2026-12-25。`WaterMeeting`）。[見た目を切り替える](docs/hot-rivers.md#見た目を切り替える)。看板・はしご・ドアなど、水をせき止める建築に使うブロックの横では補わない。[宙で止まる水](docs/hot-rivers.md#宙で止まる水)
- 温泉街の宿の浴場は、すべて男湯と女湯に分け、客室・廊下・回廊・ロビーから湯船が見えないようにする。ロビーと浴場の天井は高く取る（6ブロック以上。各階の内湯は4ブロック）（ユーザー指定 2026-12-22）。`tools/generate_town.py` の `seclude`・`look` と GameTest `innsKeepTheirBathsApart` が確かめる。[男湯と女湯](docs/town.md#男湯と女湯)
- 温泉のある施設には、脱衣所などに、浴槽に引いている源泉の温泉成分掲示表を源泉ごとに掲げる。表は横型を基本にする。男女別の浴場では両方に掲げる（ユーザー指定 2026-12-23）。新しい浴場を加えたら `tools/generate_town.py` の `report` で置く。同じファイルの `posted` と GameTest `townBathsPostTheirAnalyses` が確かめる。[成分表の掲示](docs/town.md#成分表の掲示)
- 温泉街のMinecraft標準の看板は、浴槽の種類・岩盤浴・サウナを示すものだけにする。宿・店・のれんの入口・成分表の上などには置かない。温泉マークの看板（`onsen_sign`・`large_onsen_sign`）は標準の看板ではないので、消さずに残す（ユーザー指定 2026-12-23）。`tools/generate_town.py` の `SIGNS` が、置ける標準の看板の一覧。[看板](docs/town.md#看板)
- 滝の音は、滝の大きさに合わせた音色・音量・届く距離にし、距離に応じて段差なく変える（ユーザー指定 2026-12-25）。水音はゲーム標準の距離減衰を使わず `FallAcoustics.carry` で決め、`WaterfallSoundGameTests` が確かめる。普通の水の滝の音は、見た目の設定（コマンド `/hotsprings water on` か設定ファイル）を有効にしたときだけ鳴らし、無効なら本MODのない状態と同じ音にする（ユーザー指定 2026-12-26）。温泉の湯の滝の音は、この設定にかかわらず鳴らす。Sound Physics Remasteredは任意で、ない場合も聞こえるようにする。[滝の音](docs/audio/README.md#滝の音)
- 温泉湖は円形だけにせず、山と山の間の谷やまれに地獄谷の谷底にも作る。ただし生成頻度は低く保ち、森の中にはめったに作らない（ユーザー指定 2026-12-23）。割合は `AlpinePool.FOREST_SHARE` と `ValleyLakes.SHARE`。形を変えるときも湧出口の位置は動かさない。[温泉湖](docs/springs.md#温泉湖)
- 温泉街の脱衣所の前（男湯・女湯と貸切風呂の入口）ののれんは、すべて高さ2ブロックの長のれんにする（ユーザー指定 2026-12-23）。`tools/generate_town.py` の `curtain` で掛ける。[のれん](docs/town.md#のれん)
- 溢れる湯は、隣り合う湯船の膜を重ねて描かない。1マスは最も近い縁の湯船だけが描き、共有する縁では両方の湯量を合わせる。析出の付いた縁では膜を薄くし、柄を消さない（ユーザー指定 2026-12-25。`Overflow`）。[溢れる湯](docs/bath.md#overflow)
- 野湯が数百集まる場所（TerralithのCaldera）でも軽くする。湯船の面・濁り・析出・溢れる湯はGPUに置いて使い回し（`WaterBuffer`）、毎フレーム・毎tickの作り直しは近くの湯だけにする。
- 湧出口の見た目は、周りの岩や土に合わせる（`VentRock` が選び、`VentModel` が描く）。温泉湖には複数の湧出口を作り、どの湧出口からも湯が湧いていると分かる泡・水面の動き・湯気を出す（ユーザー指定 2026-12-24）。湯と湯温を保つ湧出口は湯船に1つだけにし、ほかは `small_spring_vent` を使う。[湧出口](docs/springs.md#湧出口)
- 湧出口がある所には必ず湯を張る。新しい湯だまりを掘る処理は、掘った形（`BasinPlan`）を湧出口に渡す（ユーザー指定 2026-12-22）。[湧出口](docs/springs.md#湧出口)
- 例外として、山肌の冷鉱泉の湧き水（`cold_spring`）は湯だまりを作らず、吐水口のように水が流れ落ちるだけにする（ユーザー指定 2026-12-23）。[山肌の湧き水](docs/springs.md#山肌の湧き水)
- Maiji フルーツとMaiji コーヒーは番頭からだけ買えるようにする。レシピ・売店・戦利品に入れない（ユーザー指定 2026-12-23）。[番頭](docs/town.md#番頭)
- クリエイティブタブは1つにまとめ、まとまりごとに帯を出す（ユーザー指定 2026-12-24）。アイテムを追加したら `registry/HSTabSections` のどれか1つのまとまりに入れる。`CreativeTabGameTests` が確かめる。[クリエイティブタブ](docs/creative-tab.md)
- 温泉街はレアなものとして、まれにだけ作る（ユーザー指定 2026-12-23）。頻度を変えるときは、候補地の位置（構造物セットの `salt`・`spacing`・`separation`）を動かさず、残す割合だけを変える。[温泉街の探し方](docs/town.md#温泉街の探し方)
- 温泉街の湯どいは、一段ずつ階段状に並べず、斜め湯どいか高い滝で下げる。1ブロックだけの滝は、やぐらの出口や建物の中も含めて禁止。支持台のない、宙に浮いた区間を作らない。湯温は湯船に入る所で急に変えず、やぐらの槽と湯どいで整える（ユーザー指定 2026-12-25。`TownProfile`・`TownHeat`）。[源泉から浴槽まで](docs/town.md#源泉から浴槽まで)
- 温泉街の道の石段は、道の幅いっぱいにそろえ、1ブロックだけの盛り上がり・くぼみや、向きのばらばらな階段ブロックを作らない（`TownRoads.quantize`・`tidy`）。並んだ湯どいのうち、湯の経路でつながっていないものは、つなぎ目を必ず切り離す（`TownPlanner.cuts` と `tools/generate_town.py` の `part_troughs`）（ユーザー指定 2026-12-25）。`TownGameTests` が確かめる。[町のつくり](docs/town.md#町のつくり)
- 温泉街の湯どいは、道を路面の高さで横切らず、野湯・温泉湖・川の始まりの湯だまりを通らない。湯が落ちてくる湯どいにふたを付けない。町の建物の約半分に温泉を備える（ユーザー指定 2026-12-22）。`TownGameTests` が確かめる。
- サウナの室温と湿度は、部屋ごとに1台のストーブが20 tickごとに計算し、ほかのストーブへ配る。部屋を調べるのは100 tickごとにし、冷えて燃料のないストーブは何も計算しない。[サウナ](docs/sauna.md)
- 温泉街の建物の中（屋根裏・塀の内側の庭を含む）には、敵モブを湧かせない（ユーザー指定 2026-12-22）。屋根の下と敷地の地面に明るさ0の床を残さず、建物の範囲では `TownWatch` が自然湧きを止める。建物を足したり変えたりしたら、`townHousesAreFedAndLit` で暗い床と湯の届かない浴槽がないことを確かめる。[敵モブの湧き潰し](docs/town.md#敵モブの湧き潰し)
- 泉質は成分の値（mg/kg）から鉱泉分析法指針（平成26年改訂）の基準で判定し、泉質名も実際の命名規則で作る。泉質を成分と無関係なラベルとして持たない。基準値・適応症を変える場合は、出典を DESIGN.md に示す。[泉質と効能](DESIGN.md#spring-types)
- 温度はWaterTemperatureで扱い、源泉の分析値から独立させます。[温度の調整](DESIGN.md#temperature)
- 効能はゲームの効果として表し、病名を効果名やツールチップに使わない。文書と説明文には「ゲーム上の表現であり、医学的な効果を示すものではない」旨を残す。
- 浴槽の湯は物資として扱う。注いだ量・排水量・かけ流しの溢水量・塩素の投入量を保存し、構造変更・解体・再読み込みで複製・無言の消失・二重処理を起こさない。
- 影MODとの連携は任意にし、Irisのクラスを使うのは `IrisLink` と `mixin/iris` だけにする。シェーダーパックを使うときの湯・滝・泡・析出は `ShaderWater`、湯気は `Vapour` を通して描く。パックの中では湯気をきれいに描けないNostalgia・SEUS・Nobleだけは、パックの処理が終わった画面へ `LateVapour` で重ねる。ほかのパックをこの経路に移さない（ユーザー指定 2026-12-24。Nobleはほかのパックへの影響がないことを条件に2026-12-26に追加）。多くのパックは頂点の不透明度を隅の影として読むので、薄さは頂点ではなくテクスチャ（`FaintSprites`・`Vapour`）で表す。[影MODを使うとき](docs/flumes.md#shaders)
- 湯の花で足した濁りは湯と一緒に混ざり・薄まり・運ばれる量（`Cloud`）として持ち、時間だけでは減らさない。最も濃い湯は水面のすぐ下から見えなくするが、水面の揺らぎ・空の映り込み・濃淡を残し、ブロックのように見せない（ユーザー指定 2026-12-25。`Haze`）。[湯を濁らせる](docs/bath.md#cloudy)
- 流れる川にも、泉質に合わせた色と濁りを出す。湖と川、川と海の境目に線を見せない。濁った湯の中の泡・湯気・火花は、湯を通して見せない（ユーザー指定 2026-12-25。`HotStreamClient.Clouds`・`RiverMouth`・`WaterMeeting`・`BathBubble`）。[流れと滝](docs/hot-rivers.md#流れと滝)
- 湯どいに落ちる滝のうち、湯どいからはみ出した分は宙で切らず、縁に当たって乱れさせ、下にあるものまで落とす（ユーザー指定 2026-12-26。`FallCatch`・`FallCut`・`FallTear`）。描画と音だけの処理で、湯どいが受ける湯量は変えない。[湯どいからはみ出す滝](docs/flumes.md#overshoot)
- 湯の滝は、ほかの湯を通して裏から見ても見えるようにする（ユーザー指定 2026-12-25。`BehindWater`）。
- 深い湯では、プレイヤーは普通の水と同じように沈み、潜り、泳げる。落としたアイテムも沈む（ユーザー指定 2026-12-25。`SpringDrag`）。[湯の中の動き](docs/bath.md#湯の中の動き)
- 湯の花は、泉質に合うものが湯どい・野湯・温泉湖などに付く。いくつもの泉質を持つ湯では合う種類をすべて残し、割合は分析値から `MineralMix` だけで決める（ユーザー指定 2026-12-25）。水に接する縁には置かない。湯どいでは底と壁の面に密着させて1ピクセルずつ増やし、どの種類でも湯を詰まらせない（ユーザー指定 2026-12-25）。湯の花ブロックの模様は、辺と角で途切れさせず、並べても規則的に見せない（ユーザー指定 2026-12-25。`CrustModel` と `tools/yunohana_crust.py`）。[湯の花ブロックと湯の花の塊](docs/springs.md#湯の花ブロックと湯の花の塊)
- 劣化と衛生（放熱・汚れ・細菌・残留塩素・成分の老化）は、浴槽ごとに少数の状態量を一定間隔でまとめて更新する。毎tickの全浴槽計算・ブロック単位の流体シミュレーションをしない。

## 文書と検証

1. 新素材・装置・レシピを追加・変更したら、同じ作業で機能別の現行仕様を更新する。ID・数量・流体量・時間・温度・成分濃度・揚湯量・回転・消耗・再使用を省略しない。装置は目的、寸法、部品数、組立、接続面、搬入出、操作、停止・復帰、保存・解体を示す。未確定値を推測で埋めない。DESIGN.md の提案値を採用したら、実装値として機能別文書へ移す。
2. 現行仕様へバージョン順の追記を積まない。変更箇所を書き換える。検証・経緯は `docs/archive/` の分野別の節へまとめ、コミットID・確認結果・未確認事項・次回の注意を残す。
3. 実装・レシピ・生成元の値を照合し、変更に合う確認だけを実行する。文書のみならリンク・アンカー・根拠・コードとJARの未変更を確認し、Gradle・ゲーム・アセット生成は不要。
4. Java変更はビルド、源泉の決定性・浴槽の物量保存・劣化の計算は自動テスト（GameTestまたは単体テスト）、新装置・操作はPonderも確認する。見た目・描画・Ponder変更は実画面を見て親のDESIGN.mdと照合する。全MOD互換性や未測定の効果を保証しない。
5. **新しいブロック・装置・機能を追加するたび、同じ変更でPonderも追加する。既存の機能・操作・数値・外観を変更したときも、同じ変更で関連するPonderを必ず更新する（場面・英日の文・構造データ・登録を現行の挙動に合わせ、不要になった場面は削除する。ユーザー指定 2026-12-21、CFSと同じ継続指定）。** 構造データ（`ponder/*.nbt`）・英日の文・Javaの場面・プラグインへの登録を揃え、対象の全ブロック・アイテムから開けるようにする。実機で見られない場合は、確認していないと報告する。
6. 操作・配置・接続・外観の理解に役立つ実機スクリーンショットは、該当する文書に埋め込む。画像はリポジトリに置いて相対パスで参照し、どの画面や状態かを短く説明する。
7. 泉質の判定・命名・効能の表を変えたら、判定の単体テストに実在の分析例（DESIGN.mdの[判定の例](DESIGN.md#naming-examples)）を加える。

```bash
./gradlew build
./gradlew runGameTestServer
python3 tools/make_test_structure.py
python3 tools/make_ponder_structures.py
python3 tools/generate_textures.py
python3 tools/generate_kawayu_assets.py
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -PdocShots=docs/shots/wellhead.json
python3 tools/doc_shots.py docs/shots/wellhead.json
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -PdocShots=docs/shots/bath.json
python3 tools/doc_shots.py docs/shots/bath.json
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -PdocShots=docs/shots/bath-care.json
python3 tools/doc_shots.py docs/shots/bath-care.json
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -PdocShots=docs/shots/extras.json
python3 tools/doc_shots.py docs/shots/extras.json
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -PdocShots=docs/shots/pool.json
python3 tools/doc_shots.py docs/shots/pool.json
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -PdocShots=docs/shots/hot-river.json
python3 tools/doc_shots.py docs/shots/hot-river.json
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -PdocShots=docs/shots/cave.json
python3 tools/doc_shots.py docs/shots/cave.json
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -PdocShots=docs/shots/pipe-falls.json
python3 tools/doc_shots.py docs/shots/pipe-falls.json
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -PdocShots=docs/shots/kawayu.json
python3 tools/doc_shots.py docs/shots/kawayu.json
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -PdocShots=docs/shots/condensation.json
python3 tools/doc_shots.py docs/shots/condensation.json
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -PdocShots=docs/shots/wet.json
python3 tools/doc_shots.py docs/shots/wet.json
```

GameTestは `net.createhotsprings.gametest` に置き、構造は `empty`（16×5×5、石の床）を使う。川湯のように広い水面の要るテストは `river`（32×6×32）を使う。

## アート制作

新しいブロック・アイテムを追加するたび、同じ変更で `art/` に制作データ（仕様・寸法と接続面・仮モデルとPNG・編集元・進捗）を追加し、同フォルダー内で制作と納品が完結するようにします。ZIPで代替しません。外観は親の[基本的なデザインルール](https://github.com/Chemi-Create-Team/chemicreate-sub/blob/main/DESIGN.md#visual-policy)（16×16を原則とするピクセル密度、素材表現、形状で機能を伝える）に従います。温泉らしい素材（檜・御影石・湯の花の付いた石など）は [DESIGN.mdの外観](DESIGN.md#visuals) を参照します。

**テクスチャは、並べたときに規則的な模様・等間隔の繰り返しに見えないようにします（ユーザー指定、2026-12-22）。** 地面・石・砂利・湯の花のように面で並ぶ素材は、目立つ点（穴・しみ・明るい粒）を毎回同じ位置に置かず、数・位置・大きさ・形の違う絵柄を複数作り、ブロックステートで絵柄と向きを位置ごとに混ぜます（例：「湯の湧く砂利」は6種×4方向）。納品前に、複数のブロックを並べた状態で繰り返しが目立たないことを確認します。板・れんが・タイル・金属の部品のように、規則正しいこと自体が素材の形であるものは除きます。
