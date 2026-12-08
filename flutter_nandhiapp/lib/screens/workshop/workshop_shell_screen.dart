import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../viewmodels/app_viewmodel.dart';
import '../../viewmodels/auth_viewmodel.dart';
import '../../widgets/brand_widgets.dart';
import 'workshop_bookings_screen.dart';
import 'workshop_dashboard_screen.dart';
import 'workshop_operations_suite_screen.dart';
import 'workshop_services_offers_screen.dart';
import 'workshop_settlement_profile_screens.dart';

class WorkshopShellScreen extends StatefulWidget {
  const WorkshopShellScreen({super.key});

  @override
  State<WorkshopShellScreen> createState() => _WorkshopShellScreenState();
}

class _WorkshopShellScreenState extends State<WorkshopShellScreen> {
  bool _checkedBroadcast = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (!_checkedBroadcast) {
      _checkedBroadcast = true;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) showBroadcastPopupIfNeeded(context, UserRole.workshopPartner);
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final appVm = context.watch<AppViewModel>();
    final authVm = context.watch<AuthViewModel>();
    final repo = context.watch<NandhiRepository>();
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final cs = Theme.of(context).colorScheme;
    final wsId = authVm.currentUser?.workshopId ?? 'ws_1';
    final ws = repo.workshops.where((w) => w.id == wsId).firstOrNull ?? repo.fallbackWorkshop;

    final tabs = [
      WorkshopDashboardScreen(workshopId: ws.id),
      WorkshopBookingsScreen(workshopId: ws.id),
      WorkshopServicesOffersScreen(workshopId: ws.id),
      WorkshopOperationsSuiteScreen(workshopId: ws.id),
      WorkshopSettlementsScreen(workshopId: ws.id),
      WorkshopProfileScreen(workshopId: ws.id),
    ];

    return HomeBackConfirmWrapper(
      onLogout: authVm.signOut,
      child: Scaffold(
      body: Column(
        children: [
          // Workshop partner top header
          Container(
            decoration: BoxDecoration(
              color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
              border: Border(
                bottom: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
              ),
            ),
            child: SafeArea(
              bottom: false,
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                child: Row(
                  children: [
                    Expanded(
                      child: InkWell(
                        borderRadius: BorderRadius.circular(12),
                        onTap: () => appVm.setWorkshopTab(5),
                        child: Row(
                          children: [
                            WorkshopLogoBadge(workshop: ws, size: 42, radius: 12),
                            const SizedBox(width: 10),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  Row(
                                    children: [
                                      Flexible(
                                        child: Text(
                                          ws.name,
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                          style: const TextStyle(
                                            fontFamily: 'Sora',
                                            fontWeight: FontWeight.w800,
                                            fontSize: 15,
                                          ),
                                        ),
                                      ),
                                      if (ws.isVerified) ...[
                                        const SizedBox(width: 4),
                                        const Icon(Icons.verified_rounded, color: NandhiColors.primaryBlue, size: 16),
                                      ],
                                    ],
                                  ),
                                  Text(
                                    '${ws.locality}, ${ws.city} • Partner Console',
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: TextStyle(fontSize: 11.5, color: cs.onSurfaceVariant),
                                  ),
                                ],
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(width: 6),
                    const CloudSyncStatusPill(compact: true),
                    const SizedBox(width: 6),
                    KotlinThemeToggleButton(
                      isDark: isDark,
                      onToggle: () => appVm.toggleDarkMode(),
                    ),
                    IconButton(
                      tooltip: 'Logout',
                      onPressed: () => authVm.signOut(),
                      icon: const Icon(Icons.logout_rounded, size: 21),
                    ),
                  ],
                ),
              ),
            ),
          ),
          const CancelRevertBanner(),
          Expanded(
            child: SwipeTabWrapper(
              currentIndex: appVm.workshopTab,
              tabCount: tabs.length,
              onIndexChanged: appVm.setWorkshopTab,
              child: IndexedStack(index: appVm.workshopTab, children: tabs),
            ),
          ),
        ],
      ),
      bottomNavigationBar: WorkshopPartnerFooterBar(
        currentIndex: appVm.workshopTab,
        onTap: appVm.setWorkshopTab,
      ),
    ),
    );
  }
}
