package com.example.data.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FavoritesRepository(
    private val favoriteDao: FavoriteDao,
) {
    val favoriteIds: Flow<Set<Long>> = favoriteDao.observeFavoriteIds().map { it.toSet() }

    suspend fun toggleFavorite(mediaId: Long, uriString: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            favoriteDao.deleteById(mediaId)
        } else {
            favoriteDao.insert(FavoriteEntity(mediaId = mediaId, uriString = uriString))
        }
    }

    suspend fun setFavorites(items: List<Pair<Long, String>>, favorite: Boolean) {
        if (favorite) {
            favoriteDao.insertAll(
                items.map { (id, uri) -> FavoriteEntity(mediaId = id, uriString = uri) }
            )
        } else {
            favoriteDao.deleteByIds(items.map { it.first })
        }
    }

    suspend fun removeMissing(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            favoriteDao.deleteByIds(ids)
        }
    }
}
