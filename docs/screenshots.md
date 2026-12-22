# 文書用スクリーンショットの撮り方

文書のスクリーンショットは、実際のゲーム（開発用クライアント、1280×720）で撮ります。撮影手順は `docs/shots/*.json` に残し、表示や描画が変わったら同じ手順で撮り直します。仕組みはCreate Frontier Scienceの `DocShots` に倣っています。

```bash
./gradlew runClient -PdocShots=docs/shots/wellhead.json
python3 tools/doc_shots.py docs/shots/wellhead.json
```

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
      "ponder": {"id": "create_hot_springs:wellhead", "time": 420},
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
- `baths` の `"footBath": true` は湯船を足湯にし、`"yunohana"`（個数）はその数の湯の花を湯口で溶かします。
- `troughs` は、`start` の湯どいから向いている方へ `count` 本の湯どいを、最初の湯どいのチャンクの源泉の湯（`celsius` ℃）で満たします（連続7接続までなので8本以内）。各湯どいには、手前の湯どいを通った湯が入ります。`gather` は、先にその湯どいへ源泉の湯を何バケツ通したことにするかで、湯の花をためた状態にします。
- `boards` は、`pos` の掲示板に、`spring` の座標のチャンクの源泉の温泉分析書を貼ります。
- `"normalWorld": true` は平坦ワールドの代わりに通常のワールドを開きます（`seed` でシードを指定。既定1）。ワールド生成の結果（野湯など）を撮るときに使います。
- `findPool` は、`setup` の後で、通常のワールドの指定した中心チャンク（`center` は [X, Z]、省略時は原点）から近い順に `radius` チャンク以内を調べ、`regions`（地域のID）の源泉で、ワールド生成が掘った野湯の湧出口を探します。見つかった座標はログ（`DOC SHOTS: natural pool at`）に出ます。地域ごとの源泉の数も出るので、シードを選ぶ目安になります。湧出口の直下に続く地下の源泉の深さと、その底のブロックもログ（`DOC SHOTS: shaft depth`）に出ます。
- `poolCamera` は、見つけた野湯の真ん中から、湧出口の向きを基準に `[前, 上, 右, 見る高さ]` だけ離れた位置にカメラを置き、湧出口を見ます（前は湧出口が向いている方。見る高さは湧出口の下端からの高さ、既定0.5）。
- `caveCamera` は、プレイヤーから8チャンク以内で最も近い洞窟の温泉を探し、水面と天井がよく見える位置にカメラを置きます。`columns`（水面の最小ブロック数、既定1）、`sea`（trueで海食洞だけ）、`low`・`high`（水面からの高さの範囲、既定2・5）を指定できます。見つけた場所・湯温・カメラの位置はログに出ます。
- `camera` は `[x, y, z, 向き(yaw), 見下ろす角度(pitch)]` です。プレイヤーはクリエイティブで飛び、既定ではHUDと手を隠します（`"hud": true` で表示）。
- `slot` は選ぶホットバーの位置です。最初のスロットには、ほかのMODが最初に渡す本が入ることがあります。
- `use` はその座標のブロックの面を右クリックし、`ponder` はアイテムIDのPonderを開いて `time`（tick）まで進めます。
- `clicks` は開いた画面の `[x, y, ボタン]` をクリックし、`keys` は開いた画面にキーコード（GLFW）を送ります。Ponderの次の場面は `"keys": [68]`（Dキー）で開きます。
- 待ち時間は `commandWait`（既定10 tick）、`openWait`（20）、`wait`（撮影前、60）です。
- ゲームの時刻は正午に固定し、天候・昼夜・モブの湧きを止めて撮ります。
- `crop` は `[x, y, 幅, 高さ]`、`width` は縮小後の幅です。拡張子が `.jpg` なら品質90で保存します。

撮影処理は `net.createhotsprings.client.DocShots` で、`-PdocShots` を付けたときだけ動きます。

