import '../utils/location_rationale.dart';
import 'dart:async';
import 'dart:convert';
import 'dart:math' as math;
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import '../models/models.dart';
import '../repository/nandhi_repository.dart';
import '../services/cloud_firestore_service.dart';
import '../services/google_maps_service.dart';
import '../theme/nandhi_theme.dart';
import '../utils/booking_invoice_pdf_generator.dart';
import '../utils/platform_bridge.dart';
import '../utils/tamil_nadu_locations.dart';
import '../viewmodels/app_viewmodel.dart';
import '../viewmodels/auth_viewmodel.dart';
import '../viewmodels/shop_viewmodel.dart';

// Brand logo badge

class NandhiLogoBadge extends StatelessWidget {
  final bool isDarkBackground;
  final bool showTagline;
  final bool compact;
  final VoidCallback? onTap;

  const NandhiLogoBadge({
    super.key,
    required this.isDarkBackground,
    this.showTagline = true,
    this.compact = false,
    this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final textColor = isDarkBackground ? Colors.white : NandhiColors.secondaryNavy;
    final subColor = isDarkBackground ? const Color(0xFFCBD5E1) : NandhiColors.textSecondary;

    final row = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          width: compact ? 32 : 42,
          height: compact ? 32 : 42,
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(compact ? 9 : 12),
            color: NandhiColors.secondaryNavy,
            border: Border.all(color: NandhiColors.nandhiRed.withOpacity(0.45)),
          ),
          padding: const EdgeInsets.all(4),
          child: Image.asset(
            'assets/images/ic_nandhi_splash_mark.png',
            fit: BoxFit.contain,
            errorBuilder: (_, __, ___) =>
                const Icon(Icons.directions_car_filled, color: NandhiColors.nandhiRed, size: 22),
          ),
        ),
        const SizedBox(width: 9),
        Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisSize: MainAxisSize.min,
          children: [
            RichText(
              text: TextSpan(
                style: TextStyle(
                  fontFamily: 'Sora',
                  fontSize: compact ? 16 : 20,
                  fontWeight: FontWeight.w800,
                  letterSpacing: -0.4,
                ),
                children: [
                  TextSpan(text: 'Nandhi', style: TextStyle(color: textColor)),
                  const TextSpan(text: 'App', style: TextStyle(color: NandhiColors.nandhiRed)),
                ],
              ),
            ),
            if (showTagline)
              Text(
                'Everything Automotive. One App',
                style: TextStyle(
                  fontSize: compact ? 9.5 : 10.5,
                  fontWeight: FontWeight.w600,
                  color: subColor,
                  letterSpacing: 0.1,
                ),
              ),
          ],
        ),
      ],
    );

    if (onTap == null) return row;
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(12),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 2),
        child: row,
      ),
    );
  }
}

// Workshop logo badge (base64 photo or fallback icon)

class WorkshopLogoBadge extends StatelessWidget {
  final Workshop? workshop;
  final double size;
  final double radius;

  const WorkshopLogoBadge({
    super.key,
    required this.workshop,
    this.size = 48,
    this.radius = 12,
  });

  Uint8List? _tryDecode(String? raw) {
    if (raw == null || raw.trim().isEmpty) return null;
    try {
      final clean = raw.contains(',') ? raw.split(',').last : raw;
      return base64Decode(clean);
    } catch (_) {
      return null;
    }
  }

  @override
  Widget build(BuildContext context) {
    final bytes = _tryDecode(workshop?.logoBase64);
    return Container(
      width: size,
      height: size,
      clipBehavior: Clip.antiAlias,
      decoration: BoxDecoration(
        color: Theme.of(context).colorScheme.primaryContainer,
        borderRadius: BorderRadius.circular(radius),
        border: Border.all(color: Theme.of(context).dividerColor),
      ),
      child: bytes != null
          ? Image.memory(
              bytes,
              fit: BoxFit.cover,
              errorBuilder: (_, __, ___) =>
                  Icon(Icons.car_repair, color: NandhiColors.primaryBlue, size: size * 0.54),
            )
          : Icon(Icons.car_repair, color: NandhiColors.primaryBlue, size: size * 0.54),
    );
  }
}

// Unified top bar (logo, location picker, and cart)

class NandhiTopBar extends StatelessWidget {
  final String titleText;
  final String? currentLocation;
  final VoidCallback? onLocationClick;
  final VoidCallback? onCartClick;
  final int cartCount;
  final bool showCartIcon;
  final bool showSosIcon;
  final VoidCallback? onSosClick;
  final VoidCallback? onLogoTap;
  final VoidCallback? onLogout;

  const NandhiTopBar({
    super.key,
    required this.titleText,
    this.currentLocation,
    this.onLocationClick,
    this.onCartClick,
    this.cartCount = 0,
    this.showCartIcon = false,
    this.showSosIcon = false,
    this.onSosClick,
    this.onLogoTap,
    this.onLogout,
  });

  @override
  Widget build(BuildContext context) {
    final appVm = context.watch<AppViewModel>();
    final authVm = context.watch<AuthViewModel>();
    final shopVm = context.watch<ShopViewModel>();
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final resolvedCartCount = cartCount > 0 ? cartCount : shopVm.cartCount;

    return Container(
      decoration: BoxDecoration(
        color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
        border: Border(
          bottom: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
        ),
      ),
      child: SafeArea(
        bottom: false,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
          child: Row(
            children: [
              Expanded(
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    NandhiLogoBadge(
                      isDarkBackground: isDark,
                      compact: true,
                      showTagline: currentLocation == null,
                      onTap: onLogoTap ?? () => appVm.triggerSplashReplay(),
                    ),
                    if (currentLocation != null) ...[
                      const SizedBox(width: 6),
                      Flexible(
                        child: InkWell(
                          onTap: onLocationClick,
                          borderRadius: BorderRadius.circular(20),
                          child: Container(
                            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 5),
                            decoration: BoxDecoration(
                              color: Theme.of(context).colorScheme.primaryContainer.withOpacity(0.55),
                              borderRadius: BorderRadius.circular(20),
                            ),
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                const Icon(Icons.location_on, size: 14, color: NandhiColors.nandhiRed),
                                const SizedBox(width: 3),
                                Flexible(
                                  child: Text(
                                    currentLocation!,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600),
                                  ),
                                ),
                                const Icon(Icons.keyboard_arrow_down, size: 14),
                              ],
                            ),
                          ),
                        ),
                      ),
                    ],
                  ],
                ),
              ),
              if (showSosIcon)
                IconButton(
                  tooltip: 'Roadside SOS',
                  onPressed: onSosClick,
                  icon: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 4),
                    decoration: BoxDecoration(
                      color: NandhiColors.nandhiRed,
                      borderRadius: BorderRadius.circular(8),
                    ),
                    child: const Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(Icons.emergency_share, color: Colors.white, size: 13),
                        SizedBox(width: 3),
                        Text('SOS', style: TextStyle(color: Colors.white, fontSize: 10, fontWeight: FontWeight.w800)),
                      ],
                    ),
                  ),
                ),
              if (showCartIcon)
                Semantics(
                  label: 'Cart, $resolvedCartCount items',
                  button: true,
                  child: IconButton(
                    tooltip: 'Shop Cart ($resolvedCartCount items)',
                    onPressed: onCartClick,
                    icon: Stack(
                      clipBehavior: Clip.none,
                      children: [
                        const Icon(Icons.shopping_cart_outlined),
                        if (resolvedCartCount > 0)
                          Positioned(
                            right: -6,
                            top: -5,
                            child: Container(
                              padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1),
                              decoration: BoxDecoration(
                                color: NandhiColors.accentOrange,
                                borderRadius: BorderRadius.circular(10),
                                border: Border.all(color: Colors.white, width: 1.2),
                              ),
                              child: Text(
                                resolvedCartCount > 99 ? '99+' : '$resolvedCartCount',
                                style: const TextStyle(color: Colors.white, fontSize: 9.5, fontWeight: FontWeight.w800),
                              ),
                            ),
                          ),
                      ],
                    ),
                  ),
                ),
              const CloudSyncStatusPill(compact: true),
              const SizedBox(width: 4),
              KotlinThemeToggleButton(
                isDark: isDark,
                onToggle: () => appVm.toggleDarkMode(),
              ),
              IconButton(
                tooltip: 'Logout',
                onPressed: onLogout ?? () => authVm.signOut(),
                icon: const Icon(Icons.logout_rounded, size: 21),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

// Theme toggle and cloud sync status pill

class KotlinThemeToggleButton extends StatelessWidget {
  final bool isDark;
  final VoidCallback onToggle;

  const KotlinThemeToggleButton({
    super.key,
    required this.isDark,
    required this.onToggle,
  });

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: isDark ? 'Switch to Bright Mode' : 'Switch to Dark Mode',
      child: Material(
        color: isDark ? const Color(0xFF26282E) : const Color(0xFFE2E8F0),
        shape: const CircleBorder(),
        child: InkWell(
          onTap: onToggle,
          customBorder: const CircleBorder(),
          child: SizedBox(
            width: 36,
            height: 36,
            child: Icon(
              isDark ? Icons.wb_sunny_rounded : Icons.dark_mode_rounded,
              color: isDark ? const Color(0xFFFFD54F) : const Color(0xFF1E293B),
              size: 19,
            ),
          ),
        ),
      ),
    );
  }
}

