package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "NandhiGemini"

data class VehicleDiagnosticReport(
  val symptomSummary: String,
  val primaryIssue: String,
  val severity: String, // "LOW", "MEDIUM", "HIGH", "CRITICAL"
  val rootCauses: List<String>,
  val estimatedCostMin: Int,
  val estimatedCostMax: Int,
  val recommendedServiceCategory: String,
  val categoryId: String,
  val safeToDrive: Boolean,
  val immediateActionAdvice: String,
  val technicianNotes: List<String>
)

data class AiChatMessage(
  val id: String = java.util.UUID.randomUUID().toString(),
  val sender: String, // "user" or "gemini"
  val text: String,
  val timestamp: Long = System.currentTimeMillis(),
  val isStreaming: Boolean = false
)

object NandhiGeminiManager {

  private val diagnosticSchema = Schema.obj(
    properties = mapOf(
      "symptomSummary" to Schema.string(description = "Brief recap of the vehicle symptom described"),
      "primaryIssue" to Schema.string(description = "Identified defect, mechanical wear, or warning light cause"),
      "severity" to Schema.string(description = "Severity tier: LOW, MEDIUM, HIGH, or CRITICAL"),
      "rootCauses" to Schema.array(items = Schema.string(), description = "List of probable root causes"),
      "estimatedCostMin" to Schema.integer(description = "Minimum estimated repair/service cost in INR (₹)"),
      "estimatedCostMax" to Schema.integer(description = "Maximum estimated repair/service cost in INR (₹)"),
      "recommendedServiceCategory" to Schema.string(description = "Name of recommended automotive service category"),
      "categoryId" to Schema.string(description = "One of cat_mech, cat_tyres, cat_wash, cat_dent, cat_acc"),
      "safeToDrive" to Schema.boolean(description = "True if vehicle is safe for short drive to workshop, false if towing needed"),
      "immediateActionAdvice" to Schema.string(description = "Immediate safety recommendation for driver"),
      "technicianNotes" to Schema.array(items = Schema.string(), description = "Checklist inspection points for the technician")
    ),
    optionalProperties = emptyList()
  )

  private val diagnosticConfig = generationConfig {
    responseMimeType = "application/json"
    responseSchema = diagnosticSchema
  }

