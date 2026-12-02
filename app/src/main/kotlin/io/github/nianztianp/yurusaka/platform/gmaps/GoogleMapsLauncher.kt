package io.github.nianztianp.yurusaka.platform.gmaps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import io.github.nianztianp.yurusaka.core.i18n.FriendLanguage
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.platform.links.TabelogUrls

/**
 * Android side of the handoffs: decides *how* the URLs from [GoogleMapsUrls] / [TabelogUrls] are opened.
 *
 *  - 「Google マップで開く」: ACTION_VIEW restricted to the Maps app package (design §7.7); if the app
 *    isn't installed, the same link opens in a Custom Tab.
 *  - 「英語の Google マップで開く」: always a Custom Tab on the **web** version with `hl=en`, so the Maps app's own
 *    language setting is never touched (§7.3).
 *  - 「食べログで見る」: always a Custom Tab (the 食べログ app would drop the search keyword).
 */
object GoogleMapsLauncher {

    fun openPlaceInMapsApp(context: Context, place: Place) {
        val url = GoogleMapsUrls.place(place.name, place.id)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .setPackage(GOOGLE_MAPS_PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openInCustomTab(context, url)
        }
    }

    /** 「ストリートビュー」: the Maps app when installed, otherwise the web version in a Custom Tab. */
    fun openStreetView(context: Context, place: Place) = openDirections(context, GoogleMapsUrls.streetView(place.location))

    /**
     * Opens a Maps link built by [toGoogleMapsUrl] / [GoogleMapsUrls]. A link that carries a time is the web
     * form (design §7.7: the Maps app drops the time), so it goes to a Custom Tab; the plain form goes to the app.
     */
    fun openDirections(context: Context, url: String) {
        if ("/data=" in url) {
            openInCustomTab(context, url)
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .setPackage(GOOGLE_MAPS_PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openInCustomTab(context, url)
        }
    }

    /**
     * Opens a [MapsHandoff] (design §7.7):
     *  - no time → the Maps app (intent), falling back to a Custom Tab if it isn't installed;
     *  - time → the **web** version, because the app drops the time, in a Custom Tab pinned to the browser (the
     *    real browser renders the page reliably; the in-app WebView stayed blank on the owner's phone). If the
     *    link still ends up in the Maps app, the route card's 「アプリ内ブラウザで開く」 shows it in the WebView.
     */
    fun openHandoff(context: Context, handoff: MapsHandoff) {
        if (handoff.web) openInCustomTab(context, handoff.url) else openDirections(context, handoff.url)
    }

    /**
     * The user's default browser (Firefox, say), found with a neutral link so the Maps app's app-link claim on
     * google.com can't answer; Chrome-or-whatever Custom Tabs picks only when there is no usable default.
     */
    private fun browserPackage(context: Context): String? {
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        val pkg = context.packageManager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        return pkg?.takeIf { it != "android" && it != GOOGLE_MAPS_PACKAGE } ?: CustomTabsClient.getPackageName(context, null)
    }

    /** Opens [url] in the default browser app itself (never the Maps app). */
    fun openInBrowser(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        browserPackage(context)?.let { intent.setPackage(it) }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openInCustomTab(context, url)
        }
    }

    fun openPlaceInFriendLanguage(context: Context, place: Place, language: FriendLanguage = FriendLanguage.ENGLISH) {
        openInCustomTab(context, GoogleMapsUrls.placeInFriendLanguage(place.name, place.id, language))
    }

    fun openTabelog(context: Context, place: Place) {
        val area = TabelogUrls.areaFromAddress(place.address)
        // A Custom Tab, not a native-app intent: the 食べログ app drops the search keyword from the link.
        openInCustomTab(context, TabelogUrls.search(place.name, area))
    }

    fun openWebsite(context: Context, url: String) = openInCustomTab(context, url)

    /** Opens [url] in a Custom Tab (works from any Context). */
    fun openInCustomTab(context: Context, url: String) {
        val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
        tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Pin the Custom Tab to the browser so Android doesn't route the https link to the Maps app instead.
        browserPackage(context)?.let { tab.intent.setPackage(it) }
        try {
            tab.launchUrl(context, Uri.parse(url))
        } catch (_: ActivityNotFoundException) {
            // No browser at all: nothing sensible left to do.
        }
    }

    /** VIEW intent that must resolve to a non-browser app (API 30+); otherwise falls back to a Custom Tab. */
    fun openPreferNativeApp(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openInCustomTab(context, url)
        }
    }
}
