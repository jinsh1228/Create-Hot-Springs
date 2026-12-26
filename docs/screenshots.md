# 文書用スクリーンショットの撮り方

文書のスクリーンショットは、実際のゲーム（開発用クライアント、1280×720）で撮ります。撮影手順は `docs/shots/*.json` に残し、表示や描画が変わったら同じ手順で撮り直します。仕組みはCreate Frontier Scienceの `DocShots` に倣っています。

```bash
./gradlew runClient -PdocShots=docs/shots/wellhead.json
python3 tools/doc_shots.py docs/shots/wellhead.json
```

Cold Sweatとの連携の撮影には `./gradlew runClient -PcoldSweat -PdocShots=docs/shots/cold-sweat.json` を使います。

Createなしの撮影には `./gradlew runClient -Pstandalone -PdocShots=docs/shots/standalone.json` と `python3 tools/doc_shots.py docs/shots/standalone.json` を使います。探査計の表示を残すショットには `"keepChat": true` を指定します。

1つ目のコマンドは、新しい平坦ワールドを開いて順に撮影し、`run/screenshots/<name>.png` に保存して終了します。2つ目は、各場面の `output` へ切り抜いて写します。画面のない環境では `xvfb-run -a -s "-screen 0 1280x720x24"` を前に付けます。

```json
{
  "language": "ja_jp",
  "guiScale": 2,
  "springs": [{"block": [2, 2], "archetype": "chloride", "celsius": 68, "yield": 5, "artesian": false, "seed": 3}],
  "setup": ["最初に1回だけ実行するコマンド"],
  "setupWait": 100,
  "analyzed": [[2, -60, 2]],
  "shots": [
    {
      "name": "wellhead-goggles",
      "commands": ["この場面の前に実行するコマンド"],
      "camera": [2.5, -60.4, 4.6, 180, 16],
      "slot": 2,
      "hud": true,
      "use": [6, -61, 7, "up"],
      "ponder": {"id": "japanese_hot_springs:wellhead", "time": 420},
      "wait": 60,
      "output": "docs/images/wellhead-goggles.png",
      "crop": [320, 120, 640, 480],
      "width": 640
    }
  ]
}
```

