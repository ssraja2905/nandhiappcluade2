import '../../models/models.dart';

/// Firestore collection and subcollection paths.
class FirestoreCollections {
  static const String users = 'users';
  static const String workshops = 'workshops';
  static const String services = 'services';
  static const String workshopServices = 'services';
  static const String products = 'products';
  static const String carts = 'carts';
  static const String shopOrders = 'shopOrders';
  static const String bookings = 'bookings';
  static const String wishlists = 'wishlists';
  static const String vehicles = 'vehicles';
  static const String workshopEmployees = 'workshopEmployees';
  static const String settlementWithdrawals = 'settlementWithdrawals';

  static String userPath(String userId) => '$users/$userId';
  static String workshopPath(String workshopId) => '$workshops/$workshopId';
  static String workshopServicesPath(String workshopId) =>
      '$workshops/$workshopId/$workshopServices';
  static String workshopServicePath(String workshopId, String serviceId) =>
      '$workshops/$workshopId/$workshopServices/$serviceId';
  static String platformServicePath(String serviceId) => '$services/$serviceId';
  static String productPath(String productId) => '$products/$productId';
  static String cartPath(String uid) => '$carts/$uid';
  static String shopOrderPath(String orderId) => '$shopOrders/$orderId';
  static String bookingPath(String bookingId) => '$bookings/$bookingId';
}

/// Normalizes user role, auth provider, and approval status enums to uppercase strings for Firestore.
class FirestoreEnumCodec {
  static String encodeUserRole(UserRole role) {
    switch (role) {
      case UserRole.customer:
        return 'CUSTOMER';
      case UserRole.workshopPartner:
        return 'WORKSHOP_PARTNER';
      case UserRole.admin:
        return 'ADMIN';
    }
  }

  static UserRole decodeUserRole(dynamic raw) {
    final s = (raw ?? '').toString().trim().toUpperCase();
    switch (s) {
      case 'WORKSHOP_PARTNER':
      case 'WORKSHOPPARTNER':
      case 'PARTNER':
        return UserRole.workshopPartner;
      case 'ADMIN':
        return UserRole.admin;
      default:
        return UserRole.customer;
    }
  }

  static String encodeAuthProvider(AuthProvider provider) {
    switch (provider) {
      case AuthProvider.google:
        return 'GOOGLE';
      case AuthProvider.phone:
        return 'PHONE';
      case AuthProvider.apple:
        return 'APPLE';
      case AuthProvider.emailPassword:
        return 'EMAIL_PASSWORD';
    }
  }

  static AuthProvider decodeAuthProvider(dynamic raw) {
    final s = (raw ?? '').toString().trim().toUpperCase();
    switch (s) {
      case 'GOOGLE':
        return AuthProvider.google;
      case 'PHONE':
        return AuthProvider.phone;
      case 'APPLE':
        return AuthProvider.apple;
      default:
        return AuthProvider.emailPassword;
    }
  }

  static String encodeApprovalStatus(ApprovalStatus status) {
    switch (status) {
      case ApprovalStatus.pending:
        return 'PENDING';
      case ApprovalStatus.approved:
        return 'APPROVED';
      case ApprovalStatus.rejected:
        return 'REJECTED';
    }
  }

  static ApprovalStatus decodeApprovalStatus(
    dynamic raw, {
    ApprovalStatus fallback = ApprovalStatus.pending,
  }) {
    final s = (raw ?? '').toString().trim().toUpperCase();
    switch (s) {
      case 'PENDING':
        return ApprovalStatus.pending;
      case 'APPROVED':
        return ApprovalStatus.approved;
      case 'REJECTED':
        return ApprovalStatus.rejected;
      default:
        return fallback;
    }
  }
}

/// Client-side schema validator so invalid payloads fail fast before hitting Firestore.
class FirestoreSchemaValidator {
  static final RegExp _idRegex = RegExp(r'^[a-zA-Z0-9_\-]+$');
  static const Set<String> _validUserRoles = {'CUSTOMER', 'WORKSHOP_PARTNER', 'ADMIN'};
  static const Set<String> _validAuthProviders = {'GOOGLE', 'PHONE', 'APPLE', 'EMAIL_PASSWORD'};
  static const Set<String> _validApprovalStatuses = {'PENDING', 'APPROVED', 'REJECTED'};

  static void requireValidId(String id, {String label = 'Document ID'}) {
    if (id.trim().isEmpty || id.length > 128 || !_idRegex.hasMatch(id)) {
      throw ArgumentError(
        '$label must be 1-128 alphanumeric, underscore, or hyphen characters.',
      );
    }
  }

  static void validateUser(UserDocument doc) {
    final nameLen = doc.name.trim().length;
    if (nameLen < 1 || nameLen > 120) {
      throw ArgumentError('User name must be between 1 and 120 characters.');
    }
    if (doc.email.length > 160) {
      throw ArgumentError('User email must be at most 160 characters.');
    }
    if (doc.phone.length > 24) {
      throw ArgumentError('User phone must be at most 24 characters.');
    }
    if (!_validUserRoles.contains(doc.role)) {
      throw ArgumentError('Invalid user role: ${doc.role}');
    }
    if (!_validAuthProviders.contains(doc.authProvider)) {
      throw ArgumentError('Invalid auth provider: ${doc.authProvider}');
    }
    if (doc.workshopId != null && doc.workshopId!.length > 128) {
      throw ArgumentError('workshopId must be at most 128 characters.');
    }
    if (doc.workshopName != null && doc.workshopName!.length > 120) {
      throw ArgumentError('workshopName must be at most 120 characters.');
    }
    if (doc.profileImage != null && doc.profileImage!.length > 2048) {
      throw ArgumentError('profileImage URL must be at most 2048 characters.');
    }
  }

