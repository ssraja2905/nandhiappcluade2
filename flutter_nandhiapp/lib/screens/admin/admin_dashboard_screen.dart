import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../viewmodels/app_viewmodel.dart';
import '../../viewmodels/auth_viewmodel.dart';
import '../../widgets/brand_widgets.dart';
import '../customer/booking_detail_screen.dart';
import 'admin_shop_tabs.dart';
import 'admin_workshops_tab.dart';

/// Admin dashboard with category tabs, sub-tabs, platform KPIs, and cloud sync controls.
class AdminDashboardScreen extends StatefulWidget {
  const AdminDashboardScreen({super.key});

  @override
  State<AdminDashboardScreen> createState() => _AdminDashboardScreenState();
}

class _AdminDashboardScreenState extends State<AdminDashboardScreen> {
  String _approvalFilter = 'Pending';
  String _settlementFilter = 'Pending';

  Future<void> _showRejectReasonDialog(
    BuildContext context, {
    required String title,
    required ValueChanged<String> onConfirm,
  }) async {
    final ctrl = TextEditingController();
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
        title: Text(title),
        content: TextField(
          controller: ctrl,
          maxLines: 2,
          decoration: const InputDecoration(labelText: 'Rejection / Admin Remarks *'),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            style: ElevatedButton.styleFrom(backgroundColor: NandhiColors.errorRed, foregroundColor: Colors.white),
            onPressed: () {
              onConfirm(ctrl.text.trim().isEmpty ? 'Declined by Admin' : ctrl.text.trim());
              Navigator.pop(ctx);
            },
            child: const Text('Confirm Reject'),
          ),
        ],
      ),
    );
    ctrl.dispose();
  }

  Future<void> _showCreateSubAdminDialog(BuildContext context, AuthViewModel authVm) async {
    final nameCtrl = TextEditingController();
    final emailCtrl = TextEditingController();
    final phoneCtrl = TextEditingController();
    final pwCtrl = TextEditingController();
    String? err;
    bool submitting = false;
    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => AlertDialog(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
          title: const Text('Create Admin Account', style: TextStyle(fontWeight: FontWeight.w800)),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(
                  controller: nameCtrl,
                  decoration: const InputDecoration(labelText: 'Admin Name *'),
                ),
                const SizedBox(height: 8),
                TextField(
                  controller: emailCtrl,
                  keyboardType: TextInputType.emailAddress,
                  decoration: const InputDecoration(labelText: 'Admin Email *'),
                ),
                const SizedBox(height: 8),
                TextField(
                  controller: phoneCtrl,
                  keyboardType: TextInputType.phone,
                  decoration: const InputDecoration(labelText: 'Phone Number (Optional)'),
                ),
                const SizedBox(height: 8),
                TextField(
                  controller: pwCtrl,
                  obscureText: true,
                  decoration: const InputDecoration(labelText: 'Password (min 6 chars) *'),
                ),
                if (err != null) ...[
                  const SizedBox(height: 8),
                  Text(err!, style: const TextStyle(color: NandhiColors.errorRed, fontSize: 12)),
                ],
              ],
            ),
          ),
          actions: [
            TextButton(
              onPressed: submitting ? null : () => Navigator.pop(ctx),
              child: const Text('Cancel'),
            ),
            ElevatedButton(
              onPressed: submitting
                  ? null
                  : () async {
                      final name = nameCtrl.text.trim();
                      final email = emailCtrl.text.trim();
                      final phone = phoneCtrl.text.trim();
                      final pw = pwCtrl.text.trim();
                      if (name.isEmpty || !email.contains('@') || pw.length < 6) {
                        setS(() => err = 'Enter valid name, email, and 6+ char password.');
                        return;
                      }
                      setS(() {
                        submitting = true;
                        err = null;
                      });
                      final res = await authVm.createAdminAccountAsync(
                        name: name,
                        email: email,
                        password: pw,
                        phone: phone,
                      );
                      if (!ctx.mounted) return;
                      if (res.ok) {
                        Navigator.pop(ctx);
                        if (context.mounted) {
                          ScaffoldMessenger.of(context).showSnackBar(
                            SnackBar(content: Text(res.message)),
                          );
                        }
                      } else {
                        setS(() {
                          submitting = false;
                          err = res.message;
                        });
                      }
                    },
              child: submitting
                  ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2))
                  : const Text('Create Admin'),
            ),
          ],
        ),
      ),
    );
    nameCtrl.dispose();
    emailCtrl.dispose();
    phoneCtrl.dispose();
    pwCtrl.dispose();
  }

  Future<void> _showConfirmSettlementDialog(
    BuildContext context,
    NandhiRepository repo,
    SettlementWithdrawal sw,
  ) async {
    final refCtrl = TextEditingController(text: 'UTR${DateTime.now().millisecondsSinceEpoch}');
    final noteCtrl = TextEditingController();
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
        title: Text('Confirm ₹${sw.amount} Payout'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text('${sw.workshopName} • ${sw.bankName} (${sw.accountNumberMasked})'),
            const SizedBox(height: 10),
            TextField(controller: refCtrl, decoration: const InputDecoration(labelText: 'Bank UTR / Transaction Ref *')),
            const SizedBox(height: 8),
            TextField(controller: noteCtrl, decoration: const InputDecoration(labelText: 'Admin Note (Optional)')),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            style: ElevatedButton.styleFrom(backgroundColor: NandhiColors.emeraldGreen, foregroundColor: Colors.white),
            onPressed: () {
              if (refCtrl.text.trim().isEmpty) return;
              repo.confirmSettlementWithdrawal(sw.id, txnRef: refCtrl.text.trim(), adminNote: noteCtrl.text.trim());
              Navigator.pop(ctx);
            },
            child: const Text('Confirm Settled'),
          ),
        ],
      ),
    );
    refCtrl.dispose();
    noteCtrl.dispose();
  }

  Future<void> _showBroadcastDialog(BuildContext context, NandhiRepository repo) async {
    final titleCtrl = TextEditingController();
    final msgCtrl = TextEditingController();
    final promoCtrl = TextEditingController();
    var audience = BroadcastAudience.allUsers;
    var cat = BroadcastCategory.specialOffer;

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDialogState) => AlertDialog(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
          title: const Text('Dispatch Broadcast Alert'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(controller: titleCtrl, decoration: const InputDecoration(labelText: 'Headline *')),
                const SizedBox(height: 8),
                TextField(controller: msgCtrl, maxLines: 3, decoration: const InputDecoration(labelText: 'Message *')),
                const SizedBox(height: 8),
                DropdownButtonFormField<BroadcastAudience>(
                  value: audience,
                  decoration: const InputDecoration(labelText: 'Audience'),
                  items: BroadcastAudience.values.map((a) => DropdownMenuItem(value: a, child: Text(a.display))).toList(),
                  onChanged: (v) => setDialogState(() => audience = v!),
                ),
                const SizedBox(height: 8),
                DropdownButtonFormField<BroadcastCategory>(
                  value: cat,
                  decoration: const InputDecoration(labelText: 'Category'),
                  items: BroadcastCategory.values.map((c) => DropdownMenuItem(value: c, child: Text(c.display))).toList(),
                  onChanged: (v) => setDialogState(() => cat = v!),
                ),
                const SizedBox(height: 8),
                TextField(controller: promoCtrl, decoration: const InputDecoration(labelText: 'Promo Code (Optional)')),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (titleCtrl.text.trim().isEmpty || msgCtrl.text.trim().isEmpty) return;
                repo.sendBroadcast(
                  title: titleCtrl.text.trim(),
                  message: msgCtrl.text.trim(),
                  audience: audience,
                  category: cat,
                  promoCode: promoCtrl.text,
                );
                Navigator.pop(ctx);
              },
              child: const Text('Send Broadcast'),
            ),
          ],
        ),
      ),
    );
    titleCtrl.dispose();
    msgCtrl.dispose();
    promoCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final appVm = context.watch<AppViewModel>();
    final authVm = context.watch<AuthViewModel>();
    final repo = context.watch<NandhiRepository>();
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final cs = Theme.of(context).colorScheme;

    final pendingApprovalsCount =
        repo.approvalRequests.where((r) => r.status == ApprovalStatus.pending).length +
        repo.workshopRegistrations.where((r) => r.status == ApprovalStatus.pending).length;
    final pendingShopOrdersCount = repo.shopOrders
        .where((o) => o.status != ShopOrderStatus.delivered && o.status != ShopOrderStatus.cancelled)
        .length;
    final pendingSettlementsCount = repo.settlementWithdrawals
        .where((s) => s.status == SettlementWithdrawalStatus.pendingConfirmation)
        .length;

    final mainTab = appVm.adminMainTab;
    final subTab = switch (mainTab) {
      0 => appVm.adminOpsSubTab,
      1 => appVm.adminShopSubTab,
      2 => appVm.adminFinanceSubTab,
      _ => appVm.adminGovSubTab,
    };

    // Sub-tab labels per primary category
    final subLabels = switch (mainTab) {
      0 => const ['Approvals', 'Workshops', 'Bookings'],
      1 => const ['Shop Products', 'Catalog & Banners', 'Shop Orders'],
      2 => const ['Settlements', 'Platform KPIs'],
      _ => const ['Broadcasts', 'Audit Logs', 'Master Profile'],
    };

    final activeSub = subTab.clamp(0, subLabels.length - 1);

    final totalBookingGmv = repo.bookings
        .where((b) => b.status != BookingStatus.cancelled)
        .fold<int>(0, (s, b) => s + b.totalAmount);
    final totalShopGmv = repo.shopOrders
        .where((o) => o.status != ShopOrderStatus.cancelled)
        .fold<double>(0.0, (s, o) => s + o.totalAmount)
        .round();

    Widget buildPlatformKpisGrid() {
      return GridView.count(
        crossAxisCount: 2,
        shrinkWrap: true,
        physics: const NeverScrollableScrollPhysics(),
        crossAxisSpacing: 10,
        mainAxisSpacing: 10,
        childAspectRatio: 1.55,
        children: [
          _AdminKpiTile(
            label: 'Platform GMV',
            value: '₹${totalBookingGmv + totalShopGmv}',
            sub: 'Bookings ₹$totalBookingGmv • Shop ₹$totalShopGmv',
            icon: Icons.trending_up_rounded,
            color: NandhiColors.emeraldGreen,
          ),
          _AdminKpiTile(
            label: 'Active Workshops',
            value: '${repo.workshops.where((w) => w.isActive).length} / ${repo.workshops.length}',
            sub: '${repo.workshopBays.length} Bays • ${repo.workshopEmployees.length} Staff',
            icon: Icons.car_repair_rounded,
            color: NandhiColors.primaryBlue,
          ),
          _AdminKpiTile(
            label: 'Pending Approvals',
            value: '$pendingApprovalsCount',
            sub: '$pendingSettlementsCount Payouts pending',
            icon: Icons.fact_check_rounded,
            color: NandhiColors.nandhiRed,
          ),
          _AdminKpiTile(
            label: 'Cloud ERP Records',
            value: '${repo.jobCards.length + repo.inventoryItems.length + repo.workshopCustomers.length}',
            sub: '${repo.jobCards.length} Jobs • ${repo.inventoryItems.length} Spares',
            icon: Icons.cloud_done_rounded,
            color: const Color(0xFF7E22CE),
          ),
        ],
      );
    }

    Widget bodyContent() {
      if (mainTab == 0) {
        if (activeSub == 0) {
          final filtered = repo.approvalRequests.where((r) {
            if (_approvalFilter == 'Pending') return r.status == ApprovalStatus.pending;
            if (_approvalFilter == 'Approved') return r.status == ApprovalStatus.approved;
            if (_approvalFilter == 'Rejected') return r.status == ApprovalStatus.rejected;
            return true;
          }).toList();

          final filteredWorkshopRegs = repo.workshopRegistrations.where((r) {
            if (_approvalFilter == 'Pending') return r.status == ApprovalStatus.pending;
            if (_approvalFilter == 'Approved') return r.status == ApprovalStatus.approved;
            if (_approvalFilter == 'Rejected') return r.status == ApprovalStatus.rejected;
            return true;
          }).toList();

          return RefreshIndicator(
            color: const Color(0xFF7E22CE),
            onRefresh: () => repo.syncAllFromCloud(),
            child: ListView(
              padding: const EdgeInsets.fromLTRB(16, 10, 16, 28),
              children: [
                buildPlatformKpisGrid(),
                const SizedBox(height: 16),
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        'Approval Queue ($pendingApprovalsCount Pending)',
                        style: const TextStyle(fontFamily: 'Sora', fontWeight: FontWeight.w800, fontSize: 15),
                      ),
                    ),
                    IconButton(
                      tooltip: 'Refresh from Cloud Firestore',
                      icon: const Icon(Icons.refresh_rounded, color: NandhiColors.nandhiRed),
                      onPressed: () => repo.syncAllFromCloud(),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: Row(
                    children: ['Pending', 'Approved', 'Rejected', 'All'].map((f) {
                      return Padding(
                        padding: const EdgeInsets.only(right: 8),
                        child: FilterChip(
                          label: Text(f),
                          selected: _approvalFilter == f,
                          onSelected: (_) => setState(() => _approvalFilter = f),
                        ),
                      );
                    }).toList(),
                  ),
                ),
                const SizedBox(height: 10),
                if (filteredWorkshopRegs.isNotEmpty) ...[
                  Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: Text(
                      'New Workshop Account Verifications (${filteredWorkshopRegs.length})',
                      style: const TextStyle(
                        fontFamily: 'Sora',
                        fontWeight: FontWeight.w800,
                        fontSize: 13.5,
                        color: NandhiColors.nandhiRed,
                      ),
                    ),
                  ),
                  ...filteredWorkshopRegs.map(
                    (reg) => Card(
                      elevation: 0,
                      margin: const EdgeInsets.only(bottom: 10),
                      color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(16),
                        side: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
                      ),
                      child: Padding(
                        padding: const EdgeInsets.all(14),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              mainAxisAlignment: MainAxisAlignment.spaceBetween,
                              children: [
                                Container(
                                  padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                                  decoration: BoxDecoration(
                                    color: NandhiColors.primaryBlue.withValues(alpha: 0.12),
                                    borderRadius: BorderRadius.circular(6),
                                  ),
                                  child: Text(
                                    'Ref: ${reg.referenceNumber}',
                                    style: const TextStyle(
                                      fontSize: 11,
                                      fontWeight: FontWeight.w800,
                                      color: NandhiColors.primaryBlue,
                                    ),
                                  ),
                                ),
                                StatusBadge(
                                  text: reg.status == ApprovalStatus.pending
                                      ? 'UNDER VERIFICATION'
                                      : reg.status.display,
                                  color: reg.status == ApprovalStatus.approved
                                      ? NandhiColors.emeraldGreen
                                      : (reg.status == ApprovalStatus.rejected
                                          ? NandhiColors.errorRed
                                          : NandhiColors.accentOrange),
                                ),
                              ],
                            ),
                            const SizedBox(height: 8),
                            Text(reg.workshopName, style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
                            const SizedBox(height: 2),
                            Text('Owner: ${reg.ownerName}', style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 12.5)),
                            Text(
                              'Email: ${reg.email} • Phone: ${reg.phone}',
                              style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant),
                            ),
                            if (reg.address.isNotEmpty || reg.city.isNotEmpty)
                              Text(
                                'Location: ${[reg.address, reg.city, reg.state].where((s) => s.isNotEmpty).join(", ")}',
                                style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant),
                              ),
                            if (reg.gstNumber.isNotEmpty)
                              Text('GSTIN: ${reg.gstNumber}', style: TextStyle(fontSize: 11.5, color: cs.onSurfaceVariant)),
                            const SizedBox(height: 2),
                            Text(
                              'Owner Mail: ${reg.emailNotificationStatus}',
                              style: TextStyle(fontSize: 11, color: cs.onSurfaceVariant),
                            ),
                            if (reg.rejectionReason != null && reg.rejectionReason!.isNotEmpty) ...[
                              const SizedBox(height: 6),
                              Text(
                                'Rejection Reason: ${reg.rejectionReason}',
                                style: const TextStyle(fontSize: 12, color: NandhiColors.errorRed, fontWeight: FontWeight.w600),
                              ),
                            ],
                            if (reg.status == ApprovalStatus.pending) ...[
                              const SizedBox(height: 10),
                              Row(
                                children: [
                                  Expanded(
                                    child: OutlinedButton(
                                      style: OutlinedButton.styleFrom(
                                        foregroundColor: NandhiColors.errorRed,
                                        side: const BorderSide(color: NandhiColors.errorRed),
                                      ),
                                      onPressed: () => _showRejectReasonDialog(
                                        context,
                                        title: 'Reject ${reg.workshopName}',
                                        onConfirm: (reason) async {
                                          final err = await repo.rejectWorkshopRegistration(reg.referenceNumber, reason);
                                          if (context.mounted) {
                                            ScaffoldMessenger.of(context).showSnackBar(
                                              SnackBar(
                                                content: Text(err ?? 'Workshop registration ${reg.referenceNumber} rejected.'),
                                              ),
                                            );
                                          }
                                        },
                                      ),
                                      child: const Text('Reject'),
                                    ),
                                  ),
                                  const SizedBox(width: 10),
                                  Expanded(
                                    child: ElevatedButton(
                                      style: ElevatedButton.styleFrom(
                                        backgroundColor: NandhiColors.emeraldGreen,
                                        foregroundColor: Colors.white,
                                      ),
                                      onPressed: () async {
                                        final err = await repo.approveWorkshopRegistration(reg.referenceNumber);
                                        if (context.mounted) {
                                          ScaffoldMessenger.of(context).showSnackBar(
                                            SnackBar(
                                              content: Text(err ?? 'Workshop ${reg.workshopName} verified & published live!'),
                                            ),
                                          );
                                        }
                                      },
                                      child: const Text('Verify & Go Live'),
                                    ),
                                  ),
                                ],
                              ),
                            ],
                          ],
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(height: 6),
                ],
                if (filtered.isEmpty && filteredWorkshopRegs.isEmpty)
                  const Padding(
                    padding: EdgeInsets.symmetric(vertical: 28),
                    child: Center(child: Text('No approval requests in this status.')),
                  )
                else
                  ...filtered.map(
                    (req) => Card(
                      elevation: 0,
                      margin: const EdgeInsets.only(bottom: 10),
                      color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(16),
                        side: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
                      ),
                      child: Padding(
                        padding: const EdgeInsets.all(14),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              children: [
                                Expanded(child: Text(req.title, style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14))),
                                StatusBadge(
                                  text: req.status.display,
                                  color: req.status == ApprovalStatus.approved
                                      ? NandhiColors.emeraldGreen
                                      : (req.status == ApprovalStatus.rejected
                                          ? NandhiColors.errorRed
                                          : NandhiColors.accentOrange),
                                ),
                              ],
                            ),
                            const SizedBox(height: 3),
                            Text('${req.workshopName} • ${req.requestType.display}',
                                style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant)),
                            if (req.previousValue != null)
                              Text('Previous: ${req.previousValue}',
                                  style: TextStyle(fontSize: 11.5, color: cs.onSurfaceVariant)),
                            const SizedBox(height: 4),
                            Text('Proposed: ${req.proposedValue}',
                                style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 12.5)),
                            if (req.status == ApprovalStatus.pending) ...[
                              const SizedBox(height: 10),
                              Row(
                                children: [
                                  OutlinedButton(
                                    style: OutlinedButton.styleFrom(
                                      foregroundColor: NandhiColors.errorRed,
                                      side: const BorderSide(color: NandhiColors.errorRed),
                                    ),
                                    onPressed: () => _showRejectReasonDialog(
                                      context,
                                      title: 'Reject ${req.title}',
                                      onConfirm: (reason) => repo.rejectApprovalRequest(req.id, reason),
                                    ),
                                    child: const Text('Reject'),
                                  ),
                                  const SizedBox(width: 8),
                                  Expanded(
                                    child: ElevatedButton(
                                      style: ElevatedButton.styleFrom(
                                        backgroundColor: NandhiColors.emeraldGreen,
                                        foregroundColor: Colors.white,
                                      ),
                                      onPressed: () => repo.approveApprovalRequest(req.id),
                                      child: const Text('Approve & Go Live', style: TextStyle(fontWeight: FontWeight.w800)),
                                    ),
                                  ),
                                ],
                              ),
                            ],
                          ],
                        ),
                      ),
                    ),
                  ),
              ],
            ),
          );
        } else if (activeSub == 1) {
          return const AdminWorkshopsTab();
        } else {
          return RefreshIndicator(
            color: const Color(0xFF7E22CE),
            onRefresh: () => repo.syncAllFromCloud(),
            child: ListView.builder(
              padding: const EdgeInsets.fromLTRB(16, 10, 16, 28),
              itemCount: repo.bookings.length,
              itemBuilder: (_, i) {
                final b = repo.bookings[i];
                return Card(
                  elevation: 0,
                  margin: const EdgeInsets.only(bottom: 10),
                  color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(15),
                    side: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
                  ),
                  child: ListTile(
                    onTap: () => Navigator.of(context).push(
                      MaterialPageRoute(builder: (_) => BookingDetailScreen(bookingId: b.id, isWorkshopStaff: true)),
                    ),
                    title: Text('#${b.bookingNumber} • ${b.workshopName}', style: const TextStyle(fontWeight: FontWeight.w800)),
                    subtitle: Text('${b.customerName} • ${b.vehicle.regNumber} • ₹${b.totalAmount}'),
                    trailing: StatusBadge(text: b.status.display, color: NandhiColors.primaryBlue),
                  ),
                );
              },
            ),
          );
        }
      } else if (mainTab == 1) {
        if (activeSub == 0) return const AdminShopProductsTab();
        if (activeSub == 1) return const AdminShopCatalogBannersTab();
        return const AdminShopOrdersTab();
      } else if (mainTab == 2) {
        if (activeSub == 0) {
          final filteredSettlements = repo.settlementWithdrawals.where((s) {
            if (_settlementFilter == 'Pending') return s.status == SettlementWithdrawalStatus.pendingConfirmation;
            if (_settlementFilter == 'Confirmed') return s.status == SettlementWithdrawalStatus.confirmed;
            if (_settlementFilter == 'Rejected') return s.status == SettlementWithdrawalStatus.rejected;
            return true;
          }).toList();

          return RefreshIndicator(
            color: const Color(0xFF7E22CE),
            onRefresh: () => repo.syncAllFromCloud(),
            child: ListView(
              padding: const EdgeInsets.fromLTRB(16, 10, 16, 28),
              children: [
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: Row(
                    children: ['Pending', 'Confirmed', 'Rejected', 'All'].map((f) {
                      return Padding(
                        padding: const EdgeInsets.only(right: 8),
                        child: FilterChip(
                          label: Text(f),
                          selected: _settlementFilter == f,
                          onSelected: (_) => setState(() => _settlementFilter = f),
                        ),
                      );
                    }).toList(),
                  ),
                ),
                const SizedBox(height: 10),
                if (filteredSettlements.isEmpty)
                  const Padding(
                    padding: EdgeInsets.symmetric(vertical: 28),
                    child: Center(child: Text('No settlement payouts in this status.')),
                  )
                else
                  ...filteredSettlements.map(
                    (sw) => Card(
                      elevation: 0,
                      margin: const EdgeInsets.only(bottom: 10),
                      color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(16),
                        side: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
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
                                    '₹${sw.amount} • ${sw.workshopName}',
                                    style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14.5),
                                  ),
                                ),
                                StatusBadge(
                                  text: sw.status.display,
                                  color: sw.status == SettlementWithdrawalStatus.confirmed
                                      ? NandhiColors.emeraldGreen
                                      : (sw.status == SettlementWithdrawalStatus.rejected
                                          ? NandhiColors.errorRed
                                          : NandhiColors.accentOrange),
                                ),
                              ],
                            ),
                            const SizedBox(height: 4),
                            Text('${sw.bankName} • ${sw.accountNumberMasked} • ${sw.createdAt}',
                                style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant)),
                            if (sw.status == SettlementWithdrawalStatus.pendingConfirmation) ...[
                              const SizedBox(height: 10),
                              Row(
                                children: [
                                  OutlinedButton(
                                    style: OutlinedButton.styleFrom(
                                      foregroundColor: NandhiColors.errorRed,
                                      side: const BorderSide(color: NandhiColors.errorRed),
                                    ),
                                    onPressed: () => _showRejectReasonDialog(
                                      context,
                                      title: 'Reject Payout',
                                      onConfirm: (reason) => repo.rejectSettlementWithdrawal(sw.id, reason),
                                    ),
                                    child: const Text('Reject'),
                                  ),
                                  const SizedBox(width: 8),
                                  Expanded(
                                    child: ElevatedButton(
                                      style: ElevatedButton.styleFrom(
                                        backgroundColor: NandhiColors.emeraldGreen,
                                        foregroundColor: Colors.white,
                                      ),
                                      onPressed: () => _showConfirmSettlementDialog(context, repo, sw),
                                      child: const Text('Confirm Transfer', style: TextStyle(fontWeight: FontWeight.w800)),
                                    ),
                                  ),
                                ],
                              ),
                            ],
                          ],
                        ),
                      ),
                    ),
                  ),
              ],
            ),
          );
        } else {
          // Dedicated Platform KPIs & Live Cloud Database Health View
          return RefreshIndicator(
            color: const Color(0xFF7E22CE),
            onRefresh: () => repo.syncAllFromCloud(),
            child: ListView(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
              children: [
                buildPlatformKpisGrid(),
                const SizedBox(height: 16),
                Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                    borderRadius: BorderRadius.circular(18),
                    border: Border.all(color: const Color(0xFF7E22CE).withOpacity(0.35)),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          const Icon(Icons.cloud_done_rounded, color: NandhiColors.emeraldGreen),
                          const SizedBox(width: 8),
                          Expanded(
                            child: Text(
                              'Universal Cloud Database (${repo.cloudProjectId})',
                              style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14.5),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 8),
                      Text(
                        'Last synced: ${repo.cloudLastSyncedLabel} • Queued writes: ${repo.cloudPendingWrites}',
                        style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant),
                      ),
                      const Divider(height: 20),
                      _CloudStatRow('Workshops & Vehicles', '${repo.workshops.length} Workshops • ${repo.vehicles.length} Vehicles'),
                      _CloudStatRow('Bookings & Shop Orders', '${repo.bookings.length} Bookings • ${repo.shopOrders.length} Orders'),
                      _CloudStatRow('CRM Database', '${repo.workshopCustomers.length} Customers • ${repo.customerLeads.length} Leads • ${repo.reminderLeads.length} Reminders'),
                      _CloudStatRow('ERP Floor & Inventory', '${repo.workshopBays.length} Bays • ${repo.jobCards.length} Job Cards • ${repo.inventoryItems.length} Spares • ${repo.purchaseOrders.length} POs'),
                      _CloudStatRow('Expenses & HRMS', '${repo.workshopExpenses.length} Expenses • ${repo.workshopEmployees.length} Staff • ${repo.attendanceRecords.length} Attendance • ${repo.leaveApplications.length} Leaves'),
                      _CloudStatRow('Shop Catalog', '${repo.products.length} Products • ${repo.productCategories.length} Categories • ${repo.shopBanners.length} Banners'),
                      const SizedBox(height: 12),
                      Row(
                        children: [
                          Expanded(
                            child: OutlinedButton.icon(
                              onPressed: () async {
                                await repo.syncAllFromCloud();
                                if (!context.mounted) return;
                                ScaffoldMessenger.of(context).showSnackBar(
                                  const SnackBar(content: Text('Pulled latest records from Cloud Firestore')),
                                );
                              },
                              icon: const Icon(Icons.cloud_download_outlined, size: 18),
                              label: const Text('Pull Cloud'),
                            ),
                          ),
                          const SizedBox(width: 10),
                          Expanded(
                            child: ElevatedButton.icon(
                              style: ElevatedButton.styleFrom(backgroundColor: const Color(0xFF7E22CE), foregroundColor: Colors.white),
                              onPressed: () async {
                                await repo.pushAllLocalToCloud();
                                if (!context.mounted) return;
                                ScaffoldMessenger.of(context).showSnackBar(
                                  const SnackBar(content: Text('All local databases pushed to Cloud Firestore')),
                                );
                              },
                              icon: const Icon(Icons.cloud_upload_outlined, size: 18),
                              label: const Text('Push All Cloud'),
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
          );
        }
      } else {
        if (activeSub == 0) {
          return ListView(
            padding: const EdgeInsets.fromLTRB(16, 10, 16, 28),
            children: [
              Align(
                alignment: Alignment.centerRight,
                child: ElevatedButton.icon(
                  style: ElevatedButton.styleFrom(backgroundColor: const Color(0xFF7E22CE), foregroundColor: Colors.white),
                  onPressed: () => _showBroadcastDialog(context, repo),
                  icon: const Icon(Icons.campaign_rounded, size: 18),
                  label: const Text('New Broadcast'),
                ),
              ),
              const SizedBox(height: 10),
              ...repo.broadcasts.map(
                (b) => Card(
                  elevation: 0,
                  margin: const EdgeInsets.only(bottom: 10),
                  color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(15),
                    side: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
                  ),
                  child: ListTile(
                    title: Text(b.title, style: const TextStyle(fontWeight: FontWeight.w800)),
                    subtitle: Text('${b.message}\n${b.targetAudience.display} • ${b.timestamp}'),
                    isThreeLine: true,
                    trailing: StatusBadge(text: b.category.display, color: const Color(0xFF7E22CE)),
                  ),
                ),
              ),
            ],
          );
        } else if (activeSub == 1) {
          return ListView.builder(
            padding: const EdgeInsets.fromLTRB(16, 10, 16, 28),
            itemCount: repo.auditLogs.length,
            itemBuilder: (_, i) {
              final log = repo.auditLogs[i];
              return Card(
                elevation: 0,
                margin: const EdgeInsets.only(bottom: 8),
                color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(14),
                  side: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
                ),
                child: ListTile(
                  leading: const Icon(Icons.history_rounded, color: Color(0xFF7E22CE)),
                  title: Text(log.entityName, style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 13.5)),
                  subtitle: Text('${log.description}\n${log.actorName} • ${log.timestamp}', style: const TextStyle(fontSize: 12)),
                  isThreeLine: true,
                ),
              );
            },
          );
        } else {
          return ListView(
            padding: const EdgeInsets.all(16),
            children: [
              Card(
                elevation: 0,
                color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(18),
                  side: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
                ),
                child: Padding(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      NandhiLogoBadge(isDarkBackground: isDark, compact: false),
                      const Divider(height: 20),
                      Text(
                        authVm.currentUser?.name ?? 'Kenvira Platform Master',
                        style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w800),
                      ),
                      if ((authVm.currentUser?.email ?? '').isNotEmpty)
                        Text(authVm.currentUser!.email),
                      if ((authVm.currentUser?.phone ?? '').isNotEmpty)
                        Padding(
                          padding: const EdgeInsets.only(top: 2),
                          child: Text(
                            authVm.currentUser!.phone,
                            style: TextStyle(fontSize: 12.5, color: cs.onSurfaceVariant, fontWeight: FontWeight.w600),
                          ),
                        ),
                      const SizedBox(height: 12),
                      SwitchListTile(
                        contentPadding: EdgeInsets.zero,
                        title: const Text('Dark Mode', style: TextStyle(fontWeight: FontWeight.w700)),
                        value: appVm.isDarkMode,
                        onChanged: (_) => appVm.toggleDarkMode(),
                      ),
                      const SizedBox(height: 8),
                      SizedBox(
                        width: double.infinity,
                        child: OutlinedButton.icon(
                          onPressed: () => showChangePasswordDialog(
                            context,
                            title: 'Change Admin Password',
                            onSubmit: (currentPw, newPw) => authVm.changePasswordAsync(
                              currentPassword: currentPw,
                              newPassword: newPw,
                            ),
                          ),
                          icon: const Icon(Icons.lock_reset_rounded),
                          label: const Text('Change My Admin Password'),
                        ),
                      ),
                      const SizedBox(height: 8),
                      SizedBox(
                        width: double.infinity,
                        child: OutlinedButton.icon(
                          style: OutlinedButton.styleFrom(
                            foregroundColor: NandhiColors.errorRed,
                            side: const BorderSide(color: NandhiColors.errorRed),
                          ),
                          onPressed: authVm.signOut,
                          icon: const Icon(Icons.logout_rounded),
                          label: const Text('Sign Out Admin'),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
              if (authVm.isRootAdmin) ...[
                const SizedBox(height: 12),
                Card(
                  shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
                  child: Padding(
                    padding: const EdgeInsets.all(16),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            const Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    'Admin Access & Sub-Admins',
                                    style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800),
                                  ),
                                  Text(
                                    'Master Owner & Support Controls',
                                    style: TextStyle(fontSize: 11.5, color: NandhiColors.emeraldGreen, fontWeight: FontWeight.w600),
                                  ),
                                ],
                              ),
                            ),
                            IconButton(
                              tooltip: 'Refresh Admins',
                              onPressed: () => authVm.refreshAdminAccountsAsync(),
                              icon: const Icon(Icons.refresh),
                            ),
                            ElevatedButton.icon(
                              onPressed: () => _showCreateSubAdminDialog(context, authVm),
                              icon: const Icon(Icons.person_add_alt_1, size: 17),
                              label: const Text('Add Admin'),
                            ),
                          ],
                        ),
                        const SizedBox(height: 8),
                        if (authVm.adminAccounts.isEmpty)
                          Padding(
                            padding: const EdgeInsets.symmetric(vertical: 8),
                            child: Row(
                              children: [
                                const Expanded(
                                  child: Text(
                                    'Owner accounts (ssraja2905@gmail.com, nandhiapp@gmail.com, support@nandhiapp.com) always have full root admin access.',
                                    style: TextStyle(fontSize: 12),
                                  ),
                                ),
                                TextButton(
                                  onPressed: () => authVm.refreshAdminAccountsAsync(),
                                  child: const Text('Load List'),
                                ),
                              ],
                            ),
                          )
                        else
                          ...authVm.adminAccounts.map((acc) {
                            final uid = acc['uid']?.toString() ?? '';
                            final email = acc['email']?.toString() ?? '';
                            final name = acc['name']?.toString() ?? email;
                            final phone = acc['phone']?.toString() ?? '';
                            final isActive = acc['isActive'] != false;
                            final isRoot = acc['isRootAdmin'] == true || acc['isRootOwner'] == true || AuthViewModel.isRootAdminEmail(email);
                            return Container(
                              margin: const EdgeInsets.only(top: 8),
                              padding: const EdgeInsets.all(10),
                              decoration: BoxDecoration(
                                borderRadius: BorderRadius.circular(12),
                                border: Border.all(color: Theme.of(context).dividerColor),
                              ),
                              child: Row(
                                children: [
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment: CrossAxisAlignment.start,
                                      children: [
                                        Text(
                                          '$name${isRoot ? ' (Owner)' : ''}',
                                          style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5),
                                        ),
                                        Text(
                                          '$email${phone.isNotEmpty ? ' • $phone' : ''}',
                                          style: TextStyle(fontSize: 11.5, color: cs.onSurfaceVariant),
                                        ),
                                      ],
                                    ),
                                  ),
                                  if (isRoot)
                                    const Chip(label: Text('Root Admin', style: TextStyle(fontSize: 11)))
                                  else
                                    Switch(
                                      value: isActive,
                                      onChanged: uid.isEmpty
                                          ? null
                                          : (val) async {
                                              final err = await authVm.toggleAdminAccountStatusAsync(uid, val);
                                              if (context.mounted && err != null) {
                                                ScaffoldMessenger.of(context).showSnackBar(
                                                  SnackBar(content: Text(err)),
                                                );
                                              }
                                            },
                                    ),
                                ],
                              ),
                            );
                          }),
                      ],
                    ),
                  ),
                ),
              ],
            ],
          );
        }
      }
    }

    return HomeBackConfirmWrapper(
      onLogout: authVm.signOut,
      child: Scaffold(
      body: Column(
        children: [
          // Admin dashboard header
          Container(
            decoration: const BoxDecoration(
              gradient: LinearGradient(
                colors: [Color(0xFF581C87), Color(0xFF7E22CE)],
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
              ),
            ),
            child: SafeArea(
              bottom: false,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(14, 10, 10, 12),
                child: Row(
                  children: [
                    Container(
                      width: 40,
                      height: 40,
                      decoration: BoxDecoration(
                        color: Colors.white.withOpacity(0.18),
                        borderRadius: BorderRadius.circular(12),
                        border: Border.all(color: Colors.white.withOpacity(0.35)),
                      ),
                      child: const Icon(Icons.shield_rounded, color: Colors.white, size: 22),
                    ),
                    const SizedBox(width: 10),
                    const Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Kenvira Platform Master',
                            style: TextStyle(
                              fontFamily: 'Sora',
                              color: Colors.white,
                              fontWeight: FontWeight.w800,
                              fontSize: 15.5,
                            ),
                          ),
                          Text(
                            'NandhiApp Admin Oversight',
                            style: TextStyle(color: Color(0xFFE9D5FF), fontSize: 11.5, fontWeight: FontWeight.w500),
                          ),
                        ],
                      ),
                    ),
                    const CloudSyncStatusPill(compact: true),
                    const SizedBox(width: 6),
                    KotlinThemeToggleButton(
                      isDark: isDark,
                      onToggle: () => appVm.toggleDarkMode(),
                    ),
                    IconButton(
                      tooltip: 'Sign Out',
                      onPressed: () => authVm.signOut(),
                      icon: const Icon(Icons.logout_rounded, color: Colors.white, size: 21),
                    ),
                  ],
                ),
              ),
            ),
          ),

          // Primary category tabs with live count badges
          Container(
            color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
            padding: const EdgeInsets.fromLTRB(12, 8, 12, 4),
            child: Row(
              children: [
                _AdminPrimaryTabPill(
                  label: 'Operations',
                  badgeCount: pendingApprovalsCount,
                  selected: mainTab == 0,
                  onTap: () => appVm.setAdminMainTab(0),
                ),
                const SizedBox(width: 6),
                _AdminPrimaryTabPill(
                  label: 'Shop',
                  badgeCount: pendingShopOrdersCount,
                  selected: mainTab == 1,
                  onTap: () => appVm.setAdminMainTab(1),
                ),
                const SizedBox(width: 6),
                _AdminPrimaryTabPill(
                  label: 'Finance',
                  badgeCount: pendingSettlementsCount,
                  selected: mainTab == 2,
                  onTap: () => appVm.setAdminMainTab(2),
                ),
                const SizedBox(width: 6),
                _AdminPrimaryTabPill(
                  label: 'Govern',
                  badgeCount: 0,
                  selected: mainTab == 3,
                  onTap: () => appVm.setAdminMainTab(3),
                ),
              ],
            ),
          ),

          // Contextual Sub-Tab FilterChip Strip
          Container(
            width: double.infinity,
            padding: const EdgeInsets.fromLTRB(14, 4, 14, 8),
            decoration: BoxDecoration(
              color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
              border: Border(
                bottom: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
              ),
            ),
            child: SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Row(
                children: List.generate(subLabels.length, (i) {
                  return Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: ChoiceChip(
                      label: Text(subLabels[i], style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w700)),
                      selected: activeSub == i,
                      selectedColor: const Color(0xFF7E22CE).withOpacity(0.18),
                      onSelected: (_) => appVm.setAdminSubTab(mainTab, i),
                    ),
                  );
                }),
              ),
            ),
          ),

          Expanded(
            child: SwipeTabWrapper(
              currentIndex: mainTab,
              tabCount: 4,
              onIndexChanged: appVm.setAdminMainTab,
              child: bodyContent(),
            ),
          ),
        ],
      ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: mainTab,
        onDestinationSelected: appVm.setAdminMainTab,
        destinations: const [
          NavigationDestination(icon: Icon(Icons.dashboard_outlined), selectedIcon: Icon(Icons.dashboard), label: 'Operations'),
          NavigationDestination(icon: Icon(Icons.storefront_outlined), selectedIcon: Icon(Icons.storefront), label: 'Shop'),
          NavigationDestination(icon: Icon(Icons.account_balance_outlined), selectedIcon: Icon(Icons.account_balance), label: 'Finance'),
          NavigationDestination(icon: Icon(Icons.admin_panel_settings_outlined), selectedIcon: Icon(Icons.admin_panel_settings), label: 'Governance'),
        ],
      ),
    ),
    );
  }
}