| 撮影設定 | 撮るもの |
| --- | --- |
| `docs/shots/standalone.json` | Createなしの井戸・浴槽と探査計の表示（`-Pstandalone`） |
| `docs/shots/ponders.json` | Ponder：へらの落とし口、支持台と保温ぶた、自噴井戸、ハーブ湯とペースト、井戸のハンドル |
| `docs/shots/well-handle.json` | 井戸頭の上に乗せた井戸のハンドルと外向きの湯どい |
| `docs/shots/wellhead.json` | 井戸頭とポンプ、ゴーグル、縦の配管の断面、地熱探査計（温泉と冷鉱泉）、Ponder |
| `docs/shots/pool-goggles.json` | 湧出口の無制限表示 |
| `docs/shots/town.json` | 温泉街の全景、のれん、内湯、湯畑 |
| `docs/shots/minerals.json`、`docs/shots/mineral-ponder.json` | 付着の3色と吐水口の拡大（単体）、析出の解説（Createあり） |
| `docs/shots/hillside.json`、`docs/shots/hillside-b.json` | 山麓の温泉街の自然生成2地点と通路・地形の検査 |
| `docs/shots/furnishings.json` | 建材と番頭、建材のPonder |
| `docs/shots/materials.json` | 和の建材で組んだ浴場の正面と夕景、3色の瓦屋根、和室、洗い場、岩風呂、建材のPonder4種（Createあり） |
| `docs/shots/bath.json` | 浴槽と湯口、ゴーグル、入浴中と湯上がりの効果、浴槽と入浴のPonder |
| `docs/shots/overheat.json` | 入浴のPonderで効能とのぼせの3段階を撮影（Createあり） |
| `docs/shots/regeneration.json` | プレイヤーと動物・村人の再生能力の温度条件を説明するPonder（Createあり） |
| `docs/shots/ventilation.json` ・ `docs/shots/ventilation-ponder.json` | 密閉した浴室、換気扇の設置後、換気扇のPonder（Createあり） |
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
| `docs/shots/cave.json` | 洞窟の野湯、温泉湖2か所、蒸気噴出孔と滴る珪華のPonder（Createあり） |
| `docs/shots/sea-cave.json` | 海食洞の湯2か所。`run/mods` にTerralith 2.6.2、Tectonic 3.0.28、Lithostitched 1.8.1を入れて撮影（`-Pstandalone`） |
| `docs/shots/hot-river.json` | 温泉の川の流れ出し、析出した岩、合流、滝、滝つぼ、上空、Ponder（Createあり）。`findPool.river` に24×24チャンク単位の区画番号 [東, 南] を指定すると、川の経路・落差・湯温をログに出す |
| `docs/shots/alpine.json` | 温泉湖の全景と岸辺、湯気の中。`findPool.alpine` は12×12チャンクの区画を探索し、`poolCamera` は湖の中心からの [東, 上, 南, ヨー, ピッチ] で指定します（`-Pstandalone`） |
| `docs/shots/lake-gate.json` | 温泉湖の岸から取水する水門。閉じた状態と全開の状態を同じ位置から撮影（`-Pstandalone`） |
| `docs/shots/cross.json` | 湯どいの四方接続、レンチで東側を切断した後、分岐のPonder（Createあり） |
| `docs/shots/third-person.json` | 三人称の正面と背面から見た浴槽の水面と身体（`thirdPerson` に `front` または `back` を指定） |
| `docs/shots/steam-trees.json` | 同じ源泉チャンクで木を置く前と後の地表の湯けむり（`-Pstandalone`） |
| `docs/shots/meters.json` | 浴槽での温度計・泉質調査器の使用と両方のPonder（Create併用） |
| `docs/shots/meter-flume.json` | 井戸から湯どいへ流れる温泉水の測定（`-Pstandalone`） |
| `docs/shots/mountain.json` | 通常地形の大規模な野湯。`findPool.large` は候補を絞った後、水面が90ブロック以上の場所を撮影。後半は温泉湖の全景、湖岸、湧出口、湯気と湖底を撮影（`-Pstandalone`） |
| `docs/shots/pressure.json` | 異なる泉質の落水（`handPump` で井戸頭を10 tickごとに手押し）、井戸・へら・分岐・縁からのあふれ・温泉湖のPonder（Createあり） |
| `docs/shots/shaders.json` | IrisとMakeUp Ultra Fastのlow設定で撮影（`-Pstandalone`） |
| `docs/shots/flume-items.json` | ホットバーに並べた湯どい・斜め湯どい・ハーフ斜め湯どいなどのアイコン（`-Pstandalone`） |
| `docs/shots/flumes.json` | Createなしのへらでの開閉、水門、分岐、落水、飛沫、斜め湯どいの破壊（`-Pstandalone`） |
| `docs/shots/pool.json` | 通常のワールド（シード1）で見つけた野湯の全景、湧出口のゴーグル、湧出口・湯どいのPonder |
| `docs/shots/flume-woods.json` | 11種の木材の湯どい・ふたを掛けた湯どい・斜め湯どいの比較（`-Pstandalone`） |
| `docs/shots/portrait.json` | 縦型の温泉分析書とPonder。`portrait` が true のときは2×3、さらに `large` が true なら3×4を設置します。 |
| `docs/shots/report.json` | 温泉成分掲示表の2×1と4×2、並べた比較、作り分けのPonder。`ink` に染料の色名（例 `white`）を指定できます。`large` が true のときは左下を起点に4×2を設置します。`boards` の `reportCelsius` に測定湯温、`background` に背景のブロックIDを指定します。 |
| `docs/shots/extras.json` | 湯畑（湯どい）・ふたを掛けた湯船・掲示板の全景、掲示板の文字、湯どいの湯の花、循環ろ過器のPonder、湯の花ブロックと湯の花の塊（`setup` で置く）とそのPonder |

