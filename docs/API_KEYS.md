[English below](#english)

# API キーの設定

ゆる坂マップは、**あなた自身の Google Maps Platform の API キー**で場所の検索と徒歩ルートを使います。
キーはこの端末に暗号化して保存され、Google のサーバーにだけ送られます。料金はあなたの Google Cloud アカウントに付きます。

| | 必須？ | 何に使う |
|---|---|---|
| Google API キー（Places API (New) + Routes API） | **必須** | 検索・場所の詳細・徒歩ルート・坂の迂回 |
| Valhalla サーバーの URL | 任意 | OpenStreetMap のデータで坂の少ない道をもう1本 |
| （地図の表示） | 不要 | アプリに組み込まれたキー（地図表示専用・無料）を使います |

## 料金のめやす

2025年3月から、Google Maps Platform は API（SKU）ごとに毎月の無料枠があります（Essentials 1万回、Pro 5千回 など）。
1回の徒歩ルート検索は Routes API 1回＋坂の迂回を探すときに最大 4〜8 回、検索は Places API 1回です。
**個人がふつうに使う範囲なら無料枠に収まるのがふつう**ですが、保証はできません。下の「予算アラート」を必ず設定してください。
最新の料金: <https://developers.google.com/maps/billing-and-pricing/pricing>

## 手順（10分ほど）

1. **Google Cloud にログイン**して、新しいプロジェクトを作る: <https://console.cloud.google.com/projectcreate>
2. **請求先アカウント**をリンクする（無料枠の範囲でも必要です）。
3. **API を有効にする**（「API とサービス」→「ライブラリ」）
   - **Places API (New)**
   - **Routes API**
4. **API キーを作る**（「API とサービス」→「認証情報」→「認証情報を作成」→「API キー」）
5. **キーを制限する**（とても大事）
   - 「アプリケーションの制限」→ **Android アプリ** → 「項目を追加」
     - パッケージ名: `io.github.nianztianp.yurusaka`
     - SHA-1 証明書フィンガープリント: [公式ビルドの署名](#公式ビルドの署名)の値（自分でビルドした場合はその署名の SHA-1）
     - アプリの「はじめに」画面にも、いま入っているアプリのパッケージ名と SHA-1 が表示され、コピーできます。
   - 「API の制限」→ **キーを制限** → **Places API (New)** と **Routes API** だけ選ぶ
6. **予算アラートと上限**
   - 「お支払い」→「予算とアラート」で、たとえば月 100 円の予算アラートを作る
   - 「API とサービス」→ 各 API →「割り当て」で、1日あたりのリクエスト上限を小さめに（例: Routes API 300 回/日）
7. アプリの「はじめに」（または 設定 → API キー）に**キーを貼り付けて保存**

うまくいかないとき: 設定 → リクエストログ で、Google からの応答（403 など）を確認できます。
`API_KEY_ANDROID_APP_BLOCKED` はパッケージ名か SHA-1 の登録違いです。

## 公式ビルドの署名

GitHub Releases の APK は次の鍵で署名されています。

- パッケージ名: `io.github.nianztianp.yurusaka`
- SHA-1: `E8:EF:DC:DD:27:4B:EE:DE:88:3E:60:00:64:53:EF:0C:5B:D7:42:B4`
- SHA-256: `09:07:CE:88:A2:DA:BD:8C:E9:4B:15:D6:EF:F4:88:CA:D4:F7:0F:FF:D5:44:0D:FA:57:33:5E:02:24:39:17:6A`

## 任意: OpenStreetMap の経路サーバー（Valhalla）

URL を入れると、Google のルートとは別に、OpenStreetMap のデータで「坂を重く見た」徒歩ルートを1本探します（`use_hills: 0`）。
空欄なら使いません。

- 公開のデモサーバー（例: FOSSGIS の `https://valhalla1.openstreetmap.de/route`）は、ボランティアが運営しています。
  **1秒に1回まで**などの[利用条件](https://fossgis.de/arbeitsgruppen/osm-server/nutzungsbedingungen)を守って、少しだけ使ってください。保証はありません。
- たくさん使うなら、自分で Valhalla を立てるか、商用のサービスを使ってください。
- OpenStreetMap のルートには「© OpenStreetMap contributors」を表示します。

---

<a id="english"></a>

# API key setup (English)

Yurusaka uses **your own Google Maps Platform API key** for place search and walking routes. The key is stored
encrypted on the device and is only sent to Google. Usage is billed to your Google Cloud account.

| | Required? | Used for |
|---|---|---|
| Google API key (Places API (New) + Routes API) | **yes** | search, place details, walking routes, hill detours |
| Valhalla server URL | optional | one more hill-aware route from OpenStreetMap data |
| (map display) | no | a key built into the app (Maps SDK only, free) |

**Cost:** since March 2025 every Google Maps Platform SKU has a monthly free cap (10,000 Essentials, 5,000 Pro
events…). Personal use normally stays inside it, but set a budget alert anyway. Pricing:
<https://developers.google.com/maps/billing-and-pricing/pricing>

**Steps**

1. Create a Google Cloud project and link a billing account.
2. Enable **Places API (New)** and **Routes API**.
3. Create an API key.
4. Restrict it: *Application restrictions* → **Android apps** → package `io.github.nianztianp.yurusaka` + the SHA-1 below
   (or of your own build; the app's first-run screen shows both). *API restrictions* → only Places API (New) and Routes API.
5. Create a budget alert and lower the daily quotas.
6. Paste the key into the app (first-run screen, or 設定 → API キー).

**Official build signature:** SHA-1 `E8:EF:DC:DD:27:4B:EE:DE:88:3E:60:00:64:53:EF:0C:5B:D7:42:B4`

**Valhalla (optional):** public demo servers are volunteer-run; follow their usage policy (FOSSGIS: max. 1 request per
second, no guarantee). For heavier use, host your own Valhalla or use a commercial provider.