class CloudSyncStatusPill extends StatelessWidget {
  final bool compact;

  const CloudSyncStatusPill({super.key, this.compact = false});

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final status = repo.cloudSyncStatus;
    final pending = repo.cloudPendingWrites;

    Color accent;
    IconData icon;
    String label;
    switch (status) {
      case CloudSyncStatus.syncing:
        accent = NandhiColors.primaryBlue;
        icon = Icons.cloud_sync_rounded;
        label = 'Syncing';
        break;
      case CloudSyncStatus.live:
        accent = NandhiColors.emeraldGreen;
        icon = Icons.cloud_done_rounded;
        label = pending > 0 ? 'Sync ($pending)' : 'Cloud Live';
        break;
      case CloudSyncStatus.offline:
        accent = NandhiColors.amberWarning;
        icon = Icons.cloud_off_rounded;
        label = pending > 0 ? 'Queued ($pending)' : 'Offline';
        break;
      case CloudSyncStatus.error:
        accent = NandhiColors.errorRed;
        icon = Icons.cloud_off_rounded;
        label = 'Retry Cloud';
        break;
      case CloudSyncStatus.idle:
        accent = NandhiColors.emeraldGreen;
        icon = Icons.cloud_done_rounded;
        label = 'Cloud Ready';
        break;
    }