### 海底の熱水噴出孔

`./gradlew runClient -PdocShots=docs/shots/vent.json` の後に `python3 tools/doc_shots.py docs/shots/vent.json` を実行します。水槽内で自然生成と同じ煙突配置処理をシード101で呼び出し、暗視で撮影します。2枚目は噴流の近景、3枚目はCreate併用時のPonderです。

### 源泉ごとの濁り

`./gradlew runClient -PdocShots=docs/shots/turbidity.json` の後に `python3 tools/doc_shots.py docs/shots/turbidity.json` を実行します。湯温と水深を揃え、左列の硫黄泉は成分の乱数シードを3に固定して、別々の源泉から引いています。

### Createで排水した湯を温め直す

`./gradlew runClient -PdocShots=docs/shots/reheat.json` の後に `python3 tools/doc_shots.py docs/shots/reheat.json` を実行します。循環ろ過器のPonderの終盤で、往復の配管の間にバーナーとタンクを置いた場面を撮ります。

### バイブラ

`./gradlew runClient -PdocShots=docs/shots/vibra.json` の後に `python3 tools/doc_shots.py docs/shots/vibra.json` を実行します。5×5の浴槽にバイブラを中央に1台置いた全景と近景、Ponderの説明を撮ります。

### 瓶入り牛乳

`./gradlew runClient -PdocShots=docs/shots/milk.json` の後に `python3 tools/doc_shots.py docs/shots/milk.json` を実行します。Ponderの「湯上がりの瓶入り牛乳」で飲むタイミングを説明する場面を撮ります。

### 温泉街の撮影

`./gradlew runClient -Pstandalone -PdocShots=docs/shots/town.json` と `python3 tools/doc_shots.py docs/shots/town.json` を実行します。`town` は平坦ワールドに街の構造を配置し、指定した泉温に応じて通常生成と共通の処理でふたと調温設備を設置します。`checkTown` を付けたカットで取水・送湯・貯湯・溢れの量と温度をサーバーログに記録します。撮影用の座標はこの配置に対応しています。

## 泥湯とシャワー

`./gradlew runClient -PdocShots=docs/shots/mud.json` の後に `python3 tools/doc_shots.py docs/shots/mud.json` を実行します。5×5の泥床、散水中のシャワー、CreateのPonderを撮影します。

## 通常地形の温泉街

`./gradlew runClient -Pstandalone -PdocShots=docs/shots/town-natural.json` の後に `python3 tools/doc_shots.py docs/shots/town-natural.json` を実行します。シード12345で構造物を有効にした通常ワールドを作り、観戦モードで移動します。`town.json` の平面展示とは異なり、構造や源泉の手動設置はありません。ログの `natural town` と `natural bath` で構造の分割数、浴槽判定、湯量、絶対温度を確認できます。

### 山麓の温泉街の検査

`python3 tools/generate_hillside_town.py` は20個の構造物ファイルと検査点の一覧 `build/hill-sites.json` を出力します。設計を変えた場合は、一覧の `stair_checkpoints` と `doorways` の座標をこの順に両撮影定義の `hillPath` に反映してください。

```sh
for scene in hillside hillside-b; do
    ./gradlew runClient -Pstandalone -PdocShots=docs/shots/$scene.json || exit 1
    python3 tools/doc_shots.py docs/shots/$scene.json || exit 1
done
```

標準ワールドを新規生成し、シード12345で別々の街に移動します。手動での構造物設置や整地は行いません。各実行のログで `HILL:` を検索します。全20ピースの読み込み、通路と玄関の足場・頭上、石段の連続性、貯湯槽・受け槽・浴槽の計11槽の形状と水量を確認できます。現地の地形に合わせて変形する外縁を除き、設計上の空間を塞ぐ固体（葉は別集計）と、本来ブロックがある場所の空気を集計します。`gapsBelowBase` は地下の基礎最下面よりさらに1ブロック下の空洞を含む参考値です。
