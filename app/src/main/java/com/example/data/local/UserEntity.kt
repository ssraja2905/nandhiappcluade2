package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.UserRole

/**
 * Room Entity representing authenticated users and role-based permissions in NandhiApp.
 * Supports Customer, Workshop Partner, and Admin roles with fine-grained access control.
 */
@Entity(tableName = "users")
data class UserEntity(
  @PrimaryKey
  val id: String,
  val email: String,
  val name: String,
  val phone: String,
  val role: UserRole,
  val workshopId: String? = null,
  val permissions: String = "",
  val isDarkMode: Boolean = true,
  val lastLoginTimestamp: Long = System.currentTimeMillis()
)