    return Tooltip(
      message: '${repo.cloudProjectId} • ${repo.cloudLastSyncedLabel} (Tap to sync)',
      child: InkWell(
        borderRadius: BorderRadius.circular(20),
        onTap: () async {
          final ok = await repo.syncAllFromCloud();
          if (!context.mounted) return;
          ScaffoldMessenger.of(context).showSnackBar(
            SnackBar(
              duration: const Duration(seconds: 2),
              content: Text(
                ok
                    ? 'Cloud synced (${repo.cloudProjectId}) • ${repo.cloudLastSyncedLabel}'
                    : 'Offline mode — ${repo.cloudPendingWrites} local changes queued for cloud sync',
              ),
            ),
          );
        },
        child: Container(
          padding: EdgeInsets.symmetric(horizontal: compact ? 7 : 10, vertical: compact ? 5 : 6),
          decoration: BoxDecoration(
            color: accent.withOpacity(0.13),
            borderRadius: BorderRadius.circular(20),
            border: Border.all(color: accent.withOpacity(0.38)),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (status == CloudSyncStatus.syncing)
                SizedBox(
                  width: 12,
                  height: 12,
                  child: CircularProgressIndicator(strokeWidth: 1.8, color: accent),
                )
              else
                Icon(icon, size: compact ? 13 : 15, color: accent),
              if (!compact) ...[
                const SizedBox(width: 5),
                Text(
                  label,
                  style: TextStyle(fontSize: 10.5, fontWeight: FontWeight.w800, color: accent),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

// Workshop partner bottom navigation bar

class WorkshopPartnerFooterBar extends StatelessWidget {
  final int currentIndex;
  final ValueChanged<int> onTap;

  const WorkshopPartnerFooterBar({
    super.key,
    required this.currentIndex,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final items = [
      (icon: Icons.dashboard_outlined, activeIcon: Icons.dashboard, label: 'Home', isPro: false),
      (icon: Icons.event_note_outlined, activeIcon: Icons.event_note, label: 'Bookings', isPro: false),
      (icon: Icons.local_offer_outlined, activeIcon: Icons.local_offer, label: 'Offers', isPro: false),
      (icon: Icons.hub_outlined, activeIcon: Icons.hub, label: 'Early CRM/ERP', isPro: true),
      (icon: Icons.account_balance_wallet_outlined, activeIcon: Icons.account_balance_wallet, label: 'Settle', isPro: false),
      (icon: Icons.storefront_outlined, activeIcon: Icons.storefront, label: 'Profile', isPro: false),
    ];

    return Container(
      decoration: BoxDecoration(
        color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
        border: Border(top: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200)),
      ),
      child: SafeArea(
        top: false,
        child: SizedBox(
          height: 66,
          child: Row(
            children: List.generate(items.length, (i) {
              final item = items[i];
              final selected = currentIndex == i;
              final activeColor = item.isPro ? NandhiColors.nandhiRed : Theme.of(context).colorScheme.primary;
              final color = selected ? activeColor : Theme.of(context).colorScheme.onSurfaceVariant;
              return Expanded(
                child: InkWell(
                  onTap: () => onTap(i),
                  child: Tooltip(
                    message: item.isPro ? 'Early Version CRM/ERP' : item.label,
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        Stack(
                          clipBehavior: Clip.none,
                          children: [
                            Icon(selected ? item.activeIcon : item.icon, color: color, size: 21),
                            if (item.isPro)
                              Positioned(
                                right: -15,
                                top: -6,
                                child: Container(
                                  padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 1),
                                  decoration: BoxDecoration(
                                    color: NandhiColors.nandhiRed,
                                    borderRadius: BorderRadius.circular(5),
                                  ),
                                  child: const Text(
                                    'PRO',
                                    style: TextStyle(
                                        color: Colors.white, fontSize: 7, fontWeight: FontWeight.w900, letterSpacing: 0.3),
                                  ),
                                ),
                              ),
                          ],
                        ),
                        const SizedBox(height: 4),
                        Text(
                          item.isPro ? 'CRM/ERP' : item.label,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          textAlign: TextAlign.center,
                          style: TextStyle(
                            fontSize: 10,
                            fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
                            color: color,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              );
            }),
          ),
        ),
      ),
    );
  }
}

// Horizontal swipe tab navigation wrapper

class SwipeTabWrapper extends StatelessWidget {
  final int currentIndex;
  final int tabCount;
  final ValueChanged<int> onIndexChanged;
  final Widget child;

  const SwipeTabWrapper({
    super.key,
    required this.currentIndex,
    required this.tabCount,
    required this.onIndexChanged,
    required this.child,
  });

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      behavior: HitTestBehavior.translucent,
      onHorizontalDragEnd: (details) {
        final v = details.primaryVelocity ?? 0;
        if (v < -340 && currentIndex < tabCount - 1) {
          onIndexChanged(currentIndex + 1);
        } else if (v > 340 && currentIndex > 0) {
          onIndexChanged(currentIndex - 1);
        }
      },
      child: child,
    );
  }
}

// 4-second cancellation undo banner

class CancelRevertBanner extends StatelessWidget {
  const CancelRevertBanner({super.key});

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final appVm = context.watch<AppViewModel>();
    final rec = repo.recentCancellation;
    if (rec == null || appVm.cancelRevertSecondsLeft <= 0) return const SizedBox.shrink();

    return Material(
      color: Colors.transparent,
      child: Container(
        margin: const EdgeInsets.fromLTRB(14, 6, 14, 6),
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
        decoration: BoxDecoration(
          color: NandhiColors.secondaryNavy,
          borderRadius: BorderRadius.circular(14),
          boxShadow: const [BoxShadow(color: Colors.black26, blurRadius: 10, offset: Offset(0, 4))],
        ),
        child: Row(
          children: [
            const Icon(Icons.undo_rounded, color: NandhiColors.accentOrangeLight, size: 20),
            const SizedBox(width: 10),
            Expanded(
              child: Text(
                'Cancelled booking #${rec.bookingNumber}.',
                style: const TextStyle(color: Colors.white, fontSize: 12.5, fontWeight: FontWeight.w600),
              ),
            ),
            TextButton(
              onPressed: () => appVm.revertRecentCancellation(),
              style: TextButton.styleFrom(
                backgroundColor: NandhiColors.nandhiRed,
                foregroundColor: Colors.white,
                padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(8)),
              ),
              child: Text(
                'REVERT (${appVm.cancelRevertSecondsLeft}s)',
                style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 12),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

// Shared cards, status badges, HSRP plate, and skeleton loaders

class ServiceCategoryCard extends StatelessWidget {
  final ServiceCategory category;
  final VoidCallback onTap;

  const ServiceCategoryCard({super.key, required this.category, required this.onTap});

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Card(
      elevation: 0,
      color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(16),
        side: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
      ),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(16),
        child: Padding(
          padding: const EdgeInsets.all(10),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              SizedBox(
                height: 46,
                width: 46,
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(12),
                  child: Image.asset(
                    category.assetImagePath,
                    fit: BoxFit.cover,
                    errorBuilder: (_, __, ___) =>
                        const Icon(Icons.build_circle, size: 36, color: NandhiColors.primaryBlue),
                  ),
                ),
              ),
              const SizedBox(height: 6),
              Text(
                category.name,
                maxLines: 2,
                textAlign: TextAlign.center,
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700, height: 1.15),
              ),
              const SizedBox(height: 2),
              Text(
                'From ₹${category.startingPrice}',
                style: const TextStyle(fontSize: 10.5, fontWeight: FontWeight.w700, color: NandhiColors.accentOrange),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class ServiceProviderCard extends StatelessWidget {
  final Workshop workshop;
  final VoidCallback onTap;

  const ServiceProviderCard({super.key, required this.workshop, required this.onTap});

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final topOffer = workshop.offers.where((o) => o.status == ApprovalStatus.approved && o.isActive).firstOrNull;
    final offerBanner = topOffer != null
        ? '${topOffer.title} • ${topOffer.discountPercent}% OFF (₹${topOffer.offerPrice})'
        : workshop.activeOfferText;

    return Card(
      elevation: 0,
      margin: const EdgeInsets.only(bottom: 12),
      color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(16),
        side: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
      ),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(16),
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  WorkshopLogoBadge(workshop: workshop, size: 48, radius: 12),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            Expanded(
                              child: Text(
                                workshop.name,
                                style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15),
                              ),
                            ),
                            if (workshop.isVerified)
                              const Icon(Icons.verified, color: NandhiColors.primaryBlue, size: 17),
                          ],
                        ),
                        const SizedBox(height: 2),
                        Text(
                          '${workshop.locality}, ${workshop.city} • ${workshop.distanceKm.toStringAsFixed(1)} km',
                          style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              if (offerBanner != null && offerBanner.isNotEmpty) ...[
                const SizedBox(height: 10),
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                  decoration: BoxDecoration(
                    color: NandhiColors.accentOrangeSoft,
                    borderRadius: BorderRadius.circular(8),
                    border: Border.all(color: NandhiColors.accentOrange.withOpacity(0.35)),
                  ),
                  child: Row(
                    children: [
                      const Icon(Icons.local_offer, size: 14, color: NandhiColors.accentOrange),
                      const SizedBox(width: 6),
                      Expanded(
                        child: Text(
                          offerBanner,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: const TextStyle(
                              color: NandhiColors.accentOrange, fontSize: 11.5, fontWeight: FontWeight.w700),
                        ),
                      ),
                    ],
                  ),
                ),
              ],
              const SizedBox(height: 10),
              Row(
                children: [
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
                    decoration: BoxDecoration(color: NandhiColors.successGreenBg, borderRadius: BorderRadius.circular(6)),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(Icons.star, color: NandhiColors.ratingGold, size: 13),
                        const SizedBox(width: 3),
                        Text(
                          '${workshop.rating} (${workshop.reviewCount})',
                          style: const TextStyle(
                              color: NandhiColors.successGreenDark, fontWeight: FontWeight.w700, fontSize: 11.5),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 8),
                  if (workshop.isDoorstepAvailable)
                    const StatusBadge(
                      text: 'Pickup Available',
                      color: NandhiColors.primaryBlue,
                      bgColor: NandhiColors.primaryBlueSoft,
                    ),
                  const Spacer(),
                  Text(
                    'Starts ₹${workshop.startingPrice}',
                    style: TextStyle(
                        fontWeight: FontWeight.w800, fontSize: 13.5, color: Theme.of(context).colorScheme.primary),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class StatusBadge extends StatelessWidget {
  final String text;
  final Color color;
  final Color? bgColor;

  const StatusBadge({super.key, required this.text, required this.color, this.bgColor});

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(
        color: bgColor ?? color.withOpacity(0.14),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Text(
        text,
        style: TextStyle(color: color, fontSize: 11, fontWeight: FontWeight.w700),
      ),
    );
  }
}

class HsrpNumberPlate extends StatelessWidget {
  final String regNumber;
  const HsrpNumberPlate({super.key, required this.regNumber});

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(
        color: const Color(0xFFF8FAFC),
        borderRadius: BorderRadius.circular(6),
        border: Border.all(color: NandhiColors.secondaryNavy, width: 1.5),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 3, vertical: 1),
            decoration: BoxDecoration(color: NandhiColors.primaryBlueDark, borderRadius: BorderRadius.circular(2)),
            child: const Text('IND', style: TextStyle(color: Colors.white, fontSize: 7.5, fontWeight: FontWeight.w900)),
          ),
          const SizedBox(width: 5),
          Text(
            regNumber.toUpperCase(),
            style: const TextStyle(
                color: NandhiColors.secondaryNavy, fontSize: 11.5, fontWeight: FontWeight.w900, letterSpacing: 0.7),
          ),
        ],
      ),
    );
  }
}

class SkeletonBox extends StatelessWidget {
  final double height;
  final double? width;
  final double radius;

  const SkeletonBox({super.key, required this.height, this.width, this.radius = 12});

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Container(
      height: height,
      width: width,
      decoration: BoxDecoration(
        color: isDark ? NandhiColors.darkSurfaceVariant : NandhiColors.canvasCoolGrey200.withOpacity(0.7),
        borderRadius: BorderRadius.circular(radius),
      ),
    );
  }
}

// Interactive single workshop map pin widget

class InteractiveWorkshopMapWidget extends StatefulWidget {
  final double latitude;
  final double longitude;
  final String label;
  final void Function(double lat, double lon)? onPinDropped;
  final double height;

  const InteractiveWorkshopMapWidget({
    super.key,
    required this.latitude,
    required this.longitude,
    required this.label,
    this.onPinDropped,
    this.height = 190,
  });

  @override
  State<InteractiveWorkshopMapWidget> createState() => _InteractiveWorkshopMapWidgetState();
}

class _InteractiveWorkshopMapWidgetState extends State<InteractiveWorkshopMapWidget> {
  // Fallback Tamil Nadu viewport bounds when offline
  static const double _minLat = 8.05;
  static const double _maxLat = 13.55;
  static const double _minLon = 76.20;
  static const double _maxLon = 80.40;

  int _zoom = 15;
  bool _staticTileFailed = false;

  @override
  Widget build(BuildContext context) {
    final normX = ((widget.longitude - _minLon) / (_maxLon - _minLon)).clamp(0.06, 0.94);
    final normY = (1.0 - (widget.latitude - _minLat) / (_maxLat - _minLat)).clamp(0.08, 0.92);
    final maps = GoogleMapsService.instance;

    return Container(
      height: widget.height,
      width: double.infinity,
      clipBehavior: Clip.antiAlias,
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: Theme.of(context).dividerColor),
        color: const Color(0xFFE8F1F8),
      ),
      child: LayoutBuilder(
        builder: (context, constraints) {
          final imgW = constraints.maxWidth.round().clamp(320, 640);
          final imgH = constraints.maxHeight.round().clamp(180, 480);
          final staticUrl = _staticTileFailed
              ? null
              : maps.buildWorkshopPinStaticMapUrl(
                  latitude: widget.latitude,
                  longitude: widget.longitude,
                  zoom: _zoom,
                  width: imgW,
                  height: imgH,
                );
          final usingGoogleTiles = staticUrl != null;
          final pinX = usingGoogleTiles ? constraints.maxWidth / 2 : normX * constraints.maxWidth;
          final pinY = usingGoogleTiles ? constraints.maxHeight / 2 : normY * constraints.maxHeight;

          return GestureDetector(
            onTapDown: widget.onPinDropped == null
                ? null
                : (details) {
                    final local = details.localPosition;
                    if (usingGoogleTiles) {
                      final picked = GoogleMapsService.pixelToLatLng(
                        dx: local.dx,
                        dy: local.dy,
                        width: constraints.maxWidth,
                        height: constraints.maxHeight,
                        centerLat: widget.latitude,
                        centerLon: widget.longitude,
                        zoom: _zoom,
                      );
                      widget.onPinDropped!(picked.lat, picked.lon);
                    } else {
                      final nx = (local.dx / constraints.maxWidth).clamp(0.0, 1.0);
                      final ny = (local.dy / constraints.maxHeight).clamp(0.0, 1.0);
                      final newLon = double.parse((_minLon + nx * (_maxLon - _minLon)).toStringAsFixed(5));
                      final newLat = double.parse((_maxLat - ny * (_maxLat - _minLat)).toStringAsFixed(5));
                      widget.onPinDropped!(newLat, newLon);
                    }
                  },
            child: Stack(
              children: [
                if (usingGoogleTiles)
                  Positioned.fill(
                    child: Image.network(
                      staticUrl,
                      fit: BoxFit.cover,
                      gaplessPlayback: true,
                      errorBuilder: (_, __, ___) {
                        WidgetsBinding.instance.addPostFrameCallback((_) {
                          if (mounted && !_staticTileFailed) {
                            setState(() => _staticTileFailed = true);
                          }
                        });
                        return CustomPaint(
                          size: Size(constraints.maxWidth, constraints.maxHeight),
                          painter: _TnMapGridPainter(),
                        );
                      },
                    ),
                  )
                else
                  CustomPaint(
                    size: Size(constraints.maxWidth, constraints.maxHeight),
                    painter: _TnMapGridPainter(),
                  ),
                Positioned(
                  left: 10,
                  top: 8,
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                    decoration: BoxDecoration(
                      color: NandhiColors.secondaryNavy.withOpacity(0.88),
                      borderRadius: BorderRadius.circular(8),
                    ),
                    child: Text(
                      widget.onPinDropped != null
                          ? (usingGoogleTiles ? 'Tap Google Map to move workshop pin' : 'Tap anywhere on map to drop pin')
                          : widget.label,
                      style: const TextStyle(color: Colors.white, fontSize: 10.5, fontWeight: FontWeight.w600),
                    ),
                  ),
                ),
                if (usingGoogleTiles)
                  Positioned(
                    right: 8,
                    top: 8,
                    child: Column(
                      children: [
                        _MapZoomButton(
                          icon: Icons.add,
                          onTap: () => setState(() => _zoom = (_zoom + 1).clamp(10, 18)),
                        ),
                        const SizedBox(height: 4),
                        _MapZoomButton(
                          icon: Icons.remove,
                          onTap: () => setState(() => _zoom = (_zoom - 1).clamp(10, 18)),
                        ),
                      ],
                    ),
                  ),
                Positioned(
                  left: (pinX - 24).clamp(4.0, constraints.maxWidth - 76),
                  top: (pinY - 36).clamp(4.0, constraints.maxHeight - 54),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      const Icon(Icons.location_on, color: NandhiColors.nandhiRed, size: 34),
                      Container(
                        padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1),
                        decoration: BoxDecoration(
                          color: Colors.white,
                          borderRadius: BorderRadius.circular(4),
                          boxShadow: const [BoxShadow(color: Colors.black26, blurRadius: 3)],
                        ),
                        child: Text(
                          '${widget.latitude.toStringAsFixed(4)}, ${widget.longitude.toStringAsFixed(4)}',
                          style: const TextStyle(
                              fontSize: 8.5, fontWeight: FontWeight.w800, color: NandhiColors.secondaryNavy),
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          );
        },
      ),
    );
  }
}

class _MapZoomButton extends StatelessWidget {
  final IconData icon;
  final VoidCallback onTap;

  const _MapZoomButton({required this.icon, required this.onTap});

  @override
  Widget build(BuildContext context) {
    return Material(
      color: Colors.white,
      elevation: 2,
      borderRadius: BorderRadius.circular(8),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(8),
        child: SizedBox(
          width: 30,
          height: 30,
          child: Icon(icon, size: 17, color: NandhiColors.secondaryNavy),
        ),
      ),
    );
  }
}

// Nearby service centers map with interactive pins

class NearbyWorkshopsMapWidget extends StatefulWidget {
  final List<Workshop> workshops;
  final ValueChanged<Workshop> onOpenWorkshop;
  final double height;

  const NearbyWorkshopsMapWidget({
    super.key,
    required this.workshops,
    required this.onOpenWorkshop,
    this.height = 460,
  });

  @override
  State<NearbyWorkshopsMapWidget> createState() => _NearbyWorkshopsMapWidgetState();
}

class _NearbyWorkshopsMapWidgetState extends State<NearbyWorkshopsMapWidget> {
  Workshop? _selected;
  bool _locating = false;
  bool _staticTileFailed = false;
  bool _loadingRoute = false;
  String? _lastRouteKey;
  GoogleRouteResult? _activeRoute;
  final TransformationController _transformCtrl = TransformationController();

  @override
  void initState() {
    super.initState();
    if (widget.workshops.isNotEmpty) {
      _selected = widget.workshops.first;
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final repo = context.read<NandhiRepository>();
      if (!repo.hasLiveGps) {
        unawaited(_fetchGps(repo, silent: true));
      } else {
        unawaited(_refreshRouteForSelection(repo));
      }
    });
  }

  @override
  void didUpdateWidget(covariant NearbyWorkshopsMapWidget oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (_selected == null && widget.workshops.isNotEmpty) {
      _selected = widget.workshops.first;
    } else if (_selected != null && widget.workshops.every((w) => w.id != _selected!.id)) {
      _selected = widget.workshops.firstOrNull;
    } else if (_selected != null) {
      _selected = widget.workshops.firstWhere((w) => w.id == _selected!.id, orElse: () => _selected!);
    }
  }

  @override
  void dispose() {
    _transformCtrl.dispose();
    super.dispose();
  }

  Future<void> _refreshRouteForSelection(NandhiRepository repo) async {
    final sel = _selected;
    if (sel == null) {
      if (mounted && _activeRoute != null) {
        setState(() => _activeRoute = null);
      }
      return;
    }
    final (refLat, refLon) = repo.referenceCoordinates;
    final key = '${sel.id}_${refLat.toStringAsFixed(4)}_${refLon.toStringAsFixed(4)}_${sel.latitude.toStringAsFixed(4)}_${sel.longitude.toStringAsFixed(4)}';
    if (_lastRouteKey == key && _activeRoute != null) return;
    _lastRouteKey = key;
    if (mounted) setState(() => _loadingRoute = true);
    final route = await GoogleMapsService.instance.fetchDrivingRoute(
      originLat: refLat,
      originLon: refLon,
      destLat: sel.latitude,
      destLon: sel.longitude,
    );
    if (!mounted || _lastRouteKey != key) return;
    setState(() {
      _loadingRoute = false;
      _activeRoute = route;
      _staticTileFailed = false;
    });
  }

  void _showRouteStepsDialog(BuildContext context, Workshop ws, GoogleRouteResult route) {
    showModalBottomSheet(
      context: context,
      showDragHandle: true,
      builder: (ctx) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 4, 16, 16),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Route to ${ws.name}',
                style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 4),
              Text(
                '${route.durationText} (${route.distanceText}) via Google Routes',
                style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w700, color: NandhiColors.primaryBlue),
              ),
              const SizedBox(height: 12),
              Flexible(
                child: route.steps.isEmpty
                    ? const Text('Tap Start Navigation below for turn-by-turn Google Maps guidance.')
                    : ListView.separated(
                        shrinkWrap: true,
                        itemCount: route.steps.length,
                        separatorBuilder: (_, __) => const Divider(height: 12),
                        itemBuilder: (_, idx) {
                          final step = route.steps[idx];
                          return Row(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              CircleAvatar(
                                radius: 11,
                                backgroundColor: NandhiColors.primaryBlue.withOpacity(0.12),
                                child: Text(
                                  '${idx + 1}',
                                  style: const TextStyle(
                                      fontSize: 10, fontWeight: FontWeight.w800, color: NandhiColors.primaryBlue),
                                ),
                              ),
                              const SizedBox(width: 10),
                              Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(step.instruction, style: const TextStyle(fontSize: 12.5)),
                                    if (step.distanceText.isNotEmpty)
                                      Text(
                                        '${step.distanceText} ${step.durationText.isNotEmpty ? "• ${step.durationText}" : ""}',
                                        style: TextStyle(fontSize: 11, color: Theme.of(ctx).colorScheme.onSurfaceVariant),
                                      ),
                                  ],
                                ),
                              ),
                            ],
                          );
                        },
                      ),
              ),
              const SizedBox(height: 12),
              SizedBox(
                width: double.infinity,
                child: ElevatedButton.icon(
                  onPressed: () {
                    final (uLat, uLon) = context.read<NandhiRepository>().referenceCoordinates;
                    Navigator.pop(ctx);
                    PlatformBridge.openMaps(
                      originLatitude: uLat,
                      originLongitude: uLon,
                      latitude: ws.latitude,
                      longitude: ws.longitude,
                      label: ws.name,
                    );
                  },
                  icon: const Icon(Icons.navigation),
                  label: const Text('Start Turn-by-Turn Navigation'),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Future<void> _fetchGps(NandhiRepository repo, {bool silent = false}) async {
    if (silent) {
      // Never trigger the system permission prompt automatically before the person has been told why.
      if (!await LocationRationale.hasAccepted()) return;
    } else if (!await LocationRationale.ensureAccepted(context)) {
      return;
    }
    setState(() => _locating = true);
    final res = await PlatformBridge.getCurrentLocation();
    if (!mounted) return;
    setState(() => _locating = false);
    if (res.isSuccess && res.latitude != null && res.longitude != null) {
      repo.setUserGpsLocation(res.latitude!, res.longitude!);
      unawaited(_refreshRouteForSelection(repo));
      if (!silent) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text(
              'GPS locked (${res.latitude!.toStringAsFixed(4)}, ${res.longitude!.toStringAsFixed(4)}) • Nearby workshops sorted',
            ),
          ),
        );
      }
    } else if (!silent) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Device GPS unavailable right now — using selected Tamil Nadu city center.'),
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final (refLat, refLon) = repo.referenceCoordinates;

    // Compute dynamic bounding box enclosing user + all displayed workshops
    var minLat = refLat;
    var maxLat = refLat;
    var minLon = refLon;
    var maxLon = refLon;
    for (final w in widget.workshops) {
      minLat = math.min(minLat, w.latitude);
      maxLat = math.max(maxLat, w.latitude);
      minLon = math.min(minLon, w.longitude);
      maxLon = math.max(maxLon, w.longitude);
    }
    final latPad = math.max(0.18, (maxLat - minLat) * 0.25);
    final lonPad = math.max(0.18, (maxLon - minLon) * 0.25);
    minLat -= latPad;
    maxLat += latPad;
    minLon -= lonPad;
    maxLon += lonPad;

    Offset toCanvas(double lat, double lon, Size size) {
      final nx = ((lon - minLon) / (maxLon - minLon)).clamp(0.08, 0.92);
      final ny = (1.0 - (lat - minLat) / (maxLat - minLat)).clamp(0.10, 0.85);
      return Offset(nx * size.width, ny * size.height);
    }

    return Container(
      height: widget.height,
      width: double.infinity,
      clipBehavior: Clip.antiAlias,
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: Theme.of(context).dividerColor),
        color: const Color(0xFFEAF2FA),
      ),
      child: LayoutBuilder(
        builder: (context, constraints) {
          final size = Size(constraints.maxWidth, constraints.maxHeight);
          final userPos = toCanvas(refLat, refLon, size);
          final maps = GoogleMapsService.instance;
          final staticRouteUrl = _staticTileFailed
              ? null
              : maps.buildNearbyRoutesStaticMapUrl(
                  userLat: refLat,
                  userLon: refLon,
                  workshops: widget.workshops,
                  selected: _selected,
                  encodedPolyline: _activeRoute?.encodedPolyline,
                  width: size.width.round().clamp(340, 640),
                  height: size.height.round().clamp(260, 480),
                );
          final useGoogleStaticMap = staticRouteUrl != null;

          return Stack(
            children: [
              if (useGoogleStaticMap)
                Positioned.fill(
                  child: InteractiveViewer(
                    transformationController: _transformCtrl,
                    minScale: 1.0,
                    maxScale: 3.5,
                    child: Image.network(
                      staticRouteUrl,
                      fit: BoxFit.cover,
                      gaplessPlayback: true,
                      errorBuilder: (_, __, ___) {
                        WidgetsBinding.instance.addPostFrameCallback((_) {
                          if (mounted && !_staticTileFailed) {
                            setState(() => _staticTileFailed = true);
                          }
                        });
                        return CustomPaint(size: size, painter: _TnMapGridPainter());
                      },
                    ),
                  ),
                )
              else
                InteractiveViewer(
                  transformationController: _transformCtrl,
                  minScale: 1.0,
                  maxScale: 3.5,
                  child: SizedBox(
                    width: size.width,
                    height: size.height,
                    child: Stack(
                      children: [
                        CustomPaint(size: size, painter: _TnMapGridPainter()),

                        // Current User Location Blue Marker
                        Positioned(
                          left: userPos.dx - 24,
                          top: userPos.dy - 24,
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Container(
                                width: 26,
                                height: 26,
                                decoration: BoxDecoration(
                                  color: NandhiColors.primaryBlue.withOpacity(0.24),
                                  shape: BoxShape.circle,
                                ),
                                alignment: Alignment.center,
                                child: Container(
                                  width: 13,
                                  height: 13,
                                  decoration: BoxDecoration(
                                    color: NandhiColors.primaryBlue,
                                    shape: BoxShape.circle,
                                    border: Border.all(color: Colors.white, width: 2.2),
                                  ),
                                ),
                              ),
                              Container(
                                padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1),
                                decoration: BoxDecoration(
                                  color: NandhiColors.primaryBlueDark,
                                  borderRadius: BorderRadius.circular(5),
                                ),
                                child: Text(
                                  repo.hasLiveGps ? 'You (GPS)' : 'Your City',
                                  style: const TextStyle(color: Colors.white, fontSize: 8.5, fontWeight: FontWeight.w700),
                                ),
                              ),
                            ],
                          ),
                        ),

                        // Clickable Service Center Pins (Name + Distance)
                        ...widget.workshops.map((ws) {
                          final pt = toCanvas(ws.latitude, ws.longitude, size);
                          final isSelected = _selected?.id == ws.id;
                          final distKm = LocationUtils.calculateDistanceKm(refLat, refLon, ws.latitude, ws.longitude);
                          return Positioned(
                            left: (pt.dx - 55).clamp(4.0, size.width - 118),
                            top: (pt.dy - 46).clamp(4.0, size.height - 62),
                            child: GestureDetector(
                              onTap: () {
                                setState(() => _selected = ws);
                                unawaited(_refreshRouteForSelection(repo));
                              },
                              child: Column(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  Container(
                                    constraints: const BoxConstraints(maxWidth: 112),
                                    padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 3),
                                    decoration: BoxDecoration(
                                      color: isSelected ? NandhiColors.nandhiRed : NandhiColors.secondaryNavy,
                                      borderRadius: BorderRadius.circular(8),
                                      border: Border.all(color: Colors.white, width: 1.4),
                                      boxShadow: const [BoxShadow(color: Colors.black26, blurRadius: 4)],
                                    ),
                                    child: Text(
                                      '${ws.name.split(' ').take(2).join(' ')} • ${distKm.toStringAsFixed(1)} km',
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: const TextStyle(
                                          color: Colors.white, fontSize: 9, fontWeight: FontWeight.w800),
                                    ),
                                  ),
                                  Icon(
                                    Icons.location_on,
                                    color: isSelected ? NandhiColors.nandhiRed : NandhiColors.primaryBlueDark,
                                    size: isSelected ? 32 : 26,
                                  ),
                                ],
                              ),
                            ),
                          );
                        }),
                      ],
                    ),
                  ),
                ),

