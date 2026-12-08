import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../viewmodels/app_viewmodel.dart';
import '../../viewmodels/auth_viewmodel.dart';
import '../../viewmodels/shop_viewmodel.dart';
import '../../widgets/brand_widgets.dart';
import '../../widgets/live_tracking_widget.dart';
import '../shop/shop_cart_screen.dart';
import '../shop/shop_home_screen.dart';
import 'booking_detail_screen.dart';
import 'customer_home_screen.dart';
import 'customer_secondary_screens.dart';
import 'workshop_explore_screen.dart';

class CustomerShellScreen extends StatefulWidget {
  const CustomerShellScreen({super.key});

  @override
  State<CustomerShellScreen> createState() => _CustomerShellScreenState();
}

class _CustomerShellScreenState extends State<CustomerShellScreen> {
  bool _checkedBroadcast = false;
  bool _openExploreInMapMode = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (!_checkedBroadcast) {
      _checkedBroadcast = true;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) showBroadcastPopupIfNeeded(context, UserRole.customer);
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final appVm = context.watch<AppViewModel>();
    final repo = context.watch<NandhiRepository>();
    final shopVm = context.watch<ShopViewModel>();
    final authVm = context.watch<AuthViewModel>();
    final activeBooking = repo.bookings.where((b) => b.status.isOngoing).firstOrNull;

    final tabs = [
      CustomerHomeScreen(
        onOpenNearbyMap: () {
          setState(() => _openExploreInMapMode = true);
          appVm.setCustomerTab(1);
        },
      ),
      WorkshopExploreScreen(
        initialMapView: _openExploreInMapMode,
        onMapViewConsumed: () {
          if (_openExploreInMapMode) setState(() => _openExploreInMapMode = false);
        },
      ),
      const ShopHomeScreen(),
      const GarageScreen(),
      const CustomerProfileScreen(),
    ];

    return HomeBackConfirmWrapper(
      onLogout: authVm.signOut,
      child: Scaffold(
      body: Column(
        children: [
          NandhiTopBar(
            titleText: 'NandhiApp',
            currentLocation: repo.currentLocation,
            showCartIcon: true,
            cartCount: shopVm.cartCount,
            showSosIcon: true,
            onLogoTap: () => appVm.triggerSplashReplay(),
            onLocationClick: () => showTamilNaduLocationPickerDialog(context),
            onSosClick: () => showEmergencySosDialog(context),
            onCartClick: () => Navigator.of(context).push(
              MaterialPageRoute(builder: (_) => const ShopCartScreen()),
            ),
            onLogout: () => authVm.signOut(),
          ),
          const CancelRevertBanner(),
          Expanded(
            child: SwipeTabWrapper(
              currentIndex: appVm.customerTab,
              tabCount: tabs.length,
              onIndexChanged: (i) => appVm.setCustomerTab(i),
              child: IndexedStack(index: appVm.customerTab, children: tabs),
            ),
          ),
          if (activeBooking != null && appVm.customerTab != 0)
            FloatingLiveTrackingPill(
              booking: activeBooking,
              onTap: () => Navigator.of(context).push(
                MaterialPageRoute(builder: (_) => BookingDetailScreen(bookingId: activeBooking.id)),
              ),
            ),
        ],
      ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: appVm.customerTab,
        onDestinationSelected: (i) => appVm.setCustomerTab(i),
        destinations: const [
          NavigationDestination(icon: Icon(Icons.home_outlined), selectedIcon: Icon(Icons.home), label: 'Home'),
          NavigationDestination(icon: Icon(Icons.car_repair_outlined), selectedIcon: Icon(Icons.car_repair), label: 'Workshops'),
          NavigationDestination(icon: Icon(Icons.storefront_outlined), selectedIcon: Icon(Icons.storefront), label: 'Shop'),
          NavigationDestination(icon: Icon(Icons.directions_car_outlined), selectedIcon: Icon(Icons.directions_car), label: 'Garage'),
          NavigationDestination(icon: Icon(Icons.person_outline), selectedIcon: Icon(Icons.person), label: 'Profile'),
        ],
      ),
    ),
    );
  }
}
