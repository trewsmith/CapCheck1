package com.trewsmith.capcheck.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.trewsmith.capcheck.data.model.PriceAlert
import kotlinx.coroutines.tasks.await

class PriceAlertRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private fun userCollection() = db.collection("users")
        .document(auth.currentUser!!.uid)
        .collection("price_alerts")

    suspend fun getAlerts(): List<PriceAlert> {
        return userCollection()
            .get()
            .await()
            .toObjects(PriceAlert::class.java)
    }

    suspend fun upsertAlert(alert: PriceAlert) {
        userCollection().document(alert.symbol).set(alert).await()
    }

    suspend fun removeAlert(symbol: String) {
        userCollection().document(symbol).delete().await()
    }

    suspend fun markTriggered(symbol: String, triggeredAt: Long) {
        userCollection().document(symbol).update("lastTriggeredAt", triggeredAt).await()
    }
}