              // Top Map Controls
              Positioned(
                top: 10,
                left: 10,
                right: 10,
                child: Row(
                  children: [
                    Container(
                      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                      decoration: BoxDecoration(
                        color: NandhiColors.secondaryNavy.withOpacity(0.9),
                        borderRadius: BorderRadius.circular(20),
                      ),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          const Icon(Icons.pin_drop, size: 14, color: NandhiColors.accentOrangeLight),
                          const SizedBox(width: 5),
                          Text(
                            '${widget.workshops.length} Nearby Centers',
                            style: const TextStyle(color: Colors.white, fontSize: 11.5, fontWeight: FontWeight.w700),
                          ),
                        ],
                      ),
                    ),
                    const Spacer(),
                    Material(
                      color: Colors.white,
                      elevation: 2,
                      borderRadius: BorderRadius.circular(20),
                      child: InkWell(
                        onTap: _locating ? null : () => _fetchGps(repo),
                        borderRadius: BorderRadius.circular(20),
                        child: Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              if (_locating)
                                const SizedBox(
                                  width: 13,
                                  height: 13,
                                  child: CircularProgressIndicator(strokeWidth: 2),
                                )
                              else
                                const Icon(Icons.my_location, size: 15, color: NandhiColors.primaryBlue),
                              const SizedBox(width: 5),
                              const Text(
                                'Use My GPS',
                                style: TextStyle(
                                    color: NandhiColors.secondaryNavy, fontSize: 11, fontWeight: FontWeight.w800),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 6),
                    Material(
                      color: Colors.white,
                      elevation: 2,
                      shape: const CircleBorder(),
                      child: IconButton(
                        constraints: const BoxConstraints(minWidth: 32, minHeight: 32),
                        padding: const EdgeInsets.all(6),
                        tooltip: 'Reset Zoom',
                        onPressed: () => _transformCtrl.value = Matrix4.identity(),
                        icon: const Icon(Icons.fit_screen, size: 16, color: NandhiColors.secondaryNavy),
                      ),
                    ),
                  ],
                ),
              ),

