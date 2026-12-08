package com.example.data.repository

import com.example.data.model.FuelType
import com.example.data.model.VahanVehicleDetails
import com.example.data.model.VehicleType
import com.example.util.ValidationUtils
import java.util.Locale

object VahanDatabase {

  private val predefinedRegistry = if (com.example.BuildConfig.DEBUG) {
    mapOf(
    "TN38AB1234" to VahanVehicleDetails(
      regNumber = "TN 38 AB 1234",
      make = "Hyundai",
      model = "Creta SX(O) 1.5 Petrol",
      year = 2023,
      vehicleType = VehicleType.SUV,
      fuelType = FuelType.PETROL,
      tyreSize = "215/60 R17",
      registrationDate = "15 Mar 2023",
      insuranceExpiryDate = "14 Mar 2027",
      pollutionExpiryDate = "15 Oct 2026",
      fitnessExpiryDate = "14 Mar 2038",
      rtoOffice = "TN-38 Coimbatore South RTO, Tamil Nadu",
      ownerNameMasked = "R*** P*******"
    ),
    "TN38BK9009" to VahanVehicleDetails(
      regNumber = "TN 38 BK 9009",
      make = "Tata",
      model = "Nexon Fearless+ S 1.2 Revotron",
      year = 2024,
      vehicleType = VehicleType.SUV,
      fuelType = FuelType.PETROL,
      tyreSize = "215/60 R16",
      registrationDate = "10 Jan 2024",
      insuranceExpiryDate = "09 Jan 2027",
      pollutionExpiryDate = "22 Dec 2026",
      fitnessExpiryDate = "09 Jan 2039",
      rtoOffice = "TN-38 Coimbatore South RTO, Tamil Nadu",
      ownerNameMasked = "S**** K****"
    ),
    "TN09CB5678" to VahanVehicleDetails(
      regNumber = "TN 09 CB 5678",
      make = "Mahindra",
      model = "XUV700 AX7 Luxury Diesel AT",
      year = 2022,
      vehicleType = VehicleType.SUV,
      fuelType = FuelType.DIESEL,
      tyreSize = "235/60 R18",
      registrationDate = "04 May 2022",
      insuranceExpiryDate = "03 May 2027",
      pollutionExpiryDate = "18 Nov 2026",
      fitnessExpiryDate = "03 May 2037",
      rtoOffice = "TN-09 Chennai Central RTO, Tamil Nadu",
      ownerNameMasked = "A***** V****"
    ),
    "KA01MJ4321" to VahanVehicleDetails(
      regNumber = "KA 01 MJ 4321",
      make = "Toyota",
      model = "Innova Crysta 2.4 VX 7S",
      year = 2021,
      vehicleType = VehicleType.CAR,
      fuelType = FuelType.DIESEL,
      tyreSize = "205/65 R16",
      registrationDate = "18 Aug 2021",
      insuranceExpiryDate = "17 Aug 2026",
      pollutionExpiryDate = "25 Sep 2026",
      fitnessExpiryDate = "17 Aug 2036",
      rtoOffice = "KA-01 Koramangala, Bengaluru RTO, Karnataka",
      ownerNameMasked = "M***** S***"
    ),
    "DL01AB8888" to VahanVehicleDetails(
      regNumber = "DL 01 AB 8888",
      make = "Honda",
      model = "City ZX 1.5 i-VTEC CVT",
      year = 2023,
      vehicleType = VehicleType.CAR,
      fuelType = FuelType.PETROL,
      tyreSize = "185/55 R16",
      registrationDate = "12 Nov 2023",
      insuranceExpiryDate = "11 Nov 2026",
      pollutionExpiryDate = "30 Jan 2027",
      fitnessExpiryDate = "11 Nov 2038",
      rtoOffice = "DL-01 Civil Lines RTO, Delhi",
      ownerNameMasked = "N**** G****"
    )
  )
} else {
  emptyMap()
}

  private val stateRtoMap = mapOf(
    "TN38" to "Coimbatore South RTO, Tamil Nadu",
    "TN66" to "Coimbatore Central RTO, Tamil Nadu",
    "TN99" to "Coimbatore West RTO, Tamil Nadu",
    "TN37" to "Coimbatore North RTO, Tamil Nadu",
    "TN09" to "Chennai Central RTO, Tamil Nadu",
    "TN01" to "Chennai North RTO, Tamil Nadu",
    "TN02" to "Chennai West RTO, Tamil Nadu",
    "TN07" to "Thiruvanmiyur, Chennai RTO, Tamil Nadu",
    "TN45" to "Tiruchirappalli RTO, Tamil Nadu",
    "TN58" to "Madurai South RTO, Tamil Nadu",
    "KA01" to "Koramangala, Bengaluru RTO, Karnataka",
    "KA03" to "Indiranagar, Bengaluru RTO, Karnataka",
    "KA05" to "Jayanagar, Bengaluru RTO, Karnataka",
    "DL01" to "Civil Lines RTO, Delhi",
    "DL04" to "Janakpuri RTO, Delhi",
    "MH02" to "Mumbai West (Andheri) RTO, Maharashtra",
    "KL07" to "Ernakulam RTO, Kerala"
  )

  // Looks up a registration plate in the local registry, falling back to an RTO-based default.
  fun lookup(registrationNumber: String): VahanVehicleDetails {
    val clean = registrationNumber.replace(" ", "").trim().uppercase(Locale.ROOT)
    predefinedRegistry[clean]?.let { return it }

    val formatted = ValidationUtils.formatVehicleReg(registrationNumber)
    val statePrefix = clean.take(4)
    val rtoOffice = stateRtoMap[statePrefix] ?: "${clean.take(2)} Regional Transport Office"

    val hash = clean.hashCode()
    val makesAndModels = listOf(
      Triple("Hyundai", "Creta SX 1.5", VehicleType.SUV to "215/60 R17"),
      Triple("Tata", "Nexon XZ+ Petrol", VehicleType.SUV to "215/60 R16"),
      Triple("Maruti Suzuki", "Swift ZXi", VehicleType.CAR to "185/65 R15"),
      Triple("Mahindra", "Scorpio-N Z8 Diesel", VehicleType.SUV to "255/60 R18"),
      Triple("Honda", "Amaze VX 1.2", VehicleType.CAR to "175/65 R15"),
      Triple("Toyota", "Hyryder G Hybrid", VehicleType.SUV to "215/60 R17"),
      Triple("Kia", "Seltos HTX 1.5", VehicleType.SUV to "215/60 R17"),
      Triple("Royal Enfield", "Classic 350 Dual Channel", VehicleType.BIKE to "100/90-19 & 120/80-18")
    )
    val chosen = makesAndModels[Math.abs(hash) % makesAndModels.size]
    val (type, tyre) = chosen.third
    val fuel = if (chosen.first == "Mahindra") FuelType.DIESEL else if (chosen.second.contains("Hybrid")) FuelType.HYBRID else FuelType.PETROL
    val year = 2021 + (Math.abs(hash) % 4) // 2021-2024

    return VahanVehicleDetails(
      regNumber = formatted,
      make = chosen.first,
      model = chosen.second,
      year = year,
      vehicleType = type,
      fuelType = fuel,
      tyreSize = tyre,
      registrationDate = "15 Jun $year",
      insuranceExpiryDate = "14 Jun ${year + 3}",
      pollutionExpiryDate = "28 Oct 2026",
      fitnessExpiryDate = "14 Jun ${year + 15}",
      rtoOffice = rtoOffice,
      ownerNameMasked = "S**** P*******"
    )
  }
}
