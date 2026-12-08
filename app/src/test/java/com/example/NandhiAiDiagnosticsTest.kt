package com.example

import com.example.ai.NandhiGeminiManager
import org.junit.Assert.*
import org.junit.Test

class NandhiAiDiagnosticsTest {

  @Test
  fun testPunctureDiagnostic() {
    val report = NandhiGeminiManager.generateAutomotiveDiagnosticFallback(
      vehicleInfo = "Maruti Suzuki Swift",
      symptoms = "puncture"
    )
    assertTrue("Should identify puncture", report.primaryIssue.contains("Puncture", ignoreCase = true))
    assertEquals("cat_tyre", report.categoryId)
    assertFalse("Driving on puncture should not be safe", report.safeToDrive)
    assertTrue("Estimate min should be reasonable", report.estimatedCostMin in 100..250)
    assertTrue("Estimate max should be reasonable", report.estimatedCostMax in 300..600)
    assertTrue("Advice should warn against driving on flat", report.immediateActionAdvice.contains("flat", ignoreCase = true))
    assertEquals("Tyre Puncture & Nitrogen Fill", report.recommendedServiceCategory)
  }

  @Test
  fun testNailInTyreDiagnostic() {
    val report = NandhiGeminiManager.generateAutomotiveDiagnosticFallback(
      vehicleInfo = "Hyundai Creta",
      symptoms = "There is a sharp nail in rear right tyre and air is leaking"
    )
    assertTrue(report.primaryIssue.contains("Puncture", ignoreCase = true) || report.primaryIssue.contains("Nail", ignoreCase = true))
    assertEquals("cat_tyre", report.categoryId)
    assertFalse(report.safeToDrive)
    assertEquals("Tyre Puncture & Nitrogen Fill", report.recommendedServiceCategory)
  }

  @Test
  fun testBrakeSquealDiagnostic() {
    val report = NandhiGeminiManager.generateAutomotiveDiagnosticFallback(
      vehicleInfo = "Honda City",
      symptoms = "High pitched brake squeal noise when stopping"
    )
    assertTrue(report.primaryIssue.contains("Brake", ignoreCase = true))
    assertEquals("cat_mech", report.categoryId)
    assertFalse(report.safeToDrive)
  }

  @Test
  fun testWheelAlignmentDiagnostic() {
    val report = NandhiGeminiManager.generateAutomotiveDiagnosticFallback(
      vehicleInfo = "Tata Nexon",
      symptoms = "Steering wheel vibration and wobble at 80 km/h"
    )
    assertTrue(report.primaryIssue.contains("Alignment", ignoreCase = true) || report.primaryIssue.contains("Unbalance", ignoreCase = true))
    assertEquals("cat_align", report.categoryId)
    assertTrue(report.safeToDrive)
    assertEquals("3D Wheel Alignment & Balancing", report.recommendedServiceCategory)
  }

  @Test
  fun testBatteryFailureDiagnostic() {
    val report = NandhiGeminiManager.generateAutomotiveDiagnosticFallback(
      vehicleInfo = "Mahindra Thar",
      symptoms = "Car not starting, click sound when turning key, battery weak"
    )
    assertTrue(report.primaryIssue.contains("Battery", ignoreCase = true))
    assertEquals("cat_mech", report.categoryId)
    assertFalse(report.safeToDrive)
    assertEquals("Battery & Electrical Care", report.recommendedServiceCategory)
  }

  @Test
  fun testAcCoolingFailureDiagnostic() {
    val report = NandhiGeminiManager.generateAutomotiveDiagnosticFallback(
      vehicleInfo = "Toyota Innova",
      symptoms = "AC blowing hot air, cooling not working"
    )
    assertTrue(report.primaryIssue.contains("AC", ignoreCase = true) || report.primaryIssue.contains("Refrigerant", ignoreCase = true))
    assertEquals("cat_mech", report.categoryId)
    assertEquals("AC Service & Climate Control", report.recommendedServiceCategory)
  }

  @Test
  fun testEngineMisfireDiagnostic() {
    val report = NandhiGeminiManager.generateAutomotiveDiagnosticFallback(
      vehicleInfo = "Kia Seltos",
      symptoms = "Engine stuttering and misfire with check engine lamp flashing"
    )
    assertTrue(report.primaryIssue.contains("Ignition", ignoreCase = true) || report.primaryIssue.contains("Misfire", ignoreCase = true) || report.primaryIssue.contains("Spark", ignoreCase = true))
    assertEquals("cat_mech", report.categoryId)
    assertFalse(report.safeToDrive)
    assertEquals("Mechanical & Engine Diagnostics", report.recommendedServiceCategory)
  }

  @Test
  fun testSuspensionThudDiagnostic() {
    val report = NandhiGeminiManager.generateAutomotiveDiagnosticFallback(
      vehicleInfo = "Volkswagen Taigun",
      symptoms = "Front suspension thud noise over speed breakers"
    )
    assertTrue(report.primaryIssue.contains("Shock", ignoreCase = true) || report.primaryIssue.contains("Strut", ignoreCase = true) || report.primaryIssue.contains("Suspension", ignoreCase = true))
    assertEquals("cat_mech", report.categoryId)
    assertEquals("Suspension & Steering Overhaul", report.recommendedServiceCategory)
  }

  @Test
  fun testClutchHardDiagnostic() {
    val report = NandhiGeminiManager.generateAutomotiveDiagnosticFallback(
      vehicleInfo = "Maruti Suzuki Baleno",
      symptoms = "Clutch pedal very hard to press and difficulty shifting 1st gear"
    )
    assertTrue(report.primaryIssue.contains("Clutch", ignoreCase = true))
    assertEquals("cat_mech", report.categoryId)
    assertEquals("Clutch & Transmission Overhaul", report.recommendedServiceCategory)
  }
}