              // Bottom Nearby Quick Chips + Selected Workshop Route Card
              if (_selected != null)
                Positioned(
                  left: 10,
                  right: 10,
                  bottom: 10,
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      if (widget.workshops.length > 1)
                        SizedBox(
                          height: 34,
                          child: ListView.separated(
                            scrollDirection: Axis.horizontal,
                            itemCount: widget.workshops.length,
                            separatorBuilder: (_, __) => const SizedBox(width: 6),
                            itemBuilder: (_, idx) {
                              final ws = widget.workshops[idx];
                              final isSel = ws.id == _selected?.id;
                              final km = LocationUtils.calculateDistanceKm(refLat, refLon, ws.latitude, ws.longitude);
                              return ChoiceChip(
                                selected: isSel,
                                visualDensity: VisualDensity.compact,
                                label: Text(
                                  '${ws.name.split(' ').take(2).join(' ')} (${km.toStringAsFixed(1)} km)',
                                  style: TextStyle(
                                    fontSize: 10.5,
                                    fontWeight: FontWeight.w700,
                                    color: isSel ? Colors.white : NandhiColors.secondaryNavy,
                                  ),
                                ),
                                selectedColor: NandhiColors.nandhiRed,
                                backgroundColor: Colors.white,
                                onSelected: (_) {
                                  setState(() => _selected = ws);
                                  unawaited(_refreshRouteForSelection(repo));
                                },
                              );
                            },
                          ),
                        ),
                      const SizedBox(height: 6),
                      Card(
                        elevation: 6,
                        margin: EdgeInsets.zero,
                        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                        child: Padding(
                          padding: const EdgeInsets.all(12),
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Row(
                                children: [
                                  WorkshopLogoBadge(workshop: _selected, size: 42, radius: 10),
                                  const SizedBox(width: 10),
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment: CrossAxisAlignment.start,
                                      children: [
                                        Row(
                                          children: [
                                            Expanded(
                                              child: Text(
                                                _selected!.name,
                                                maxLines: 1,
                                                overflow: TextOverflow.ellipsis,
                                                style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14),
                                              ),
                                            ),
                                            StatusBadge(
                                              text: _activeRoute != null && _activeRoute!.durationText.isNotEmpty
                                                  ? '${_activeRoute!.durationText} • ${_activeRoute!.distanceText}'
                                                  : '${LocationUtils.calculateDistanceKm(refLat, refLon, _selected!.latitude, _selected!.longitude).toStringAsFixed(1)} km',
                                              color: NandhiColors.primaryBlue,
                                            ),
                                          ],
                                        ),
                                        Text(
                                          '${_selected!.locality}, ${_selected!.city} • ★ ${_selected!.rating} (${_selected!.reviewCount})',
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                          style: TextStyle(
                                              fontSize: 11.5, color: Theme.of(context).colorScheme.onSurfaceVariant),
                                        ),
                                      ],
                                    ),
                                  ),
                                ],
                              ),
                              if (_loadingRoute) ...[
                                const SizedBox(height: 6),
                                const LinearProgressIndicator(minHeight: 2),
                              ],
                              const SizedBox(height: 10),
                              Row(
                                children: [
                                  Expanded(
                                    child: OutlinedButton.icon(
                                      onPressed: () {
                                        if (_activeRoute != null && _activeRoute!.steps.isNotEmpty) {
                                          _showRouteStepsDialog(context, _selected!, _activeRoute!);
                                        } else {
                                          PlatformBridge.openMaps(
                                            originLatitude: refLat,
                                            originLongitude: refLon,
                                            latitude: _selected!.latitude,
                                            longitude: _selected!.longitude,
                                            label: _selected!.name,
                                          );
                                        }
                                      },
                                      icon: const Icon(Icons.directions, size: 16),
                                      label: Text(_activeRoute != null ? 'Route (${_activeRoute!.durationText})' : 'Directions'),
                                    ),
                                  ),
                                  const SizedBox(width: 8),
                                  Expanded(
                                    child: ElevatedButton.icon(
                                      onPressed: () => widget.onOpenWorkshop(_selected!),
                                      icon: const Icon(Icons.car_repair, size: 16),
                                      label: const Text('View & Book'),
                                    ),
                                  ),
                                ],
                              ),
                            ],
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
            ],
          );
        },
      ),
    );
  }
}

