package com.example.data.firestore

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

// Entry point for Firestore services targeting the configured database instance.
class NandhiFirestoreDataService(
  val db: FirebaseFirestore,
  val auth: FirebaseAuth = Firebase.auth
) {
  constructor(context: Context) : this(
    db = FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    ),
    auth = Firebase.auth
  )

  val users: UserFirestoreService = UserFirestoreService(db = db, auth = auth)
  val workshops: WorkshopFirestoreService = WorkshopFirestoreService(db = db, auth = auth)
  val services: ServiceFirestoreService = ServiceFirestoreService(db = db, auth = auth)
  val shop: ShopFirestoreService = ShopFirestoreService(db = db, auth = auth)
}