  static void validateWorkshop(WorkshopDocument doc) {
    final nameLen = doc.name.trim().length;
    if (nameLen < 2 || nameLen > 120) {
      throw ArgumentError('Workshop name must be between 2 and 120 characters.');
    }
    if (doc.ownerName.length > 100) {
      throw ArgumentError('Owner name must be at most 100 characters.');
    }
    if (doc.phone.length > 24) {
      throw ArgumentError('Workshop phone must be at most 24 characters.');
    }
    if (doc.email.length > 160) {
      throw ArgumentError('Workshop email must be at most 160 characters.');
    }
    if (doc.address.length > 300) {
      throw ArgumentError('Workshop address must be at most 300 characters.');
    }
    if (doc.locality.length > 120) {
      throw ArgumentError('Locality must be at most 120 characters.');
    }
    if (doc.city.length > 80) {
      throw ArgumentError('City must be at most 80 characters.');
    }
    if (doc.state.length > 80) {
      throw ArgumentError('State must be at most 80 characters.');
    }
    if (doc.pincode.length > 12) {
      throw ArgumentError('Pincode must be at most 12 characters.');
    }
    if (doc.latitude < -90.0 || doc.latitude > 90.0) {
      throw ArgumentError('Latitude must be within -90..90.');
    }
    if (doc.longitude < -180.0 || doc.longitude > 180.0) {
      throw ArgumentError('Longitude must be within -180..180.');
    }
    if (doc.rating < 0.0 || doc.rating > 5.0) {
      throw ArgumentError('Rating must be within 0..5.');
    }
    if (doc.reviewCount < 0) {
      throw ArgumentError('Review count must be non-negative.');
    }
    if (doc.startingPrice < 0) {
      throw ArgumentError('Starting price must be non-negative.');
    }
    if (doc.about.length > 2000) {
      throw ArgumentError('About description must be at most 2000 characters.');
    }
    if (doc.amenities.length > 30) {
      throw ArgumentError('Amenities cannot exceed 30 entries.');
    }
    if (doc.categories.length > 30) {
      throw ArgumentError('Categories cannot exceed 30 entries.');
    }
    if (doc.workingDays.length > 7) {
      throw ArgumentError('Working days cannot exceed 7 entries.');
    }
    if (doc.availableTimeSlots.length > 32) {
      throw ArgumentError('Available time slots cannot exceed 32 entries.');
    }
    if (doc.disabledTimeSlots.length > 32) {
      throw ArgumentError('Disabled time slots cannot exceed 32 entries.');
    }
    if (doc.holidayDates.length > 60) {
      throw ArgumentError('Holiday dates cannot exceed 60 entries.');
    }
    if (!_validApprovalStatuses.contains(doc.approvalStatus)) {
      throw ArgumentError('Invalid approval status: ${doc.approvalStatus}');
    }
  }

  static void validateWorkshopService(WorkshopServiceDocument doc) {
    final nameLen = doc.name.trim().length;
    if (nameLen < 2 || nameLen > 120) {
      throw ArgumentError('Service name must be between 2 and 120 characters.');
    }
    final catLen = doc.categoryId.trim().length;
    if (catLen < 1 || catLen > 64) {
      throw ArgumentError('Category ID must be between 1 and 64 characters.');
    }
    if (doc.description.length > 1000) {
      throw ArgumentError('Description must be at most 1000 characters.');
    }
    if (doc.durationMinutes < 5 || doc.durationMinutes > 14400) {
      throw ArgumentError('Duration must be between 5 and 14400 minutes.');
    }
    if (doc.standardPrice < 0 || doc.standardPrice > 1000000) {
      throw ArgumentError('Standard price must be between 0 and 1,000,000.');
    }
    if (doc.offerPrice != null &&
        (doc.offerPrice! < 0 || doc.offerPrice! > doc.standardPrice)) {
      throw ArgumentError(
        'Offer price (${doc.offerPrice}) must be non-negative and not exceed standard price (${doc.standardPrice}).',
      );
    }
    if (!_validApprovalStatuses.contains(doc.approvalStatus)) {
      throw ArgumentError('Invalid approval status: ${doc.approvalStatus}');
    }
    if (doc.rejectionReason != null && doc.rejectionReason!.length > 500) {
      throw ArgumentError('Rejection reason must be at most 500 characters.');
    }
  }

  static void validatePlatformService(PlatformServiceDocument doc) {
    final nameLen = doc.name.trim().length;
    if (nameLen < 2 || nameLen > 100) {
      throw ArgumentError('Platform service name must be between 2 and 100 characters.');
    }
    if (doc.iconName.length > 64) {
      throw ArgumentError('Icon name must be at most 64 characters.');
    }
    if (doc.description.length > 500) {
      throw ArgumentError('Description must be at most 500 characters.');
    }
    if (doc.startingPrice < 0 || doc.startingPrice > 1000000) {
      throw ArgumentError('Starting price must be between 0 and 1,000,000.');
    }
    if (doc.sortOrder < 0 || doc.sortOrder > 1000) {
      throw ArgumentError('Sort order must be between 0 and 1000.');
    }
  }
}

/// Helper parsing utilities for safe Firestore map deserialization.
int _safeInt(dynamic v, [int fallback = 0]) {
  if (v is int) return v;
  if (v is num) return v.toInt();
  return int.tryParse(v?.toString() ?? '') ?? fallback;
}

double _safeDouble(dynamic v, [double fallback = 0.0]) {
  if (v is double) return v;
  if (v is num) return v.toDouble();
  return double.tryParse(v?.toString() ?? '') ?? fallback;
}

bool _safeBool(dynamic v, [bool fallback = false]) {
  if (v is bool) return v;
  return fallback;
}

String _safeStr(dynamic v, [String fallback = '']) {
  if (v is String) return v;
  return fallback;
}

String? _safeNullableStr(dynamic v) {
  if (v is String && v.trim().isNotEmpty) return v;
  return null;
}

List<String> _safeStrList(dynamic v, [List<String> fallback = const []]) {
  if (v is List) {
    return v.whereType<String>().toList();
  }
  return fallback;
}

DateTime? _safeDateTime(dynamic v) {
  if (v is DateTime) return v;
  if (v is String && v.trim().isNotEmpty) {
    return DateTime.tryParse(v.trim());
  }
  return null;
}

// User document schema (/users/{userId})

class UserDocument {
  final String documentId;
  final String uid;
  final String name;
  final String email;
  final String phone;
  final String role;
  final String? workshopId;
  final String? workshopName;
  final String authProvider;
  final String? profileImage;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const UserDocument({
    this.documentId = '',
    this.uid = '',
    this.name = '',
    this.email = '',
    this.phone = '',
    this.role = 'CUSTOMER',
    this.workshopId,
    this.workshopName,
    this.authProvider = 'GOOGLE',
    this.profileImage,
    this.createdAt,
    this.updatedAt,
  });

  String get resolvedId => documentId.trim().isNotEmpty ? documentId : uid;

