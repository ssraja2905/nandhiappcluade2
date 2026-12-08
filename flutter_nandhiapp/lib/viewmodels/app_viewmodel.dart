import 'dart:async';
import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';
import '../models/models.dart';
import '../repository/nandhi_repository.dart';

class AppViewModel extends ChangeNotifier {
  final NandhiRepository _repo = NandhiRepository.instance;

  bool _isDarkMode = false;
  bool get isDarkMode => _isDarkMode;

  bool _showReplaySplash = false;
  bool get showReplaySplash => _showReplaySplash;

  // Customer Tabs: 0=Home, 1=Workshops, 2=Shop, 3=Garage, 4=Profile
  int _customerTab = 0;
  int get customerTab => _customerTab;
  String? _exploreCategoryFilter;
  String? get exploreCategoryFilter => _exploreCategoryFilter;

  // Workshop Tabs: 0=Dashboard, 1=Bookings, 2=Services&Offers, 3=CRM/ERP Suite, 4=Settlements, 5=Profile
  int _workshopTab = 0;
  int get workshopTab => _workshopTab;

  // Admin Categorized Tabs:
  // 0=Operations(Approvals, Workshops, Orders)
  // 1=Shop(Products, Catalog & Banners)
  // 2=Finance(Settlements, Audit Trail)
  // 3=Governance(Broadcasts, Platform Profile)
  int _adminMainTab = 0;
  int get adminMainTab => _adminMainTab;
  int _adminOpsSubTab = 0;
  int get adminOpsSubTab => _adminOpsSubTab;
  int _adminShopSubTab = 0;
  int get adminShopSubTab => _adminShopSubTab;
  int _adminFinanceSubTab = 0;
  int get adminFinanceSubTab => _adminFinanceSubTab;
  int _adminGovSubTab = 0;
  int get adminGovSubTab => _adminGovSubTab;

  // Cancellation 4-second revert countdown
  Timer? _cancelTimer;
  int _cancelRevertSecondsLeft = 0;
  int get cancelRevertSecondsLeft => _cancelRevertSecondsLeft;

  // AI Diagnostics chat thread
  final List<DiagnosticChatMessage> _diagnosticMessages = [
    const DiagnosticChatMessage(
      id: 'ai_welcome',
      isUser: false,
      text: 'Hello! I am the NandhiApp Automotive Diagnostics Specialist. Describe any noise, warning light, vibration, AC, or mileage issue with your vehicle to receive an inspection report and instant workshop cost estimate.',
    ),
  ];
  List<DiagnosticChatMessage> get diagnosticMessages => List.unmodifiable(_diagnosticMessages);
  bool _isDiagnosticLoading = false;
  bool get isDiagnosticLoading => _isDiagnosticLoading;

  AppViewModel() {
    _repo.addListener(_onRepoChanged);
    _loadTheme();
  }

