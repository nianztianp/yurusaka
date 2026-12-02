# NOTICE

ゆる坂マップ (Yurusaka)
Copyright (C) 2026 nianztianp and contributors
SPDX-License-Identifier: GPL-3.0-or-later

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public
License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later
version. See [LICENSE](LICENSE).

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied
warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.

## Additional permission (GPL-3.0 section 7)

If you modify this program, or any covered work, by linking or combining it with the Google Play services client
libraries (including the Maps SDK for Android, `com.google.android.gms:*`) or the Maps Compose library, containing
parts covered by the terms of their respective licenses, the licensors of this program grant you additional permission
to convey the resulting work. This permission does not apply to any other non-free library.

## Names and icon

"ゆる坂マップ", "Yurusaka" and the app icon identify the official builds. They are not licensed under the GPL; see
[TRADEMARKS.md](TRADEMARKS.md). If you distribute a modified version, give it a different name, a different icon and a
different application ID, and do not suggest that it is the official app.

## Third-party libraries

The app bundles libraries under their own licenses (Apache-2.0 for almost all of them, BSD-3-Clause for one protobuf
file, the Android Software Development Kit License for Google Play services). Their notices are shown in the app under
設定 → オープンソースライセンス (generated at build time by the AboutLibraries Gradle plugin).

## Third-party data and services

Using the app means using services under their own terms, which the license of this code does not change:

- Google Maps Platform (Maps SDK for Android, Places API (New), Routes API): [Google Maps Platform Terms of Service](https://cloud.google.com/maps-platform/terms),
  [Google Maps/Google Earth Additional Terms of Service](https://maps.google.com/help/terms_maps/), [Google Privacy Policy](https://policies.google.com/privacy).
- 国土地理院 標高タイル: [国土地理院コンテンツ利用規約](https://www.gsi.go.jp/kikakuchousei/kikakuchousei40182.html) (公共データ利用規約 第1.0版 / PDL1.0).
  The app shows 「地理院タイル（標高タイル）を加工して作成」.
- OpenStreetMap data via a Valhalla server (optional, user-configured): © OpenStreetMap contributors, [ODbL](https://www.openstreetmap.org/copyright).
  Public servers have their own usage policies (for FOSSGIS: [Nutzungsbedingungen](https://fossgis.de/arbeitsgruppen/osm-server/nutzungsbedingungen)).
- Hand-offs to Google Maps, Yahoo!乗換案内 and 食べログ are plain links to their own apps or sites.
