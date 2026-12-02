# 参加のしかた / Contributing

ありがとうございます！日本語でも英語でも大丈夫です。 / Thanks! Japanese or English are both fine.

## Issue

- 不具合: 再現手順、アプリの版（設定 → アプリについて）、端末と Android の版、スクリーンショット。
  **API キーや自宅の位置が写らないように**してください。
- 要望: 何に困っているか、どうなってほしいか。

## Pull request

1. Issue で相談してから大きな変更を始めてください。
2. `main` から branch を作り、小さくまとまった PR にしてください。
3. `./gradlew testDebugUnitTest assembleDebug` が通ること（CI でも動きます）。
4. 守ること（[CLAUDE.md](CLAUDE.md) にもあります）:
   - 画面の文字は日本語で、`app/src/main/res/values/strings.xml` にだけ書く（`ResourcesPolicyTest` が確認します）。
   - **Google の場所は場所 ID だけを保存する**（`core/places/PlaceStorage`）。ルートの結果や名前・住所・座標を DB やファイルに書かない。
   - 電車・バスの経路検索は入れない（乗換アプリへの受け渡しだけ）。
   - Room のスキーマ変更には migration と書き出したスキーマが必要。
   - キー・パスワード・keystore をコミットしない。
5. コードは GPL-3.0-or-later（[NOTICE.md](NOTICE.md) の追加許可つき）で提供されます。PR を出すことで、その条件で提供することに同意したものとします。

## Pull requests (English)

Open an issue before large changes, keep PRs small, make `./gradlew testDebugUnitTest assembleDebug` pass, keep UI text
Japanese in `strings.xml`, store Google places as place IDs only (`PlaceStorage`), add no transit routing, add a Room
migration for schema changes, and never commit keys or keystores. Contributions are licensed under GPL-3.0-or-later
with the additional permission in [NOTICE.md](NOTICE.md).
