# 参加のしかた / Contributing

ありがとうございます！日本語でも英語でも大丈夫です。 / Thanks! Japanese or English are both fine.

## Issue

- 不具合: 再現手順、アプリの版（設定 → アプリについて）、端末と Android の版、スクリーンショット。
  **API キーや自宅の位置が写らないように**してください。
- 要望: 何に困っているか、どうなってほしいか。

## Pull request

1. Issue で相談してから大きな変更を始めてください。
2. `develop` から branch を作り（PR の宛先も `develop`。`main` は公開版用）、小さくまとまった PR にしてください。
3. `./gradlew testDebugUnitTest assembleDebug` が通ること（CI でも動きます）。
   コードの地図は [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)（構成・保存のルール）、[docs/UI.md](docs/UI.md)（画面・戻る操作）、[docs/ROUTE_SEARCH.md](docs/ROUTE_SEARCH.md)（ルート沿いで探す）にあります。
4. 守ること（[CLAUDE.md](CLAUDE.md) にもあります）:
   - 画面の文字は日本語で、`app/src/main/res/values/strings.xml` にだけ書く（`ResourcesPolicyTest` が確認します）。
   - **Google の場所は場所 ID だけを保存する**（`core/places/PlaceStorage`）。ルートの結果や名前・住所・座標を DB やファイルに書かない。
   - 電車・バスの経路検索は入れない（乗換アプリへの受け渡しだけ）。
   - Room のスキーマ変更には migration と書き出したスキーマが必要。
   - キー・パスワード・keystore をコミットしない。
5. **貢献の許諾（大事）**: 下の「Contributor license grant」を読んでください。PR を出すと、それに同意したことになります。

## Pull requests (English)

Start with `docs/ARCHITECTURE.md`, `docs/UI.md` and `docs/ROUTE_SEARCH.md` (the code map). Open an issue before large changes, keep PRs small, make `./gradlew testDebugUnitTest assembleDebug` pass, keep UI text
Japanese in `strings.xml`, store Google places as place IDs only (`PlaceStorage`), add no transit routing, add a Room
migration for schema changes, and never commit keys or keystores.

## Contributor license grant / 貢献の許諾

By submitting a pull request (or any other contribution) to this repository, you agree that:

1. You wrote the contribution yourself, or otherwise have the right to submit it under these terms.
2. You grant the project owner (nianztianp) and anyone the owner licenses the project to a **perpetual, worldwide,
   non-exclusive, royalty-free, irrevocable** license to use, reproduce, modify, publish, distribute, sublicense,
   **relicense** (under any license, including a commercial or proprietary one) and **commercially distribute** your
   contribution, as part of this project or otherwise.
3. You keep the copyright in your contribution; the license to everyone else is the project's license
   ([GNU GPL v3 or later](LICENSE), with the additional permission in [NOTICE.md](NOTICE.md)).

PR を出すと、次に同意したことになります: (1) 自分で書いたか、出す権利がある。(2) オーナー（nianztianp）と、オーナーが許諾した人に、
あなたの貢献を使う・改変する・公開する・再許諾する・**別のライセンスに変える（商用・非公開を含む）**・**商用で配布する**ための、
永久・全世界・非独占・無償・**取り消せない**許諾を与える。(3) 著作権はあなたに残り、ほかの人への許諾はこのプロジェクトのライセンスのとおり。