  UserDocument copyWith({
    String? documentId,
    String? uid,
    String? name,
    String? email,
    String? phone,
    String? role,
    String? workshopId,
    String? workshopName,
    String? authProvider,
    String? profileImage,
    DateTime? createdAt,
    DateTime? updatedAt,
  }) {
    return UserDocument(
      documentId: documentId ?? this.documentId,
      uid: uid ?? this.uid,
      name: name ?? this.name,
      email: email ?? this.email,
      phone: phone ?? this.phone,
      role: role ?? this.role,
      workshopId: workshopId ?? this.workshopId,
      workshopName: workshopName ?? this.workshopName,
      authProvider: authProvider ?? this.authProvider,
      profileImage: profileImage ?? this.profileImage,
      createdAt: createdAt ?? this.createdAt,
      updatedAt: updatedAt ?? this.updatedAt,
    );
  }

  /// Strict allowlisted create payload (server timestamps `createdAt`/`updatedAt`
  /// are attached via Firestore REST `updateTransforms` on `:commit`).
  Map<String, dynamic> toCreateMap(String ownerUid) {
    final map = <String, dynamic>{
      'uid': ownerUid,
      'name': name.trim(),
      'email': email.trim(),
      'phone': phone.trim(),
      'role': role,
      'authProvider': authProvider,
    };
    if (workshopId != null && workshopId!.trim().isNotEmpty) {
      map['workshopId'] = workshopId!.trim();
    }
    if (workshopName != null && workshopName!.trim().isNotEmpty) {
      map['workshopName'] = workshopName!.trim();
    }
    if (profileImage != null && profileImage!.trim().isNotEmpty) {
      map['profileImage'] = profileImage!.trim();
    }
    return map;
  }

  User toDomain() => User(
        id: resolvedId,
        name: name,
        email: email,
        phone: phone,
        role: FirestoreEnumCodec.decodeUserRole(role),
        workshopId: workshopId,
        workshopName: workshopName,
        authProvider: FirestoreEnumCodec.decodeAuthProvider(authProvider),
        profileImage: profileImage,
      );

  factory UserDocument.fromDomain(User user) => UserDocument(
        documentId: user.id,
        uid: user.id,
        name: user.name,
        email: user.email,
        phone: user.phone,
        role: FirestoreEnumCodec.encodeUserRole(user.role),
        workshopId: user.workshopId,
        workshopName: user.workshopName,
        authProvider: FirestoreEnumCodec.encodeAuthProvider(user.authProvider),
        profileImage: user.profileImage,
      );

  factory UserDocument.fromFirestoreMap(Map<String, dynamic> data, {String? fallbackId}) {
    final docId = _safeStr(data['_documentId']).isNotEmpty
        ? _safeStr(data['_documentId'])
        : (fallbackId ?? _safeStr(data['id'], _safeStr(data['uid'])));
    return UserDocument(
      documentId: docId,
      uid: _safeStr(data['uid'], docId),
      name: _safeStr(data['name']),
      email: _safeStr(data['email']),
      phone: _safeStr(data['phone']),
      role: FirestoreEnumCodec.encodeUserRole(FirestoreEnumCodec.decodeUserRole(data['role'])),
      workshopId: _safeNullableStr(data['workshopId']),
      workshopName: _safeNullableStr(data['workshopName']),
      authProvider: FirestoreEnumCodec.encodeAuthProvider(
        FirestoreEnumCodec.decodeAuthProvider(data['authProvider']),
      ),
      profileImage: _safeNullableStr(data['profileImage']),
      createdAt: _safeDateTime(data['createdAt']),
      updatedAt: _safeDateTime(data['updatedAt']),
    );
  }
}

class UserProfileUpdateRequest {
  final String? name;
  final String? email;
  final String? phone;
  final String? authProvider;
  final String? profileImage;
  final String? workshopName;

  const UserProfileUpdateRequest({
    this.name,
    this.email,
    this.phone,
    this.authProvider,
    this.profileImage,
    this.workshopName,
  });

  Map<String, dynamic> toUpdateMap() {
    final map = <String, dynamic>{};
    if (name != null) {
      final trimmed = name!.trim();
      if (trimmed.isEmpty || trimmed.length > 120) {
        throw ArgumentError('User name must be between 1 and 120 characters.');
      }
      map['name'] = trimmed;
    }
    if (email != null) {
      final trimmed = email!.trim();
      if (trimmed.length > 160) {
        throw ArgumentError('User email must be at most 160 characters.');
      }
      map['email'] = trimmed;
    }
    if (phone != null) {
      final trimmed = phone!.trim();
      if (trimmed.length > 24) {
        throw ArgumentError('User phone must be at most 24 characters.');
      }
      map['phone'] = trimmed;
    }
    if (authProvider != null) {
      map['authProvider'] = authProvider;
    }
    if (profileImage != null) {
      if (profileImage!.length > 2048) {
        throw ArgumentError('Profile image URL must be at most 2048 characters.');
      }
      map['profileImage'] = profileImage;
    }
    if (workshopName != null) {
      if (workshopName!.length > 120) {
        throw ArgumentError('Workshop name must be at most 120 characters.');
      }
      map['workshopName'] = workshopName!.trim();
    }
    if (map.isEmpty) {
      throw ArgumentError('At least one field must be provided for user update.');
    }
    return map;
  }
}

// Workshop document schema (/workshops/{workshopId})

