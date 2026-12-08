import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';

class WorkshopAvailabilityScreen extends StatelessWidget {
  final String workshopId;

  const WorkshopAvailabilityScreen({super.key, required this.workshopId});

  Future<void> _showSlotDialog(BuildContext context, NandhiRepository repo, {String? existing}) async {
    final ctrl = TextEditingController(text: existing ?? '05:00 PM - 06:00 PM');
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(existing == null ? 'Add Time Slot' : 'Edit Time Slot'),
        content: TextField(
          controller: ctrl,
          decoration: const InputDecoration(labelText: 'Slot Window (e.g. 05:00 PM - 06:00 PM)'),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              if (existing == null) {
                repo.addWorkshopTimeSlot(workshopId, ctrl.text);
              } else {
                repo.editWorkshopTimeSlot(workshopId, existing, ctrl.text);
              }
              Navigator.pop(ctx);
            },
            child: const Text('Save Slot'),
          ),
        ],
      ),
    );
    ctrl.dispose();
  }

  Future<void> _pickHoliday(BuildContext context, NandhiRepository repo) async {
    final picked = await showDatePicker(
      context: context,
      initialDate: DateTime.now().add(const Duration(days: 1)),
      firstDate: DateTime.now(),
      lastDate: DateTime.now().add(const Duration(days: 180)),
    );
    if (picked != null) {
      final dateStr = DateFormat('dd MMM yyyy').format(picked);
      repo.addWorkshopHolidayDate(workshopId, dateStr);
    }
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final ws = repo.workshops.where((w) => w.id == workshopId).firstOrNull ?? repo.fallbackWorkshop;
    const allDays = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];

    return Scaffold(
      appBar: AppBar(title: const Text('Schedule, Slots & Holidays')),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
        children: [
          const Text('Weekly Working Days', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15.5)),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 6,
            children: allDays.map((d) {
              final active = ws.workingDays.any((w) => w.toLowerCase().startsWith(d.substring(0, 3).toLowerCase()));
              return FilterChip(
                label: Text(d.substring(0, 3)),
                selected: active,
                onSelected: (_) => repo.toggleWorkshopWorkingDay(ws.id, d),
              );
            }).toList(),
          ),
          const Divider(height: 28),

          Row(
            children: [
              const Expanded(
                child: Text('Booking Time Slots', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15.5)),
              ),
              ElevatedButton.icon(
                onPressed: () => _showSlotDialog(context, repo),
                icon: const Icon(Icons.add, size: 17),
                label: const Text('Add Slot'),
              ),
            ],
          ),
          const SizedBox(height: 8),
          ...ws.availableTimeSlots.map((slot) {
            final enabled = !ws.disabledTimeSlots.contains(slot);
            return Card(
              elevation: 0,
              margin: const EdgeInsets.only(bottom: 8),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(12),
                side: BorderSide(color: Theme.of(context).dividerColor),
              ),
              child: ListTile(
                title: Text(slot, style: const TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text(enabled ? 'Accepting Customer Bookings' : 'Temporarily Paused'),
                trailing: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Switch(
                      value: enabled,
                      onChanged: (_) => repo.toggleWorkshopTimeSlotEnabled(ws.id, slot),
                    ),
                    IconButton(
                      onPressed: () => _showSlotDialog(context, repo, existing: slot),
                      icon: const Icon(Icons.edit_outlined, size: 19),
                    ),
                    IconButton(
                      onPressed: () => repo.deleteWorkshopTimeSlot(ws.id, slot),
                      icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed, size: 19),
                    ),
                  ],
                ),
              ),
            );
          }),

          const Divider(height: 28),
          Row(
            children: [
              const Expanded(
                child: Text('Blocked Holiday Dates', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15.5)),
              ),
              OutlinedButton.icon(
                onPressed: () => _pickHoliday(context, repo),
                icon: const Icon(Icons.event_busy, size: 17),
                label: const Text('Block Date'),
              ),
            ],
          ),
          const SizedBox(height: 8),
          if (ws.holidayDates.isEmpty)
            const Text('No upcoming blocked holiday dates.')
          else
            Wrap(
              spacing: 8,
              runSpacing: 6,
              children: ws.holidayDates
                  .map(
                    (d) => InputChip(
                      avatar: const Icon(Icons.event_busy, size: 15, color: NandhiColors.errorRed),
                      label: Text(d),
                      onDeleted: () => repo.removeWorkshopHolidayDate(ws.id, d),
                    ),
                  )
                  .toList(),
            ),
        ],
      ),
    );
  }
}