  // Initialized lazily so App Check is installed before the first model call.
  private val diagnosticModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash",
      generationConfig = diagnosticConfig
    )
  }

  private val chatModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash"
    )
  }

  suspend fun diagnoseVehicleIssue(
    vehicleInfo: String,
    symptomsDescription: String,
    photo: Bitmap? = null
  ): VehicleDiagnosticReport {
    return try {
      val prompt = buildString {
        appendLine("You are Nandhi Automotive AI, an expert Master Mechanic and Automotive Diagnostic Consultant in India.")
        appendLine("Analyze the following vehicle and driver symptoms:")
        appendLine("Vehicle: $vehicleInfo")
        appendLine("Reported Symptoms: $symptomsDescription")
        appendLine("Provide accurate Indian automotive market estimates in INR (₹), practical advice, and appropriate service categorization.")
      }

      val response = withTimeout(30_000L) {
        if (photo != null) {
          diagnosticModel.generateContent(
            content {
              image(photo)
              text(prompt)
            }
          )
        } else {
          diagnosticModel.generateContent(prompt)
        }
      }

      val jsonString = response.text ?: throw IllegalStateException("Gemini returned empty response.")
      Log.d(TAG, "Gemini diagnostic response JSON: $jsonString")
      parseDiagnosticJson(jsonString)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Gemini diagnostic inference failed, using fallback", e)
      generateAutomotiveDiagnosticFallback(vehicleInfo, symptomsDescription)
    }
  }

  fun generateAutomotiveDiagnosticFallback(
    vehicleInfo: String,
    symptoms: String
  ): VehicleDiagnosticReport {
    val lower = symptoms.lowercase()
    return when {
      lower.contains("puncture") || lower.contains("flat") || lower.contains("nail") -> VehicleDiagnosticReport(
        symptomSummary = "Punctured tyre / nail penetration in $vehicleInfo",
        primaryIssue = "Tyre Puncture & Air Leakage",
        severity = "HIGH",
        rootCauses = listOf("Nail or debris puncture", "Tread penetration", "Valve leak"),
        estimatedCostMin = 150,
        estimatedCostMax = 350,
        recommendedServiceCategory = "Tyre Puncture & Nitrogen Fill",
        categoryId = "cat_tyre",
        safeToDrive = false,
        immediateActionAdvice = "Do not drive on a flat tyre as it damages the rim. Fit the spare wheel or call mobile tyre puncture repair.",
        technicianNotes = listOf("Inspect inner liner for cord separation", "Apply mushroom patch plug", "Check tyre pressure and nitrogen refill")
      )
      lower.contains("brake") || lower.contains("squeal") -> VehicleDiagnosticReport(
        symptomSummary = "Brake noise while braking in $vehicleInfo",
        primaryIssue = "Worn Brake Pads & Caliper Squeal",
        severity = "HIGH",
        rootCauses = listOf("Brake pad worn down to wear indicator", "Brake disc rotor scoring", "Dust accumulation"),
        estimatedCostMin = 1200,
        estimatedCostMax = 3200,
        recommendedServiceCategory = "Brake Service & Pad Replacement",
        categoryId = "cat_mech",
        safeToDrive = false,
        immediateActionAdvice = "Drive cautiously to the nearest service centre. Avoid sudden high-speed braking.",
        technicianNotes = listOf("Measure pad thickness (replace if < 3mm)", "Inspect rotor runout", "Bleed brake lines")
      )
      lower.contains("vibration") || lower.contains("wobble") || lower.contains("alignment") -> VehicleDiagnosticReport(
        symptomSummary = "High-speed steering wobble in $vehicleInfo",
        primaryIssue = "Wheel Unbalance & 3D Alignment Deviation",
        severity = "MEDIUM",
        rootCauses = listOf("Unbalanced tyre weights", "Toe-in / camber deviation", "Slight wheel rim bend"),
        estimatedCostMin = 600,
        estimatedCostMax = 1400,
        recommendedServiceCategory = "3D Wheel Alignment & Balancing",
        categoryId = "cat_align",
        safeToDrive = true,
        immediateActionAdvice = "Vehicle can be driven at moderate speeds. Get 3D alignment and wheel balancing done soon to prevent uneven tyre wear.",
        technicianNotes = listOf("Perform 3D alignment check", "Dynamic wheel balancing on computer balancer", "Inspect tie rod ends")
      )
      lower.contains("battery") || lower.contains("not starting") || lower.contains("click sound") -> VehicleDiagnosticReport(
        symptomSummary = "Starting trouble & low voltage in $vehicleInfo",
        primaryIssue = "Dead Battery & Starter Solenoid Drop",
        severity = "HIGH",
        rootCauses = listOf("Battery sulfation / cell dead", "Alternator charging fault", "Terminal corrosion"),
        estimatedCostMin = 450,
        estimatedCostMax = 4800,
        recommendedServiceCategory = "Battery & Electrical Care",
        categoryId = "cat_mech",
        safeToDrive = false,
        immediateActionAdvice = "Jump start the car or request doorstep battery jump-start service. Do not stall engine until checked.",
        technicianNotes = listOf("Conduct digital battery load test (CCA)", "Check alternator output voltage (13.8V - 14.4V)", "Clean battery terminals")
      )
      lower.contains("ac") || lower.contains("cooling") || lower.contains("hot air") -> VehicleDiagnosticReport(
        symptomSummary = "AC cooling loss in $vehicleInfo",
        primaryIssue = "AC Compressor & Refrigerant Leakage",
        severity = "MEDIUM",
        rootCauses = listOf("Refrigerant gas low", "Cabin filter clogged", "Condenser coil leakage"),
        estimatedCostMin = 1500,
        estimatedCostMax = 4200,
        recommendedServiceCategory = "AC Service & Climate Control",
        categoryId = "cat_mech",
        safeToDrive = true,
        immediateActionAdvice = "Turn off AC compressor to prevent compressor seizure until refrigerant level is refilled.",
        technicianNotes = listOf("Nitrogen pressure leak test", "Evacuate and recharge R134a/R1234yf gas", "Clean cooling coil & replace cabin filter")
      )
      lower.contains("misfire") || lower.contains("stutter") || lower.contains("check engine") -> VehicleDiagnosticReport(
        symptomSummary = "Engine misfire & check engine warning in $vehicleInfo",
        primaryIssue = "Ignition Coil & Spark Plug Misfire",
        severity = "CRITICAL",
        rootCauses = listOf("Fouled spark plug", "Failed ignition coil pack", "Fuel injector clogging"),
        estimatedCostMin = 1800,
        estimatedCostMax = 5500,
        recommendedServiceCategory = "Mechanical & Engine Diagnostics",
        categoryId = "cat_mech",
        safeToDrive = false,
        immediateActionAdvice = "Do not drive long distances with a flashing check engine light as unburnt fuel damages the catalytic converter.",
        technicianNotes = listOf("Scan OBD-II codes (check P0300-P0304)", "Inspect spark plug electrode gap", "Test ignition coil resistance")
      )
      lower.contains("suspension") || lower.contains("thud") || lower.contains("speed breaker") -> VehicleDiagnosticReport(
        symptomSummary = "Suspension noise over bumps in $vehicleInfo",
        primaryIssue = "Worn Suspension Struts & Bushings",
        severity = "MEDIUM",
        rootCauses = listOf("Strut mount bearing worn", "Stabilizer link rod loose", "Lower arm bush cracked"),
        estimatedCostMin = 1600,
        estimatedCostMax = 5200,
        recommendedServiceCategory = "Suspension & Steering Overhaul",
        categoryId = "cat_mech",
        safeToDrive = true,
        immediateActionAdvice = "Drive slowly over potholes and bumps until suspension bushings are replaced.",
        technicianNotes = listOf("Inspect shock absorber oil leakage", "Check stabilizer bar end links", "Inspect ball joints and tie rods")
      )
      lower.contains("clutch") -> VehicleDiagnosticReport(
        symptomSummary = "Hard clutch pedal and gear shifting issue in $vehicleInfo",
        primaryIssue = "Clutch Pressure Plate & Release Bearing Wear",
        severity = "HIGH",
        rootCauses = listOf("Worn clutch friction disc", "Hardened diaphragm spring", "Clutch slave cylinder leakage"),
        estimatedCostMin = 2800,
        estimatedCostMax = 7500,
        recommendedServiceCategory = "Clutch & Transmission Overhaul",
        categoryId = "cat_mech",
        safeToDrive = true,
        immediateActionAdvice = "Avoid heavy clutch riding or high-rev starts to prevent sudden breakdown.",
        technicianNotes = listOf("Inspect clutch pedal free play", "Check clutch master & slave cylinder hydraulic line", "Replace clutch overhaul kit if slipping")
      )
      else -> VehicleDiagnosticReport(
        symptomSummary = "General vehicle check for $vehicleInfo",
        primaryIssue = "Periodic Inspection & Health Scan Required",
        severity = "LOW",
        rootCauses = listOf("Routine wear and tear", "Maintenance interval due"),
        estimatedCostMin = 499,
        estimatedCostMax = 2000,
        recommendedServiceCategory = "Comprehensive General Service",
        categoryId = "cat_mech",
        safeToDrive = true,
        immediateActionAdvice = "Schedule inspection at your preferred verified partner workshop.",
        technicianNotes = listOf("Comprehensive 40-point vehicle digital health inspection")
      )
    }
  }

  fun streamAutomotiveChat(
    vehicleContext: String,
    chatHistory: List<AiChatMessage>,
    newQuestion: String
  ): Flow<String> = flow {
    val systemPrompt = buildString {
      appendLine("You are Nandhi Automotive AI Assistant, a friendly and experienced Indian automotive technical consultant.")
      appendLine("Vehicle context: $vehicleContext")
      appendLine("Give clear, trustworthy, expert advice on car maintenance, tyre care, fuel economy, breakdown troubleshooting, and repairs.")
      appendLine("Keep answers concise, actionable, and formatted with bullet points where appropriate.")
      appendLine()
      appendLine("Recent conversation:")
      chatHistory.takeLast(4).forEach {
        appendLine("${it.sender.uppercase()}: ${it.text}")
      }
      appendLine("USER: $newQuestion")
      appendLine("ASSISTANT:")
    }

    try {
      withTimeout(60_000L) {
        val stream = chatModel.generateContentStream(systemPrompt)
        stream.collect { chunk ->
          val text = chunk.text
          if (!text.isNullOrEmpty()) {
            emit(text)
          }
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Gemini chat stream failed", e)
      throw e
    }
  }

  suspend fun generateJobCardEstimate(
    vehicleInfo: String,
    customerComplaints: String
  ): String {
    val prompt = """
      You are a Service Advisor AI for automobile workshops in India.
      Vehicle: $vehicleInfo
      Customer Complaints: $customerComplaints
      
      Generate a professional workshop intake checklist:
      1. Inspection Checklist (5 key check items)
      2. Recommended OEM / OES Spares to replace
      3. Estimated Labor Time (Hours)
      4. Estimated Bill Range (₹ INR with GST breakdown)
      Keep it structured, clear, and professional.
    """.trimIndent()

    return try {
      val response = withTimeout(60_000L) {
        chatModel.generateContent(prompt)
      }
      response.text ?: "Could not generate job card checklist."
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to generate job card estimate", e)
      throw e
    }
  }

  private fun parseDiagnosticJson(jsonString: String): VehicleDiagnosticReport {
    val json = JSONObject(jsonString)
    val rootCausesArray = json.optJSONArray("rootCauses")
    val rootCauses = mutableListOf<String>()
    if (rootCausesArray != null) {
      for (i in 0 until rootCausesArray.length()) {
        rootCauses.add(rootCausesArray.getString(i))
      }
    }

    val techNotesArray = json.optJSONArray("technicianNotes")
    val techNotes = mutableListOf<String>()
    if (techNotesArray != null) {
      for (i in 0 until techNotesArray.length()) {
        techNotes.add(techNotesArray.getString(i))
      }
    }

    return VehicleDiagnosticReport(
      symptomSummary = json.optString("symptomSummary", "Automotive symptom check"),
      primaryIssue = json.optString("primaryIssue", "Vehicle Inspection Required"),
      severity = json.optString("severity", "MEDIUM").uppercase(),
      rootCauses = rootCauses,
      estimatedCostMin = json.optInt("estimatedCostMin", 500),
      estimatedCostMax = json.optInt("estimatedCostMax", 2500),
      recommendedServiceCategory = json.optString("recommendedServiceCategory", "Mechanical & Electrical Repair"),
      categoryId = json.optString("categoryId", "cat_mech"),
      safeToDrive = json.optBoolean("safeToDrive", true),
      immediateActionAdvice = json.optString("immediateActionAdvice", "Drive cautiously and have a certified technician inspect the vehicle soon."),
      technicianNotes = techNotes
    )
  }
}
