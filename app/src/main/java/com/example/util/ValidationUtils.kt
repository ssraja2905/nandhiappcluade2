package com.example.util

data class ValidationResult(
  val isValid: Boolean,
  val errorMessage: String? = null
)

data class PasswordValidationResult(
  val isValid: Boolean,
  val hasMinLength: Boolean,
  val hasUpper: Boolean,
  val hasLower: Boolean,
  val hasDigit: Boolean,
  val hasSpecial: Boolean,
  val errorMessage: String? = null
)

object ValidationUtils {

  // Validates a 10-digit Indian mobile number starting with 6-9.
  fun validateIndianMobile(phone: String): ValidationResult {
    val trimmed = phone.trim()
    if (trimmed.isEmpty()) {
      return ValidationResult(false, "Mobile number is required.")
    }
    if (!trimmed.all { it.isDigit() }) {
      return ValidationResult(false, "Mobile number must contain digits only.")
    }
    if (trimmed.length < 10) {
      return ValidationResult(false, "Mobile number is too short (${trimmed.length}/10 digits).")
    }
    if (trimmed.length > 10) {
      return ValidationResult(false, "Mobile number cannot exceed 10 digits (${trimmed.length} digits entered).")
    }
    val firstDigit = trimmed[0]
    if (firstDigit !in '6'..'9') {
      return ValidationResult(false, "Invalid Indian mobile number. Must start with 6, 7, 8, or 9.")
    }
    return ValidationResult(true)
  }

  fun validateEmail(email: String): ValidationResult {
    val trimmed = email.trim()
    if (trimmed.isEmpty()) {
      return ValidationResult(false, "Email address is required.")
    }
    val emailRegex = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    if (!emailRegex.matches(trimmed)) {
      return ValidationResult(false, "Please enter a valid email address (e.g. name@company.in or user@gmail.com).")
    }
    return ValidationResult(true)
  }

  fun validateStrongPassword(password: String): PasswordValidationResult {
    val hasMinLength = password.length >= 8
    val hasUpper = password.any { it.isUpperCase() }
    val hasLower = password.any { it.isLowerCase() }
    val hasDigit = password.any { it.isDigit() }
    val specialChars = "!@#$%^&*()_+-=[]{}|;':\",./<>?~`"
    val hasSpecial = password.any { specialChars.contains(it) }

    val isValid = hasMinLength && hasUpper && hasLower && hasDigit && hasSpecial

    val missing = mutableListOf<String>()
    if (!hasMinLength) missing.add("at least 8 characters")
    if (!hasUpper) missing.add("1 uppercase letter")
    if (!hasLower) missing.add("1 lowercase letter")
    if (!hasDigit) missing.add("1 number")
    if (!hasSpecial) missing.add("1 special character (!@#\$%^&*)")

    val errorMessage = if (isValid) null else "Password must include: ${missing.joinToString(", ")}."

    return PasswordValidationResult(
      isValid = isValid,
      hasMinLength = hasMinLength,
      hasUpper = hasUpper,
      hasLower = hasLower,
      hasDigit = hasDigit,
      hasSpecial = hasSpecial,
      errorMessage = errorMessage
    )
  }

  fun validateAccountNumber(acc: String): ValidationResult {
    val trimmed = acc.trim()
    if (trimmed.isEmpty()) return ValidationResult(false, "Account number is required.")
    if (!trimmed.all { it.isDigit() }) return ValidationResult(false, "Account number must contain numeric digits only.")
    if (trimmed.length !in 9..18) return ValidationResult(false, "Account number must be between 9 and 18 digits.")
    return ValidationResult(true)
  }

  // Standard 11-char IFSC format: 4 letters, '0', then 6 alphanumeric chars.
  fun validateIfscCode(ifsc: String): ValidationResult {
    val trimmed = ifsc.trim().uppercase()
    if (trimmed.isEmpty()) return ValidationResult(false, "IFSC code is required.")
    val ifscRegex = Regex("^[A-Z]{4}0[A-Z0-9]{6}$")
    if (!ifscRegex.matches(trimmed)) {
      return ValidationResult(false, "Invalid IFSC code format (e.g. HDFC0001234: 4 letters, '0', 6 letters/digits).")
    }
    return ValidationResult(true)
  }

  fun validateUpiId(upi: String): ValidationResult {
    val trimmed = upi.trim()
    if (trimmed.isEmpty()) return ValidationResult(true)
    val upiRegex = Regex("^[a-zA-Z0-9.\\-_]{2,256}@[a-zA-Z]{2,64}$")
    if (!upiRegex.matches(trimmed)) {
      return ValidationResult(false, "Invalid UPI ID format (e.g. workshop@upi or 9876543210@paytm).")
    }
    return ValidationResult(true)
  }

  fun validateVehicleRegNumber(reg: String): ValidationResult {
    val clean = reg.replace(" ", "").trim().uppercase()
    if (clean.isEmpty()) return ValidationResult(false, "Vehicle registration number is required.")
    val regRegex = Regex("^[A-Z]{2}[0-9]{1,2}[A-Z]{0,3}[0-9]{4}$")
    if (!regRegex.matches(clean)) {
      return ValidationResult(false, "Invalid registration format (e.g. TN 38 AB 1234 or KA 01 MJ 9876).")
    }
    return ValidationResult(true)
  }

  fun formatVehicleReg(reg: String): String {
    val clean = reg.replace(" ", "").trim().uppercase()
    val match = Regex("^([A-Z]{2})([0-9]{1,2})([A-Z]{0,3})([0-9]{4})$").find(clean)
    return if (match != null) {
      val (state, rto, series, num) = match.destructured
      if (series.isNotEmpty()) "$state $rto $series $num" else "$state $rto $num"
    } else {
      reg.uppercase().trim()
    }
  }
}