class _TnMapGridPainter extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    final bgPaint = Paint()..color = const Color(0xFFEEF5FB);
    canvas.drawRect(Rect.fromLTWH(0, 0, size.width, size.height), bgPaint);

    final gridPaint = Paint()
      ..color = const Color(0xFFD5E3F0)
      ..strokeWidth = 1;
    for (var x = 0.0; x < size.width; x += 28) {
      canvas.drawLine(Offset(x, 0), Offset(x, size.height), gridPaint);
    }
    for (var y = 0.0; y < size.height; y += 28) {
      canvas.drawLine(Offset(0, y), Offset(size.width, y), gridPaint);
    }
    final roadPaint = Paint()
      ..color = const Color(0xFFFCD34D).withOpacity(0.65)
      ..strokeWidth = 4
      ..strokeCap = StrokeCap.round;
    canvas.drawLine(Offset(size.width * 0.12, size.height * 0.72), Offset(size.width * 0.88, size.height * 0.22), roadPaint);
    canvas.drawLine(Offset(size.width * 0.25, size.height * 0.15), Offset(size.width * 0.65, size.height * 0.88), roadPaint);
    canvas.drawLine(Offset(0, size.height * 0.5), Offset(size.width, size.height * 0.45), roadPaint);
  }

  @override
  bool shouldRepaint(covariant CustomPainter oldDelegate) => false;
}

// Shared dialogs: location picker, SOS, broadcast, invoice, rating

