[English summary below](#english)

# プライバシーポリシー（ゆる坂マップ）

最終更新: 2026年12月4日

ゆる坂マップ（以下「本アプリ」）は、個人が開発し、ソースコードを公開しているアプリです。開発者はサーバーを持たず、
**利用者の情報を集めません。**

## 1. 開発者が集める情報

ありません。アカウント登録、広告、アクセス解析、クラッシュの自動送信はありません。

## 2. 端末の中に保存される情報

次の情報は**端末の中だけ**に保存され、開発者には送られません。アプリを削除すると消えます。

- 保存した場所（マイプレイス・お気に入り・リスト）、検索履歴、ルートの履歴とブックマーク、開いているタブ
  - Google の場所は**場所 ID だけ**を保存します。名前・住所・位置は表示のたびに Google から取り直し、メモリーにだけ置きます。
- 快走（早歩き）の記録（日時・時間・距離・ルートの両端）
- 設定（快走の「あなたについて」に任意で入れた年齢・性別・身長を含みます。目安の速さを決めるためだけに使い、端末の外には出ません。設定 → 快走 の「削除」で消せます）、あなたの API キー（Android Keystore の鍵で暗号化）
- 通信の記録（リクエストログ: 送った要求の概要。キーは伏せ字）とクラッシュの記録
- 国土地理院の標高タイルのキャッシュ

設定 → バックアップ で、これらを JSON ファイルに書き出せます。ファイルの扱いは利用者の責任です。
クラッシュの記録は、利用者が「共有」を押したときだけ、選んだアプリに渡されます。

## 3. 外部サービスに送られる情報

機能を使うと、次のサービスに情報が送られます。各サービスのプライバシーポリシーが適用されます。

| 送り先 | いつ | 何を |
|---|---|---|
| Google（Maps SDK, Places API, Routes API） | 地図の表示、検索、場所の詳細、ルート | 地図の表示範囲、検索語、現在地や出発地・目的地の位置、あなたの API キー、端末とアプリの識別情報 |
| 国土地理院（cyberjapandata.gsi.go.jp） | 坂の計算 | 表示するルート付近の標高タイルの番号（＝おおよその場所） |
| Valhalla サーバー（設定した場合だけ） | 徒歩ルート | 出発地と目的地の位置 |
| GitHub（api.github.com） | 起動時の更新確認 | アプリの版を調べる要求（位置情報は送りません） |
| Google マップ / Yahoo!乗換案内 / 食べログ | ボタンを押したとき | 出発地・目的地・時刻などをリンクに入れて、そのアプリ・サイトを開きます |

- Google: [Google プライバシーポリシー](https://policies.google.com/privacy)
- 本アプリは Google マップの機能を含みます。その利用には [Google マップ / Google Earth 追加利用規約](https://maps.google.com/help/terms_maps/) が適用されます。

## 4. 位置情報と端末の権限

位置情報は、現在地の表示、現在地からのルート、道案内・快走のために使います。アプリを開いて使っているときに取得します。
バックグラウンドの位置情報の権限（「常に許可」）は求めません。

快走の間だけは、画面を消したりポケットに入れたりしても時間・合図・到着の判定が続くように、
**フォアグラウンドサービス**（位置情報）として動き、通知に経過時間と「一時停止・再開・終了」を表示します。
快走を終えるとサービスは止まり、位置情報の取得も止まります。取得した位置は端末の中で計算に使うだけで、
快走の記録には位置を保存しません（ルートの両端の名前だけ）。

| 権限 | 使い道 |
|---|---|
| 位置情報（正確・おおよそ） | 現在地、道案内、快走 |
| 通知 | 快走中の通知（許可しなくても快走は動きます） |
| フォアグラウンドサービス（位置情報） | 快走中、画面を消しても計測を続ける |
| スリープ防止（WAKE_LOCK） | 快走中の 1 秒ごとのタイマーと合図 |
| バイブレーション | 快走の合図 |
| アプリのインストール | 設定 → アプリの更新 |

## 5. 子どもの利用

特定の年齢層を対象にしていません。

## 6. 変更

このポリシーを変えるときは、この文書（GitHub）を更新します。

## 7. 連絡先

GitHub の Issues: <https://github.com/nianztianp/yurusaka/issues>

---

<a id="english"></a>

# Privacy policy (English summary)

Last updated: 4 December 2026

- The developer runs no server and **collects no data**. No account, ads, analytics or automatic crash reports.
- Saved places, history, tabs, brisk-walk records, settings and your API key (encrypted with the Android Keystore) stay
  **on your device**. Google places are stored as **place IDs only**; their details are fetched again and kept in memory.
- When you use a feature, data goes to the service that provides it: Google (map, search, routes: viewport, query,
  locations, your API key, app/device identifiers), GSI (elevation tiles near the route), your Valhalla server if you
  set one (start and goal), GitHub (update check, no location). Buttons that open Google Maps, Yahoo!乗換案内 or
  食べログ pass the trip in the link.
- The app includes Google Maps features; their use is subject to the [Google Maps/Google Earth Additional Terms of
  Service](https://maps.google.com/help/terms_maps/) and the [Google Privacy Policy](https://policies.google.com/privacy).
- Location is used while you use the app; no background location permission is requested. During a brisk walk (快走)
  only, a location foreground service with a notification keeps the timer, cues and arrival detection running with the
  screen off; it stops when the walk ends. Other permissions: notifications (optional), wake lock (the walk's timer),
  vibration, installing updates.
- Contact: <https://github.com/nianztianp/yurusaka/issues>