- `language` は撮影する言語です。`build.gradle` が起動前に `run/options.txt` へ書きます（ゲームの中で切り替えると、全リソースの再読み込みでソフトウェア描画が止まるため）。
- `springs` は、そのブロックを含むチャンクに、指定した型（`springs.md` の泉質の型）・泉温・適正揚湯量の源泉を置きます。平坦ワールドの平原には源泉がほとんどないためです。湯けむりは、チャンクがプレイヤーへ送られるときに伝わるので、湯けむりを撮る源泉は描画距離の外（例：x=600）に置き、カメラを移します。
- `handPump` は、指定した井戸頭を、上に井戸のハンドルを乗せたときと同じように10 tickごとに1回押し上げます（井戸頭の自動供給は廃止したため、横の湯どいや湯口へ湯を入れる撮影で使います）。
- `analyzed` は、`setup` の後でその井戸頭に分析書を掲示した状態にします。
- `baths` は、`setup` の後でその座標の湯口の浴槽に、湯口のあるチャンクの源泉の湯を `celsius`（℃）で `amount`（mB）張ります。`"analyzed": true` で分析書を掲示した状態にします。続けて、`water`（mB）の水、`overflow`（mB）の源泉の湯（満水の湯船から溢れさせ、かけ流しの状態にする）を入れ、`dirt`・`bacteria` で汚れと細菌を日数が経ったときの値にします。浴槽の縁と床は `setup` で組んでおきます。かけ流しの掲示は溢れてから200 tickしか出ないので、その場面は最初に撮ります。
- `baths` の `"footBath": true` は湯船を足湯にし、`"yunohana"`（個数）はその数の湯の花を湯口で溶かし、`"cloud": {"mineral": "lime", "count": 2}` はその種類（`sulfur`・`iron`・`lime`・`alum`・`silica`）の湯の花を入れます。
- `pours` は、`at` の地面に、`from`（ブロック座標 [x, z]）のチャンクの源泉の湯をバケツ1杯（`celsius` ℃）置きます。
- `troughs` は、`start` の湯どいから向いている方へ `count` 本の湯どいを、最初の湯どいのチャンクの源泉の湯（`celsius` ℃）で満たします（連続7接続までなので8本以内）。各湯どいには、手前の湯どいを通った湯が入ります。`gather` は、先にその湯どいへ源泉の湯を何バケツ通したことにするかで、湯の花をためた状態にします。
- `boards` は、`pos` の掲示板に、`spring` の座標のチャンクの源泉の温泉分析書を貼ります。
- `"normalWorld": true` は平坦ワールドの代わりに通常のワールドを開きます（`seed` でシードを指定。既定1）。ワールド生成の結果（野湯など）を撮るときに使います。
- `findPool` は、`setup` の後で、通常のワールドの指定した中心チャンク（`center` は [X, Z]、省略時は原点）から近い順に `radius` チャンク以内を調べ、`regions`（地域のID）の源泉で、ワールド生成が掘った野湯の湧出口を探します。見つかった座標はログ（`DOC SHOTS: natural pool at`）に出ます。地域ごとの源泉の数も出るので、シードを選ぶ目安になります。湧出口の直下に続く地下の源泉の深さと、その底のブロックもログ（`DOC SHOTS: shaft depth`）に出ます。
- `poolCamera` は、見つけた野湯の真ん中から、湧出口の向きを基準に `[前, 上, 右, 見る高さ]` だけ離れた位置にカメラを置き、湧出口を見ます（前は湧出口が向いている方。見る高さは湧出口の下端からの高さ、既定0.5）。
- `caveCamera` は、プレイヤーから8チャンク以内で最も近い洞窟の温泉を探し、水面と天井がよく見える位置にカメラを置きます。`columns`（水面の最小ブロック数、既定1）、`low`・`high`（水面からの高さの範囲、既定2・5）を指定できます。見つけた場所・湯温・カメラの位置はログに出ます。
- `camera` は `[x, y, z, 向き(yaw), 見下ろす角度(pitch)]` です。プレイヤーはクリエイティブで飛び、既定ではHUDと手を隠します（`"hud": true` で表示）。
- `slot` は選ぶホットバーの位置です。最初のスロットには、ほかのMODが最初に渡す本が入ることがあります。
- `creativeTab` は、そのIDのタブを開いた状態のクリエイティブの持ち物画面を出します。`scroll` でマウスホイールと同じ送りができます（`[0, -1]` で1段下）。
- `use` はその座標のブロックの面を右クリックし、`ponder` はアイテムIDのPonderを開いて `time`（tick）まで進めます。
- `clicks` は開いた画面の `[x, y, ボタン]` をクリックし、`keys` は開いた画面にキーコード（GLFW）を送ります。Ponderの次の場面は `"keys": [68]`（Dキー）で開きます。
- 待ち時間は `commandWait`（既定10 tick）、`openWait`（20）、`wait`（撮影前、60）です。
- `"naturalWater": true` は、普通の水の[見た目の変更](hot-rivers.md#見た目を切り替える)を有効にして撮ります。設定ファイルは変えません。普通の水の滝を撮る手順には必ず付けます。
- `clientCommand` は、クライアントのコマンドをプレイヤーとして実行します（`/` は付けない）。
- `fallReport`（チャンク数）は、プレイヤーの周りの落ちる水を数え、滝として描くものとブロックのまま描くものをログに書きます。
- `measure`（tick）は、撮影の前にその長さだけ垂直同期とフレーム数の上限を外し、1フレームの平均時間と、そのうち描画スレッドが計算に使った時間をログに書きます。軽量化の前後を比べるときに使います。値は環境で大きく変わるので、続けて測ったものどうしを比べます。
- ゲームの時刻は正午に固定し、天候・昼夜・モブの湧きを止めて撮ります。
- `crop` は `[x, y, 幅, 高さ]`、`width` は縮小後の幅です。拡張子が `.jpg` なら品質90で保存します。

### 影MODでの撮影

`shaderPack` に `run/shaderpacks/` のファイル名を指定すると、その場面からシェーダーパックを切り替えます。空の文字列（`""`）はシェーダーなしです。

1. IrisとSodiumのJARを `run/mods/` に置きます。Sodiumはクラスパスからは読み込めないため、`build.gradle` では実行時に加えません。版は `gradle.properties` の `iris_version_id` の注記に合わせます。
2. シェーダーパックのZIPを `run/shaderpacks/` に、撮影設定の `shaderPack` と同じ名前で置きます。パックはリポジトリに入れません。
   - ソフトウェア描画でRethinking VoxelsやNobleが `OutOfVideoMemoryError` になるときは、環境変数 `MESA_EXTENSION_OVERRIDE=-GL_NVX_gpu_memory_info` を付けて起動します。
3. 撮影が終わったら `run/mods/` のJARを外します。残すと、ほかの撮影やGameTestにもIrisが入ります。

撮影処理は `net.createhotsprings.client.DocShots` で、`-PdocShots` を付けたときだけ動きます。

| 撮影設定 | 撮るもの |
| --- | --- |
| `docs/shots/standalone.json` | Createなしの井戸・浴槽と探査計の表示（`-Pstandalone`） |
| `docs/shots/water-tones.json` | せせらぎ・湯どい・着水・落水を1種類ずつ鳴らす録音用の場面。落水は速度1.1倍、ほかは等速。[測定手順](archive/extras.md#water-tones) |
| `docs/shots/spring-motion.json` | 三人称での方向転換、ジャンプとダッシュ、遠くの滝の再生継続、石段の陰での密閉と開放の検査（内蔵音響オン、Sound Physics Remasteredなし） |
| `docs/shots/spring-audio.json` | 内蔵音響の実機検査。左右の滝の遮蔽と開口、屋外・崖のそば・檜・タイル・石室での鹿威しを比較（内蔵音響オン、Sound Physics Remasteredなし） |
| `docs/shots/water-audio.json` | 並んだ滝の再生位置・再生開始回数・再生速度と、`/hotsprings water` で滝音が切り替わることをゲーム内で検査（音声出力が必要。Sound Physics Remasteredを入れると鳴らし直しで回数が変わる） |
| `docs/shots/hot-spring-bucket.json` | 湯船の前で手に持った温泉水入りバケツ、地面に置いた湯、バケツのPonder（Createあり） |
| `docs/shots/ponders.json` | Ponder：へらの落とし口、支持台と保温ぶた、ハーブ湯とペースト、井戸のハンドル |
| `docs/shots/well-handle.json` | 井戸頭の上に乗せた井戸のハンドルと外向きの湯どい |
| `docs/shots/wellhead.json` | 井戸頭とポンプ、ゴーグル、縦の配管の断面、地熱探査計（温泉と冷鉱泉）、Ponder |
| `docs/shots/pool-goggles.json` | 湧出口の無制限表示 |
| `docs/shots/town-walk.json` | 朝の石畳を散策する宿の住民（単体） |
| `docs/shots/residents.json` | 宿の村人の入浴と就寝、客室の布団（単体） |
| `docs/shots/zombie-professions.json` | 番頭・売店の店主の村人とゾンビ村人 |
| `docs/shots/town.json` | 自然生成した温泉街の全景、広場、門、大浴場、宿、足湯、湯どい |
| `docs/shots/spa-town.json` | 自然生成した大湯御殿のある町。大湯御殿の内外、大浴場の宿、蒸し湯、貸切風呂、足湯茶屋、5階建ての大旅館 |
| `docs/shots/open-air.json` | 自然生成した露天の湯 |
| `docs/shots/minerals.json`、`docs/shots/mineral-ponder.json` | 付着の3色と吐水口の拡大（単体）、析出の解説と析出こそぎの解説（Createあり） |
| `docs/shots/mineral-scraper.json` | 析出こそぎで湯どいと浴槽の跡を落とした姿（単体） |
| `docs/shots/hillside.json` | 自然生成した山麓の温泉街の全景、石段、湯どい、共同浴場 |
| `docs/shots/river-town.json` | 自然生成した温泉の川の流れる町の全景、滝、橋、温泉御殿の内外、売店 |
| `docs/shots/steaming.json` | 蒸籠と売り台、店主との取引画面、蒸籠のPonder（Createあり） |
| `docs/shots/furnishings.json` | 建材と番頭、建材のPonder |
| `docs/shots/noren.json` | 6種ののれんと長のれんを1〜3枚並べた様子、のれんのPonder（Createあり） |
| `docs/shots/materials.json` | 和の建材で組んだ浴場の正面と夕景、3色の瓦屋根、和室、洗い場、岩風呂、建材のPonder4種（Createあり） |
| `docs/shots/spring-entry.json` | 歩行・ダッシュ・ジャンプ・高所からの着水と、湯の中での移動・普通の水・温泉の川で鳴った入水音を照合。入浴のPonderも撮影（Createあり） |
| `docs/shots/bath.json` | 浴槽と湯口、ゴーグル、入浴中と湯上がりの効果、浴槽と入浴のPonder |
| `docs/shots/overheat.json` | 入浴のPonderで効能とのぼせの3段階を撮影（Createあり） |
| `docs/shots/regeneration.json` | プレイヤーと動物・村人の再生能力の温度条件を説明するPonder（Createあり） |
| `docs/shots/ventilation.json` ・ `docs/shots/ventilation-ponder.json` | 密閉した浴室、換気扇の設置後、換気扇のPonder（Createあり） |
| `docs/shots/condensation.json` ・ `docs/shots/condensation-ponder.json` | 雪原の浴室で、曇った窓（内と外）、流れる水滴（GIF）、`draw` で右クリックを押したまま視点を動かして描いた絵、天井の水滴、温度計の湿度、換気で晴れる途中と晴れた窓、結露のPonder（Createあり） |
| `docs/shots/clothing.json` | 防具立ての4柄の浴衣と下駄、歩く姿、三人称の浴衣姿と頭のタオル、浴衣・下駄・タオルのPonder |
| `docs/shots/wet.json` | 濡れた身体の正面・背中・一人称の手、乾いた身体。`fov` で画角を狭めて撮る |
| `docs/shots/timber.json` | 杉と檜で組んだ浴槽、木口と踏み段、苗木の比較、板材と原木を並べた見本、苗木から開くPonder（Createあり） |
| `docs/shots/hinoki.json` | 檜風呂の全景、湯口の判定、幸運、Ponder（Createあり） |
| `docs/shots/spa.json` | ハーブ湯への入浴、湯の花のペースト使用、農民との取引（`trade` で近くの村人と取引） |
| `docs/shots/bath-care.json` | 源泉かけ流し・濁り・腐敗の湯船、その湯口のゴーグル、Ponder「湯を保つ」（`keys` で3つ目の場面へ） |
| `docs/shots/shower.json` ・ `docs/shots/shower-ponder.json` | 湯どいの端に付けた3つの打たせ湯の注ぎ口と湯の筋、その横からの弧、Ponder（Createあり） |
| `docs/shots/outlet.json` ・ `docs/shots/outlet-ponder.json` | 湯船の縁に置いた3種の吐水口と湯面への注ぎ、吐水口のPonder（Createあり） |
| `docs/shots/pipe-falls.json` | 岩の湯口のある露天風呂、パイプの先から落ちる湯の4種（横・壁の中・下・上）。`nozzles` の `side` で開いた端へ湯を送る（Createあり） |
| `docs/shots/pipe-ponder.json` | 岩の湯口・埋め込み配管・パイプの先の湯・下から配管した吐水口のPonder（Createあり） |
| `docs/shots/supports.json` | 1～4段の支持台と湯どいの比較（単体） |
| `docs/shots/slopes.json` | 分岐の先で1段と半段の坂を比較。平らな湯どいと坂の保温ぶた、同じ継ぎ目を切断・再接続した状態とPonderも撮影（Createあり） |
| `docs/shots/lowland.json` | 通常ワールド（シード1）でチャンク（19, 22）の平野（`lowland`）の野湯を探し、`docs/images/lowland-pool.png` に出力 |
| `docs/shots/summit.json` | 山頂の温泉湖。下記の地形MODを併用し、`findPool.summit` で山頂の候補だけを探して全景と岸辺を撮影 |
| `docs/shots/terrain.json` | `-Pstandalone` でTerralith 2.6.2、Tectonic 3.0.28、Lithostitched 1.8.1を入れ、シード1の通常地形に自然生成された野湯を撮影 |
| `docs/shots/caldera.json` | Terralith 2.6.2とLithostitched 1.8.1を `run/mods/` に入れ、シード1のCalderaに集まる野湯を撮影 |
| `docs/shots/cave.json` | 洞窟の野湯、温泉湖2か所、蒸気噴出孔と滴る珪華のPonder（Createあり） |
| `docs/shots/sea-cave.json` | 海食洞の熱い地面と、岸を石で囲った湯船。`findKawayu` の `"cave": true` で海食洞の熱い地面を探し、`from` で始める区画を指定する。`run/mods` にTerralith 2.6.2、Tectonic 3.0.28、Lithostitched 1.8.1を入れて撮影（`-Pstandalone`） |
| `docs/shots/valley.json` | 通常ワールド（シード12345）の地獄谷。湖から落ちる滝、山の上の湖、野湯、間欠泉（`burst` に噴出口の座標を指定すると噴き上がる時刻まで待つ）、地獄谷と間欠泉のPonder（Createあり） |
| `docs/shots/spouting-pool.json` | 通常ワールド（シード12345）の噴き上がる野湯、温泉湖の湧出口と、上向きの湧出口・小さな湧出口のPonder（Createあり） |
| `docs/shots/spring-vents.json` | 岩に合わせた湧出口の見た目 |
| `docs/shots/waterfall.json` | 通常の水を石の縁から落とした滝と滝つぼ |
| `docs/shots/cave-cascade.json` | 通常ワールド（シード1）の洞窟で、生成されたままの水が岩の段を伝って落ちる様子 |
| `docs/shots/stopped-water.json` | 平らなワールドの石の壁で、ヒカリゴケの上で止まる水。普通の水の見た目を無効・有効にして撮り、無効へ戻るかも確かめる |
| `docs/shots/swim-deep.json` | 深さ2の湯船での浮き沈みと泳ぎ。`probe` は `forward`・`jump`・`sneak`・`sprint` のキーと `pitch` を時間ごとに指定し、位置・姿勢・息をログに出す |
| `docs/shots/hot-river-dug.json` | 川岸を掘って広げた温泉の川と、川底の穴から地下の空洞へ落ちる湯。`commands` の `fill` で掘る |
| `docs/shots/hot-river.json` | 温泉の川の流れ出し、析出した岩、合流、滝（下・正面・川と源泉近くの落ち口）、滝つぼ、上空、Ponder（Createあり）。`findPool.river` に24×24チャンク単位の区画番号 [東, 南] を指定すると、川の経路・落差・湯温をログに出す |
| `docs/shots/alpine.json` | 温泉湖の全景と岸辺、湯気の中、湖底、約165ブロック離れた遠景。`findPool.alpine` は12×12チャンクの区画を探索し、`kind` に `summit`・`crater`・`slope`・`valley` を指定すると種類を絞れます。`poolCamera` は湖の中心からの [東, 上, 南, ヨー, ピッチ] で指定します（`-Pstandalone`） |
| `docs/shots/lakes.json` | 通常ワールド（シード12345）の谷の湖、地獄谷の谷底の硫黄泉と含鉄泉の湖、三日月形と入り江の多い湖（Createあり） |
| `docs/shots/crater.json` | 通常ワールド（シード7）の火口湖（Createあり） |
| `docs/shots/lake-gate.json` | 温泉湖の岸から取水する水門。閉じた状態と全開の状態を同じ位置から撮影（`-Pstandalone`） |
| `docs/shots/cross.json` | 湯どいの四方接続、レンチで東側を切断した後、分岐のPonder（Createあり） |
| `docs/shots/third-person.json` | 三人称の正面と背面から見た浴槽の水面と身体（`thirdPerson` に `front` または `back` を指定） |
| `docs/shots/steam-trees.json` | 同じ源泉チャンクで木を置く前と後の地表の湯けむり（`-Pstandalone`） |
| `docs/shots/meters.json` | 浴槽での温度計・泉質調査器の使用と両方のPonder（Create併用） |
| `docs/shots/meter-flume.json` | 井戸から湯どいへ流れる温泉水の測定（`-Pstandalone`） |
| `docs/shots/mountain.json` | 通常地形の大規模な野湯。`findPool.large` は候補を絞った後、水面が90ブロック以上の場所を撮影。（`-Pstandalone`） |
| `docs/shots/pressure.json` | 異なる泉質の落水（`handPump` で井戸頭を10 tickごとに手押し）、井戸・へら・分岐・縁からのあふれ・温泉湖のPonder（Createあり） |
| `docs/shots/shaders.json` | 影MODでの湯気と落水。Complementary Reimagined・BSL・SEUS Renewed・Nostalgia・Nobleを切り替えて撮影（`-Pstandalone`。[準備](#影modでの撮影)） |
| `docs/shots/ray-steam.json` | [Rayの湯気](flumes.md#ray)。`run/shaderpacks/` に `Ray-0.1.0a0-5527c06-nightly.zip` と `Yukemuri-JHS.zip` を置く。夜の浴室で湯船の外と中から窓を見て、被写界深度を有効にしたまま比べる（`-Pstandalone`。[準備](#影modでの撮影)） |
| `docs/shots/ray-vent.json` | [Rayの湧出口](flumes.md#ray)。上の2つのパックで源泉やぐらの槽を昼夜に撮り、泡の周りで木枠や底石の見え方を比べる（`-Pstandalone`。[準備](#影modでの撮影)） |
| `docs/shots/ray-bath.json` | [Rayでの入浴](flumes.md#ray)。上の2つのパックで、室内のバイブラ、鉄の湯の花で濁らせた湯面を撮る。入浴中と水面すれすれの視点で画面下の濁りと正面のピントを比べる（`-Pstandalone`。[準備](#影modでの撮影)） |
| `docs/shots/ray-minerals.json` | [Rayのにごり湯](flumes.md#ray)。上の2つのパックで、花崗岩の壁に囲まれた深さ2ブロックの湯船を正面・斜め上・水面すれすれから見て、水際の濁りと映り込みを比べる（`-Pstandalone`。[準備](#影modでの撮影)） |
| `docs/shots/ray-report.json` | [Rayで見る温泉成分掲示表](extras.md#ray-report)。上の2つのパックで、ランタンの下の黒文字・木目に白文字・縦型・小型・未記入の紙面を撮る。屋根を外した昼の見え方も確かめる（`-Pstandalone`。[準備](#影modでの撮影)） |
| `docs/shots/yukemuri.json` | [Rayの温泉対応版](flumes.md#ray)で撮る湯どいの落水・湯気・濁りの違う浴槽・夜の照明・サウナストーブ。`run/shaderpacks/` に `Yukemuri-JHS.zip` を置く（`-Pstandalone`。[準備](#影modでの撮影)） |
| `docs/shots/yukemuri-river.json` | 同じパックで撮る、自然にできた温泉の川の滝と川底（`-Pstandalone`） |
| `docs/shots/shader-river.json` | Complementary Reimaginedで見た温泉の川の滝と、にごり湯の川の底（`-Pstandalone`。[準備](#影modでの撮影)）。`findPool.cloudyRivers` に区画の数を指定すると、世界の中心からその範囲のにごり湯の川をログに出す |
| `docs/shots/shader-cloudy.json` | BSLで見た4種のにごり湯（`-Pstandalone`。[準備](#影modでの撮影)） |
| `docs/shots/shader-spill.json` | Blissで見た湯船から溢れる湯（[準備](#影modでの撮影)） |
| `docs/shots/flume-items.json` | ホットバーに並べた湯どい・斜め湯どい・ハーフ斜め湯どいなどのアイコン（`-Pstandalone`） |
| `docs/shots/flume-current.json` | 曲がり角と、急坂・ハーフの先で白い筋が徐々に薄れる様子。各32コマを毎秒20コマのWebPにします |
| `docs/shots/slopes.json` | 急坂・ハーフの接続、ふた、切断と再接続、Ponder「勾配をつけて湯を引く」「湯どいの支持台と保温ぶた」 |
| `docs/shots/flume-flow.json` | 毎秒8・40・80 mBの落水を並べて32コマ撮影したWebP、同じ湯量での急坂の比較、平らな湯どいと急坂のふたの下をのぞいた様子 |
| `docs/shots/flume-landing.json` | ふた付きの落ち口を見上げた様子と、落差2・6ブロック、毎秒20・80 mBで比べた着水後の白い筋（`-Pstandalone`） |
| `docs/shots/flume-overshoot.json` | 10ブロック下の湯どいで受ける滝と、下段の湯どいから湯船へ注ぐPonder |
| `docs/shots/flumes.json` | へらでの開閉、水門、分岐、落水、飛沫、斜め湯どいの破壊（`-Pstandalone`）。寒冷地の湯気（`hot-spring-cold`）を撮るときだけ源泉を83 ℃、浴槽を48 ℃に設定 |
| `docs/shots/kawayu.json` | 平坦ワールドに川を作り、熱い地面を置いた[川湯](kawayu.md)。せき止める前と後、ゴーグル、Ponder。`kawayu` に中心・半径・湧く温度・模様の番号（`salt`）・泉質を指定する |
| `docs/shots/kawayu-wild.json` | 通常のワールド（シード1）に自然に生成された川湯。`findKawayu` で原点から区画を順に調べ、見つけた場所をログに出す。`ring` が true なら古い石組みのある場所だけを選ぶ。カメラは `kawayuCamera`（見つけた場所からの東・上・南への距離） |
| `docs/shots/pool.json` | 通常のワールド（シード1）で見つけた野湯の全景、湧出口のゴーグル、湧出口・湯どいのPonder |
| `docs/shots/flume-woods.json` | 11種の木材の湯どい・ふたを掛けた湯どい・斜め湯どいの比較（`-Pstandalone`） |
| `docs/shots/portrait.json` | 縦型の温泉分析書とPonder。`portrait` が true のときは2×3、さらに `large` が true なら3×4を設置します。 |
| `docs/shots/report.json` | 温泉成分掲示表の2×1と4×2、並べた比較、作り分けのPonder。`ink` に染料の色名（例 `white`）を指定できます。`large` が true のときは左下を起点に4×2を設置します。`boards` の `reportCelsius` に測定湯温、`background` に背景のブロックIDを指定します。 |
| `docs/shots/extras.json` | 湯畑（湯どい）・ふたを掛けた湯船・掲示板の全景、掲示板の文字、湯どいの湯の花、循環ろ過器のPonder、湯の花ブロックと湯の花の塊（`setup` で置く）とそのPonder |
| `docs/shots/yunohana-kinds.json` | 5種の湯の花ブロックと塊、含鉄泉・塩化物泉・酸性泉を流した湯どい、湯の花のPonder |

### 海底の熱水噴出孔

`./gradlew runClient -PdocShots=docs/shots/vent.json` の後に `python3 tools/doc_shots.py docs/shots/vent.json` を実行します。水槽内で自然生成と同じ煙突配置処理をシード101で呼び出し、暗視で撮影します。2枚目は噴流の近景、3枚目はCreate併用時のPonderです。

### にごり湯

`docs/shots/cloudy-bath.json` で入れた個数ごと・種類ごとの湯と入浴中の姿、`docs/shots/cloudy-ponder.json` でPonderを撮ります。

### 源泉ごとの濁り

`./gradlew runClient -PdocShots=docs/shots/turbidity.json` の後に `python3 tools/doc_shots.py docs/shots/turbidity.json` を実行します。湯温と水深を揃え、左列の硫黄泉は成分の乱数シードを3に固定して、別々の源泉から引いています。

### Createで排水した湯を温め直す

`./gradlew runClient -PdocShots=docs/shots/reheat.json` の後に `python3 tools/doc_shots.py docs/shots/reheat.json` を実行します。循環ろ過器のPonderの終盤で、往復の配管の間にバーナーとタンクを置いた場面を撮ります。

### バイブラ

`./gradlew runClient -PdocShots=docs/shots/vibra.json` の後に `python3 tools/doc_shots.py docs/shots/vibra.json` を実行します。5×5の浴槽にバイブラを中央に1台置いた全景と近景、Ponderの説明を撮ります。

### 湯もみ板・座り湯・電気風呂・ジェットバス・岩盤浴

`./gradlew runClient -PdocShots=docs/shots/bath-attractions.json` の後に `python3 tools/doc_shots.py docs/shots/bath-attractions.json` を実行します。各設備を1列に並べた場所で、全景・近景と、座る・横になる・かき混ぜる場面を撮ります。Ponderは `docs/shots/bath-attractions-ponder.json` です。

### 冷鉱泉の湧き水と冷たい飲み物

`docs/shots/cold-spring.json` で、通常ワールド（シード1）の湧き水と、湧き水のPonderを撮ります。`findPool.cold` は、中心チャンクから近い順に指定した数の湧き水を探してログ（`DOC SHOTS: cold spring at`）に座標を出し、最後に見つけたものを `poolCamera` の対象にします。

### 瓶入り牛乳とMaiji フルーツ・コーヒー

`./gradlew runClient -PdocShots=docs/shots/milk.json` の後に `python3 tools/doc_shots.py docs/shots/milk.json` を実行します。Ponderの「湯上がりの瓶入り牛乳」で飲むタイミングを説明する場面と、Maiji フルーツ・コーヒーの場面、四ツ矢サイダーの場面を撮ります。

### 温泉街の撮影

`./gradlew runClient -Pstandalone -PdocShots=docs/shots/town.json` と `python3 tools/doc_shots.py docs/shots/town.json` を実行します。シード12345で構造物を有効にした通常ワールドを作り、観戦モードで `naturalTown` の座標の町へ移動します。構造や源泉の手動設置はありません。

- `spring-motion.json` の `probeGain` では `probe` で操作している間、再生中の滝ごとに遮蔽後の振幅倍率が上下限の範囲にあることを毎tick確かめます。走行の有無、落水音の高さと音量もログに出します。
- `spring-audio.json` の `muffledX` には遮蔽される滝のX座標を列挙します。該当する音の計算上の振幅倍率が0.65以下、ほかの滝は0.86以上かを判定します。`decay` は残響時間の設定値の下限と上限（秒）です。`send` を併記すると、空間ごとの残響の送り量も指定範囲内か調べます。録音波形の判定は別途行います。
- `water-audio.json` は音声出力を有効にして実行します。`waterfallX` は再生中の滝のブロックX座標を昇順で指定します。`waterfallStarts` は検査開始からその場面までの滝の再生開始回数です。1ブロックおきまでに並んだ落水は1つの滝として扱います。X座標は音の方向を調整する前の、聞き手に一番近い水柱を基準にします。再生位置や回数が指定と違う場合や、高さの違う滝などで同じ落水音が別々の速度で鳴った場合は、検査が失敗します。
- `residents.json` は時刻を6000から15000に変えて観察します。`checkResidents` は撮影地点から各軸160ブロック以内の読み込み済みの村人と住民、眠っている住民を数えます。`sleepCamera` は近くで眠っている村人の布団を足元側から撮ります。村人の位置は固定していません。
- `townCamera` は `[建物の種類, 何棟目か, x, y, z, 向き, 俯角]` です。座標と向きは `tools/generate_town.py` の雛形（入口が北、z=0）で書き、実際に置かれた場所と向きに直して撮ります。その建物がない町では `the town has no` と記録します。
- `inspectTown` を付けたカットでは、町の全浴槽の形・湯量・絶対温度をログに記録します。`whole true` なら浴槽として成立しています。
- `"clouds": false` で雲を消します。

### 山麓の温泉街の検査

上と同じ手順で `docs/shots/hillside.json` を使います。

### 温泉の川の流れる町

上と同じ手順で `docs/shots/river-town.json` を使います。

## 泥湯とシャワー

`./gradlew runClient -PdocShots=docs/shots/mud.json` の後に `python3 tools/doc_shots.py docs/shots/mud.json` を実行します。5×5の泥床、散水中のシャワー、CreateのPonderを撮影します。
- 進捗画面は `"advancements": true` で「日本の温泉」タブを開きます。`"scroll": [横, 縦]` は開いた画面をホイールで動かします（正の値で左上へ）。

### 柚子風呂

```bash
./gradlew runClient -Pstandalone -PdocShots=docs/shots/yuzu.json
python3 tools/doc_shots.py docs/shots/yuzu.json
./gradlew runClient -Pstandalone -PdocShots=docs/shots/yuzu-spill.json
python3 tools/doc_shots.py docs/shots/yuzu-spill.json
./gradlew runClient -PdocShots=docs/shots/yuzu-ponder.json
python3 tools/doc_shots.py docs/shots/yuzu-ponder.json
```

## 汗だくと湯桶

`./gradlew runClient -PdocShots=docs/shots/kakeyu.json` の後に `python3 tools/doc_shots.py docs/shots/kakeyu.json` を実行します。シャワーと蛇口の洗い場、湯桶と置いたひしゃく、手に持った湯桶と「汗だく」の表示、Ponder「かけ湯と湯桶」を撮影します。
