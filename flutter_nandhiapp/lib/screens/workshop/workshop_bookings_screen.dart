import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../utils/booking_invoice_pdf_generator.dart';
import '../../utils/job_card_pdf_generator.dart';
import '../../viewmodels/app_viewmodel.dart';
import '../../widgets/brand_widgets.dart';
import '../customer/booking_detail_screen.dart';
import 'job_card_detail_screen.dart';

class WorkshopBookingsScreen extends StatefulWidget {
  final String workshopId;

  const WorkshopBookingsScreen({super.key, required this.workshopId});

  @override
  State<WorkshopBookingsScreen> createState() => _WorkshopBookingsScreenState();
}

class _WorkshopBookingsScreenState extends State<WorkshopBookingsScreen> {
  int _tab = 0; // 0=Ongoing, 1=All, 2=Completed, 3=Cancelled
  final _searchCtrl = TextEditingController();

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<void> _showCancelDialog(AppViewModel appVm, Booking b) async {
    final remarksCtrl = TextEditingController();
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('Cancel #${b.bookingNumber}?'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Text('Enter cancellation remarks. You can revert within 4 seconds after cancelling.'),
            const SizedBox(height: 10),
            TextField(
              controller: remarksCtrl,
              maxLines: 3,
              decoration: const InputDecoration(labelText: 'Remarks *', hintText: 'e.g. Bay unavailable / Customer rescheduled'),
            ),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Back')),
          ElevatedButton(
            style: ElevatedButton.styleFrom(backgroundColor: NandhiColors.errorRed),
            onPressed: () {
              final r = remarksCtrl.text.trim().isEmpty ? 'Cancelled by Workshop Partner' : remarksCtrl.text.trim();
              Navigator.pop(ctx);
              appVm.cancelBookingWithCountdown(b.id, r);
            },
            child: const Text('Confirm Cancel'),
          ),
        ],
      ),
    );
    remarksCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final appVm = context.watch<AppViewModel>();
    final q = _searchCtrl.text.trim().toLowerCase();

    final allWsBookings = repo.bookings.where((b) => b.workshopId == widget.workshopId).toList();
    final wsBookings = allWsBookings.where((b) {
      if (_tab == 0 && !b.status.isOngoing) return false;
      if (_tab == 2 && b.status != BookingStatus.delivered) return false;
      if (_tab == 3 && b.status != BookingStatus.cancelled) return false;
      if (q.isNotEmpty) {
        return b.bookingNumber.toLowerCase().contains(q) ||
            b.customerName.toLowerCase().contains(q) ||
            b.vehicle.regNumber.toLowerCase().contains(q);
      }
      return true;
    }).toList();

    final wsErpJobCards = repo.jobCards
        .where((jc) => jc.workshopId == widget.workshopId)
        .where((jc) => !allWsBookings.any((b) =>
            jc.bookingId == b.id ||
            b.jobCardId == jc.id ||
            (jc.vehicleRegNumber.isNotEmpty &&
                b.vehicle.regNumber.toLowerCase() == jc.vehicleRegNumber.toLowerCase())))
        .where((jc) {
      if (_tab == 0 && !jc.stage.isActiveFloorStage) return false;
      if (_tab == 2 && jc.stage != JobCardStage.delivered && jc.stage != JobCardStage.closed) return false;
      if (_tab == 3 && jc.stage != JobCardStage.cancelled && jc.stage != JobCardStage.rejected) return false;
      if (q.isNotEmpty) {
        return jc.jobCardNumber.toLowerCase().contains(q) ||
            jc.customerName.toLowerCase().contains(q) ||
            jc.vehicleRegNumber.toLowerCase().contains(q) ||
            jc.vehicleMakeModel.toLowerCase().contains(q);
      }
      return true;
    }).toList();

    JobCardStage? nextStageFor(JobCardStage stage) {
      const ordered = [
        JobCardStage.draft,
        JobCardStage.checkIn,
        JobCardStage.inspection,
        JobCardStage.estimatePrepared,
        JobCardStage.awaitingCustomerApproval,
        JobCardStage.approved,
        JobCardStage.inProgress,
        JobCardStage.qualityCheck,
        JobCardStage.readyForDelivery,
        JobCardStage.delivered,
        JobCardStage.closed,
      ];
      final idx = ordered.indexOf(stage);
      if (idx < 0 || idx >= ordered.length - 1) return null;
      return ordered[idx + 1];
    }

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 10, 16, 6),
          child: Column(
            children: [
              TextField(
                controller: _searchCtrl,
                onChanged: (_) => setState(() {}),
                decoration: const InputDecoration(
                  hintText: 'Search booking #, JC #, customer, reg plate...',
                  prefixIcon: Icon(Icons.search),
                ),
              ),
              const SizedBox(height: 8),
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: Row(
                  children: [
                    ChoiceChip(label: const Text('Ongoing'), selected: _tab == 0, onSelected: (_) => setState(() => _tab = 0)),
                    const SizedBox(width: 6),
                    ChoiceChip(label: const Text('All'), selected: _tab == 1, onSelected: (_) => setState(() => _tab = 1)),
                    const SizedBox(width: 6),
                    ChoiceChip(label: const Text('Delivered'), selected: _tab == 2, onSelected: (_) => setState(() => _tab = 2)),
                    const SizedBox(width: 6),
                    ChoiceChip(label: const Text('Cancelled'), selected: _tab == 3, onSelected: (_) => setState(() => _tab = 3)),
                  ],
                ),
              ),
            ],
          ),
        ),
        Expanded(
          child: (wsBookings.isEmpty && wsErpJobCards.isEmpty)
              ? const Center(child: Text('No bookings or active job cards in this view.'))
              : ListView(
                  padding: const EdgeInsets.fromLTRB(16, 6, 16, 28),
                  children: [
                    if (wsErpJobCards.isNotEmpty) ...[
                      Padding(
                        padding: const EdgeInsets.only(bottom: 8),
                        child: Row(
                          children: [
                            const Icon(Icons.assignment_outlined, size: 16, color: NandhiColors.nandhiRed),
                            const SizedBox(width: 6),
                            Expanded(
                              child: Text(
                                'Live ERP Floor Job Cards (${wsErpJobCards.length})',
                                style: const TextStyle(
                                  fontWeight: FontWeight.w800,
                                  fontSize: 13.5,
                                  color: NandhiColors.nandhiRed,
                                ),
                              ),
                            ),
                            Text(
                              'Synced with CRM/ERP',
                              style: TextStyle(fontSize: 11, color: Theme.of(context).colorScheme.onSurfaceVariant),
                            ),
                          ],
                        ),
                      ),
                      ...wsErpJobCards.map((jc) {
                        final nextStage = nextStageFor(jc.stage);
                        return Card(
                          elevation: 0,
                          margin: const EdgeInsets.only(bottom: 10),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(14),
                            side: BorderSide(color: NandhiColors.nandhiRed.withOpacity(0.35)),
                          ),
                          child: InkWell(
                            borderRadius: BorderRadius.circular(14),
                            onTap: () => Navigator.of(context).push(
                              MaterialPageRoute(
                                builder: (_) => JobCardDetailScreen(
                                  workshopId: widget.workshopId,
                                  jobCardId: jc.id,
                                ),
                              ),
                            ),
                            child: Padding(
                              padding: const EdgeInsets.all(14),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(
                                    children: [
                                      Expanded(
                                        child: Text(
                                          '${jc.jobCardNumber} • ${jc.customerName}',
                                          style: const TextStyle(fontWeight: FontWeight.w800),
                                        ),
                                      ),
                                      StatusBadge(text: jc.stage.displayName, color: NandhiColors.accentOrange),
                                    ],
                                  ),
                                  const SizedBox(height: 6),
                                  Row(
                                    children: [
                                      HsrpNumberPlate(regNumber: jc.vehicleRegNumber),
                                      const SizedBox(width: 8),
                                      Expanded(child: Text(jc.vehicleMakeModel)),
                                      Text('₹${jc.calculatedTotalCost}', style: const TextStyle(fontWeight: FontWeight.w900)),
                                    ],
                                  ),
                                  const SizedBox(height: 4),
                                  Text(
                                    'Bay: ${jc.assignedBay.isEmpty ? "Unassigned" : jc.assignedBay} • Tech: ${jc.assignedTechnician.isEmpty ? "Unassigned" : jc.assignedTechnician}',
                                    style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: NandhiColors.primaryBlue),
                                  ),
                                  if (jc.customerComplaints.isNotEmpty)
                                    Text(
                                      'Work: ${jc.customerComplaints}',
                                      style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                                    ),
                                  Text(
                                    'Spares: ${jc.partsUsed.length} • Labour: ${jc.laborItems.length} • ${jc.createdAt}',
                                    style: TextStyle(fontSize: 11.5, color: Theme.of(context).colorScheme.onSurfaceVariant),
                                  ),
                                  const SizedBox(height: 10),
                                  Row(
                                    children: [
                                      Expanded(
                                        child: OutlinedButton.icon(
                                          onPressed: () => Navigator.of(context).push(
                                            MaterialPageRoute(
                                              builder: (_) => JobCardDetailScreen(
                                                workshopId: widget.workshopId,
                                                jobCardId: jc.id,
                                              ),
                                            ),
                                          ),
                                          icon: const Icon(Icons.assignment_outlined, size: 15),
                                          label: const Text('Open Job Card', style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700)),
                                        ),
                                      ),
                                      if (nextStage != null) ...[
                                        const SizedBox(width: 8),
                                        Expanded(
                                          child: ElevatedButton(
                                            style: ElevatedButton.styleFrom(
                                              backgroundColor: NandhiColors.nandhiRed,
                                              foregroundColor: Colors.white,
                                            ),
                                            onPressed: () {
                                              repo.advanceJobCardStage(jc.id, nextStage);
                                              ScaffoldMessenger.of(context).showSnackBar(
                                                SnackBar(content: Text('${jc.jobCardNumber} moved to ${nextStage.displayName}')),
                                              );
                                            },
                                            child: Text(
                                              'Next: ${nextStage.displayName}',
                                              maxLines: 1,
                                              overflow: TextOverflow.ellipsis,
                                              style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w800),
                                            ),
                                          ),
                                        ),
                                      ],
                                    ],
                                  ),
                                ],
                              ),
                            ),
                          ),
                        );
                      }),
                      if (wsBookings.isNotEmpty)
                        Padding(
                          padding: const EdgeInsets.only(top: 6, bottom: 8),
                          child: Text(
                            'Workshop Bookings (${wsBookings.length})',
                            style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 13.5),
                          ),
                        ),
                    ],
                    ...wsBookings.map((b) {
                      final ws = repo.workshops.where((w) => w.id == b.workshopId).firstOrNull;
                      final linkedJc = repo.jobCards
                          .where((j) => j.id == b.jobCardId || j.bookingId == b.id || j.vehicleRegNumber == b.vehicle.regNumber)
                          .firstOrNull;
                      final jcVerified = repo.isJobCardVerifiedForBooking(b);
                      final invoiceReady = BookingInvoicePdfGenerator.isInvoiceReady(b);
                      final canAdvance = b.status.isOngoing && b.status.index < BookingStatus.delivered.index;
                      final nextStatus = canAdvance ? BookingStatus.values[b.status.index + 1] : null;

                      return Card(
                      elevation: 0,
                      margin: const EdgeInsets.only(bottom: 10),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(14),
                        side: BorderSide(color: Theme.of(context).dividerColor),
                      ),
                      child: InkWell(
                        borderRadius: BorderRadius.circular(14),
                        onTap: () => Navigator.of(context).push(
                          MaterialPageRoute(
                            builder: (_) => BookingDetailScreen(bookingId: b.id, isWorkshopStaff: true),
                          ),
                        ),
                        child: Padding(
                          padding: const EdgeInsets.all(14),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Row(
                                children: [
                                  Expanded(
                                    child: Text('#${b.bookingNumber} • ${b.customerName}',
                                        style: const TextStyle(fontWeight: FontWeight.w800)),
                                  ),
                                  StatusBadge(text: b.status.display, color: NandhiColors.primaryBlue),
                                ],
                              ),
                              const SizedBox(height: 6),
                              Row(
                                children: [
                                  HsrpNumberPlate(regNumber: b.vehicle.regNumber),
                                  const SizedBox(width: 8),
                                  Expanded(child: Text('${b.vehicle.make} ${b.vehicle.model}')),
                                  if (b.isPaid) ...[
                                    const StatusBadge(text: 'PAID', color: NandhiColors.emeraldGreen),
                                    const SizedBox(width: 6),
                                  ],
                                  Text('₹${b.totalAmount}', style: const TextStyle(fontWeight: FontWeight.w900)),
                                ],
                              ),
                              const SizedBox(height: 4),
                              Text('${b.scheduledDate} • ${b.scheduledTimeSlot}',
                                  style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant)),
                              const SizedBox(height: 8),
                              Row(
                                children: [
                                  Expanded(
                                    child: OutlinedButton.icon(
                                      onPressed: () {
                                        final jc = linkedJc ?? repo.ensureJobCardForBooking(b);
                                        Navigator.of(context).push(
                                          MaterialPageRoute(
                                            builder: (_) => JobCardDetailScreen(
                                              workshopId: widget.workshopId,
                                              jobCardId: jc.id,
                                            ),
                                          ),
                                        );
                                      },
                                      icon: const Icon(Icons.assignment_outlined, size: 15),
                                      label: Text(
                                        linkedJc != null ? 'Job Card (${linkedJc.jobCardNumber})' : '+ Open Job Card',
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700),
                                      ),
                                    ),
                                  ),
                                  const SizedBox(width: 8),
                                  Expanded(
                                    child: ElevatedButton.icon(
                                      style: ElevatedButton.styleFrom(
                                        backgroundColor: const Color(0xFF25D366),
                                        foregroundColor: Colors.white,
                                        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 8),
                                      ),
                                      onPressed: () async {
                                        final payload = JobCardPdfGenerator.buildPayload(b, linkedJc);
                                        await JobCardPdfGenerator.shareJobCardPdfViaWhatsApp(
                                          booking: b,
                                          workshop: ws,
                                          jobCard: linkedJc,
                                          payload: payload,
                                          whatsappMessageText:
                                              'NandhiApp Job Card #${payload.jobCardNumber} for ${b.vehicle.make} ${b.vehicle.model} (${b.vehicle.regNumber}) at ${b.workshopName}. Total: ₹${b.totalAmount}.',
                                        );
                                      },
                                      icon: const Icon(Icons.picture_as_pdf, size: 15),
                                      label: const Text('PDF + WA', style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w800)),
                                    ),
                                  ),
                                ],
                              ),
                              if (invoiceReady) ...[
                                const SizedBox(height: 8),
                                Container(
                                  width: double.infinity,
                                  padding: const EdgeInsets.all(10),
                                  decoration: BoxDecoration(
                                    color: const Color(0xFFECFDF5),
                                    borderRadius: BorderRadius.circular(10),
                                    border: Border.all(color: NandhiColors.emeraldGreen.withOpacity(0.5)),
                                  ),
                                  child: Column(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      const Row(
                                        children: [
                                          Icon(Icons.verified, size: 15, color: NandhiColors.emeraldGreen),
                                          SizedBox(width: 6),
                                          Expanded(
                                            child: Text(
                                              'Service & Payment Completed • Invoice PDF Ready',
                                              style: TextStyle(
                                                fontSize: 11,
                                                fontWeight: FontWeight.w800,
                                                color: NandhiColors.emeraldGreen,
                                              ),
                                            ),
                                          ),
                                        ],
                                      ),
                                      const SizedBox(height: 8),
                                      Row(
                                        children: [
                                          Expanded(
                                            child: OutlinedButton.icon(
                                              onPressed: () => showBookingInvoiceDialog(
                                                context,
                                                b,
                                                workshop: ws,
                                                jobCard: linkedJc,
                                              ),
                                              icon: const Icon(Icons.receipt_long, size: 15),
                                              label: const Text('Tax Invoice', style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700)),
                                            ),
                                          ),
                                          const SizedBox(width: 8),
                                          Expanded(
                                            child: ElevatedButton.icon(
                                              style: ElevatedButton.styleFrom(
                                                backgroundColor: const Color(0xFF25D366),
                                                foregroundColor: Colors.white,
                                                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 8),
                                              ),
                                              onPressed: () async {
                                                await BookingInvoicePdfGenerator.shareBookingInvoicePdfViaWhatsApp(
                                                  booking: b,
                                                  workshop: ws,
                                                  jobCard: linkedJc,
                                                );
                                              },
                                              icon: const Icon(Icons.picture_as_pdf, size: 15),
                                              label: const Text('Invoice PDF + WA', style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w800)),
                                            ),
                                          ),
                                        ],
                                      ),
                                    ],
                                  ),
                                ),
                              ],
                              if (b.status == BookingStatus.accepted && !jcVerified)
                                const Padding(
                                  padding: EdgeInsets.only(top: 6),
                                  child: StatusBadge(
                                    text: 'Job Card verification required before Vehicle Received',
                                    color: NandhiColors.accentOrange,
                                  ),
                                ),
                              if (nextStatus != null) ...[
                                const SizedBox(height: 10),
                                Row(
                                  children: [
                                    OutlinedButton(
                                      style: OutlinedButton.styleFrom(foregroundColor: NandhiColors.errorRed),
                                      onPressed: () => _showCancelDialog(appVm, b),
                                      child: const Text('Cancel'),
                                    ),
                                    const SizedBox(width: 8),
                                    Expanded(
                                      child: ElevatedButton(
                                        onPressed: () {
                                          final err = repo.advanceBookingStatus(b.id, nextStatus);
                                          if (err != null) {
                                            ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(err)));
                                            Navigator.of(context).push(
                                              MaterialPageRoute(
                                                builder: (_) => BookingDetailScreen(bookingId: b.id, isWorkshopStaff: true),
                                              ),
                                            );
                                          }
                                        },
                                        child: Text('Next: ${nextStatus.display}'),
                                      ),
                                    ),
                                  ],
                                ),
                              ],
                            ],
                          ),
                        ),
                      ),
                      );
                    }),
                  ],
                ),
        ),
      ],
    );
  }
}