class WorkshopDocument {
  final String documentId;
  final String name;
  final String ownerName;
  final String ownerUserId;
  final String phone;
  final String email;
  final String address;
  final String locality;
  final String city;
  final String state;
  final String pincode;
  final double latitude;
  final double longitude;
  final String geohash;
  final double rating;
  final int reviewCount;
  final int startingPrice;
  final bool isVerified;
  final bool isOpen;
  final bool isActive;
  final bool isDoorstepAvailable;
  final String openingHours;
  final String weeklyHolidays;
  final String about;
  final List<String> amenities;
  final List<String> categories;
  final String gstNumber;
  final String? upiId;
  final String approvalStatus;
  final List<String> workingDays;
  final List<String> availableTimeSlots;
  final List<String> disabledTimeSlots;
  final List<String> holidayDates;
  final bool isProEnabled;
  final bool isShopEnabled;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const WorkshopDocument({
    this.documentId = '',
    this.name = '',
    this.ownerName = '',
    this.ownerUserId = '',
    this.phone = '',
    this.email = '',
    this.address = '',
    this.locality = '',
    this.city = 'Coimbatore',
    this.state = 'Tamil Nadu',
    this.pincode = '641004',
    this.latitude = 11.0168,
    this.longitude = 76.9558,
    this.geohash = '',
    this.rating = 0.0,
    this.reviewCount = 0,
    this.startingPrice = 0,
    this.isVerified = false,
    this.isOpen = true,
    this.isActive = true,
    this.isDoorstepAvailable = true,
    this.openingHours = '08:30 AM - 08:30 PM',
    this.weeklyHolidays = 'None (Open 7 Days)',
    this.about = '',
    this.amenities = const [],
    this.categories = const [],
    this.gstNumber = '',
    this.upiId,
    this.approvalStatus = 'PENDING',
    this.workingDays = const ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'],
    this.availableTimeSlots = const [
      '09:30 AM - 10:30 AM',
      '11:30 AM - 12:30 PM',
      '02:00 PM - 03:00 PM',
      '03:30 PM - 04:30 PM',
      '05:00 PM - 06:00 PM',
    ],
    this.disabledTimeSlots = const [],
    this.holidayDates = const [],
    this.isProEnabled = false,
    this.isShopEnabled = false,
    this.createdAt,
    this.updatedAt,
  });

  WorkshopDocument copyWith({
    String? documentId,
    String? name,
    String? ownerName,
    String? ownerUserId,
    String? phone,
    String? email,
    String? address,
    String? locality,
    String? city,
    String? state,
    String? pincode,
    double? latitude,
    double? longitude,
    String? geohash,
    double? rating,
    int? reviewCount,
    int? startingPrice,
    bool? isVerified,
    bool? isOpen,
    bool? isActive,
    bool? isDoorstepAvailable,
    String? openingHours,
    String? weeklyHolidays,
    String? about,
    List<String>? amenities,
    List<String>? categories,
    String? gstNumber,
    String? upiId,
    String? approvalStatus,
    List<String>? workingDays,
    List<String>? availableTimeSlots,
    List<String>? disabledTimeSlots,
    List<String>? holidayDates,
    bool? isProEnabled,
    bool? isShopEnabled,
    DateTime? createdAt,
    DateTime? updatedAt,
  }) {
    return WorkshopDocument(
      documentId: documentId ?? this.documentId,
      name: name ?? this.name,
      ownerName: ownerName ?? this.ownerName,
      ownerUserId: ownerUserId ?? this.ownerUserId,
      phone: phone ?? this.phone,
      email: email ?? this.email,
      address: address ?? this.address,
      locality: locality ?? this.locality,
      city: city ?? this.city,
      state: state ?? this.state,
      pincode: pincode ?? this.pincode,
      latitude: latitude ?? this.latitude,
      longitude: longitude ?? this.longitude,
      geohash: geohash ?? this.geohash,
      rating: rating ?? this.rating,
      reviewCount: reviewCount ?? this.reviewCount,
      startingPrice: startingPrice ?? this.startingPrice,
      isVerified: isVerified ?? this.isVerified,
      isOpen: isOpen ?? this.isOpen,
      isActive: isActive ?? this.isActive,
      isDoorstepAvailable: isDoorstepAvailable ?? this.isDoorstepAvailable,
      openingHours: openingHours ?? this.openingHours,
      weeklyHolidays: weeklyHolidays ?? this.weeklyHolidays,
      about: about ?? this.about,
      amenities: amenities ?? this.amenities,
      categories: categories ?? this.categories,
      gstNumber: gstNumber ?? this.gstNumber,
      upiId: upiId ?? this.upiId,
      approvalStatus: approvalStatus ?? this.approvalStatus,
      workingDays: workingDays ?? this.workingDays,
      availableTimeSlots: availableTimeSlots ?? this.availableTimeSlots,
      disabledTimeSlots: disabledTimeSlots ?? this.disabledTimeSlots,
      holidayDates: holidayDates ?? this.holidayDates,
      isProEnabled: isProEnabled ?? this.isProEnabled,
      isShopEnabled: isShopEnabled ?? this.isShopEnabled,
      createdAt: createdAt ?? this.createdAt,
      updatedAt: updatedAt ?? this.updatedAt,
    );
  }

  Map<String, dynamic> toCreateMap({
    required String resolvedOwnerUid,
    String? resolvedApprovalStatus,
  }) {
    final map = <String, dynamic>{
      'name': name.trim(),
      'ownerName': ownerName.trim(),
      'ownerUserId': resolvedOwnerUid,
      'phone': phone.trim(),
      'email': email.trim(),
      'address': address.trim(),
      'locality': locality.trim(),
      'city': city.trim(),
      'state': state.trim(),
      'pincode': pincode.trim(),
      'latitude': latitude,
      'longitude': longitude,
      'geohash': geohash.trim(),
      'rating': rating,
      'reviewCount': reviewCount,
      'startingPrice': startingPrice,
      'isVerified': isVerified,
      'isOpen': isOpen,
      'isActive': isActive,
      'isDoorstepAvailable': isDoorstepAvailable,
      'openingHours': openingHours.trim(),
      'weeklyHolidays': weeklyHolidays.trim(),
      'about': about.trim(),
      'amenities': amenities,
      'categories': categories,
      'gstNumber': gstNumber.trim(),
      'approvalStatus': resolvedApprovalStatus ?? approvalStatus,
      'workingDays': workingDays,
      'availableTimeSlots': availableTimeSlots,
      'disabledTimeSlots': disabledTimeSlots,
      'holidayDates': holidayDates,
      'isProEnabled': isProEnabled,
      'isShopEnabled': isShopEnabled,
    };
    if (upiId != null && upiId!.trim().isNotEmpty) {
      map['upiId'] = upiId!.trim();
    }
    return map;
  }

