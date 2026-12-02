package io.github.nianztianp.yurusaka.data.sync

import io.github.nianztianp.yurusaka.core.sync.RowCodec
import io.github.nianztianp.yurusaka.core.sync.SyncCodecs
import io.github.nianztianp.yurusaka.core.sync.SyncCollection
import io.github.nianztianp.yurusaka.core.sync.SyncRow
import io.github.nianztianp.yurusaka.core.sync.SyncTables
import io.github.nianztianp.yurusaka.data.local.FavoriteDao
import io.github.nianztianp.yurusaka.data.local.LabeledPlaceDao
import io.github.nianztianp.yurusaka.data.local.PlaceListDao
import io.github.nianztianp.yurusaka.data.local.SearchHistoryDao
import io.github.nianztianp.yurusaka.data.local.toDomain
import io.github.nianztianp.yurusaka.data.local.toEntity
import javax.inject.Inject
import javax.inject.Singleton

/** The Room side of every synced table, adapted to the pure sync engine. */
@Singleton
class LocalSyncCollections @Inject constructor(
    labeled: LabeledPlaceDao,
    favorites: FavoriteDao,
    lists: PlaceListDao,
    history: SearchHistoryDao,
) {
    val all: List<SyncCollection> = listOf(
        object : SyncCollection {
            override val table = SyncTables.LABELED_PLACES
            override suspend fun localRows(): List<SyncRow> =
                labeled.getAll().map { SyncCodecs.labeledPlaces.toRow(it.toDomain()) }

            override suspend fun applyPulled(rows: List<SyncRow>) =
                labeled.applyPulled(rows.decode(SyncCodecs.labeledPlaces).map { it.toEntity() })
        },
        object : SyncCollection {
            override val table = SyncTables.FAVORITES
            override suspend fun localRows(): List<SyncRow> =
                favorites.getAll().map { SyncCodecs.favorites.toRow(it.toDomain()) }

            override suspend fun applyPulled(rows: List<SyncRow>) =
                favorites.applyPulled(rows.decode(SyncCodecs.favorites).map { it.toEntity() })
        },
        object : SyncCollection {
            override val table = SyncTables.LISTS
            override suspend fun localRows(): List<SyncRow> =
                lists.getAll().map { SyncCodecs.lists.toRow(it.toDomain()) }

            override suspend fun applyPulled(rows: List<SyncRow>) =
                lists.applyPulled(rows.decode(SyncCodecs.lists).map { it.toEntity() })
        },
        object : SyncCollection {
            override val table = SyncTables.SEARCH_HISTORY
            override suspend fun localRows(): List<SyncRow> =
                history.getAll().map { SyncCodecs.searchHistory.toRow(it.toDomain()) }

            override suspend fun applyPulled(rows: List<SyncRow>) =
                history.applyPulled(rows.decode(SyncCodecs.searchHistory).map { it.toEntity() })
        },
    )

    private fun <T> List<SyncRow>.decode(codec: RowCodec<T>): List<T> = mapNotNull { codec.fromRow(it) }
}
