import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'models/models.dart';
import 'repository/nandhi_repository.dart';
import 'screens/admin/admin_dashboard_screen.dart';
import 'screens/auth/login_screen.dart';
import 'screens/customer/customer_shell_screen.dart';
import 'screens/splash_screen.dart';
import 'screens/workshop/workshop_shell_screen.dart';
import 'services/push_notification_service.dart';
import 'theme/nandhi_theme.dart';
import 'viewmodels/app_viewmodel.dart';
import 'viewmodels/auth_viewmodel.dart';
import 'viewmodels/shop_viewmodel.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await SystemChrome.setPreferredOrientations([
    DeviceOrientation.portraitUp,
    DeviceOrientation.portraitDown,
  ]);
  await NandhiRepository.instance.initialize();
  await PushNotificationService.instance.initialize();
  runApp(
    MultiProvider(
      providers: [
        ChangeNotifierProvider.value(value: NandhiRepository.instance),
        ChangeNotifierProvider.value(value: PushNotificationService.instance),
        ChangeNotifierProvider(create: (_) => AuthViewModel()),
        ChangeNotifierProvider(create: (_) => AppViewModel()),
        ChangeNotifierProvider(create: (_) => ShopViewModel()),
      ],
      child: const NandhiApp(),
    ),
  );
}

class NandhiApp extends StatelessWidget {
  static final GlobalKey<NavigatorState> navigatorKey = GlobalKey<NavigatorState>();
  static final GlobalKey<ScaffoldMessengerState> scaffoldMessengerKey = GlobalKey<ScaffoldMessengerState>();

  const NandhiApp({super.key});

  @override
  Widget build(BuildContext context) {
    return Selector<AppViewModel, bool>(
      selector: (_, vm) => vm.isDarkMode,
      builder: (context, isDarkMode, _) {
        return MaterialApp(
          navigatorKey: navigatorKey,
          scaffoldMessengerKey: scaffoldMessengerKey,
          title: 'NandhiApp',
          debugShowCheckedModeBanner: false,
          theme: NandhiTheme.lightTheme,
          darkTheme: NandhiTheme.darkTheme,
          themeMode: isDarkMode ? ThemeMode.dark : ThemeMode.light,
          home: const _NandhiRootRouter(),
        );
      },
    );
  }
}

class _NandhiRootRouter extends StatefulWidget {
  const _NandhiRootRouter();

  @override
  State<_NandhiRootRouter> createState() => _NandhiRootRouterState();
}

class _NandhiRootRouterState extends State<_NandhiRootRouter> {
  bool _showInitialSplash = true;
  bool _requestedNotifPerm = false;
  bool _wasAuthenticated = false;

  void _handleSignOutTransition(AppViewModel appVm) {
    _requestedNotifPerm = false;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      FocusManager.instance.primaryFocus?.unfocus();
      NandhiApp.scaffoldMessengerKey.currentState?.clearSnackBars();
      final nav = NandhiApp.navigatorKey.currentState;
      if (nav != null && nav.canPop()) {
        nav.popUntil((route) => route.isFirst);
      }
      if (mounted) {
        appVm.resetSessionState();
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    if (_showInitialSplash) {
      return NandhiStartupSplashScreen(
        onAnimationComplete: () {
          if (mounted) setState(() => _showInitialSplash = false);
        },
      );
    }

    final authVm = context.watch<AuthViewModel>();
    final appVm = context.watch<AppViewModel>();
    final isAuthenticated = authVm.isAuthenticated;

    if (_wasAuthenticated && !isAuthenticated) {
      _handleSignOutTransition(appVm);
    }
    _wasAuthenticated = isAuthenticated;

    if (isAuthenticated && !_requestedNotifPerm) {
      _requestedNotifPerm = true;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        PushNotificationService.instance.requestPermission();
      });
    }

    final Widget mainContent;
    final String routeKey;
    if (!isAuthenticated) {
      routeKey = 'auth_login';
      mainContent = const LoginScreen(key: ValueKey('login_screen'));
    } else {
      switch (authVm.currentRole) {
        case UserRole.customer:
          routeKey = 'role_customer';
          mainContent = const CustomerShellScreen(key: ValueKey('customer_shell'));
          break;
        case UserRole.workshopPartner:
          routeKey = 'role_workshop';
          mainContent = const WorkshopShellScreen(key: ValueKey('workshop_shell'));
          break;
        case UserRole.admin:
          routeKey = 'role_admin';
          mainContent = const AdminDashboardScreen(key: ValueKey('admin_shell'));
          break;
      }
    }

    return Stack(
      fit: StackFit.expand,
      children: [
        KeyedSubtree(
          key: ValueKey(routeKey),
          child: mainContent,
        ),
        if (appVm.showReplaySplash && isAuthenticated)
          Positioned.fill(
            child: NandhiStartupSplashScreen(
              onAnimationComplete: appVm.finishSplashReplay,
            ),
          ),
      ],
    );
  }
}
