import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../widgets/brand_widgets.dart';
import 'booking_detail_screen.dart';

class CustomerBookingsListScreen extends StatefulWidget {
  const CustomerBookingsListScreen({super.key});

  @override
  State<CustomerBookingsListScreen> createState() => _CustomerBookingsListScreenState();
}

class _CustomerBookingsListScreenState extends State<CustomerBookingsListScreen> {
  int _filterTab = 0; // 0=All, 1=Ongoing, 2=Completed, 3=Cancelled

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final all = repo.bookings;
    final filtered = all.where((b) {
      if (_filterTab == 1) return b.status.isOngoing;
      if (_filterTab == 2) return b.status == BookingStatus.delivered;
      if (_filterTab == 3) return b.status == BookingStatus.cancelled;
      return true;
    }).toList();

    return Scaffold(
      appBar: AppBar(title: const Text('My Service Bookings')),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 10, 16, 6),
            child: SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Row(
                children: [
                  ChoiceChip(label: Text('All (${all.length})'), selected: _filterTab == 0, onSelected: (_) => setState(() => _filterTab = 0)),
                  const SizedBox(width: 8),
                  ChoiceChip(
                    label: Text('Ongoing (${all.where((b) => b.status.isOngoing).length})'),
                    selected: _filterTab == 1,
                    onSelected: (_) => setState(() => _filterTab = 1),
                  ),
                  const SizedBox(width: 8),
                  ChoiceChip(
                    label: Text('Completed (${all.where((b) => b.status == BookingStatus.delivered).length})'),
                    selected: _filterTab == 2,
                    onSelected: (_) => setState(() => _filterTab = 2),
                  ),
                  const SizedBox(width: 8),
                  ChoiceChip(
                    label: Text('Cancelled (${all.where((b) => b.status == BookingStatus.cancelled).length})'),
                    selected: _filterTab == 3,
                    onSelected: (_) => setState(() => _filterTab = 3),
                  ),
                ],
              ),
            ),
          ),
          Expanded(
            child: filtered.isEmpty
                ? const Center(child: Text('No service bookings in this category.'))
                : ListView.builder(
                    padding: const EdgeInsets.fromLTRB(16, 6, 16, 24),
                    itemCount: filtered.length,
                    itemBuilder: (_, i) {
                      final b = filtered[i];
                      return Card(
                        elevation: 0,
                        margin: const EdgeInsets.only(bottom: 10),
                        shape: RoundedRectangleBorder(
                          borderRadius: BorderRadius.circular(14),
                          side: BorderSide(color: Theme.of(context).dividerColor),
                        ),
                        child: ListTile(
                          contentPadding: const EdgeInsets.all(14),
                          onTap: () => Navigator.of(context).push(
                            MaterialPageRoute(builder: (_) => BookingDetailScreen(bookingId: b.id)),
                          ),
                          title: Row(
                            children: [
                              Expanded(
                                child: Text('#${b.bookingNumber} • ${b.workshopName}',
                                    style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14)),
                              ),
                              StatusBadge(
                                text: b.status.display,
                                color: b.status == BookingStatus.cancelled
                                    ? NandhiColors.errorRed
                                    : (b.status == BookingStatus.delivered
                                        ? NandhiColors.emeraldGreen
                                        : NandhiColors.primaryBlue),
                              ),
                            ],
                          ),
                          subtitle: Padding(
                            padding: const EdgeInsets.only(top: 6),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text('${b.vehicle.make} ${b.vehicle.model} (${b.vehicle.regNumber})'),
                                Text('${b.scheduledDate} • ${b.scheduledTimeSlot} • ₹${b.totalAmount}',
                                    style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 12.5)),
                              ],
                            ),
                          ),
                        ),
                      );
                    },
                  ),
          ),
        ],
      ),
    );
  }
}
