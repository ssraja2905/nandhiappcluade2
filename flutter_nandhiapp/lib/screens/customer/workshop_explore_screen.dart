import '../../utils/location_rationale.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../utils/platform_bridge.dart';
import '../../viewmodels/app_viewmodel.dart';
import '../../widgets/brand_widgets.dart';
import 'workshop_detail_screen.dart';

class WorkshopExploreScreen extends StatefulWidget {
  final bool initialMapView;
  final VoidCallback? onMapViewConsumed;

  const WorkshopExploreScreen({
    super.key,
    this.initialMapView = false,
    this.onMapViewConsumed,
  });

  @override
  State<WorkshopExploreScreen> createState() => _WorkshopExploreScreenState();
}

class _WorkshopExploreScreenState extends State<WorkshopExploreScreen> {
  final _searchCtrl = TextEditingController();
  bool _mapView = false;
  bool _pickupOnly = false;
  bool _topRatedOnly = false;
  String _sortBy = 'distance'; // distance, rating, price
  bool _locating = false;

  @override
  void initState() {
    super.initState();
    _mapView = widget.initialMapView;
  }

  @override
  void didUpdateWidget(covariant WorkshopExploreScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.initialMapView && !_mapView) {
      setState(() => _mapView = true);
      WidgetsBinding.instance.addPostFrameCallback((_) => widget.onMapViewConsumed?.call());
    }
  }

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<void> _locateMe(NandhiRepository repo) async {
    if (!await LocationRationale.ensureAccepted(context)) return;
    setState(() => _locating = true);
    final res = await PlatformBridge.getCurrentLocation();
    if (!mounted) return;
    setState(() => _locating = false);
    if (res.isSuccess && res.latitude != null && res.longitude != null) {
      repo.setUserGpsLocation(res.latitude!, res.longitude!);
    } else {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('GPS unavailable — showing distance from selected city.')),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final appVm = context.watch<AppViewModel>();
    final catFilter = appVm.exploreCategoryFilter;
    final q = _searchCtrl.text.trim().toLowerCase();

    var list = repo.workshops.where((w) => w.isActive).where((w) {
      if (catFilter != null && !w.categories.contains(catFilter)) return false;
      if (_pickupOnly && !w.isDoorstepAvailable) return false;
      if (_topRatedOnly && w.rating < 4.5) return false;
      if (q.isNotEmpty) {
        final match = w.name.toLowerCase().contains(q) ||
            w.locality.toLowerCase().contains(q) ||
            w.city.toLowerCase().contains(q) ||
            w.services.any((s) => s.name.toLowerCase().contains(q));
        if (!match) return false;
      }
      return true;
    }).toList();

    switch (_sortBy) {
      case 'rating':
        list.sort((a, b) => b.rating.compareTo(a.rating));
        break;
      case 'price':
        list.sort((a, b) => a.startingPrice.compareTo(b.startingPrice));
        break;
      default:
        list.sort((a, b) => a.distanceKm.compareTo(b.distanceKm));
    }

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
          child: Column(
            children: [
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _searchCtrl,
                      onChanged: (_) => setState(() {}),
                      decoration: InputDecoration(
                        hintText: 'Search center, locality or service...',
                        prefixIcon: const Icon(Icons.search),
                        suffixIcon: _searchCtrl.text.isNotEmpty
                            ? IconButton(
                                onPressed: () => setState(() => _searchCtrl.clear()),
                                icon: const Icon(Icons.clear),
                              )
                            : null,
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  SegmentedButton<bool>(
                    segments: const [
                      ButtonSegment(value: false, icon: Icon(Icons.view_list, size: 18), label: Text('List')),
                      ButtonSegment(value: true, icon: Icon(Icons.map, size: 18), label: Text('Map')),
                    ],
                    selected: {_mapView},
                    onSelectionChanged: (s) => setState(() => _mapView = s.first),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: Row(
                  children: [
                    ActionChip(
                      avatar: _locating
                          ? const SizedBox(width: 14, height: 14, child: CircularProgressIndicator(strokeWidth: 2))
                          : const Icon(Icons.my_location, size: 15, color: NandhiColors.primaryBlue),
                      label: Text(repo.hasLiveGps ? 'GPS Active' : 'Detect GPS'),
                      onPressed: () => _locateMe(repo),
                    ),
                    const SizedBox(width: 6),
                    FilterChip(
                      label: const Text('Pickup'),
                      selected: _pickupOnly,
                      onSelected: (v) => setState(() => _pickupOnly = v),
                    ),
                    const SizedBox(width: 6),
                    FilterChip(
                      label: const Text('4.5★+'),
                      selected: _topRatedOnly,
                      onSelected: (v) => setState(() => _topRatedOnly = v),
                    ),
                    const SizedBox(width: 6),
                    PopupMenuButton<String>(
                      initialValue: _sortBy,
                      onSelected: (v) => setState(() => _sortBy = v),
                      itemBuilder: (_) => const [
                        PopupMenuItem(value: 'distance', child: Text('Sort: Nearest First')),
                        PopupMenuItem(value: 'rating', child: Text('Sort: Top Rated')),
                        PopupMenuItem(value: 'price', child: Text('Sort: Lowest Starting Price')),
                      ],
                      child: Chip(
                        avatar: const Icon(Icons.sort, size: 15),
                        label: Text(
                          _sortBy == 'rating'
                              ? 'Top Rated'
                              : (_sortBy == 'price' ? 'Lowest Price' : 'Nearest'),
                        ),
                      ),
                    ),
                    if (catFilter != null) ...[
                      const SizedBox(width: 6),
                      InputChip(
                        label: Text(
                          repo.categories.where((c) => c.id == catFilter).firstOrNull?.name ?? 'Category',
                        ),
                        onDeleted: () => appVm.clearExploreCategoryFilter(),
                      ),
                    ],
                  ],
                ),
              ),
            ],
          ),
        ),
        Expanded(
          child: list.isEmpty
              ? Center(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      const Icon(Icons.location_off_outlined, size: 48, color: NandhiColors.textTertiary),
                      const SizedBox(height: 10),
                      const Text('No workshops match your filters.', style: TextStyle(fontWeight: FontWeight.w700)),
                      const SizedBox(height: 8),
                      TextButton(
                        onPressed: () {
                          _searchCtrl.clear();
                          appVm.clearExploreCategoryFilter();
                          setState(() {
                            _pickupOnly = false;
                            _topRatedOnly = false;
                          });
                        },
                        child: const Text('Reset Filters'),
                      ),
                    ],
                  ),
                )
              : _mapView
                  ? Padding(
                      padding: const EdgeInsets.fromLTRB(16, 4, 16, 16),
                      child: NearbyWorkshopsMapWidget(
                        workshops: list,
                        height: double.infinity,
                        onOpenWorkshop: (ws) => Navigator.of(context).push(
                          MaterialPageRoute(builder: (_) => WorkshopDetailScreen(workshopId: ws.id)),
                        ),
                      ),
                    )
                  : ListView.builder(
                      padding: const EdgeInsets.fromLTRB(16, 4, 16, 24),
                      itemCount: list.length,
                      itemBuilder: (_, i) => ServiceProviderCard(
                        workshop: list[i],
                        onTap: () => Navigator.of(context).push(
                          MaterialPageRoute(builder: (_) => WorkshopDetailScreen(workshopId: list[i].id)),
                        ),
                      ),
                    ),
        ),
      ],
    );
  }
}