Future<void> showTamilNaduLocationPickerDialog(BuildContext context) async {
  final repo = context.read<NandhiRepository>();
  final ctrl = TextEditingController();
  bool fetchingGps = false;

  await showDialog(
    context: context,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setState) {
        final q = ctrl.text.trim().toLowerCase();
        final cities = q.isEmpty
            ? LocationUtils.tamilNaduCities
            : LocationUtils.tamilNaduCities
                .where((c) =>
                    c.name.toLowerCase().contains(q) ||
                    c.district.toLowerCase().contains(q) ||
                    c.defaultPincode.contains(q))
                .toList();

        return AlertDialog(
          title: const Text('Select Location'),
          content: SizedBox(
            width: 390,
            height: 400,
            child: Column(
              children: [
                SizedBox(
                  width: double.infinity,
                  child: OutlinedButton.icon(
                    onPressed: fetchingGps
                        ? null
                        : () async {
                            setState(() => fetchingGps = true);
                            final res = await PlatformBridge.getCurrentLocation();
                            if (!ctx.mounted) return;
                            setState(() => fetchingGps = false);
                            if (res.isSuccess && res.latitude != null && res.longitude != null) {
                              repo.setUserGpsLocation(res.latitude!, res.longitude!);
                              Navigator.pop(ctx);
                            } else {
                              ScaffoldMessenger.of(context).showSnackBar(
                                const SnackBar(
                                  content: Text('Could not read GPS signal. Please select a city below.'),
                                ),
                              );
                            }
                          },
                    icon: fetchingGps
                        ? const SizedBox(width: 14, height: 14, child: CircularProgressIndicator(strokeWidth: 2))
                        : const Icon(Icons.my_location, color: NandhiColors.primaryBlue),
                    label: Text(fetchingGps ? 'Locating GPS...' : 'Use Current Device GPS'),
                  ),
                ),
                const SizedBox(height: 10),
                TextField(
                  controller: ctrl,
                  onChanged: (_) => setState(() {}),
                  decoration: const InputDecoration(
                    hintText: 'Search city or pincode (e.g. Trichy, 641004)',
                    prefixIcon: Icon(Icons.search),
                  ),
                ),
                const SizedBox(height: 10),
                Expanded(
                  child: cities.isEmpty
                      ? const Center(child: Text('No matching Tamil Nadu locations found.'))
                      : ListView.builder(
                          itemCount: cities.length,
                          itemBuilder: (_, i) {
                            final c = cities[i];
                            return ListTile(
                              dense: true,
                              leading: const Icon(Icons.location_city, color: NandhiColors.primaryBlue),
                              title: Text(c.name, style: const TextStyle(fontWeight: FontWeight.w700)),
                              subtitle: Text('${c.district} • ${c.defaultPincode}'),
                              onTap: () {
                                repo.setLocation('${c.name} (${c.defaultPincode})', clearGps: true);
                                Navigator.pop(ctx);
                              },
                            );
                          },
                        ),
                ),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Close')),
          ],
        );
      },
    ),
  );
  ctrl.dispose();
}

Future<void> showEmergencySosDialog(BuildContext context) async {
  await showDialog(
    context: context,
    builder: (ctx) => AlertDialog(
      icon: const Icon(Icons.emergency_share, color: NandhiColors.nandhiRed, size: 38),
      title: const Text('24x7 Roadside Assistance (SOS)'),
      content: const Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text('Need emergency flat-bed towing, jumpstart, or highway tyre rescue across Tamil Nadu?'),
          SizedBox(height: 12),
          ListTile(
            dense: true,
            leading: Icon(Icons.phone_in_talk, color: NandhiColors.nandhiRed),
            title: Text('77080 44044', style: TextStyle(fontWeight: FontWeight.w800)),
            subtitle: Text('NandhiApp Instant Dispatch Desk'),
          ),
        ],
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
        ElevatedButton.icon(
          onPressed: () {
            Navigator.pop(ctx);
            PlatformBridge.dialPhone('7708044044');
          },
          icon: const Icon(Icons.call),
          label: const Text('Call Helpline Now'),
        ),
      ],
    ),
  );
}

Future<void> showBroadcastPopupIfNeeded(BuildContext context, UserRole role) async {
  final repo = context.read<NandhiRepository>();
  final active = repo.activeBroadcastForRole(role);
  if (active == null) return;
  repo.markBroadcastPopupShown(active.id);
  await showDialog(
    context: context,
    builder: (ctx) => AlertDialog(
      icon: const Icon(Icons.campaign_rounded, color: NandhiColors.nandhiRed, size: 34),
      title: Text(active.title),
      content: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          StatusBadge(text: active.category.display, color: NandhiColors.primaryBlue),
          const SizedBox(height: 10),
          Text(active.message),
          if (active.promoCode != null) ...[
            const SizedBox(height: 12),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
              decoration: BoxDecoration(
                color: NandhiColors.accentOrangeSoft,
                borderRadius: BorderRadius.circular(10),
                border: Border.all(color: NandhiColors.accentOrange),
              ),
              child: Row(
                children: [
                  const Icon(Icons.confirmation_number_outlined, color: NandhiColors.accentOrange, size: 18),
                  const SizedBox(width: 8),
                  Text('PROMO: ${active.promoCode}',
                      style: const TextStyle(fontWeight: FontWeight.w800, color: NandhiColors.accentOrange)),
                ],
              ),
            ),
          ],
        ],
      ),
      actions: [
        TextButton(
          onPressed: () {
            repo.dismissBroadcast(active.id);
            Navigator.pop(ctx);
          },
          child: const Text('Close & Don\'t Show Again'),
        ),
      ],
    ),
  );
}

Future<void> showRateWorkshopDialog(BuildContext context, Booking booking) async {
  final repo = context.read<NandhiRepository>();
  int q = 5, c = 5, b = 5, p = 5;
  final commentCtrl = TextEditingController();
  await showDialog(
    context: context,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setState) {
        Widget starRow(String label, int val, ValueChanged<int> onChange) => Row(
              children: [
                Expanded(child: Text(label, style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600))),
                ...List.generate(5, (i) {
                  final star = i + 1;
                  return InkWell(
                    onTap: () => onChange(star),
                    child: Icon(
                      star <= val ? Icons.star : Icons.star_border,
                      color: NandhiColors.ratingGold,
                      size: 22,
                    ),
                  );
                }),
              ],
            );
        return AlertDialog(
          title: Text('Rate ${booking.workshopName}'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                starRow('Work Quality', q, (v) => setState(() => q = v)),
                const SizedBox(height: 6),
                starRow('Cleanliness', c, (v) => setState(() => c = v)),
                const SizedBox(height: 6),
                starRow('Staff Behaviour', b, (v) => setState(() => b = v)),
                const SizedBox(height: 6),
                starRow('Value for Money', p, (v) => setState(() => p = v)),
                const SizedBox(height: 12),
                TextField(
                  controller: commentCtrl,
                  maxLines: 3,
                  decoration: const InputDecoration(hintText: 'Share your workshop experience...'),
                ),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                repo.submitWorkshopReview(
                  booking: booking,
                  quality: q,
                  cleanliness: c,
                  behaviour: b,
                  price: p,
                  comment: commentCtrl.text.trim().isEmpty ? 'Great automotive service!' : commentCtrl.text.trim(),
                );
                Navigator.pop(ctx);
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(content: Text('Thank you for rating the workshop!')),
                );
              },
              child: const Text('Submit Review'),
            ),
          ],
        );
      },
    ),
  );
  commentCtrl.dispose();
}