  Future<void> _loadTheme() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      _isDarkMode = prefs.getBool('nandhi_dark_mode') ?? false;
      notifyListeners();
    } catch (_) {}
  }

  Future<void> toggleDarkMode() async {
    _isDarkMode = !_isDarkMode;
    notifyListeners();
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.setBool('nandhi_dark_mode', _isDarkMode);
    } catch (_) {}
  }

  void triggerSplashReplay() {
    _showReplaySplash = true;
    notifyListeners();
  }

  void finishSplashReplay() {
    _showReplaySplash = false;
    notifyListeners();
  }

  void resetSessionState() {
    _showReplaySplash = false;
    _customerTab = 0;
    _exploreCategoryFilter = null;
    _workshopTab = 0;
    _adminMainTab = 0;
    _adminOpsSubTab = 0;
    _adminShopSubTab = 0;
    _adminFinanceSubTab = 0;
    _adminGovSubTab = 0;
    _cancelTimer?.cancel();
    _cancelRevertSecondsLeft = 0;
    notifyListeners();
  }

  void setCustomerTab(int index, {String? categoryFilter}) {
    _customerTab = index.clamp(0, 4);
    if (categoryFilter != null) _exploreCategoryFilter = categoryFilter;
    notifyListeners();
  }

  void clearExploreCategoryFilter() {
    _exploreCategoryFilter = null;
    notifyListeners();
  }

  void setWorkshopTab(int index) {
    _workshopTab = index.clamp(0, 5);
    notifyListeners();
  }

  void setAdminMainTab(int index) {
    _adminMainTab = index.clamp(0, 3);
    notifyListeners();
  }

  void setAdminSubTab(int mainTab, int subIndex) {
    switch (mainTab) {
      case 0:
        _adminOpsSubTab = subIndex;
        break;
      case 1:
        _adminShopSubTab = subIndex;
        break;
      case 2:
        _adminFinanceSubTab = subIndex;
        break;
      case 3:
        _adminGovSubTab = subIndex;
        break;
    }
    notifyListeners();
  }

  void cancelBookingWithCountdown(String bookingId, String remarks) {
    _repo.cancelBooking(bookingId, remarks);
    _cancelTimer?.cancel();
    _cancelRevertSecondsLeft = 4;
    notifyListeners();
    _cancelTimer = Timer.periodic(const Duration(seconds: 1), (t) {
      _cancelRevertSecondsLeft--;
      if (_cancelRevertSecondsLeft <= 0) {
        t.cancel();
        _repo.clearExpiredCancellation();
      }
      notifyListeners();
    });
  }

  void revertRecentCancellation() {
    _cancelTimer?.cancel();
    _cancelRevertSecondsLeft = 0;
    _repo.revertBookingCancellation();
    notifyListeners();
  }

  void dismissCancelBanner() {
    _cancelTimer?.cancel();
    _cancelRevertSecondsLeft = 0;
    _repo.clearExpiredCancellation();
    notifyListeners();
  }

  Future<void> sendDiagnosticQuery(String query, Vehicle? activeVehicle) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty) return;
    _diagnosticMessages.add(DiagnosticChatMessage(
      id: 'u_${DateTime.now().millisecondsSinceEpoch}',
      isUser: true,
      text: trimmed,
    ));
    _isDiagnosticLoading = true;
    notifyListeners();

    await Future.delayed(const Duration(milliseconds: 550));
    final report = _buildStructuredReport(trimmed, activeVehicle);
    _diagnosticMessages.add(DiagnosticChatMessage(
      id: 'ai_${DateTime.now().millisecondsSinceEpoch}',
      isUser: false,
      text: 'Diagnostic scan complete for ${activeVehicle != null ? "${activeVehicle.make} ${activeVehicle.model}" : "your vehicle"}:',
      report: report,
    ));
    _isDiagnosticLoading = false;
    notifyListeners();
  }

  void resetDiagnostics() {
    _diagnosticMessages.removeRange(1, _diagnosticMessages.length);
    notifyListeners();
  }

  DiagnosticReport _buildStructuredReport(String input, Vehicle? v) {
    final q = input.toLowerCase();
    if (q.contains('ac') || q.contains('cool') || q.contains('air') || q.contains('smell')) {
      return const DiagnosticReport(
        symptomSummary: 'Cabin cooling efficiency drop or odor from HVAC vents.',
        possibleCause: 'Low R134a refrigerant pressure, clogged cabin pollen filter, or condenser fin dust buildup.',
        urgencyLevel: 'MEDIUM',
        recommendedCategoryId: 'cat_ac',
        recommendedCategoryName: 'AC Repair & Gas',
        estimatedCostMin: 699,
        estimatedCostMax: 1850,
        safetyTip: 'Avoid running AC at max blower when cooling is absent to prevent compressor clutch overheat.',
      );
    }
    if (q.contains('pull') || q.contains('wheel') || q.contains('vibrat') || q.contains('steering') || q.contains('tyre')) {
      return const DiagnosticReport(
        symptomSummary: 'Steering drift, uneven tyre wear, or high-speed vibration.',
        possibleCause: 'Front camber/toe misalignment from pothole impact or wheel balancing weight loss.',
        urgencyLevel: 'MEDIUM',
        recommendedCategoryId: 'cat_align',
        recommendedCategoryName: 'Wheel Alignment',
        estimatedCostMin: 350,
        estimatedCostMax: 850,
        safetyTip: 'Check front tyre pressures immediately and schedule 3D Wheel Alignment within 200 km.',
      );
    }
    if (q.contains('brake') || q.contains('squeak') || q.contains('grinding') || q.contains('stop')) {
      return const DiagnosticReport(
        symptomSummary: 'Audible brake squeal or extended stopping distance.',
        possibleCause: 'Worn front ceramic brake pads (<3mm remaining), scored rotor disc, or moisture in brake fluid.',
        urgencyLevel: 'CRITICAL',
        recommendedCategoryId: 'cat_service',
        recommendedCategoryName: 'Periodic Service',
        estimatedCostMin: 1200,
        estimatedCostMax: 3200,
        safetyTip: 'CRITICAL: Avoid high-speed highway driving until brake pads and caliper pins are inspected.',
      );
    }
    if (q.contains('battery') || q.contains('start') || q.contains('crank') || q.contains('light')) {
      return const DiagnosticReport(
        symptomSummary: 'Slow engine cranking, dim headlamps, or electrical flicker.',
        possibleCause: 'Sulphated 12V battery cell (CCA below threshold), loose terminal clamp, or weak alternator diode.',
        urgencyLevel: 'MEDIUM',
        recommendedCategoryId: 'cat_battery',
        recommendedCategoryName: 'Battery & Electrics',
        estimatedCostMin: 199,
        estimatedCostMax: 450,
        safetyTip: 'Switch off cabin lights and infotainment before cranking; request a doorstep load test if voltage drops below 12.1V.',
      );
    }
    return DiagnosticReport(
      symptomSummary: 'Reported symptom: "${input.length > 70 ? "${input.substring(0, 70)}..." : input}"',
      possibleCause: 'Routine 40-point fluid, filter, and OBD-II sensor scan recommended for ${v?.make ?? "vehicle"} (${v?.odometerKm ?? 24000} km).',
      urgencyLevel: 'LOW',
      recommendedCategoryId: 'cat_service',
      recommendedCategoryName: 'Periodic Service',
      estimatedCostMin: 1499,
      estimatedCostMax: 2899,
      safetyTip: 'Check engine oil dipstick and coolant reservoir level before your next long trip.',
    );
  }

  void _onRepoChanged() => notifyListeners();

  @override
  void dispose() {
    _cancelTimer?.cancel();
    _repo.removeListener(_onRepoChanged);
    super.dispose();
  }
}
