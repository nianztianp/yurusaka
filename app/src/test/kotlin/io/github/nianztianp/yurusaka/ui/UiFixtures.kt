package io.github.nianztianp.yurusaka.ui

import io.github.nianztianp.yurusaka.TestFixtures
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.OpeningHours
import io.github.nianztianp.yurusaka.core.model.Place
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.Stop

/** Fixtures for the Compose UI smoke tests. */
object UiFixtures {
    val shibuya = Stop("渋谷駅", code = "JY20", coord = LatLng(35.6580, 139.7016), gateway = "ハチ公口")
    val takadanobaba = Stop("高田馬場駅", code = "JY14", coord = LatLng(35.7128, 139.7038), gateway = "早稲田口")

    /** A Google walking route 渋谷駅 → インドカリー店 (one walk leg). */
    fun route(): Route {
        val depart = TestFixtures.at(8, 0)
        val legs = listOf(
            Leg.Walk(
                from = shibuya,
                to = Stop("インドカリー店", coord = LatLng(35.7131, 139.7031)),
                minutes = 21,
                meters = 1680,
                polyline = listOf(LatLng(35.6580, 139.7016), LatLng(35.7131, 139.7031)),
                exit = null,
                offsetMin = 0,
            ),
        )
        return Route(Provider.GOOGLE_WALK, depart, depart.plusMinutes(21), 21, null, 0, legs, durationSec = 21 * 60)
    }

    fun place(eatery: Boolean = true) = Place(
        id = "ChIJspicecurry",
        name = "スパイスカレー 高田馬場店",
        address = "東京都新宿区高田馬場1-1-1",
        location = LatLng(35.7131, 139.7031),
        types = if (eatery) listOf("indian_restaurant", "restaurant") else listOf("park"),
        primaryType = if (eatery) "indian_restaurant" else "park",
        primaryTypeLabel = if (eatery) "インド料理店" else "公園",
        rating = 4.3,
        userRatingCount = 120,
        openingHours = OpeningHours(true, listOf("月曜日: 11:00～22:00", "火曜日: 11:00～22:00")),
        phone = "03-1234-5678",
        websiteUri = "https://example.com/curry",
    )
}
