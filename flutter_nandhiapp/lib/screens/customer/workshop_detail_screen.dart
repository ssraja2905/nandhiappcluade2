import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../utils/platform_bridge.dart';
import '../../widgets/brand_widgets.dart';
import 'booking_flow_screen.dart';

class WorkshopDetailScreen extends StatefulWidget {
  final String workshopId;

  const WorkshopDetailScreen({super.key, required this.workshopId});

  @override
  State<WorkshopDetailScreen> createState() => _WorkshopDetailScreenState();
}

class _WorkshopDetailScreenState extends State<WorkshopDetailScreen> {
  final Set<String> _selectedServiceIds = {};
  int _tabIndex = 0; // 0=Services, 1=About & Facilities, 2=Reviews

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final ws = repo.workshops.where((w) => w.id == widget.workshopId).firstOrNull;
    if (ws == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Workshop')),
        body: const Center(child: Text('Workshop not found.')),
      );
    }

    final approvedOffers = ws.offers.where((o) => o.status == ApprovalStatus.approved && o.isActive).toList();
    final visibleServices = ws.services
        .where((s) => !s.isDeleted && s.isAvailable && s.approvalStatus == ApprovalStatus.approved)
        .toList();

    // Push services matching approved offers to the top!
    final offerNames = approvedOffers.map((o) => o.applicableServiceName.trim().toLowerCase()).toSet();
    visibleServices.sort((a, b) {
      final aHas = a.hasDiscount || offerNames.any((n) => n.isNotEmpty && a.name.toLowerCase().contains(n));
      final bHas = b.hasDiscount || offerNames.any((n) => n.isNotEmpty && b.name.toLowerCase().contains(n));
      return (bHas ? 1 : 0).compareTo(aHas ? 1 : 0);
    });

    final selectedServices = visibleServices.where((s) => _selectedServiceIds.contains(s.id)).toList();
    final selectedTotal = selectedServices.fold<int>(0, (s, item) => s + item.effectivePrice);
    final wsReviews = repo.reviews.where((r) => r.workshopId == ws.id).toList();

    return Scaffold(
      appBar: AppBar(
        title: Text(ws.name, maxLines: 1, overflow: TextOverflow.ellipsis),
        actions: [
          IconButton(
            tooltip: 'Call Workshop',
            onPressed: () => PlatformBridge.dialPhone(ws.phone),
            icon: const Icon(Icons.call_outlined),
          ),
          IconButton(
            tooltip: 'Directions from Current Location',
            onPressed: () {
              final (uLat, uLon) = repo.referenceCoordinates;
              PlatformBridge.openMaps(
                originLatitude: uLat,
                originLongitude: uLon,
                latitude: ws.latitude,
                longitude: ws.longitude,
                label: ws.name,
              );
            },
            icon: const Icon(Icons.directions_outlined),
          ),
        ],
      ),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 100),
        children: [
          // Header Card
          Card(
            elevation: 0,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
              side: BorderSide(color: Theme.of(context).dividerColor),
            ),
            child: Padding(
              padding: const EdgeInsets.all(14),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      WorkshopLogoBadge(workshop: ws, size: 58, radius: 14),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              children: [
                                Expanded(
                                  child: Text(ws.name, style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
                                ),
                                if (ws.isVerified) const Icon(Icons.verified, color: NandhiColors.primaryBlue, size: 19),
                              ],
                            ),
                            const SizedBox(height: 3),
                            Text(
                              '${ws.address.isNotEmpty ? ws.address : ws.locality}, ${ws.city} - ${ws.pincode}',
                              style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                            ),
                            const SizedBox(height: 6),
                            Wrap(
                              spacing: 8,
                              runSpacing: 6,
                              children: [
                                StatusBadge(
                                  text: '★ ${ws.rating} (${ws.reviewCount})',
                                  color: NandhiColors.successGreenDark,
                                  bgColor: NandhiColors.successGreenBg,
                                ),
                                StatusBadge(
                                  text: '${ws.distanceKm.toStringAsFixed(1)} km away',
                                  color: NandhiColors.primaryBlue,
                                ),
                                if (ws.isDoorstepAvailable)
                                  const StatusBadge(text: 'Pickup & Drop', color: NandhiColors.emeraldGreen),
                              ],
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 12),
                  Row(
                    children: [
                      Expanded(
                        child: OutlinedButton.icon(
                          onPressed: () => PlatformBridge.dialPhone(ws.phone),
                          icon: const Icon(Icons.call, size: 16),
                          label: const Text('Call'),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: OutlinedButton.icon(
                          onPressed: () => PlatformBridge.openWhatsApp(
                            phone: ws.phone,
                            message: 'Hi ${ws.name}, I would like to enquire about vehicle service on NandhiApp.',
                          ),
                          icon: const Icon(Icons.chat_bubble_outline, size: 16),
                          label: const Text('WhatsApp'),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: OutlinedButton.icon(
                          onPressed: () {
                            final (uLat, uLon) = repo.referenceCoordinates;
                            PlatformBridge.openMaps(
                              originLatitude: uLat,
                              originLongitude: uLon,
                              latitude: ws.latitude,
                              longitude: ws.longitude,
                              label: ws.name,
                            );
                          },
                          icon: const Icon(Icons.directions, size: 16),
                          label: const Text('Directions'),
                        ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),

          // Pushed Approved Workshop Offers
          if (approvedOffers.isNotEmpty) ...[
            const SizedBox(height: 12),
            ...approvedOffers.map(
              (off) => Container(
                margin: const EdgeInsets.only(bottom: 8),
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: NandhiColors.accentOrangeSoft,
                  borderRadius: BorderRadius.circular(14),
                  border: Border.all(color: NandhiColors.accentOrange.withOpacity(0.4)),
                ),
                child: Row(
                  children: [
                    const Icon(Icons.local_offer, color: NandhiColors.accentOrange),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            '${off.title} • ${off.discountPercent}% OFF',
                            style: const TextStyle(
                                fontWeight: FontWeight.w800, fontSize: 13.5, color: NandhiColors.secondaryNavy),
                          ),
                          Text(
                            '${off.applicableServiceName} at ₹${off.offerPrice} (MRP ₹${off.originalPrice}) • Valid till ${off.endDate}',
                            style: const TextStyle(fontSize: 11.5, color: NandhiColors.textSecondary),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ],

          const SizedBox(height: 12),
          SegmentedButton<int>(
            segments: const [
              ButtonSegment(value: 0, label: Text('Services')),
              ButtonSegment(value: 1, label: Text('About & Info')),
              ButtonSegment(value: 2, label: Text('Reviews')),
            ],
            selected: {_tabIndex},
            onSelectionChanged: (s) => setState(() => _tabIndex = s.first),
          ),
          const SizedBox(height: 12),

          if (_tabIndex == 0) ...[
            if (visibleServices.isEmpty)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 28),
                child: Center(child: Text('No approved services listed yet.')),
              )
            else
              ...visibleServices.map((svc) {
                final selected = _selectedServiceIds.contains(svc.id);
                return Card(
                  elevation: 0,
                  margin: const EdgeInsets.only(bottom: 10),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(14),
                    side: BorderSide(
                      color: selected ? NandhiColors.primaryBlue : Theme.of(context).dividerColor,
                      width: selected ? 1.5 : 1,
                    ),
                  ),
                  child: InkWell(
                    borderRadius: BorderRadius.circular(14),
                    onTap: () => setState(() {
                      if (selected) {
                        _selectedServiceIds.remove(svc.id);
                      } else {
                        _selectedServiceIds.add(svc.id);
                      }
                    }),
                    child: Padding(
                      padding: const EdgeInsets.all(13),
                      child: Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Checkbox(
                            value: selected,
                            onChanged: (_) => setState(() {
                              if (selected) {
                                _selectedServiceIds.remove(svc.id);
                              } else {
                                _selectedServiceIds.add(svc.id);
                              }
                            }),
                          ),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Row(
                                  children: [
                                    Expanded(
                                      child: Text(svc.name, style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14.5)),
                                    ),
                                    if (svc.hasDiscount)
                                      const StatusBadge(
                                        text: 'OFFER',
                                        color: Colors.white,
                                        bgColor: NandhiColors.accentOrange,
                                      ),
                                  ],
                                ),
                                const SizedBox(height: 3),
                                Text(
                                  svc.description,
                                  style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                                ),
                                const SizedBox(height: 6),
                                Row(
                                  children: [
                                    const Icon(Icons.schedule, size: 14, color: NandhiColors.textSecondary),
                                    const SizedBox(width: 4),
                                    Text('${svc.durationMinutes} mins', style: const TextStyle(fontSize: 11.5)),
                                    const Spacer(),
                                    if (svc.hasDiscount) ...[
                                      Text(
                                        '₹${svc.standardPrice}',
                                        style: const TextStyle(
                                          fontSize: 12,
                                          decoration: TextDecoration.lineThrough,
                                          color: NandhiColors.textSecondary,
                                        ),
                                      ),
                                      const SizedBox(width: 6),
                                    ],
                                    Text(
                                      '₹${svc.effectivePrice}',
                                      style: const TextStyle(
                                        fontWeight: FontWeight.w900,
                                        fontSize: 15,
                                        color: NandhiColors.primaryBlue,
                                      ),
                                    ),
                                  ],
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                );
              }),
          ] else if (_tabIndex == 1) ...[
            Card(
              elevation: 0,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(14),
                side: BorderSide(color: Theme.of(context).dividerColor),
              ),
              child: Padding(
                padding: const EdgeInsets.all(14),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Text('About Workshop', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
                    const SizedBox(height: 6),
                    Text(ws.about, style: const TextStyle(fontSize: 13, height: 1.4)),
                    const Divider(height: 22),
                    const Text('Opening Hours & Working Days', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 14)),
                    const SizedBox(height: 4),
                    Text('${ws.openingHours} • Holidays: ${ws.weeklyHolidays}'),
                    const SizedBox(height: 4),
                    Text('Active Days: ${ws.workingDays.join(', ')}',
                        style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant)),
                    const Divider(height: 22),
                    const Text('Verified Facilities on Site', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 14)),
                    const SizedBox(height: 8),
                    if (ws.amenities.isEmpty)
                      const Text('No verified facilities tagged yet.')
                    else
                      Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        children: ws.amenities
                            .map(
                              (a) => Chip(
                                avatar: const Icon(Icons.verified_outlined, size: 16, color: NandhiColors.emeraldGreen),
                                label: Text(a, style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600)),
                              ),
                            )
                            .toList(),
                      ),
                    const SizedBox(height: 14),
                    const Text('Workshop Location Pin', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 14)),
                    const SizedBox(height: 8),
                    InteractiveWorkshopMapWidget(
                      latitude: ws.latitude,
                      longitude: ws.longitude,
                      label: ws.name,
                      height: 170,
                    ),
                  ],
                ),
              ),
            ),
          ] else ...[
            if (wsReviews.isEmpty)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 28),
                child: Center(child: Text('No verified customer reviews yet.')),
              )
            else
              ...wsReviews.map(
                (r) => Card(
                  elevation: 0,
                  margin: const EdgeInsets.only(bottom: 10),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(14),
                    side: BorderSide(color: Theme.of(context).dividerColor),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            Expanded(
                              child: Text(r.customerName, style: const TextStyle(fontWeight: FontWeight.w800)),
                            ),
                            StatusBadge(
                              text: '★ ${r.overallRating}',
                              color: NandhiColors.successGreenDark,
                              bgColor: NandhiColors.successGreenBg,
                            ),
                          ],
                        ),
                        Text(r.date, style: TextStyle(fontSize: 11, color: Theme.of(context).colorScheme.onSurfaceVariant)),
                        const SizedBox(height: 6),
                        Text(r.comment, style: const TextStyle(fontSize: 13)),
                        if (r.workshopReply != null && r.workshopReply!.isNotEmpty) ...[
                          const SizedBox(height: 8),
                          Container(
                            width: double.infinity,
                            padding: const EdgeInsets.all(10),
                            decoration: BoxDecoration(
                              color: Theme.of(context).colorScheme.surfaceContainerHighest,
                              borderRadius: BorderRadius.circular(10),
                            ),
                            child: Text('Workshop Reply: ${r.workshopReply}', style: const TextStyle(fontSize: 12)),
                          ),
                        ],
                      ],
                    ),
                  ),
                ),
              ),
          ],
        ],
      ),
      bottomSheet: selectedServices.isEmpty
          ? null
          : Container(
              padding: const EdgeInsets.fromLTRB(16, 10, 16, 14),
              decoration: BoxDecoration(
                color: Theme.of(context).cardColor,
                border: Border(top: BorderSide(color: Theme.of(context).dividerColor)),
                boxShadow: const [BoxShadow(color: Colors.black12, blurRadius: 8, offset: Offset(0, -2))],
              ),
              child: SafeArea(
                top: false,
                child: Row(
                  children: [
                    Column(
                      mainAxisSize: MainAxisSize.min,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          '${selectedServices.length} Service(s) Selected',
                          style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600),
                        ),
                        Text(
                          '₹$selectedTotal',
                          style: const TextStyle(
                              fontSize: 18, fontWeight: FontWeight.w900, color: NandhiColors.primaryBlue),
                        ),
                      ],
                    ),
                    const Spacer(),
                    ElevatedButton.icon(
                      onPressed: () => Navigator.of(context).push(
                        MaterialPageRoute(
                          builder: (_) => BookingFlowScreen(
                            workshop: ws,
                            selectedServices: selectedServices,
                          ),
                        ),
                      ),
                      icon: const Icon(Icons.calendar_today, size: 17),
                      label: const Text('Book Services'),
                    ),
                  ],
                ),
              ),
            ),
    );
  }
}