  Workshop toDomain({List<WorkshopService> services = const []}) => Workshop(
        id: documentId,
        name: name,
        ownerName: ownerName,
        ownerUserId: ownerUserId,
        phone: phone,
        email: email.trim().isNotEmpty ? email : 'support@nandhiapp.co.in',
        address: address,
        locality: locality,
        city: city,
        state: state,
        pincode: pincode,
        latitude: latitude,
        longitude: longitude,
        distanceKm: 0.0,
        geohash: geohash,
        rating: rating,
        reviewCount: reviewCount,
        startingPrice: startingPrice,
        isVerified: isVerified,
        isOpen: isOpen,
        openingHours: openingHours,
        weeklyHolidays: weeklyHolidays,
        about: about,
        amenities: amenities,
        categories: categories,
        services: services,
        gstNumber: gstNumber,
        approvalStatus: FirestoreEnumCodec.decodeApprovalStatus(
          approvalStatus,
          fallback: ApprovalStatus.pending,
        ),
        isActive: isActive,
        isDoorstepAvailable: isDoorstepAvailable,
        upiId: upiId,
        workingDays: workingDays,
        availableTimeSlots: availableTimeSlots,
        disabledTimeSlots: disabledTimeSlots,
        holidayDates: holidayDates,
        isShopEnabled: isShopEnabled,
        isProEnabled: isProEnabled,
      );

  factory WorkshopDocument.fromDomain(Workshop workshop) => WorkshopDocument(
        documentId: workshop.id,
        name: workshop.name,
        ownerName: workshop.ownerName,
        ownerUserId: workshop.ownerUserId,
        phone: workshop.phone,
        email: workshop.email,
        address: workshop.address,
        locality: workshop.locality,
        city: workshop.city,
        state: workshop.state,
        pincode: workshop.pincode,
        latitude: workshop.latitude,
        longitude: workshop.longitude,
        geohash: workshop.geohash,
        rating: workshop.rating,
        reviewCount: workshop.reviewCount,
        startingPrice: workshop.startingPrice,
        isVerified: workshop.isVerified,
        isOpen: workshop.isOpen,
        isActive: workshop.isActive,
        isDoorstepAvailable: workshop.isDoorstepAvailable,
        openingHours: workshop.openingHours,
        weeklyHolidays: workshop.weeklyHolidays,
        about: workshop.about,
        amenities: workshop.amenities,
        categories: workshop.categories,
        gstNumber: workshop.gstNumber,
        upiId: workshop.upiId,
        approvalStatus: FirestoreEnumCodec.encodeApprovalStatus(workshop.approvalStatus),
        workingDays: workshop.workingDays,
        availableTimeSlots: workshop.availableTimeSlots,
        disabledTimeSlots: workshop.disabledTimeSlots,
        holidayDates: workshop.holidayDates,
        isProEnabled: workshop.isProEnabled,
        isShopEnabled: workshop.isShopEnabled,
      );

  factory WorkshopDocument.fromFirestoreMap(Map<String, dynamic> data, {String? fallbackId}) {
    final docId = _safeStr(data['_documentId']).isNotEmpty
        ? _safeStr(data['_documentId'])
        : (fallbackId ?? _safeStr(data['id']));
    final days = _safeStrList(data['workingDays']);
    return WorkshopDocument(
      documentId: docId,
      name: _safeStr(data['name']),
      ownerName: _safeStr(data['ownerName']),
      ownerUserId: _safeStr(data['ownerUserId']),
      phone: _safeStr(data['phone']),
      email: _safeStr(data['email']),
      address: _safeStr(data['address']),
      locality: _safeStr(data['locality']),
      city: _safeStr(data['city'], 'Coimbatore'),
      state: _safeStr(data['state'], 'Tamil Nadu'),
      pincode: _safeStr(data['pincode'], '641004'),
      latitude: _safeDouble(data['latitude'], 11.0168),
      longitude: _safeDouble(data['longitude'], 76.9558),
      geohash: _safeStr(data['geohash']),
      rating: _safeDouble(data['rating'], 0.0),
      reviewCount: _safeInt(data['reviewCount'], 0),
      startingPrice: _safeInt(data['startingPrice'], 0),
      isVerified: _safeBool(data['isVerified'], false),
      isOpen: _safeBool(data['isOpen'], true),
      isActive: _safeBool(data['isActive'], true),
      isDoorstepAvailable: _safeBool(data['isDoorstepAvailable'], true),
      openingHours: _safeStr(data['openingHours'], '08:30 AM - 08:30 PM'),
      weeklyHolidays: _safeStr(data['weeklyHolidays'], 'None (Open 7 Days)'),
      about: _safeStr(data['about']),
      amenities: _safeStrList(data['amenities']),
      categories: _safeStrList(data['categories']),
      gstNumber: _safeStr(data['gstNumber']),
      upiId: _safeNullableStr(data['upiId']),
      approvalStatus: FirestoreEnumCodec.encodeApprovalStatus(
        FirestoreEnumCodec.decodeApprovalStatus(data['approvalStatus']),
      ),
      workingDays: days.isNotEmpty
          ? days
          : const ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'],
      availableTimeSlots: _safeStrList(data['availableTimeSlots']),
      disabledTimeSlots: _safeStrList(data['disabledTimeSlots']),
      holidayDates: _safeStrList(data['holidayDates']),
      isProEnabled: _safeBool(data['isProEnabled'], false),
      isShopEnabled: _safeBool(data['isShopEnabled'], false),
      createdAt: _safeDateTime(data['createdAt']),
      updatedAt: _safeDateTime(data['updatedAt']),
    );
  }
}

class WorkshopUpdateRequest {
  final String? name;
  final String? ownerName;
  final String? phone;
  final String? email;
  final String? address;
  final String? locality;
  final String? city;
  final String? state;
  final String? pincode;
  final double? latitude;
  final double? longitude;
  final int? startingPrice;
  final bool? isOpen;
  final bool? isActive;
  final bool? isDoorstepAvailable;
  final String? openingHours;
  final String? weeklyHolidays;
  final String? about;
  final List<String>? amenities;
  final List<String>? categories;
  final String? gstNumber;
  final String? upiId;
  final List<String>? workingDays;
  final List<String>? availableTimeSlots;
  final List<String>? disabledTimeSlots;
  final List<String>? holidayDates;

  const WorkshopUpdateRequest({
    this.name,
    this.ownerName,
    this.phone,
    this.email,
    this.address,
    this.locality,
    this.city,
    this.state,
    this.pincode,
    this.latitude,
    this.longitude,
    this.startingPrice,
    this.isOpen,
    this.isActive,
    this.isDoorstepAvailable,
    this.openingHours,
    this.weeklyHolidays,
    this.about,
    this.amenities,
    this.categories,
    this.gstNumber,
    this.upiId,
    this.workingDays,
    this.availableTimeSlots,
    this.disabledTimeSlots,
    this.holidayDates,
  });

