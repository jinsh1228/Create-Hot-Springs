# 掲示板

壁に掛け、温泉分析書を貼る板です。近くの浴槽の泉質・掲示・湯温・状態を、看板と同じ文字で正面に描きます（[掲示板](../../docs/extras.md#掲示板)）。

## 仕様

| 項目 | 内容 |
| --- | --- |
| ID | `japanese_hot_springs:notice_board` |
| 素材の表現 | 檜の木枠に貼った紙。上端に赤い留め具 |
| 形で伝えること | 壁から2ピクセル浮いた板。文字は紙の面に描く（`NoticeBoardRenderer`、1ブロックを96ピクセルとする大きさ、幅76ピクセルで折り返し、8行まで） |
| 向き | `facing`（水平4方向）。正面が手前。背面の壁が固い面でないと落ちる |

## 寸法と接続面

| 部分 | 範囲（ピクセル） | テクスチャ |
| --- | --- | --- |
| 板 | (1, 1, 14)〜(15, 15, 16)（北向きのとき） | 正面 `notice_board`、ほかの面 `hinoki` |

接続面はありません。

## ファイル

| ファイル | 内容 |
| --- | --- |
| `notice_board.model.json` | 仮モデル（`models/block/notice_board.json` の写し。北が正面） |
| `notice_board.png` | 仮テクスチャ（`tools/generate_textures.py` で作る。木枠は `../bath_cover/hinoki.png`） |

## 進捗

| 日付 | 内容 |
| --- | --- |
| 2026-12-20 | 仮モデルと仮テクスチャを作り、0.5.0で組込み。実画面で確認（`docs/images/notice-board.png`） |

大きさ別の掲示板（`report_board`・`large_report_board`・`portrait_report_board`・`large_portrait_report_board`）は、このブロックの見た目を共用します（アイテムモデルは `block/notice_board` の写し。大きさ別の専用絵は未制作）。

温泉成分掲示表は横2×縦1または横4×縦2ブロックの壁掛けです。分析書を使う前は、同じ大きさの木枠と無地の紙に案内の文字だけを描きます。左右の境目をまたぐ背景、罫線と測定値を NoticeBoardRenderer で描画します。[設置例](../../docs/images/spring-report-wall.png)

縦型は2×3と3×4の壁掛けです。上に分析値、中央にイオンと遊離成分の表、下に泉質と検印を配置します。[大小の設置例](../../docs/images/portrait-pair.png)
