package com.example.data.local

import androidx.room.*
import com.example.data.model.UserRole
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Room database operations on User entities.
 */
@Dao
interface UserDao {
  @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
  suspend fun getUserByEmail(email: String): UserEntity?

  @Query("SELECT * FROM users WHERE phone = :phone LIMIT 1")
  suspend fun getUserByPhone(phone: String): UserEntity?

  @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
  suspend fun getUserById(id: String): UserEntity?

  @Query("SELECT * FROM users ORDER BY name ASC")
  fun getAllUsers(): Flow<List<UserEntity>>

  @Query("SELECT * FROM users WHERE role = :role")
  fun getUsersByRole(role: UserRole): Flow<List<UserEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertUser(user: UserEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertUsers(users: List<UserEntity>)

  @Update
  suspend fun updateUser(user: UserEntity)

  @Query("UPDATE users SET isDarkMode = :isDark WHERE id = :id")
  suspend fun updateThemePreference(id: String, isDark: Boolean)

  @Query("UPDATE users SET lastLoginTimestamp = :timestamp WHERE id = :id")
  suspend fun updateLastLogin(id: String, timestamp: Long)

  @Query("DELETE FROM users WHERE id = :id")
  suspend fun deleteUser(id: String)
}
