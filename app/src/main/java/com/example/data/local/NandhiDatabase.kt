package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.UserRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Local Room Database for NandhiApp persistence.
 * Stores user profiles, authentication roles, access control permissions, and user preferences.
 */
@Database(entities = [UserEntity::class], version = 1, exportSchema = false)
@TypeConverters(Converters::class)
abstract class NandhiDatabase : RoomDatabase() {
  abstract fun userDao(): UserDao

  companion object {
    @Volatile
    private var INSTANCE: NandhiDatabase? = null

    fun getDatabase(context: Context): NandhiDatabase {
      return INSTANCE ?: synchronized(this) {
        val instance = Room.databaseBuilder(
          context.applicationContext,
          NandhiDatabase::class.java,
          "nandhi_database"
        )
        .fallbackToDestructiveMigration()
        .addCallback(object : RoomDatabase.Callback() {
          override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            CoroutineScope(Dispatchers.IO).launch {
              getDatabase(context).userDao().insertUsers(emptyList())
            }
          }
        })
        .build()
        INSTANCE = instance
        instance
      }
    }

    fun seedUsers(): List<UserEntity> = listOf(
      UserEntity(
        id = "usr_cust_1",
        email = "ssraja2905@gmail.com",
        name = "S. Raja",
        phone = "9876543210",
        role = UserRole.CUSTOMER,
        permissions = "VIEW_WORKSHOPS,BOOK_SERVICE,MANAGE_GARAGE,SUBMIT_REVIEW",
        isDarkMode = true
      ),
      UserEntity(
        id = "usr_workshop_1",
        email = "partner@nandhiapp.co.in",
        name = "S. Raja (Partner)",
        phone = "77080 44044",
        role = UserRole.WORKSHOP_PARTNER,
        workshopId = "ws_1",
        permissions = "MANAGE_JOB_CARDS,MANAGE_SERVICES,CREATE_OFFERS,VIEW_PAYOUTS,TOGGLE_BAY_STATUS",
        isDarkMode = true
      ),
      UserEntity(
        id = "usr_admin_1",
        email = "admin@nandhiapp.co.in",
        name = "Kenvira Admin",
        phone = "1800 123 4567",
        role = UserRole.ADMIN,
        permissions = "ALL_ACCESS,APPROVE_WORKSHOPS,APPROVE_SERVICES,APPROVE_OFFERS,MANAGE_COMMISSIONS,SYSTEM_AUDIT",
        isDarkMode = true
      )
    )
  }
}
