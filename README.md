<img src="docs/icon/icon-512.png" width="96">

[English](README.en.md) | **日本語**

# ゆる坂マップ (Yurusaka)

**坂の少ない道を選んで歩く、日本向けの Android 地図アプリです。** 早歩きの運動（快走）にも使えます。

- 🟥 **坂が見える**: 徒歩ルートの上り坂をオレンジ・赤、急な下りを紫で地図に表示します（国土地理院の標高データ）。
- 🔀 **坂を避ける**: Google の候補に加えて、坂を迂回するルートを自動で探し、「坂なし」「急坂なし」を選べます。赤い坂をタップすると「この坂を迂回」も。
- 🏃 **快走（早歩き）**: インターバル速歩（3分速く・3分ゆっくり）やタイム挑戦。坂の区間は目標から外します。記録は端末内だけに保存。
- 🧭 **道案内**: 進行方向モード、残り時間の表示。
- 🚃 **電車・バス**: このアプリには乗換検索はありません。徒歩が長いとき（初期値 20 分超）は、Google マップ / Yahoo!乗換案内で開くボタンを出します。
- 🔎 場所の検索、近くを探す、ルート沿いで探す、マイプレイス・お気に入り・リスト、タブ。

> 🤖 **バイブコーディングで作ったアプリです。** コードのほぼすべては、AI（Anthropic の Claude）との会話で書いたものです。
> 人が一行ずつ書いて確かめたコードではありません。自動テスト（700件以上）は通していますが、思わぬ不具合があるかもしれません。

> ⚠️ **β版です。** 坂の判定は地面の標高から計算した目安です。歩道橋・階段・地下道などは実際と違うことがあります。歩きながら画面を見ないでください。

## 必要なもの

| もの | 必須？ | 用途 |
|---|---|---|
| Android 13 以上 | 必須 | |
| **あなた自身の Google Maps Platform API キー** | **必須**（検索・ルート） | Places API (New) と Routes API。個人の利用なら無料枠に収まるのがふつうです（請求先アカウントの登録は必要）。 |
| OpenStreetMap の経路サーバー（Valhalla）の URL | 任意 | OpenStreetMap のデータで坂の少ない道をもう1本探します。 |

地図そのものの表示はアプリに組み込まれたキー（地図表示専用・無料）を使うので、キーがなくても地図は見られます。

**キーの取り方は [docs/API_KEYS.md](docs/API_KEYS.md) を見てください。** 初回起動時の「はじめに」画面でも案内します。

## インストール

1. [Releases](../../releases/latest) から `yurusaka-<版>.apk` をダウンロード
2. 「提供元不明のアプリ」を許可してインストール
3. 「はじめに」で API キーを入力

以後の更新は アプリ内（設定 → アプリの更新）でできます。

> 公式ビルドの署名: SHA-1 は [docs/API_KEYS.md](docs/API_KEYS.md#公式ビルドの署名) に書いてあります。Google API キーの制限にはこの値を使います。

### 公式版

公式版は **nianztianp だけ**が、このリポジトリの [Releases](../../releases) で公開しています（Google Play で公開したら、ここにリンクを載せます）。
公式版のパッケージ名（applicationId）は **`io.github.nianztianp.yurusaka`** です。ほかのパッケージ名のものは公式版ではありません。

## 自分でビルドする

```sh
# Android SDK (platform 36) が必要
echo "sdk.dir=/path/to/android-sdk" > local.properties
# 自分のキー（任意: 地図表示用と検索用を兼ねられます）
echo "GOOGLE_MAPS_API_KEY=AIza..." >> local.properties
./gradlew testDebugUnitTest assembleDebug
```

Android に依存しないロジックだけなら SDK なしで: `./gradlew -p tools/jvm-check test`

自分でビルドした APK は署名が違うため、公式ビルドの上には入りません（先にアンインストールが必要）。

## データとプライバシー

- アカウント登録なし。広告・解析・クラッシュ送信なし。
- 保存した場所・履歴・快走の記録は**端末内だけ**。Google の場所は**場所 ID だけ**を保存し、名前や住所は表示のたびに Google から取り直します（Google Maps Platform の規約）。
- 位置情報は、ルートや検索をしたときに Google（と設定した場合の Valhalla サーバー、標高タイルの国土地理院）に送られます。
- 権限: 位置情報（現在地・道案内・快走）、バイブ、通知と位置情報のフォアグラウンドサービス（快走中だけ。画面を消しても計測を続けるため）、スリープ防止（快走中のタイマー）、アプリの更新のインストール。バックグラウンドの位置情報の権限は求めません。

くわしくは [プライバシーポリシー](PRIVACY.md) と [利用規約](TERMS.md)。

## クレジット

- 地図・場所・徒歩ルート: Google（[Google マップ / Google Earth 追加利用規約](https://maps.google.com/help/terms_maps/)、[Google プライバシーポリシー](https://policies.google.com/privacy)）
- 標高: [国土地理院](https://maps.gsi.go.jp/development/ichiran.html) の地理院タイル（標高タイル）を加工して作成
- OpenStreetMap の経路（使う場合）: © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)（ODbL）, [Valhalla](https://github.com/valhalla/valhalla)

## ライセンス

**オープンソースです。** ライセンスは [GNU GPL v3](LICENSE)（またはそれ以降の版、SPDX: `GPL-3.0-or-later`）。

- ✅ だれでも無料で、コードを読む・改変する・ビルドする・使う・配布することができます。
- 🔁 改変版を配布するときは、**そのソースコードも GPL v3 で公開**してください（アプリストアで配布する場合も同じです）。
- Google Play 開発者サービス（Maps SDK）と組み合わせて配布することは、追加の許可で認めています（[NOTICE.md](NOTICE.md)）。
- 名前「ゆる坂マップ」「Yurusaka」とアイコンはライセンスに含まれません。フォークは名前・アイコン・applicationId を変えてください（[TRADEMARKS.md](TRADEMARKS.md)）。
- 同梱しているライブラリはそれぞれのライセンス（ほぼ Apache-2.0）です。アプリの 設定 → オープンソースライセンス で見られます（[NOTICE.md](NOTICE.md)）。

## 参加する

不具合・要望は [Issues](../../issues) へ（日本語でも英語でも OK）。プルリクエストの前に [CONTRIBUTING.md](CONTRIBUTING.md) を読んでください。コードの構成は [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)、[docs/UI.md](docs/UI.md)、[docs/ROUTE_SEARCH.md](docs/ROUTE_SEARCH.md) にあります。
セキュリティの問題は [SECURITY.md](SECURITY.md) の方法で非公開で知らせてください。

個人で気ままに作っているプロジェクトです。返事が遅れることがあります。
