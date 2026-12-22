# 山麓の温泉街

山裾の門から、石段を上って左右の宿を訪ね、最上段の大浴場へ。谷側を振り返ると、商店の屋根越しに山の麓を見渡せます。

![山側の浴場まで続く五段の街](images/hill-overview.png)

## 探し方

構造物を有効にしたオーバーワールドの新規生成範囲に出現します。コマンドを使える場合は `/locate structure create_hot_springs:hillside_town` で探せます。[従来の温泉街](town.md)も残ります。

街の幅は128ブロック、奥行きは160ブロックです。東西南北で斜面を比較し、山側と谷側の標高差が32〜68ブロックある場所を探します。各段の地形を計135地点で調べ、全段の基礎と屋根が収まる高さを選びます。入口の手前12ブロックは、森や草原との高さの差に合わせて階段か石畳になります。近くに25℃以上の源泉も必要です。

## 石段と湯巡り

中央の大石段と左右の小道を踊り場でつなぎ、12ブロックずつ計48ブロック上ります。中腹の旅館は4階建て。最上段の内湯から一段下りると岩風呂があります。湯畑の3列の湯どいには、周辺の源泉に合わせてフタと熱源を配置します。

![桜と茶屋が並ぶ中央の石段](images/hill-stairs.png)

![石段の途中から望む木造旅館](images/hill-middle.png)

![山側から見た湯畑と街](images/hill-down.png)

左右の浴場には脱衣籠と洗い場を設けました。内湯と露天風呂の湯面はそれぞれ15×9ブロックで、足湯は9×3ブロックです。近くに温泉湖があると、[第1系統が湖から取水](town.md#温泉湖からの引き湯)します。

![山上の大浴場](images/hill-bath.png)

![桜のある露天風呂](images/hill-out.png)

![木の湯どいが並ぶ湯畑](images/hill-water.png)

## 通常ワールドで訪ねる

Minecraft 1.21.1の標準地形で構造物を有効にし、シード `12345` を使った例です。観戦モードで以下の座標へ移動すると上空から見渡せます。

- サバンナ側の街　`/tp @s 13384 200 8120`
- 針葉樹林側の街　`/tp @s 10680 175 13064`

![針葉樹林の斜面の温泉街](images/hill-valley.png)

![夕方の山門](images/hill-approach.png)

![灯りがともる旅館街](images/hill-evening.png)

## 設計の参考にした温泉地

- [渋川市・伊香保の石段街](https://www.city.shibukawa.lg.jp/kankou-site/kankou/000357/000360/p000206.html)と[大堰と小間口](https://tabi-mag.jp/gu0027/)を参考に、宿と店が迫る階段を街の軸にし、山側で湯を分ける構成にしました。
- [渋温泉・金具屋斉月楼の文化財資料](https://online.bunka.go.jp/heritages/detail/194429)と[宿の夜景](https://www.kanaguya.com/)から、木造の上階を重ねた軒と窓の並びを研究しました。
- [湯平の石畳](https://yufuin.gr.jp/spot/spot-1263/)、[黒川温泉の湯あかり](https://www.kurokawaonsen.or.jp/event/yuakari/)、[有馬の湯本坂](https://www.jalan.net/kankou/spt_28100af2160017390/)を路地の幅や足元の照明の参考にしました。
- [野沢温泉の大湯](https://nozawakanko.jp/spot/spot-7450/)の玄関と[道後温泉本館](https://www.city.matsuyama.ehime.jp/kanko/kankoguide/rekishibunka/bunkazai/kuni/dougoonsen_honkan.html)の屋根を、大浴場の正面を考える際に参照しました。
- [積善館の本館](https://www.sekizenkan.co.jp/honkan/)と[山の斜面に連なる各館](https://www.sekizenkan.co.jp/about)から高低差を生かす配置を、[草津の湯畑](https://www.kusatsu-onsen.ne.jp/kankou/1004.php)から木樋を見下ろす景観を取り入れました。