  Map<String, dynamic> toUpdateMap() {
    final map = <String, dynamic>{};
    if (name != null) {
      final trimmed = name!.trim();
      if (trimmed.length < 2 || trimmed.length > 120) {
        throw ArgumentError('Workshop name must be between 2 and 120 characters.');
      }
      map['name'] = trimmed;
    }
    if (ownerName != null) {
      if (ownerName!.length > 100) throw ArgumentError('Owner name must be at most 100 characters.');
      map['ownerName'] = ownerName!.trim();
    }
    if (phone != null) {
      if (phone!.length > 24) throw ArgumentError('Phone must be at most 24 characters.');
      map['phone'] = phone!.trim();
    }
    if (email != null) {
      if (email!.length > 160) throw ArgumentError('Email must be at most 160 characters.');
      map['email'] = email!.trim();
    }
    if (address != null) {
      if (address!.length > 300) throw ArgumentError('Address must be at most 300 characters.');
      map['address'] = address!.trim();
    }
    if (locality != null) {
      if (locality!.length > 120) throw ArgumentError('Locality must be at most 120 characters.');
      map['locality'] = locality!.trim();
    }
    if (city != null) {
      if (city!.length > 80) throw ArgumentError('City must be at most 80 characters.');
      map['city'] = city!.trim();
    }
    if (state != null) {
      if (state!.length > 80) throw ArgumentError('State must be at most 80 characters.');
      map['state'] = state!.trim();
    }
    if (pincode != null) {
      if (pincode!.length > 12) throw ArgumentError('Pincode must be at most 12 characters.');
      map['pincode'] = pincode!.trim();
    }
    if (latitude != null) {
      if (latitude! < -90.0 || latitude! > 90.0) {
        throw ArgumentError('Latitude must be within -90..90.');
      }
      map['latitude'] = latitude;
    }
    if (longitude != null) {
      if (longitude! < -180.0 || longitude! > 180.0) {
        throw ArgumentError('Longitude must be within -180..180.');
      }
      map['longitude'] = longitude;
    }
    if (startingPrice != null) {
      if (startingPrice! < 0) throw ArgumentError('Starting price must be non-negative.');
      map['startingPrice'] = startingPrice;
    }
    if (isOpen != null) map['isOpen'] = isOpen;
    if (isActive != null) map['isActive'] = isActive;
    if (isDoorstepAvailable != null) map['isDoorstepAvailable'] = isDoorstepAvailable;
    if (openingHours != null) {
      if (openingHours!.length > 100) {
        throw ArgumentError('Opening hours must be at most 100 characters.');
      }
      map['openingHours'] = openingHours!.trim();
    }
    if (weeklyHolidays != null) {
      if (weeklyHolidays!.length > 100) {
        throw ArgumentError('Weekly holidays must be at most 100 characters.');
      }
      map['weeklyHolidays'] = weeklyHolidays!.trim();
    }
    if (about != null) {
      if (about!.length > 2000) throw ArgumentError('About must be at most 2000 characters.');
      map['about'] = about!.trim();
    }
    if (amenities != null) {
      if (amenities!.length > 30) throw ArgumentError('Amenities cannot exceed 30 entries.');
      map['amenities'] = amenities;
    }
    if (categories != null) {
      if (categories!.length > 30) throw ArgumentError('Categories cannot exceed 30 entries.');
      map['categories'] = categories;
    }
    if (gstNumber != null) {
      if (gstNumber!.length > 24) throw ArgumentError('GST number must be at most 24 characters.');
      map['gstNumber'] = gstNumber!.trim();
    }
    if (upiId != null) {
      if (upiId!.length > 100) throw ArgumentError('UPI ID must be at most 100 characters.');
      map['upiId'] = upiId!.trim();
    }
    if (workingDays != null) {
      if (workingDays!.length > 7) throw ArgumentError('Working days cannot exceed 7 entries.');
      map['workingDays'] = workingDays;
    }
    if (availableTimeSlots != null) {
      if (availableTimeSlots!.length > 32) {
        throw ArgumentError('Available time slots cannot exceed 32 entries.');
      }
      map['availableTimeSlots'] = availableTimeSlots;
    }
    if (disabledTimeSlots != null) {
      if (disabledTimeSlots!.length > 32) {
        throw ArgumentError('Disabled time slots cannot exceed 32 entries.');
      }
      map['disabledTimeSlots'] = disabledTimeSlots;
    }
    if (holidayDates != null) {
      if (holidayDates!.length > 60) {
        throw ArgumentError('Holiday dates cannot exceed 60 entries.');
      }
      map['holidayDates'] = holidayDates;
    }
    if (map.isEmpty) {
      throw ArgumentError('At least one field must be provided for workshop update.');
    }
    return map;
  }
}

// Workshop service document schema (/workshops/{workshopId}/services/{serviceId})

class WorkshopServiceDocument {
  final String documentId;
  final String workshopId;
  final String categoryId;
  final String name;
  final String description;
  final int durationMinutes;
  final int standardPrice;
  final int? offerPrice;
  final int effectivePrice;
  final bool isAvailable;
  final String approvalStatus;
  final String? rejectionReason;
  final bool isDeleted;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const WorkshopServiceDocument({
    this.documentId = '',
    this.workshopId = '',
    this.categoryId = '',
    this.name = '',
    this.description = '',
    this.durationMinutes = 30,
    this.standardPrice = 0,
    this.offerPrice,
    int? effectivePrice,
    this.isAvailable = true,
    this.approvalStatus = 'APPROVED',
    this.rejectionReason,
    this.isDeleted = false,
    this.createdAt,
    this.updatedAt,
  }) : effectivePrice = effectivePrice ?? offerPrice ?? standardPrice;

  WorkshopServiceDocument copyWith({
    String? documentId,
    String? workshopId,
    String? categoryId,
    String? name,
    String? description,
    int? durationMinutes,
    int? standardPrice,
    int? offerPrice,
    int? effectivePrice,
    bool? isAvailable,
    String? approvalStatus,
    String? rejectionReason,
    bool? isDeleted,
    DateTime? createdAt,
    DateTime? updatedAt,
  }) {
    final nextStd = standardPrice ?? this.standardPrice;
    final nextOffer = offerPrice ?? this.offerPrice;
    return WorkshopServiceDocument(
      documentId: documentId ?? this.documentId,
      workshopId: workshopId ?? this.workshopId,
      categoryId: categoryId ?? this.categoryId,
      name: name ?? this.name,
      description: description ?? this.description,
      durationMinutes: durationMinutes ?? this.durationMinutes,
      standardPrice: nextStd,
      offerPrice: nextOffer,
      effectivePrice: effectivePrice ?? nextOffer ?? nextStd,
      isAvailable: isAvailable ?? this.isAvailable,
      approvalStatus: approvalStatus ?? this.approvalStatus,
      rejectionReason: rejectionReason ?? this.rejectionReason,
      isDeleted: isDeleted ?? this.isDeleted,
      createdAt: createdAt ?? this.createdAt,
      updatedAt: updatedAt ?? this.updatedAt,
    );
  }