class _AdminPrimaryTabPill extends StatelessWidget {
  final String label;
  final int badgeCount;
  final bool selected;
  final VoidCallback onTap;

  const _AdminPrimaryTabPill({
    required this.label,
    required this.badgeCount,
    required this.selected,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Expanded(
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(12),
        child: Container(
          padding: const EdgeInsets.symmetric(vertical: 8, horizontal: 4),
          decoration: BoxDecoration(
            color: selected
                ? const Color(0xFF7E22CE)
                : (isDark ? NandhiColors.darkSurfaceVariant : NandhiColors.canvasCoolGrey100),
            borderRadius: BorderRadius.circular(12),
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Flexible(
                child: Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    fontSize: 11.5,
                    fontWeight: FontWeight.w800,
                    color: selected ? Colors.white : Theme.of(context).colorScheme.onSurfaceVariant,
                  ),
                ),
              ),
              if (badgeCount > 0) ...[
                const SizedBox(width: 4),
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1),
                  decoration: BoxDecoration(
                    color: NandhiColors.nandhiRed,
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Text(
                    '$badgeCount',
                    style: const TextStyle(color: Colors.white, fontSize: 9, fontWeight: FontWeight.w900),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

class _AdminKpiTile extends StatelessWidget {
  final String label;
  final String value;
  final String sub;
  final IconData icon;
  final Color color;

  const _AdminKpiTile({
    required this.label,
    required this.value,
    required this.sub,
    required this.icon,
    required this.color,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: color, size: 19),
          const Spacer(),
          Text(value, style: const TextStyle(fontFamily: 'Sora', fontSize: 18, fontWeight: FontWeight.w900)),
          Text(label, maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700)),
          Text(
            sub,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(fontSize: 10, color: Theme.of(context).colorScheme.onSurfaceVariant),
          ),
        ],
      ),
    );
  }
}

class _CloudStatRow extends StatelessWidget {
  final String label;
  final String value;

  const _CloudStatRow(this.label, this.value);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 130,
            child: Text(label, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 12)),
          ),
          Expanded(
            child: Text(
              value,
              textAlign: TextAlign.right,
              style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
            ),
          ),
        ],
      ),
    );
  }
}