Future<void> showBookingInvoiceDialog(
  BuildContext context,
  Booking booking, {
  Workshop? workshop,
  JobCard? jobCard,
}) async {
  final inv = BookingInvoicePdfGenerator.buildInvoiceForBooking(booking, workshop);
  await showDialog(
    context: context,
    builder: (ctx) => AlertDialog(
      title: Text('Tax Invoice • ${inv.invoiceNumber}'),
      content: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const NandhiLogoBadge(isDarkBackground: false, compact: true),
          const Divider(height: 18),
          Text('Workshop: ${booking.workshopName}', style: const TextStyle(fontWeight: FontWeight.w700)),
          Text('GSTIN: ${inv.workshopGstin}', style: const TextStyle(fontSize: 12)),
          Text('Customer: ${booking.customerName} (${booking.vehicle.regNumber})',
              style: const TextStyle(fontSize: 12)),
          const Divider(height: 16),
          _invRow('Spares & Parts', '₹${inv.partsTotal}'),
          _invRow('Service Labour', '₹${inv.labourTotal}'),
          if (inv.discountTotal > 0) _invRow('Offer / Coupon Discount', '-₹${inv.discountTotal}'),
          _invRow('CGST (9%) + SGST (9%)', '₹${inv.gstAmount} (incl.)'),
          const Divider(height: 16),
          _invRow('Grand Total', '₹${inv.grandTotal}', bold: true),
          const SizedBox(height: 8),
          StatusBadge(
            text: inv.isPaid ? 'PAID via ${inv.paymentMode}' : 'PAYMENT PENDING',
            color: inv.isPaid ? NandhiColors.emeraldGreen : NandhiColors.amberWarning,
          ),
        ],
      ),
      actions: [
        ElevatedButton.icon(
          style: ElevatedButton.styleFrom(
            backgroundColor: const Color(0xFF25D366),
            foregroundColor: Colors.white,
          ),
          onPressed: () async {
            await BookingInvoicePdfGenerator.shareBookingInvoicePdfViaWhatsApp(
              booking: booking,
              workshop: workshop,
              jobCard: jobCard,
              invoice: inv,
            );
          },
          icon: const Icon(Icons.picture_as_pdf, size: 17),
          label: const Text('PDF + WhatsApp'),
        ),
        TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Done')),
      ],
    ),
  );
}

Widget _invRow(String k, String v, {bool bold = false}) => Padding(
      padding: const EdgeInsets.symmetric(vertical: 2),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(k, style: TextStyle(fontWeight: bold ? FontWeight.w800 : FontWeight.w500)),
          Text(v, style: TextStyle(fontWeight: bold ? FontWeight.w800 : FontWeight.w600)),
        ],
      ),
    );

// Home back-gesture confirmation dialog

Future<void> showLeaveAppConfirmDialog(
  BuildContext context, {
  required VoidCallback onLogout,
}) async {
  final shown = await showDialog<bool>(
    context: context,
    barrierDismissible: true,
    builder: (ctx) => AlertDialog(
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
      title: const Row(
        children: [
          Icon(Icons.logout_rounded, color: NandhiColors.nandhiRed, size: 22),
          SizedBox(width: 8),
          Text('Leave NandhiApp?', style: TextStyle(fontWeight: FontWeight.w800)),
        ],
      ),
      content: const Text(
        'Do you want to log out of your current account or close NandhiApp?',
        style: TextStyle(fontSize: 13.5),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(ctx).pop(false),
          child: const Text('Stay'),
        ),
        OutlinedButton(
          onPressed: () {
            Navigator.of(ctx).pop(true);
            SystemNavigator.pop();
          },
          child: const Text('Exit App', style: TextStyle(fontWeight: FontWeight.w700)),
        ),
        ElevatedButton(
          style: ElevatedButton.styleFrom(
            backgroundColor: NandhiColors.nandhiRed,
            foregroundColor: Colors.white,
          ),
          onPressed: () {
            Navigator.of(ctx).pop(true);
            onLogout();
          },
          child: const Text('Logout', style: TextStyle(fontWeight: FontWeight.w700)),
        ),
      ],
    ),
  );
  if (shown == null) return;
}

class HomeBackConfirmWrapper extends StatefulWidget {
  final VoidCallback onLogout;
  final Widget child;

  const HomeBackConfirmWrapper({
    super.key,
    required this.onLogout,
    required this.child,
  });

  @override
  State<HomeBackConfirmWrapper> createState() => _HomeBackConfirmWrapperState();
}

class _HomeBackConfirmWrapperState extends State<HomeBackConfirmWrapper> {
  bool _dialogOpen = false;

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) async {
        if (didPop || _dialogOpen) return;
        _dialogOpen = true;
        try {
          await showLeaveAppConfirmDialog(context, onLogout: widget.onLogout);
        } finally {
          _dialogOpen = false;
        }
      },
      child: widget.child,
    );
  }
}

Future<void> showChangePasswordDialog(
  BuildContext context, {
  String title = 'Change Cloud Password',
  required Future<String?> Function(String currentPassword, String newPassword) onSubmit,
}) async {
  final curCtrl = TextEditingController();
  final newCtrl = TextEditingController();
  final confirmCtrl = TextEditingController();
  var obscureCur = true;
  var obscureNew = true;
  var isSaving = false;
  String? errorMsg;

  await showDialog<void>(
    context: context,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setState) => AlertDialog(
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
        title: Row(
          children: [
            const Icon(Icons.lock_reset_rounded, color: NandhiColors.nandhiRed),
            const SizedBox(width: 8),
            Expanded(
              child: Text(
                title,
                style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 17),
              ),
            ),
          ],
        ),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const Text(
                'Your new password is updated directly on Firebase Cloud Auth and works across all devices.',
                style: TextStyle(fontSize: 12),
              ),
              const SizedBox(height: 12),
              if (errorMsg != null) ...[
                Container(
                  padding: const EdgeInsets.all(10),
                  decoration: BoxDecoration(
                    color: const Color(0xFFFEE2E2),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Text(
                    errorMsg!,
                    style: const TextStyle(color: NandhiColors.errorRed, fontSize: 12, fontWeight: FontWeight.w600),
                  ),
                ),
                const SizedBox(height: 10),
              ],
              TextField(
                controller: curCtrl,
                obscureText: obscureCur,
                decoration: InputDecoration(
                  labelText: 'Current Password (optional for OTP logins)',
                  suffixIcon: IconButton(
                    icon: Icon(obscureCur ? Icons.visibility_outlined : Icons.visibility_off_outlined),
                    onPressed: () => setState(() => obscureCur = !obscureCur),
                  ),
                ),
              ),
              const SizedBox(height: 10),
              TextField(
                controller: newCtrl,
                obscureText: obscureNew,
                decoration: InputDecoration(
                  labelText: 'New Password (min 6 chars) *',
                  suffixIcon: IconButton(
                    icon: Icon(obscureNew ? Icons.visibility_outlined : Icons.visibility_off_outlined),
                    onPressed: () => setState(() => obscureNew = !obscureNew),
                  ),
                ),
              ),
              const SizedBox(height: 10),
              TextField(
                controller: confirmCtrl,
                obscureText: obscureNew,
                decoration: const InputDecoration(
                  labelText: 'Confirm New Password *',
                ),
              ),
            ],
          ),
        ),
        actions: [
          TextButton(
            onPressed: isSaving ? null : () => Navigator.pop(ctx),
            child: const Text('Cancel'),
          ),
          ElevatedButton(
            style: ElevatedButton.styleFrom(
              backgroundColor: NandhiColors.nandhiRed,
              foregroundColor: Colors.white,
            ),
            onPressed: isSaving
                ? null
                : () async {
                    final newPass = newCtrl.text;
                    if (newPass.length < 6) {
                      setState(() => errorMsg = 'New password must be at least 6 characters.');
                      return;
                    }
                    if (newPass != confirmCtrl.text) {
                      setState(() => errorMsg = 'New password and confirmation do not match.');
                      return;
                    }
                    setState(() {
                      isSaving = true;
                      errorMsg = null;
                    });
                    final err = await onSubmit(curCtrl.text, newPass);
                    if (!ctx.mounted) return;
                    if (err != null) {
                      setState(() {
                        isSaving = false;
                        errorMsg = err;
                      });
                    } else {
                      Navigator.pop(ctx);
                      if (context.mounted) {
                        ScaffoldMessenger.of(context).showSnackBar(
                          const SnackBar(
                            content: Text('Password updated on cloud! Use your new password on any device.'),
                          ),
                        );
                      }
                    }
                  },
            child: isSaving
                ? const SizedBox(
                    width: 16,
                    height: 16,
                    child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white),
                  )
                : const Text('Update Password', style: TextStyle(fontWeight: FontWeight.w700)),
          ),
        ],
      ),
    ),
  );
  curCtrl.dispose();
  newCtrl.dispose();
  confirmCtrl.dispose();
}
