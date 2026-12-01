package com.trewsmith.capcheck.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

data class WatchlistItem(
    val symbol: String = "",
    val name: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val order: Long = 0L
)

class WatchlistRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private fun userCollection() = db.collection("users")
        .document(auth.currentUser!!.uid)
        .collection("watchlist")

    suspend fun getWatchlist(): List<WatchlistItem> {
        return userCollection().get().await()
            .toObjects(WatchlistItem::class.java)
    }

    suspend fun addToWatchlist(symbol: String, name: String) {
        val snapshot = userCollection().get().await()
        val nextOrder = (snapshot.documents.mapNotNull { it.getLong("order") }.maxOrNull() ?: -1L) + 1L
        val item = WatchlistItem(symbol = symbol, name = name, addedAt = System.currentTimeMillis(), order = nextOrder)
        userCollection().document(symbol).set(item, SetOptions.merge()).await()
    }

    suspend fun removeFromWatchlist(symbol: String) {
        userCollection().document(symbol).delete().await()
    }

    suspend fun updateOrder(symbolsInOrder: List<String>) {
        val batch = db.batch()
        symbolsInOrder.forEachIndexed { idx, symbol ->
            val doc = userCollection().document(symbol)
            batch.update(doc, "order", idx.toLong())
        }
        batch.commit().await()
    }
}