  Map<String, dynamic> toCreateMap(String parentWorkshopId) {
    final computedEffective = offerPrice ?? standardPrice;
    final map = <String, dynamic>{
      'workshopId': parentWorkshopId,
      'categoryId': categoryId.trim(),
      'name': name.trim(),
      'description': description.trim(),
      'durationMinutes': durationMinutes,
      'standardPrice': standardPrice,
      'effectivePrice': computedEffective,
      'isAvailable': isAvailable,
      'approvalStatus': approvalStatus,
      'isDeleted': isDeleted,
    };
    if (offerPrice != null) {
      map['offerPrice'] = offerPrice;
    }
    if (rejectionReason != null && rejectionReason!.trim().isNotEmpty) {
      map['rejectionReason'] = rejectionReason!.trim();
    }
    return map;
  }

  WorkshopService toDomain() => WorkshopService(
        id: documentId,
        categoryId: categoryId,
        name: name,
        description: description,
        durationMinutes: durationMinutes,
        standardPrice: standardPrice,
        offerPrice: offerPrice,
        isAvailable: isAvailable,
        approvalStatus: FirestoreEnumCodec.decodeApprovalStatus(
          approvalStatus,
          fallback: ApprovalStatus.approved,
        ),
        rejectionReason: rejectionReason,
        isDeleted: isDeleted,
      );

  factory WorkshopServiceDocument.fromDomain(String workshopId, WorkshopService service) =>
      WorkshopServiceDocument(
        documentId: service.id,
        workshopId: workshopId,
        categoryId: service.categoryId,
        name: service.name,
        description: service.description,
        durationMinutes: service.durationMinutes,
        standardPrice: service.standardPrice,
        offerPrice: service.offerPrice,
        effectivePrice: service.effectivePrice,
        isAvailable: service.isAvailable,
        approvalStatus: FirestoreEnumCodec.encodeApprovalStatus(service.approvalStatus),
        rejectionReason: service.rejectionReason,
        isDeleted: service.isDeleted,
      );

  factory WorkshopServiceDocument.fromFirestoreMap(
    Map<String, dynamic> data, {
    String fallbackWorkshopId = '',
    String? fallbackId,
  }) {
    final docId = _safeStr(data['_documentId']).isNotEmpty
        ? _safeStr(data['_documentId'])
        : (fallbackId ?? _safeStr(data['id']));
    final stdPrice = _safeInt(data['standardPrice'], 0);
    final rawOffer = data['offerPrice'];
    final offer = rawOffer is num ? rawOffer.toInt() : null;
    return WorkshopServiceDocument(
      documentId: docId,
      workshopId: _safeStr(data['workshopId'], fallbackWorkshopId),
      categoryId: _safeStr(data['categoryId'], 'cat_service'),
      name: _safeStr(data['name']),
      description: _safeStr(data['description']),
      durationMinutes: _safeInt(data['durationMinutes'], 30),
      standardPrice: stdPrice,
      offerPrice: offer,
      effectivePrice: _safeInt(data['effectivePrice'], offer ?? stdPrice),
      isAvailable: _safeBool(data['isAvailable'], true),
      approvalStatus: FirestoreEnumCodec.encodeApprovalStatus(
        FirestoreEnumCodec.decodeApprovalStatus(
          data['approvalStatus'],
          fallback: ApprovalStatus.approved,
        ),
      ),
      rejectionReason: _safeNullableStr(data['rejectionReason']),
      isDeleted: _safeBool(data['isDeleted'], false),
      createdAt: _safeDateTime(data['createdAt']),
      updatedAt: _safeDateTime(data['updatedAt']),
    );
  }
}

class WorkshopServiceUpdatePayload {
  final Map<String, dynamic> fields;
  final List<String> deleteFields;

  const WorkshopServiceUpdatePayload({
    required this.fields,
    this.deleteFields = const [],
  });
}

class WorkshopServiceUpdateRequest {
  final String? categoryId;
  final String? name;
  final String? description;
  final int? durationMinutes;
  final int? standardPrice;
  final int? offerPrice;
  final bool clearOfferPrice;
  final bool? isAvailable;
  final ApprovalStatus? approvalStatus;
  final String? rejectionReason;
  final bool? isDeleted;

  const WorkshopServiceUpdateRequest({
    this.categoryId,
    this.name,
    this.description,
    this.durationMinutes,
    this.standardPrice,
    this.offerPrice,
    this.clearOfferPrice = false,
    this.isAvailable,
    this.approvalStatus,
    this.rejectionReason,
    this.isDeleted,
  });

