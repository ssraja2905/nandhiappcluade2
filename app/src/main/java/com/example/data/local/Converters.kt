package com.example.data.local

import androidx.room.TypeConverter
import com.example.data.model.UserRole

/**
 * Room TypeConverter for enum and complex types.
 */
class Converters {
  @TypeConverter
  fun fromUserRole(role: UserRole): String = role.name

  @TypeConverter
  fun toUserRole(name: String): UserRole = try {
    UserRole.valueOf(name)
  } catch (e: Exception) {
    UserRole.CUSTOMER
  }
}