  WorkshopServiceUpdatePayload toUpdatePayload() {
    final map = <String, dynamic>{};
    final deletions = <String>[];

    if (categoryId != null) {
      final trimmed = categoryId!.trim();
      if (trimmed.isEmpty || trimmed.length > 64) {
        throw ArgumentError('Category ID must be between 1 and 64 characters.');
      }
      map['categoryId'] = trimmed;
    }
    if (name != null) {
      final trimmed = name!.trim();
      if (trimmed.length < 2 || trimmed.length > 120) {
        throw ArgumentError('Service name must be between 2 and 120 characters.');
      }
      map['name'] = trimmed;
    }
    if (description != null) {
      if (description!.length > 1000) {
        throw ArgumentError('Description must be at most 1000 characters.');
      }
      map['description'] = description!.trim();
    }
    if (durationMinutes != null) {
      if (durationMinutes! < 5 || durationMinutes! > 14400) {
        throw ArgumentError('Duration must be between 5 and 14400 minutes.');
      }
      map['durationMinutes'] = durationMinutes;
    }
    if (standardPrice != null) {
      if (standardPrice! < 0 || standardPrice! > 1000000) {
        throw ArgumentError('Standard price must be between 0 and 1,000,000.');
      }
      map['standardPrice'] = standardPrice;
    }

    if (clearOfferPrice) {
      deletions.add('offerPrice');
      if (standardPrice != null) {
        map['effectivePrice'] = standardPrice;
      }
    } else if (offerPrice != null) {
      if (offerPrice! < 0 || offerPrice! > 1000000) {
        throw ArgumentError('Offer price must be between 0 and 1,000,000.');
      }
      if (standardPrice != null && offerPrice! > standardPrice!) {
        throw ArgumentError(
          'Offer price ($offerPrice) cannot exceed standard price ($standardPrice).',
        );
      }
      map['offerPrice'] = offerPrice;
      map['effectivePrice'] = offerPrice;
    } else if (standardPrice != null) {
      map['effectivePrice'] = standardPrice;
    }

    if (isAvailable != null) map['isAvailable'] = isAvailable;
    if (approvalStatus != null) {
      map['approvalStatus'] = FirestoreEnumCodec.encodeApprovalStatus(approvalStatus!);
    }
    if (rejectionReason != null) {
      if (rejectionReason!.length > 500) {
        throw ArgumentError('Rejection reason must be at most 500 characters.');
      }
      map['rejectionReason'] = rejectionReason!.trim();
    }
    if (isDeleted != null) map['isDeleted'] = isDeleted;

    if (map.isEmpty && deletions.isEmpty) {
      throw ArgumentError('At least one field must be provided for service update.');
    }
    return WorkshopServiceUpdatePayload(fields: map, deleteFields: deletions);
  }
}

// Platform service catalog schema (/services/{serviceId})

class PlatformServiceDocument {
  final String documentId;
  final String name;
  final String iconName;
  final String description;
  final int startingPrice;
  final bool isPopular;
  final bool isActive;
  final int sortOrder;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const PlatformServiceDocument({
    this.documentId = '',
    this.name = '',
    this.iconName = '',
    this.description = '',
    this.startingPrice = 0,
    this.isPopular = false,
    this.isActive = true,
    this.sortOrder = 0,
    this.createdAt,
    this.updatedAt,
  });

  PlatformServiceDocument copyWith({
    String? documentId,
    String? name,
    String? iconName,
    String? description,
    int? startingPrice,
    bool? isPopular,
    bool? isActive,
    int? sortOrder,
    DateTime? createdAt,
    DateTime? updatedAt,
  }) {
    return PlatformServiceDocument(
      documentId: documentId ?? this.documentId,
      name: name ?? this.name,
      iconName: iconName ?? this.iconName,
      description: description ?? this.description,
      startingPrice: startingPrice ?? this.startingPrice,
      isPopular: isPopular ?? this.isPopular,
      isActive: isActive ?? this.isActive,
      sortOrder: sortOrder ?? this.sortOrder,
      createdAt: createdAt ?? this.createdAt,
      updatedAt: updatedAt ?? this.updatedAt,
    );
  }

  Map<String, dynamic> toCreateMap() => {
        'name': name.trim(),
        'iconName': iconName.trim(),
        'description': description.trim(),
        'startingPrice': startingPrice,
        'isPopular': isPopular,
        'isActive': isActive,
        'sortOrder': sortOrder,
      };

  ServiceCategory toDomain() => ServiceCategory(
        id: documentId,
        name: name,
        iconName: iconName,
        description: description,
        startingPrice: startingPrice,
        isPopular: isPopular,
      );

  factory PlatformServiceDocument.fromDomain(ServiceCategory category, {int sortOrder = 0}) =>
      PlatformServiceDocument(
        documentId: category.id,
        name: category.name,
        iconName: category.iconName,
        description: category.description,
        startingPrice: category.startingPrice,
        isPopular: category.isPopular,
        isActive: true,
        sortOrder: sortOrder,
      );

  factory PlatformServiceDocument.fromFirestoreMap(
    Map<String, dynamic> data, {
    String? fallbackId,
  }) {
    final docId = _safeStr(data['_documentId']).isNotEmpty
        ? _safeStr(data['_documentId'])
        : (fallbackId ?? _safeStr(data['id']));
    return PlatformServiceDocument(
      documentId: docId,
      name: _safeStr(data['name']),
      iconName: _safeStr(data['iconName']),
      description: _safeStr(data['description']),
      startingPrice: _safeInt(data['startingPrice'], 0),
      isPopular: _safeBool(data['isPopular'], false),
      isActive: _safeBool(data['isActive'], true),
      sortOrder: _safeInt(data['sortOrder'], 0),
      createdAt: _safeDateTime(data['createdAt']),
      updatedAt: _safeDateTime(data['updatedAt']),
    );
  }
}

class PlatformServiceUpdateRequest {
  final String? name;
  final String? iconName;
  final String? description;
  final int? startingPrice;
  final bool? isPopular;
  final bool? isActive;
  final int? sortOrder;

  const PlatformServiceUpdateRequest({
    this.name,
    this.iconName,
    this.description,
    this.startingPrice,
    this.isPopular,
    this.isActive,
    this.sortOrder,
  });

  Map<String, dynamic> toUpdateMap() {
    final map = <String, dynamic>{};
    if (name != null) {
      final trimmed = name!.trim();
      if (trimmed.length < 2 || trimmed.length > 100) {
        throw ArgumentError('Platform service name must be between 2 and 100 characters.');
      }
      map['name'] = trimmed;
    }
    if (iconName != null) {
      if (iconName!.length > 64) throw ArgumentError('Icon name must be at most 64 characters.');
      map['iconName'] = iconName!.trim();
    }
    if (description != null) {
      if (description!.length > 500) {
        throw ArgumentError('Description must be at most 500 characters.');
      }
      map['description'] = description!.trim();
    }
    if (startingPrice != null) {
      if (startingPrice! < 0 || startingPrice! > 1000000) {
        throw ArgumentError('Starting price must be between 0 and 1,000,000.');
      }
      map['startingPrice'] = startingPrice;
    }
    if (isPopular != null) map['isPopular'] = isPopular;
    if (isActive != null) map['isActive'] = isActive;
    if (sortOrder != null) {
      if (sortOrder! < 0 || sortOrder! > 1000) {
        throw ArgumentError('Sort order must be between 0 and 1000.');
      }
      map['sortOrder'] = sortOrder;
    }
    if (map.isEmpty) {
      throw ArgumentError('At least one field must be provided for platform service update.');
    }
    return map;
  }
}
