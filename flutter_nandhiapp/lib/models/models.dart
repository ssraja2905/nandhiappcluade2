import 'dart:convert';

extension IterableFirstOrNullX<T> on Iterable<T> {
  T? get firstOrNull => isEmpty ? null : first;
}

// Auth & user models

enum UserRole { customer, workshopPartner, admin }

extension UserRoleX on UserRole {
  String get display {
    switch (this) {
      case UserRole.customer:
        return 'Customer';
      case UserRole.workshopPartner:
        return 'Workshop';
      case UserRole.admin:
        return 'Admin';
    }
  }
}

enum AuthProvider { emailPassword, google, apple, phone }

UserRole _parseUserRole(dynamic raw) {
  final s = (raw ?? '').toString().trim().toLowerCase();
  if (s == 'workshoppartner' || s == 'workshop_partner' || s == 'partner') {
    return UserRole.workshopPartner;
  }
  if (s == 'admin') return UserRole.admin;
  return UserRole.customer;
}

AuthProvider _parseAuthProvider(dynamic raw) {
  final s = (raw ?? '').toString().trim().toLowerCase();
  if (s == 'google') return AuthProvider.google;
  if (s == 'apple') return AuthProvider.apple;
  if (s == 'phone') return AuthProvider.phone;
  return AuthProvider.emailPassword;
}

ApprovalStatus _parseApprovalStatus(dynamic raw, {ApprovalStatus fallback = ApprovalStatus.approved}) {
  final s = (raw ?? '').toString().trim().toLowerCase();
  if (s == 'pending') return ApprovalStatus.pending;
  if (s == 'approved') return ApprovalStatus.approved;
  if (s == 'rejected') return ApprovalStatus.rejected;
  return fallback;
}

class User {
  final String id;
  final String name;
  final String email;
  final String phone;
  final UserRole role;
  final String? workshopId;
  final String? workshopName;
  final AuthProvider authProvider;
  final String? profileImage;

  const User({
    required this.id,
    required this.name,
    required this.email,
    required this.phone,
    required this.role,
    this.workshopId,
    this.workshopName,
    this.authProvider = AuthProvider.emailPassword,
    this.profileImage,
  });

  User copyWith({
    String? id,
    String? name,
    String? email,
    String? phone,
    UserRole? role,
    String? workshopId,
    String? workshopName,
    AuthProvider? authProvider,
    String? profileImage,
  }) {
    return User(
      id: id ?? this.id,
      name: name ?? this.name,
      email: email ?? this.email,
      phone: phone ?? this.phone,
      role: role ?? this.role,
      workshopId: workshopId ?? this.workshopId,
      workshopName: workshopName ?? this.workshopName,
      authProvider: authProvider ?? this.authProvider,
      profileImage: profileImage ?? this.profileImage,
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'name': name,
        'email': email,
        'phone': phone,
        'role': role.name,
        'workshopId': workshopId,
        'workshopName': workshopName,
        'authProvider': authProvider.name,
        'profileImage': profileImage,
      };

  factory User.fromJson(Map<String, dynamic> j) => User(
        id: j['id'] ?? j['uid'] ?? '',
        name: j['name'] ?? '',
        email: j['email'] ?? '',
        phone: j['phone'] ?? '',
        role: _parseUserRole(j['role']),
        workshopId: j['workshopId'],
        workshopName: j['workshopName'],
        authProvider: _parseAuthProvider(j['authProvider']),
        profileImage: j['profileImage'],
      );
}

class AuthSession {
  final User? currentUser;
  final bool isAuthenticated;
  final String? token;

  const AuthSession({
    this.currentUser,
    this.isAuthenticated = false,
    this.token,
  });

  Map<String, dynamic> toJson() => {
        'currentUser': currentUser?.toJson(),
        'isAuthenticated': isAuthenticated,
        'token': token,
      };

  factory AuthSession.fromJson(Map<String, dynamic> j) => AuthSession(
        currentUser: j['currentUser'] != null ? User.fromJson(Map<String, dynamic>.from(j['currentUser'])) : null,
        isAuthenticated: j['isAuthenticated'] ?? false,
        token: j['token'],
      );
}

// Approvals, workshops & services

enum ApprovalStatus {
  pending('Pending Approval'),
  approved('Approved / Live'),
  rejected('Rejected');

  final String display;
  const ApprovalStatus(this.display);
}

enum ApprovalRequestType {
  newWorkshop('New Workshop Registration'),
  workshopProfileChange('Workshop Profile Change'),
  newService('New Service Addition'),
  serviceChange('Service Modification'),
  servicePriceChange('Service Price Change'),
  newOffer('New Promotional Offer'),
  offerChange('Offer Modification');

  final String display;
  const ApprovalRequestType(this.display);
}

class WorkshopBankingDetails {
  final String accountHolderName;
  final String bankName;
  final String accountNumber;
  final String ifscCode;
  final String branchName;
  final String? upiId;
  final bool isVerified;

  const WorkshopBankingDetails({
    required this.accountHolderName,
    required this.bankName,
    required this.accountNumber,
    required this.ifscCode,
    required this.branchName,
    this.upiId,
    this.isVerified = true,
  });

  String get maskedAccountNumber {
    final trimmed = accountNumber.trim();
    if (trimmed.length > 4) {
      return 'XXXX XXXX ${trimmed.substring(trimmed.length - 4)}';
    }
    return 'XXXX $trimmed';
  }

  WorkshopBankingDetails copyWith({
    String? accountHolderName,
    String? bankName,
    String? accountNumber,
    String? ifscCode,
    String? branchName,
    String? upiId,
    bool? isVerified,
  }) =>
      WorkshopBankingDetails(
        accountHolderName: accountHolderName ?? this.accountHolderName,
        bankName: bankName ?? this.bankName,
        accountNumber: accountNumber ?? this.accountNumber,
        ifscCode: ifscCode ?? this.ifscCode,
        branchName: branchName ?? this.branchName,
        upiId: upiId ?? this.upiId,
        isVerified: isVerified ?? this.isVerified,
      );

  Map<String, dynamic> toJson() => {
        'accountHolderName': accountHolderName,
        'bankName': bankName,
        'accountNumber': accountNumber,
        'ifscCode': ifscCode,
        'branchName': branchName,
        'upiId': upiId,
        'isVerified': isVerified,
      };

  factory WorkshopBankingDetails.fromJson(Map<String, dynamic> j) => WorkshopBankingDetails(
        accountHolderName: j['accountHolderName'] ?? '',
        bankName: j['bankName'] ?? '',
        accountNumber: j['accountNumber'] ?? '',
        ifscCode: j['ifscCode'] ?? '',
        branchName: j['branchName'] ?? '',
        upiId: j['upiId'],
        isVerified: j['isVerified'] ?? true,
      );
}

class WorkshopProfileUpdate {
  final String name;
  final String ownerName;
  final String phone;
  final String email;
  final String address;
  final String locality;
  final String city;
  final String state;
  final String pincode;
  final double? latitude;
  final double? longitude;
  final String openingHours;
  final String weeklyHolidays;
  final String about;
  final String gstNumber;
  final List<String> amenities;
  final bool isDoorstepAvailable;
  final String? logoBase64;

  const WorkshopProfileUpdate({
    required this.name,
    required this.ownerName,
    required this.phone,
    required this.email,
    required this.address,
    this.locality = '',
    required this.city,
    this.state = 'Tamil Nadu',
    this.pincode = '641004',
    this.latitude,
    this.longitude,
    required this.openingHours,
    required this.weeklyHolidays,
    required this.about,
    required this.gstNumber,
    required this.amenities,
    this.isDoorstepAvailable = true,
    this.logoBase64,
  });

  Map<String, dynamic> toJson() => {
        'name': name,
        'ownerName': ownerName,
        'phone': phone,
        'email': email,
        'address': address,
        'locality': locality,
        'city': city,
        'state': state,
        'pincode': pincode,
        'latitude': latitude,
        'longitude': longitude,
        'openingHours': openingHours,
        'weeklyHolidays': weeklyHolidays,
        'about': about,
        'gstNumber': gstNumber,
        'amenities': amenities,
        'isDoorstepAvailable': isDoorstepAvailable,
        'logoBase64': logoBase64,
      };

  factory WorkshopProfileUpdate.fromJson(Map<String, dynamic> j) => WorkshopProfileUpdate(
        name: j['name'] ?? '',
        ownerName: j['ownerName'] ?? '',
        phone: j['phone'] ?? '',
        email: j['email'] ?? '',
        address: j['address'] ?? '',
        locality: j['locality'] ?? '',
        city: j['city'] ?? 'Coimbatore',
        state: j['state'] ?? 'Tamil Nadu',
        pincode: j['pincode'] ?? '641004',
        latitude: (j['latitude'] as num?)?.toDouble(),
        longitude: (j['longitude'] as num?)?.toDouble(),
        openingHours: j['openingHours'] ?? '',
        weeklyHolidays: j['weeklyHolidays'] ?? '',
        about: j['about'] ?? '',
        gstNumber: j['gstNumber'] ?? '',
        amenities: List<String>.from(j['amenities'] ?? const []),
        isDoorstepAvailable: j['isDoorstepAvailable'] ?? true,
        logoBase64: j['logoBase64'],
      );
}

class WorkshopOffer {
  final String id;
  final String workshopId;
  final String title;
  final String description;
  final String applicableServiceName;
  final int originalPrice;
  final int offerPrice;
  final int discountPercent;
  final String startDate;
  final String endDate;
  final String terms;
  final ApprovalStatus status;
  final bool isActive;
  final String? rejectionReason;

  const WorkshopOffer({
    required this.id,
    required this.workshopId,
    required this.title,
    required this.description,
    required this.applicableServiceName,
    required this.originalPrice,
    required this.offerPrice,
    required this.discountPercent,
    required this.startDate,
    required this.endDate,
    required this.terms,
    this.status = ApprovalStatus.pending,
    this.isActive = true,
    this.rejectionReason,
  });

  WorkshopOffer copyWith({
    String? id,
    String? workshopId,
    String? title,
    String? description,
    String? applicableServiceName,
    int? originalPrice,
    int? offerPrice,
    int? discountPercent,
    String? startDate,
    String? endDate,
    String? terms,
    ApprovalStatus? status,
    bool? isActive,
    String? rejectionReason,
    bool clearRejectionReason = false,
  }) =>
      WorkshopOffer(
        id: id ?? this.id,
        workshopId: workshopId ?? this.workshopId,
        title: title ?? this.title,
        description: description ?? this.description,
        applicableServiceName: applicableServiceName ?? this.applicableServiceName,
        originalPrice: originalPrice ?? this.originalPrice,
        offerPrice: offerPrice ?? this.offerPrice,
        discountPercent: discountPercent ?? this.discountPercent,
        startDate: startDate ?? this.startDate,
        endDate: endDate ?? this.endDate,
        terms: terms ?? this.terms,
        status: status ?? this.status,
        isActive: isActive ?? this.isActive,
        rejectionReason: clearRejectionReason ? null : (rejectionReason ?? this.rejectionReason),
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'title': title,
        'description': description,
        'applicableServiceName': applicableServiceName,
        'originalPrice': originalPrice,
        'offerPrice': offerPrice,
        'discountPercent': discountPercent,
        'startDate': startDate,
        'endDate': endDate,
        'terms': terms,
        'status': status.name,
        'isActive': isActive,
        'rejectionReason': rejectionReason,
      };

  factory WorkshopOffer.fromJson(Map<String, dynamic> j) => WorkshopOffer(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        title: j['title'] ?? '',
        description: j['description'] ?? '',
        applicableServiceName: j['applicableServiceName'] ?? '',
        originalPrice: (j['originalPrice'] as num?)?.toInt() ?? 0,
        offerPrice: (j['offerPrice'] as num?)?.toInt() ?? 0,
        discountPercent: (j['discountPercent'] as num?)?.toInt() ?? 0,
        startDate: j['startDate'] ?? '',
        endDate: j['endDate'] ?? '',
        terms: j['terms'] ?? '',
        status: ApprovalStatus.values.firstWhere((e) => e.name == j['status'], orElse: () => ApprovalStatus.pending),
        isActive: j['isActive'] ?? true,
        rejectionReason: j['rejectionReason'],
      );
}

class WorkshopService {
  final String id;
  final String categoryId;
  final String name;
  final String description;
  final int durationMinutes;
  final int standardPrice;
  final int? offerPrice;
  final bool isAvailable;
  final ApprovalStatus approvalStatus;
  final String? rejectionReason;
  final bool isDeleted;

  const WorkshopService({
    required this.id,
    required this.categoryId,
    required this.name,
    required this.description,
    required this.durationMinutes,
    required this.standardPrice,
    this.offerPrice,
    this.isAvailable = true,
    this.approvalStatus = ApprovalStatus.approved,
    this.rejectionReason,
    this.isDeleted = false,
  });

  int get effectivePrice => offerPrice ?? standardPrice;
  bool get hasDiscount => offerPrice != null && offerPrice! < standardPrice;
  int get discountPercent {
    if (offerPrice != null && standardPrice > 0 && offerPrice! < standardPrice) {
      return (((standardPrice - offerPrice!) / standardPrice) * 100).round();
    }
    return 0;
  }

  WorkshopService copyWith({
    String? id,
    String? categoryId,
    String? name,
    String? description,
    int? durationMinutes,
    int? standardPrice,
    int? offerPrice,
    bool clearOfferPrice = false,
    bool? isAvailable,
    ApprovalStatus? approvalStatus,
    String? rejectionReason,
    bool clearRejectionReason = false,
    bool? isDeleted,
  }) =>
      WorkshopService(
        id: id ?? this.id,
        categoryId: categoryId ?? this.categoryId,
        name: name ?? this.name,
        description: description ?? this.description,
        durationMinutes: durationMinutes ?? this.durationMinutes,
        standardPrice: standardPrice ?? this.standardPrice,
        offerPrice: clearOfferPrice ? null : (offerPrice ?? this.offerPrice),
        isAvailable: isAvailable ?? this.isAvailable,
        approvalStatus: approvalStatus ?? this.approvalStatus,
        rejectionReason: clearRejectionReason ? null : (rejectionReason ?? this.rejectionReason),
        isDeleted: isDeleted ?? this.isDeleted,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'categoryId': categoryId,
        'name': name,
        'description': description,
        'durationMinutes': durationMinutes,
        'standardPrice': standardPrice,
        'offerPrice': offerPrice,
        'isAvailable': isAvailable,
        'approvalStatus': approvalStatus.name,
        'rejectionReason': rejectionReason,
        'isDeleted': isDeleted,
      };

  factory WorkshopService.fromJson(Map<String, dynamic> j) => WorkshopService(
        id: j['id'] ?? '',
        categoryId: j['categoryId'] ?? '',
        name: j['name'] ?? '',
        description: j['description'] ?? '',
        durationMinutes: (j['durationMinutes'] as num?)?.toInt() ?? 30,
        standardPrice: (j['standardPrice'] as num?)?.toInt() ?? 0,
        offerPrice: (j['offerPrice'] as num?)?.toInt(),
        isAvailable: j['isAvailable'] ?? true,
        approvalStatus: _parseApprovalStatus(j['approvalStatus'], fallback: ApprovalStatus.approved),
        rejectionReason: j['rejectionReason'],
        isDeleted: j['isDeleted'] ?? false,
      );
}

class ApprovalRequest {
  final String id;
  final String workshopId;
  final String workshopName;
  final String userId;
  final ApprovalRequestType requestType;
  final String entityId;
  final String title;
  final String description;
  final String? previousValue;
  final String proposedValue;
  final ApprovalStatus status;
  final String? adminComments;
  final String createdAt;
  final String updatedAt;
  final WorkshopService? servicePayload;
  final WorkshopOffer? offerPayload;
  final WorkshopProfileUpdate? profilePayload;

  const ApprovalRequest({
    required this.id,
    required this.workshopId,
    required this.workshopName,
    required this.userId,
    required this.requestType,
    required this.entityId,
    required this.title,
    required this.description,
    this.previousValue,
    required this.proposedValue,
    this.status = ApprovalStatus.pending,
    this.adminComments,
    required this.createdAt,
    required this.updatedAt,
    this.servicePayload,
    this.offerPayload,
    this.profilePayload,
  });

  ApprovalRequest copyWith({
    ApprovalStatus? status,
    String? adminComments,
    String? updatedAt,
  }) =>
      ApprovalRequest(
        id: id,
        workshopId: workshopId,
        workshopName: workshopName,
        userId: userId,
        requestType: requestType,
        entityId: entityId,
        title: title,
        description: description,
        previousValue: previousValue,
        proposedValue: proposedValue,
        status: status ?? this.status,
        adminComments: adminComments ?? this.adminComments,
        createdAt: createdAt,
        updatedAt: updatedAt ?? this.updatedAt,
        servicePayload: servicePayload,
        offerPayload: offerPayload,
        profilePayload: profilePayload,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'workshopName': workshopName,
        'userId': userId,
        'requestType': requestType.name,
        'entityId': entityId,
        'title': title,
        'description': description,
        'previousValue': previousValue,
        'proposedValue': proposedValue,
        'status': status.name,
        'adminComments': adminComments,
        'createdAt': createdAt,
        'updatedAt': updatedAt,
        'servicePayload': servicePayload?.toJson(),
        'offerPayload': offerPayload?.toJson(),
        'profilePayload': profilePayload?.toJson(),
      };

  factory ApprovalRequest.fromJson(Map<String, dynamic> j) => ApprovalRequest(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        workshopName: j['workshopName'] ?? '',
        userId: j['userId'] ?? '',
        requestType: ApprovalRequestType.values.firstWhere((e) => e.name == j['requestType'], orElse: () => ApprovalRequestType.newService),
        entityId: j['entityId'] ?? '',
        title: j['title'] ?? '',
        description: j['description'] ?? '',
        previousValue: j['previousValue'],
        proposedValue: j['proposedValue'] ?? '',
        status: ApprovalStatus.values.firstWhere((e) => e.name == j['status'], orElse: () => ApprovalStatus.pending),
        adminComments: j['adminComments'],
        createdAt: j['createdAt'] ?? '',
        updatedAt: j['updatedAt'] ?? '',
        servicePayload: j['servicePayload'] != null ? WorkshopService.fromJson(Map<String, dynamic>.from(j['servicePayload'])) : null,
        offerPayload: j['offerPayload'] != null ? WorkshopOffer.fromJson(Map<String, dynamic>.from(j['offerPayload'])) : null,
        profilePayload: j['profilePayload'] != null ? WorkshopProfileUpdate.fromJson(Map<String, dynamic>.from(j['profilePayload'])) : null,
      );
}

class WorkshopRegistrationRequest {
  final String referenceNumber;
  final String workshopName;
  final String ownerName;
  final String email;
  final String phone;
  final String address;
  final String city;
  final String state;
  final String gstNumber;
  final String authProvider;
  final ApprovalStatus status;
  final String emailNotificationStatus;
  final String? rejectionReason;
  final String? approvedWorkshopId;
  final String createdAt;
  final String updatedAt;

  const WorkshopRegistrationRequest({
    required this.referenceNumber,
    required this.workshopName,
    required this.ownerName,
    required this.email,
    required this.phone,
    this.address = '',
    this.city = '',
    this.state = '',
    this.gstNumber = '',
    this.authProvider = 'EMAIL_PASSWORD',
    this.status = ApprovalStatus.pending,
    this.emailNotificationStatus = 'QUEUED',
    this.rejectionReason,
    this.approvedWorkshopId,
    this.createdAt = '',
    this.updatedAt = '',
  });

  WorkshopRegistrationRequest copyWith({
    ApprovalStatus? status,
    String? emailNotificationStatus,
    String? rejectionReason,
    String? approvedWorkshopId,
    String? updatedAt,
  }) =>
      WorkshopRegistrationRequest(
        referenceNumber: referenceNumber,
        workshopName: workshopName,
        ownerName: ownerName,
        email: email,
        phone: phone,
        address: address,
        city: city,
        state: state,
        gstNumber: gstNumber,
        authProvider: authProvider,
        status: status ?? this.status,
        emailNotificationStatus: emailNotificationStatus ?? this.emailNotificationStatus,
        rejectionReason: rejectionReason ?? this.rejectionReason,
        approvedWorkshopId: approvedWorkshopId ?? this.approvedWorkshopId,
        createdAt: createdAt,
        updatedAt: updatedAt ?? this.updatedAt,
      );

  Map<String, dynamic> toJson() => {
        'id': referenceNumber,
        'referenceNumber': referenceNumber,
        'workshopName': workshopName,
        'ownerName': ownerName,
        'email': email,
        'phone': phone,
        'address': address,
        'city': city,
        'state': state,
        'gstNumber': gstNumber,
        'authProvider': authProvider,
        'status': status == ApprovalStatus.pending
            ? 'PENDING_VERIFICATION'
            : (status == ApprovalStatus.approved ? 'APPROVED' : 'REJECTED'),
        'emailNotificationStatus': emailNotificationStatus,
        if (rejectionReason != null) 'rejectionReason': rejectionReason,
        if (approvedWorkshopId != null) 'approvedWorkshopId': approvedWorkshopId,
        'createdAt': createdAt,
        'updatedAt': updatedAt,
      };

  static String _parseTimestamp(dynamic value) {
    if (value == null) return '';
    if (value is String) return value;
    if (value is DateTime) return value.toIso8601String();
    return value.toString();
  }

  static ApprovalStatus _parseRegStatus(dynamic raw) {
    final normalized = (raw ?? '').toString().trim().toUpperCase();
    if (normalized == 'APPROVED') return ApprovalStatus.approved;
    if (normalized == 'REJECTED') return ApprovalStatus.rejected;
    return ApprovalStatus.pending;
  }

  factory WorkshopRegistrationRequest.fromJson(Map<String, dynamic> j) => WorkshopRegistrationRequest(
        referenceNumber: (j['referenceNumber'] ?? j['id'] ?? '').toString(),
        workshopName: (j['workshopName'] ?? '').toString(),
        ownerName: (j['ownerName'] ?? '').toString(),
        email: (j['email'] ?? '').toString(),
        phone: (j['phone'] ?? '').toString(),
        address: (j['address'] ?? '').toString(),
        city: (j['city'] ?? '').toString(),
        state: (j['state'] ?? '').toString(),
        gstNumber: (j['gstNumber'] ?? '').toString(),
        authProvider: (j['authProvider'] ?? 'EMAIL_PASSWORD').toString(),
        status: _parseRegStatus(j['status']),
        emailNotificationStatus: (j['emailNotificationStatus'] ?? 'QUEUED').toString(),
        rejectionReason: j['rejectionReason']?.toString(),
        approvedWorkshopId: j['approvedWorkshopId']?.toString(),
        createdAt: _parseTimestamp(j['createdAt']),
        updatedAt: _parseTimestamp(j['updatedAt']),
      );
}

class AppNotification {
  final String id;
  final String? recipientUserId;
  final UserRole recipientRole;
  final String? workshopId;
  final String title;
  final String message;
  final String type;
  final String timestamp;
  final bool isRead;

  const AppNotification({
    required this.id,
    this.recipientUserId,
    required this.recipientRole,
    this.workshopId,
    required this.title,
    required this.message,
    this.type = 'SYSTEM',
    required this.timestamp,
    this.isRead = false,
  });

  AppNotification copyWith({bool? isRead}) => AppNotification(
        id: id,
        recipientUserId: recipientUserId,
        recipientRole: recipientRole,
        workshopId: workshopId,
        title: title,
        message: message,
        type: type,
        timestamp: timestamp,
        isRead: isRead ?? this.isRead,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'recipientUserId': recipientUserId,
        'recipientRole': recipientRole.name,
        'workshopId': workshopId,
        'title': title,
        'message': message,
        'type': type,
        'timestamp': timestamp,
        'isRead': isRead,
      };

  factory AppNotification.fromJson(Map<String, dynamic> j) => AppNotification(
        id: j['id'] ?? '',
        recipientUserId: j['recipientUserId'],
        recipientRole: UserRole.values.firstWhere((e) => e.name == j['recipientRole'], orElse: () => UserRole.customer),
        workshopId: j['workshopId'],
        title: j['title'] ?? '',
        message: j['message'] ?? '',
        type: j['type'] ?? 'SYSTEM',
        timestamp: j['timestamp'] ?? '',
        isRead: j['isRead'] ?? false,
      );
}

// Vehicles & service categories

enum VehicleType { car, suv, bike, commercial }

extension VehicleTypeX on VehicleType {
  String get display {
    switch (this) {
      case VehicleType.car:
        return 'Car / Sedan';
      case VehicleType.suv:
        return 'SUV / MUV';
      case VehicleType.bike:
        return '2-Wheeler';
      case VehicleType.commercial:
        return 'Commercial';
    }
  }
}

enum FuelType { petrol, diesel, cng, ev, hybrid }

extension FuelTypeX on FuelType {
  String get display {
    switch (this) {
      case FuelType.petrol:
        return 'Petrol';
      case FuelType.diesel:
        return 'Diesel';
      case FuelType.cng:
        return 'CNG';
      case FuelType.ev:
        return 'Electric (EV)';
      case FuelType.hybrid:
        return 'Hybrid';
    }
  }
}

class Vehicle {
  final String id;
  final String make;
  final String model;
  final int year;
  final VehicleType type;
  final FuelType fuelType;
  final String regNumber;
  final String tyreSize;
  final int odometerKm;
  final String lastServiceDate;
  final String insuranceExpiryDate;
  final String pollutionExpiryDate;
  final bool isDefault;
  final String customerId;
  final String variant;
  final String nextServiceDate;
  final int nextServiceKm;

  const Vehicle({
    required this.id,
    required this.make,
    required this.model,
    required this.year,
    required this.type,
    required this.fuelType,
    required this.regNumber,
    this.tyreSize = '195/65 R15',
    this.odometerKm = 24500,
    this.lastServiceDate = '12 Aug 2026',
    this.insuranceExpiryDate = '15 Nov 2026',
    this.pollutionExpiryDate = '28 Oct 2026',
    this.isDefault = false,
    this.customerId = '',
    this.variant = '',
    this.nextServiceDate = '',
    this.nextServiceKm = 0,
  });

  String get registrationNumber => regNumber.replaceAll(' ', '').toUpperCase();

  Vehicle copyWith({
    String? id,
    String? make,
    String? model,
    int? year,
    VehicleType? type,
    FuelType? fuelType,
    String? regNumber,
    String? tyreSize,
    int? odometerKm,
    String? lastServiceDate,
    String? insuranceExpiryDate,
    String? pollutionExpiryDate,
    bool? isDefault,
    String? customerId,
    String? variant,
    String? nextServiceDate,
    int? nextServiceKm,
  }) =>
      Vehicle(
        id: id ?? this.id,
        make: make ?? this.make,
        model: model ?? this.model,
        year: year ?? this.year,
        type: type ?? this.type,
        fuelType: fuelType ?? this.fuelType,
        regNumber: regNumber ?? this.regNumber,
        tyreSize: tyreSize ?? this.tyreSize,
        odometerKm: odometerKm ?? this.odometerKm,
        lastServiceDate: lastServiceDate ?? this.lastServiceDate,
        insuranceExpiryDate: insuranceExpiryDate ?? this.insuranceExpiryDate,
        pollutionExpiryDate: pollutionExpiryDate ?? this.pollutionExpiryDate,
        isDefault: isDefault ?? this.isDefault,
        customerId: customerId ?? this.customerId,
        variant: variant ?? this.variant,
        nextServiceDate: nextServiceDate ?? this.nextServiceDate,
        nextServiceKm: nextServiceKm ?? this.nextServiceKm,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'make': make,
        'model': model,
        'year': year,
        'type': type.name,
        'fuelType': fuelType.name,
        'regNumber': regNumber,
        'tyreSize': tyreSize,
        'odometerKm': odometerKm,
        'lastServiceDate': lastServiceDate,
        'insuranceExpiryDate': insuranceExpiryDate,
        'pollutionExpiryDate': pollutionExpiryDate,
        'isDefault': isDefault,
        'customerId': customerId,
        'userId': customerId,
        'variant': variant,
        'nextServiceDate': nextServiceDate,
        'nextServiceKm': nextServiceKm,
      };

  factory Vehicle.fromJson(Map<String, dynamic> j) => Vehicle(
        id: j['id'] ?? '',
        make: j['make'] ?? '',
        model: j['model'] ?? '',
        year: (j['year'] as num?)?.toInt() ?? 2022,
        type: VehicleType.values.firstWhere((e) => e.name == j['type'], orElse: () => VehicleType.car),
        fuelType: FuelType.values.firstWhere((e) => e.name == j['fuelType'], orElse: () => FuelType.petrol),
        regNumber: j['regNumber'] ?? '',
        tyreSize: j['tyreSize'] ?? '195/65 R15',
        odometerKm: (j['odometerKm'] as num?)?.toInt() ?? 24500,
        lastServiceDate: j['lastServiceDate'] ?? '12 Aug 2026',
        insuranceExpiryDate: j['insuranceExpiryDate'] ?? '15 Nov 2026',
        pollutionExpiryDate: j['pollutionExpiryDate'] ?? '28 Oct 2026',
        isDefault: j['isDefault'] ?? false,
        customerId: j['customerId'] ?? '',
        variant: j['variant'] ?? '',
        nextServiceDate: j['nextServiceDate'] ?? '',
        nextServiceKm: (j['nextServiceKm'] as num?)?.toInt() ?? 0,
      );
}

class ServiceCategory {
  final String id;
  final String name;
  final String iconName;
  final String description;
  final int startingPrice;
  final bool isPopular;

  const ServiceCategory({
    required this.id,
    required this.name,
    required this.iconName,
    required this.description,
    required this.startingPrice,
    this.isPopular = false,
  });

  String get assetImagePath {
    switch (id) {
      case 'cat_align':
        return 'assets/images/cat_wheel_alignment.png';
      case 'cat_tyre':
        return 'assets/images/cat_tyre_nitrogen.png';
      case 'cat_wash':
        return 'assets/images/cat_foam_wash.png';
      case 'cat_detail':
        return 'assets/images/cat_ceramic_detailing.png';
      case 'cat_service':
        return 'assets/images/cat_periodic_service.png';
      case 'cat_battery':
        return 'assets/images/cat_battery_electrics.png';
      case 'cat_ac':
        return 'assets/images/cat_ac_repair.png';
      case 'cat_dent':
        return 'assets/images/cat_denting_painting.png';
      case 'cat_parts':
        return 'assets/images/cat_parts_spares.png';
      default:
        return 'assets/images/cat_periodic_service.png';
    }
  }
}

class Workshop {
  final String id;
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
  final double distanceKm;
  final String geohash;
  final double rating;
  final int reviewCount;
  final int startingPrice;
  final bool isVerified;
  final bool isOpen;
  final String openingHours;
  final String weeklyHolidays;
  final String about;
  final List<String> amenities;
  final List<String> categories;
  final List<WorkshopService> services;
  final List<WorkshopOffer> offers;
  final String? activeOfferText;
  final String gstNumber;
  final bool isGstVerified;
  final bool isGstUnregistered;
  final int unsettledEarnings;
  final ApprovalStatus approvalStatus;
  final WorkshopBankingDetails? bankingDetails;
  final String registrationDate;
  final bool isActive;
  final bool isDoorstepAvailable;
  final String? logoBase64;
  final bool allowNegativeStock;
  final String? upiId;
  final List<String> workingDays;
  final List<String> availableTimeSlots;
  final List<String> disabledTimeSlots;
  final List<String> holidayDates;
  final bool isShopEnabled;
  final bool isProEnabled;

  const Workshop({
    required this.id,
    required this.name,
    required this.ownerName,
    this.ownerUserId = '',
    required this.phone,
    this.email = 'support@nandhiapp.co.in',
    required this.address,
    required this.locality,
    this.city = 'Coimbatore',
    this.state = 'Tamil Nadu',
    this.pincode = '641004',
    required this.latitude,
    required this.longitude,
    required this.distanceKm,
    this.geohash = '',
    required this.rating,
    required this.reviewCount,
    required this.startingPrice,
    this.isVerified = true,
    this.isOpen = true,
    this.openingHours = '08:30 AM - 08:30 PM',
    this.weeklyHolidays = 'None (Open 7 Days)',
    this.about = 'Premier automotive care centre equipped with 3D alignment sensors, nitrogen plant, foam detailing stations, and OEM diagnostic scanners.',
    this.amenities = const ['AC Lounge', 'Wi-Fi', 'UPI / Card Accepted', 'Customer CCTV View'],
    required this.categories,
    required this.services,
    this.offers = const [],
    this.activeOfferText,
    this.gstNumber = '',
    this.isGstVerified = false,
    this.isGstUnregistered = false,
    this.unsettledEarnings = 0,
    this.approvalStatus = ApprovalStatus.approved,
    this.bankingDetails,
    this.registrationDate = '15 Jan 2026',
    this.isActive = true,
    this.isDoorstepAvailable = true,
    this.logoBase64,
    this.allowNegativeStock = false,
    this.upiId,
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
    this.isShopEnabled = false,
    this.isProEnabled = false,
  });

  String? get resolvedUpiId => upiId ?? bankingDetails?.upiId;
  List<String> get enabledTimeSlots => availableTimeSlots.where((s) => !disabledTimeSlots.contains(s)).toList();

  Workshop copyWith({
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
    double? distanceKm,
    String? geohash,
    double? rating,
    int? reviewCount,
    int? startingPrice,
    bool? isVerified,
    bool? isOpen,
    String? openingHours,
    String? weeklyHolidays,
    String? about,
    List<String>? amenities,
    List<String>? categories,
    List<WorkshopService>? services,
    List<WorkshopOffer>? offers,
    String? activeOfferText,
    bool clearActiveOfferText = false,
    String? gstNumber,
    bool? isGstVerified,
    bool? isGstUnregistered,
    int? unsettledEarnings,
    ApprovalStatus? approvalStatus,
    WorkshopBankingDetails? bankingDetails,
    bool? isActive,
    bool? isDoorstepAvailable,
    String? logoBase64,
    bool? allowNegativeStock,
    String? upiId,
    List<String>? workingDays,
    List<String>? availableTimeSlots,
    List<String>? disabledTimeSlots,
    List<String>? holidayDates,
    bool? isShopEnabled,
    bool? isProEnabled,
  }) =>
      Workshop(
        id: id,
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
        distanceKm: distanceKm ?? this.distanceKm,
        geohash: geohash ?? this.geohash,
        rating: rating ?? this.rating,
        reviewCount: reviewCount ?? this.reviewCount,
        startingPrice: startingPrice ?? this.startingPrice,
        isVerified: isVerified ?? this.isVerified,
        isOpen: isOpen ?? this.isOpen,
        openingHours: openingHours ?? this.openingHours,
        weeklyHolidays: weeklyHolidays ?? this.weeklyHolidays,
        about: about ?? this.about,
        amenities: amenities ?? this.amenities,
        categories: categories ?? this.categories,
        services: services ?? this.services,
        offers: offers ?? this.offers,
        activeOfferText: clearActiveOfferText ? null : (activeOfferText ?? this.activeOfferText),
        gstNumber: gstNumber ?? this.gstNumber,
        isGstVerified: isGstVerified ?? this.isGstVerified,
        isGstUnregistered: isGstUnregistered ?? this.isGstUnregistered,
        unsettledEarnings: unsettledEarnings ?? this.unsettledEarnings,
        approvalStatus: approvalStatus ?? this.approvalStatus,
        bankingDetails: bankingDetails ?? this.bankingDetails,
        registrationDate: registrationDate,
        isActive: isActive ?? this.isActive,
        isDoorstepAvailable: isDoorstepAvailable ?? this.isDoorstepAvailable,
        logoBase64: logoBase64 ?? this.logoBase64,
        allowNegativeStock: allowNegativeStock ?? this.allowNegativeStock,
        upiId: upiId ?? this.upiId,
        workingDays: workingDays ?? this.workingDays,
        availableTimeSlots: availableTimeSlots ?? this.availableTimeSlots,
        disabledTimeSlots: disabledTimeSlots ?? this.disabledTimeSlots,
        holidayDates: holidayDates ?? this.holidayDates,
        isShopEnabled: isShopEnabled ?? this.isShopEnabled,
        isProEnabled: isProEnabled ?? this.isProEnabled,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'name': name,
        'ownerName': ownerName,
        'ownerUserId': ownerUserId,
        'phone': phone,
        'email': email,
        'address': address,
        'locality': locality,
        'city': city,
        'state': state,
        'pincode': pincode,
        'latitude': latitude,
        'longitude': longitude,
        'distanceKm': distanceKm,
        'geohash': geohash,
        'rating': rating,
        'reviewCount': reviewCount,
        'startingPrice': startingPrice,
        'isVerified': isVerified,
        'isOpen': isOpen,
        'openingHours': openingHours,
        'weeklyHolidays': weeklyHolidays,
        'about': about,
        'amenities': amenities,
        'categories': categories,
        'services': services.map((s) => s.toJson()).toList(),
        'offers': offers.map((o) => o.toJson()).toList(),
        'activeOfferText': activeOfferText,
        'gstNumber': gstNumber,
        'isGstVerified': isGstVerified,
        'isGstUnregistered': isGstUnregistered,
        'unsettledEarnings': unsettledEarnings,
        'approvalStatus': approvalStatus.name,
        'bankingDetails': bankingDetails?.toJson(),
        'registrationDate': registrationDate,
        'isActive': isActive,
        'isDoorstepAvailable': isDoorstepAvailable,
        'logoBase64': logoBase64,
        'allowNegativeStock': allowNegativeStock,
        'upiId': upiId,
        'workingDays': workingDays,
        'availableTimeSlots': availableTimeSlots,
        'disabledTimeSlots': disabledTimeSlots,
        'holidayDates': holidayDates,
        'isShopEnabled': isShopEnabled,
        'isProEnabled': isProEnabled,
      };

  factory Workshop.fromJson(Map<String, dynamic> j) => Workshop(
        id: j['id'] ?? '',
        name: j['name'] ?? '',
        ownerName: j['ownerName'] ?? '',
        ownerUserId: j['ownerUserId'] ?? '',
        phone: j['phone'] ?? '',
        email: j['email'] ?? 'support@nandhiapp.co.in',
        address: j['address'] ?? '',
        locality: j['locality'] ?? '',
        city: j['city'] ?? 'Coimbatore',
        state: j['state'] ?? 'Tamil Nadu',
        pincode: j['pincode'] ?? '641004',
        latitude: (j['latitude'] as num?)?.toDouble() ?? 11.0168,
        longitude: (j['longitude'] as num?)?.toDouble() ?? 76.9558,
        distanceKm: (j['distanceKm'] as num?)?.toDouble() ?? 2.0,
        geohash: j['geohash'] ?? '',
        rating: (j['rating'] as num?)?.toDouble() ?? 4.7,
        reviewCount: (j['reviewCount'] as num?)?.toInt() ?? 0,
        startingPrice: (j['startingPrice'] as num?)?.toInt() ?? 399,
        isVerified: j['isVerified'] ?? true,
        isOpen: j['isOpen'] ?? true,
        openingHours: j['openingHours'] ?? '08:30 AM - 08:30 PM',
        weeklyHolidays: j['weeklyHolidays'] ?? 'None',
        about: j['about'] ?? '',
        amenities: List<String>.from(j['amenities'] ?? const []),
        categories: List<String>.from(j['categories'] ?? const []),
        services: (j['services'] as List? ?? const []).map((e) => WorkshopService.fromJson(Map<String, dynamic>.from(e))).toList(),
        offers: (j['offers'] as List? ?? const []).map((e) => WorkshopOffer.fromJson(Map<String, dynamic>.from(e))).toList(),
        activeOfferText: j['activeOfferText'],
        gstNumber: j['gstNumber'] ?? '',
        isGstVerified: j['isGstVerified'] ?? false,
        isGstUnregistered: j['isGstUnregistered'] ?? false,
        unsettledEarnings: (j['unsettledEarnings'] as num?)?.toInt() ?? 0,
        approvalStatus: _parseApprovalStatus(j['approvalStatus'], fallback: ApprovalStatus.approved),
        bankingDetails: j['bankingDetails'] != null ? WorkshopBankingDetails.fromJson(Map<String, dynamic>.from(j['bankingDetails'])) : null,
        registrationDate: j['registrationDate'] ?? '15 Jan 2026',
        isActive: j['isActive'] ?? true,
        isDoorstepAvailable: j['isDoorstepAvailable'] ?? true,
        logoBase64: j['logoBase64'],
        allowNegativeStock: j['allowNegativeStock'] ?? false,
        upiId: j['upiId'],
        workingDays: List<String>.from(j['workingDays'] ?? const ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday']),
        availableTimeSlots: List<String>.from(j['availableTimeSlots'] ?? const ['09:30 AM - 10:30 AM', '11:30 AM - 12:30 PM', '02:00 PM - 03:00 PM', '03:30 PM - 04:30 PM', '05:00 PM - 06:00 PM']),
        disabledTimeSlots: List<String>.from(j['disabledTimeSlots'] ?? const []),
        holidayDates: List<String>.from(j['holidayDates'] ?? const []),
        isShopEnabled: j['isShopEnabled'] ?? false,
        isProEnabled: j['isProEnabled'] ?? false,
      );
}

class VahanVehicleDetails {
  final String regNumber;
  final String make;
  final String model;
  final int year;
  final VehicleType vehicleType;
  final FuelType fuelType;
  final String tyreSize;
  final String registrationDate;
  final String insuranceExpiryDate;
  final String pollutionExpiryDate;
  final String fitnessExpiryDate;
  final String rtoOffice;
  final String ownerNameMasked;

  const VahanVehicleDetails({
    required this.regNumber,
    required this.make,
    required this.model,
    required this.year,
    required this.vehicleType,
    required this.fuelType,
    required this.tyreSize,
    required this.registrationDate,
    required this.insuranceExpiryDate,
    required this.pollutionExpiryDate,
    required this.fitnessExpiryDate,
    required this.rtoOffice,
    this.ownerNameMasked = 'R*** P******',
  });
}

// Bookings, invoices & rewards

enum BookingStatus {
  requested('Pending Confirmation'),
  accepted('Workshop Accepted'),
  vehicleReceived('Vehicle Received'),
  serviceStarted('Service in Progress'),
  serviceCompleted('Service Completed'),
  readyForPickup('Ready for Pickup'),
  delivered('Delivered & Closed'),
  cancelled('Cancelled');

  final String display;
  const BookingStatus(this.display);
}

extension BookingStatusX on BookingStatus {
  bool get isOngoing => this != BookingStatus.delivered && this != BookingStatus.cancelled;

  static BookingStatus parseWire(dynamic raw, {BookingStatus fallback = BookingStatus.requested}) {
    final normalized = (raw ?? '').toString().trim().replaceAll('_', '').toLowerCase();
    if (normalized.isEmpty) return fallback;
    return BookingStatus.values.firstWhere(
      (e) => e.name.toLowerCase() == normalized,
      orElse: () => fallback,
    );
  }
}

class StatusHistoryItem {
  final BookingStatus? previousStatus;
  final BookingStatus newStatus;
  final String date;
  final String time;
  final String changedBy;
  final String? serviceAdvisor;

  const StatusHistoryItem({
    this.previousStatus,
    required this.newStatus,
    required this.date,
    required this.time,
    required this.changedBy,
    this.serviceAdvisor,
  });

  Map<String, dynamic> toJson() => {
        'previousStatus': previousStatus?.name,
        'newStatus': newStatus.name,
        'date': date,
        'time': time,
        'changedBy': changedBy,
        'serviceAdvisor': serviceAdvisor,
      };

  factory StatusHistoryItem.fromJson(Map<String, dynamic> j) => StatusHistoryItem(
        previousStatus: j['previousStatus'] != null
            ? BookingStatusX.parseWire(j['previousStatus'])
            : null,
        newStatus: BookingStatusX.parseWire(j['newStatus']),
        date: j['date'] ?? '',
        time: j['time'] ?? '',
        changedBy: j['changedBy'] ?? '',
        serviceAdvisor: j['serviceAdvisor'],
      );
}

class BookingTimelineItem {
  final BookingStatus status;
  final String title;
  final String time;
  final String note;
  final bool isCompleted;
  final String? serviceAdvisor;

  const BookingTimelineItem({
    required this.status,
    required this.title,
    required this.time,
    required this.note,
    required this.isCompleted,
    this.serviceAdvisor,
  });

  BookingTimelineItem copyWith({
    String? title,
    String? time,
    String? note,
    bool? isCompleted,
    String? serviceAdvisor,
  }) =>
      BookingTimelineItem(
        status: status,
        title: title ?? this.title,
        time: time ?? this.time,
        note: note ?? this.note,
        isCompleted: isCompleted ?? this.isCompleted,
        serviceAdvisor: serviceAdvisor ?? this.serviceAdvisor,
      );

  Map<String, dynamic> toJson() => {
        'status': status.name,
        'title': title,
        'time': time,
        'note': note,
        'isCompleted': isCompleted,
        'serviceAdvisor': serviceAdvisor,
      };

  factory BookingTimelineItem.fromJson(Map<String, dynamic> j) => BookingTimelineItem(
        status: BookingStatusX.parseWire(j['status']),
        title: j['title'] ?? '',
        time: j['time'] ?? '',
        note: j['note'] ?? '',
        isCompleted: j['isCompleted'] ?? false,
        serviceAdvisor: j['serviceAdvisor'],
      );
}

class Invoice {
  final String invoiceNumber;
  final String date;
  final int partsTotal;
  final int labourTotal;
  final int discountTotal;
  final int gstAmount;
  final int grandTotal;
  final String paymentMode;
  final bool isPaid;
  final String workshopGstin;

  const Invoice({
    required this.invoiceNumber,
    required this.date,
    required this.partsTotal,
    required this.labourTotal,
    required this.discountTotal,
    required this.gstAmount,
    required this.grandTotal,
    required this.paymentMode,
    required this.isPaid,
    this.workshopGstin = '33AABCN1234F1Z5',
  });

  int get subtotal => partsTotal + labourTotal;
  int get cgst => gstAmount ~/ 2;
  int get sgst => gstAmount - cgst;

  Invoice copyWith({bool? isPaid, String? paymentMode}) => Invoice(
        invoiceNumber: invoiceNumber,
        date: date,
        partsTotal: partsTotal,
        labourTotal: labourTotal,
        discountTotal: discountTotal,
        gstAmount: gstAmount,
        grandTotal: grandTotal,
        paymentMode: paymentMode ?? this.paymentMode,
        isPaid: isPaid ?? this.isPaid,
        workshopGstin: workshopGstin,
      );

  Map<String, dynamic> toJson() => {
        'invoiceNumber': invoiceNumber,
        'date': date,
        'partsTotal': partsTotal,
        'labourTotal': labourTotal,
        'discountTotal': discountTotal,
        'gstAmount': gstAmount,
        'grandTotal': grandTotal,
        'paymentMode': paymentMode,
        'isPaid': isPaid,
        'workshopGstin': workshopGstin,
      };

  factory Invoice.fromJson(Map<String, dynamic> j) => Invoice(
        invoiceNumber: j['invoiceNumber'] ?? '',
        date: j['date'] ?? '',
        partsTotal: (j['partsTotal'] as num?)?.toInt() ?? 0,
        labourTotal: (j['labourTotal'] as num?)?.toInt() ?? 0,
        discountTotal: (j['discountTotal'] as num?)?.toInt() ?? 0,
        gstAmount: (j['gstAmount'] as num?)?.toInt() ?? 0,
        grandTotal: (j['grandTotal'] as num?)?.toInt() ?? 0,
        paymentMode: j['paymentMode'] ?? 'Pay at Workshop',
        isPaid: j['isPaid'] ?? false,
        workshopGstin: j['workshopGstin'] ?? '33AABCN1234F1Z5',
      );
}

class Booking {
  final String id;
  final String bookingNumber;
  final String customerName;
  final String customerPhone;
  final String workshopId;
  final String workshopName;
  final String workshopPhone;
  final String workshopLocality;
  final Vehicle vehicle;
  final List<WorkshopService> services;
  final String scheduledDate;
  final String scheduledTimeSlot;
  final bool isPickupRequired;
  final String pickupAddress;
  final String customerNotes;
  final int subtotal;
  final int discountAmount;
  final int totalAmount;
  final String paymentMethod;
  final bool isPaid;
  final BookingStatus status;
  final List<BookingTimelineItem> timeline;
  final String createdAt;
  final Invoice? invoice;
  final bool hasReview;
  final String? serviceAdvisor;
  final String? technicianName;
  final BookingStatus? previousStatus;
  final List<StatusHistoryItem> statusHistory;
  final String customerId;
  final String? jobCardId;
  final List<EstimateLineItem> estimateItems;
  final EstimateStatus estimateStatus;
  final String estimateNote;

  const Booking({
    required this.id,
    required this.bookingNumber,
    required this.customerName,
    required this.customerPhone,
    required this.workshopId,
    required this.workshopName,
    required this.workshopPhone,
    required this.workshopLocality,
    required this.vehicle,
    required this.services,
    required this.scheduledDate,
    required this.scheduledTimeSlot,
    this.isPickupRequired = false,
    this.pickupAddress = '',
    this.customerNotes = '',
    required this.subtotal,
    this.discountAmount = 0,
    required this.totalAmount,
    this.paymentMethod = 'Pay at Workshop',
    this.isPaid = false,
    this.status = BookingStatus.requested,
    required this.timeline,
    required this.createdAt,
    this.invoice,
    this.hasReview = false,
    this.serviceAdvisor,
    this.technicianName,
    this.previousStatus,
    this.statusHistory = const [],
    this.customerId = '',
    this.jobCardId,
    this.estimateItems = const [],
    this.estimateStatus = EstimateStatus.none,
    this.estimateNote = '',
  });

  String get vehicleModel => '${vehicle.make} ${vehicle.model}'.trim();
  int get estimateTotal => estimateItems.fold<int>(0, (s, e) => s + e.amount);

  Booking copyWith({
    String? workshopName,
    String? scheduledDate,
    String? scheduledTimeSlot,
    BookingStatus? status,
    List<BookingTimelineItem>? timeline,
    Invoice? invoice,
    bool? isPaid,
    String? paymentMethod,
    bool? hasReview,
    String? serviceAdvisor,
    String? technicianName,
    BookingStatus? previousStatus,
    List<StatusHistoryItem>? statusHistory,
    String? jobCardId,
    int? totalAmount,
    int? subtotal,
    List<EstimateLineItem>? estimateItems,
    EstimateStatus? estimateStatus,
    String? estimateNote,
  }) =>
      Booking(
        id: id,
        bookingNumber: bookingNumber,
        customerName: customerName,
        customerPhone: customerPhone,
        workshopId: workshopId,
        workshopName: workshopName ?? this.workshopName,
        workshopPhone: workshopPhone,
        workshopLocality: workshopLocality,
        vehicle: vehicle,
        services: services,
        scheduledDate: scheduledDate ?? this.scheduledDate,
        scheduledTimeSlot: scheduledTimeSlot ?? this.scheduledTimeSlot,
        isPickupRequired: isPickupRequired,
        pickupAddress: pickupAddress,
        customerNotes: customerNotes,
        subtotal: subtotal ?? this.subtotal,
        discountAmount: discountAmount,
        totalAmount: totalAmount ?? this.totalAmount,
        paymentMethod: paymentMethod ?? this.paymentMethod,
        isPaid: isPaid ?? this.isPaid,
        status: status ?? this.status,
        timeline: timeline ?? this.timeline,
        createdAt: createdAt,
        invoice: invoice ?? this.invoice,
        hasReview: hasReview ?? this.hasReview,
        serviceAdvisor: serviceAdvisor ?? this.serviceAdvisor,
        technicianName: technicianName ?? this.technicianName,
        previousStatus: previousStatus ?? this.previousStatus,
        statusHistory: statusHistory ?? this.statusHistory,
        customerId: customerId,
        jobCardId: jobCardId ?? this.jobCardId,
        estimateItems: estimateItems ?? this.estimateItems,
        estimateStatus: estimateStatus ?? this.estimateStatus,
        estimateNote: estimateNote ?? this.estimateNote,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'bookingNumber': bookingNumber,
        'customerName': customerName,
        'customerPhone': customerPhone,
        'workshopId': workshopId,
        'workshopName': workshopName,
        'workshopPhone': workshopPhone,
        'workshopLocality': workshopLocality,
        'vehicle': vehicle.toJson(),
        'services': services.map((s) => s.toJson()).toList(),
        'scheduledDate': scheduledDate,
        'scheduledTimeSlot': scheduledTimeSlot,
        'isPickupRequired': isPickupRequired,
        'pickupAddress': pickupAddress,
        'customerNotes': customerNotes,
        'subtotal': subtotal,
        'discountAmount': discountAmount,
        'totalAmount': totalAmount,
        'paymentMethod': paymentMethod,
        'isPaid': isPaid,
        'status': status.name,
        'timeline': timeline.map((t) => t.toJson()).toList(),
        'createdAt': createdAt,
        'invoice': invoice?.toJson(),
        'hasReview': hasReview,
        'serviceAdvisor': serviceAdvisor,
        'technicianName': technicianName,
        'previousStatus': previousStatus?.name,
        'statusHistory': statusHistory.map((h) => h.toJson()).toList(),
        'customerId': customerId,
        'jobCardId': jobCardId,
        'estimateItems': estimateItems.map((e) => e.toJson()).toList(),
        'estimateStatus': estimateStatus.name,
        'estimateNote': estimateNote,
      };

  factory Booking.fromJson(Map<String, dynamic> j) => Booking(
        id: j['id'] ?? '',
        bookingNumber: j['bookingNumber'] ?? '',
        customerName: j['customerName'] ?? '',
        customerPhone: j['customerPhone'] ?? '',
        workshopId: j['workshopId'] ?? '',
        workshopName: j['workshopName'] ?? '',
        workshopPhone: j['workshopPhone'] ?? '',
        workshopLocality: j['workshopLocality'] ?? '',
        vehicle: Vehicle.fromJson(Map<String, dynamic>.from(j['vehicle'] ?? {})),
        services: (j['services'] as List? ?? const []).map((e) => WorkshopService.fromJson(Map<String, dynamic>.from(e))).toList(),
        scheduledDate: j['scheduledDate'] ?? '',
        scheduledTimeSlot: j['scheduledTimeSlot'] ?? '',
        isPickupRequired: j['isPickupRequired'] ?? false,
        pickupAddress: j['pickupAddress'] ?? '',
        customerNotes: j['customerNotes'] ?? '',
        subtotal: (j['subtotal'] as num?)?.toInt() ?? 0,
        discountAmount: (j['discountAmount'] as num?)?.toInt() ?? 0,
        totalAmount: (j['totalAmount'] as num?)?.toInt() ?? 0,
        paymentMethod: j['paymentMethod'] ?? 'Pay at Workshop',
        isPaid: j['isPaid'] ?? false,
        status: BookingStatusX.parseWire(j['status']),
        timeline: (j['timeline'] as List? ?? const []).map((e) => BookingTimelineItem.fromJson(Map<String, dynamic>.from(e))).toList(),
        createdAt: j['createdAtLabel']?.toString().isNotEmpty == true
            ? j['createdAtLabel'].toString()
            : (j['createdAt']?.toString() ?? ''),
        invoice: j['invoice'] != null ? Invoice.fromJson(Map<String, dynamic>.from(j['invoice'])) : null,
        hasReview: j['hasReview'] ?? false,
        serviceAdvisor: j['serviceAdvisor'],
        technicianName: j['technicianName'],
        previousStatus: j['previousStatus'] != null
            ? BookingStatusX.parseWire(j['previousStatus'])
            : null,
        statusHistory: (j['statusHistory'] as List? ?? const []).map((e) => StatusHistoryItem.fromJson(Map<String, dynamic>.from(e))).toList(),
        customerId: j['customerId'] ?? '',
        jobCardId: j['jobCardId'],
        estimateItems: (j['estimateItems'] as List? ?? const []).map((e) => EstimateLineItem.fromJson(Map<String, dynamic>.from(e))).toList(),
        estimateStatus: EstimateStatus.values.firstWhere(
          (e) => e.name.toLowerCase() == (j['estimateStatus'] ?? '').toString().trim().replaceAll('_', '').toLowerCase(),
          orElse: () => EstimateStatus.none,
        ),
        estimateNote: j['estimateNote'] ?? '',
      );
}

enum EstimateStatus {
  none('No Extra Estimate'),
  pendingApproval('Awaiting Customer Approval'),
  approved('Customer Approved'),
  rejected('Customer Declined');

  final String display;
  const EstimateStatus(this.display);
}

class EstimateLineItem {
  final String id;
  final String title;
  final String category; // SPARE or LABOUR
  final int amount;

  const EstimateLineItem({
    required this.id,
    required this.title,
    this.category = 'SPARE',
    required this.amount,
  });

  Map<String, dynamic> toJson() => {'id': id, 'title': title, 'category': category, 'amount': amount};
  factory EstimateLineItem.fromJson(Map<String, dynamic> j) => EstimateLineItem(
        id: j['id'] ?? '',
        title: j['title'] ?? '',
        category: j['category'] ?? 'SPARE',
        amount: (j['amount'] as num?)?.toInt() ?? 0,
      );
}

class RecentCancellationRecord {
  final String bookingId;
  final String bookingNumber;
  final BookingStatus previousStatus;
  final List<BookingTimelineItem> previousTimeline;
  final List<StatusHistoryItem> previousStatusHistory;
  final String remarks;
  final int expiresAtMs;

  const RecentCancellationRecord({
    required this.bookingId,
    required this.bookingNumber,
    required this.previousStatus,
    required this.previousTimeline,
    required this.previousStatusHistory,
    required this.remarks,
    required this.expiresAtMs,
  });
}

enum ReminderType {
  engineOil,
  wheelAlignment,
  tyreRotation,
  batteryCheck,
  insuranceRenewal,
  pollutionCertificate,
  acDisinfection,
  brakePads,
}

class MaintenanceReminder {
  final String id;
  final String vehicleId;
  final String vehicleName;
  final ReminderType type;
  final String title;
  final String dueInfo;
  final bool isUrgent;
  final bool isDismissed;
  final String userId;

  const MaintenanceReminder({
    required this.id,
    required this.vehicleId,
    required this.vehicleName,
    required this.type,
    required this.title,
    required this.dueInfo,
    this.isUrgent = false,
    this.isDismissed = false,
    this.userId = '',
  });

  MaintenanceReminder copyWith({bool? isDismissed, String? userId}) => MaintenanceReminder(
        id: id,
        vehicleId: vehicleId,
        vehicleName: vehicleName,
        type: type,
        title: title,
        dueInfo: dueInfo,
        isUrgent: isUrgent,
        isDismissed: isDismissed ?? this.isDismissed,
        userId: userId ?? this.userId,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'vehicleId': vehicleId,
        'vehicleName': vehicleName,
        'type': type.name,
        'title': title,
        'dueInfo': dueInfo,
        'isUrgent': isUrgent,
        'isDismissed': isDismissed,
        'userId': userId,
      };

  factory MaintenanceReminder.fromJson(Map<String, dynamic> j) => MaintenanceReminder(
        id: j['id'] ?? '',
        vehicleId: j['vehicleId'] ?? '',
        vehicleName: j['vehicleName'] ?? '',
        type: ReminderType.values.firstWhere(
          (e) => e.name == j['type'] || e.name.toUpperCase() == (j['type'] ?? '').toString().toUpperCase(),
          orElse: () => ReminderType.engineOil,
        ),
        title: j['title'] ?? '',
        dueInfo: j['dueInfo'] ?? '',
        isUrgent: j['isUrgent'] ?? false,
        isDismissed: j['isDismissed'] ?? false,
        userId: (j['userId'] ?? j['customerId'] ?? '').toString(),
      );
}

class Review {
  final String id;
  final String bookingId;
  final String workshopId;
  final String customerName;
  final String date;
  final int ratingQuality;
  final int ratingCleanliness;
  final int ratingBehaviour;
  final int ratingPrice;
  final double overallRating;
  final String comment;
  final String? workshopReply;
  final String customerId;

  const Review({
    required this.id,
    required this.bookingId,
    required this.workshopId,
    required this.customerName,
    required this.date,
    required this.ratingQuality,
    required this.ratingCleanliness,
    required this.ratingBehaviour,
    required this.ratingPrice,
    required this.overallRating,
    required this.comment,
    this.workshopReply,
    this.customerId = '',
  });

  Map<String, dynamic> toJson() => {
        'id': id,
        'bookingId': bookingId,
        'workshopId': workshopId,
        'customerName': customerName,
        'customerId': customerId,
        'date': date,
        'ratingQuality': ratingQuality,
        'ratingCleanliness': ratingCleanliness,
        'ratingBehaviour': ratingBehaviour,
        'ratingPrice': ratingPrice,
        'overallRating': overallRating,
        'comment': comment,
        'workshopReply': workshopReply,
      };

  factory Review.fromJson(Map<String, dynamic> j) => Review(
        id: j['id'] ?? '',
        bookingId: j['bookingId'] ?? '',
        workshopId: j['workshopId'] ?? '',
        customerName: j['customerName'] ?? '',
        date: j['date'] ?? '',
        ratingQuality: (j['ratingQuality'] as num?)?.toInt() ?? 5,
        ratingCleanliness: (j['ratingCleanliness'] as num?)?.toInt() ?? 5,
        ratingBehaviour: (j['ratingBehaviour'] as num?)?.toInt() ?? 5,
        ratingPrice: (j['ratingPrice'] as num?)?.toInt() ?? 5,
        overallRating: (j['overallRating'] as num?)?.toDouble() ?? 5.0,
        comment: j['comment'] ?? '',
        workshopReply: j['workshopReply'],
        customerId: (j['customerId'] ?? j['userId'] ?? '').toString(),
      );
}

class OfferCoupon {
  final String id;
  final String code;
  final String title;
  final String description;
  final int discountPercent;
  final int maxDiscount;
  final int minSpend;
  final String expiryDate;
  final bool isActive;

  const OfferCoupon({
    required this.id,
    required this.code,
    required this.title,
    required this.description,
    required this.discountPercent,
    required this.maxDiscount,
    required this.minSpend,
    required this.expiryDate,
    this.isActive = true,
  });

  OfferCoupon copyWith({
    String? code,
    String? title,
    String? description,
    int? discountPercent,
    int? maxDiscount,
    int? minSpend,
    String? expiryDate,
    bool? isActive,
  }) =>
      OfferCoupon(
        id: id,
        code: code ?? this.code,
        title: title ?? this.title,
        description: description ?? this.description,
        discountPercent: discountPercent ?? this.discountPercent,
        maxDiscount: maxDiscount ?? this.maxDiscount,
        minSpend: minSpend ?? this.minSpend,
        expiryDate: expiryDate ?? this.expiryDate,
        isActive: isActive ?? this.isActive,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'code': code,
        'title': title,
        'description': description,
        'discountPercent': discountPercent,
        'maxDiscount': maxDiscount,
        'minSpend': minSpend,
        'expiryDate': expiryDate,
        'isActive': isActive,
      };

  factory OfferCoupon.fromJson(Map<String, dynamic> j) => OfferCoupon(
        id: j['id'] ?? '',
        code: j['code'] ?? '',
        title: j['title'] ?? '',
        description: j['description'] ?? '',
        discountPercent: (j['discountPercent'] as num?)?.toInt() ?? 10,
        maxDiscount: (j['maxDiscount'] as num?)?.toInt() ?? 200,
        minSpend: (j['minSpend'] as num?)?.toInt() ?? 499,
        expiryDate: j['expiryDate'] ?? '31 Dec 2026',
        isActive: j['isActive'] ?? true,
      );
}

class ScratchCard {
  final String id;
  final String title;
  final String rewardText;
  final int rewardAmount;
  final bool isScratched;

  const ScratchCard({
    required this.id,
    required this.title,
    required this.rewardText,
    required this.rewardAmount,
    this.isScratched = false,
  });

  ScratchCard copyWith({bool? isScratched}) => ScratchCard(
        id: id,
        title: title,
        rewardText: rewardText,
        rewardAmount: rewardAmount,
        isScratched: isScratched ?? this.isScratched,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'title': title,
        'rewardText': rewardText,
        'rewardAmount': rewardAmount,
        'isScratched': isScratched,
      };

  factory ScratchCard.fromJson(Map<String, dynamic> j) => ScratchCard(
        id: (j['id'] ?? '').toString(),
        title: (j['title'] ?? '').toString(),
        rewardText: (j['rewardText'] ?? '').toString(),
        rewardAmount: (j['rewardAmount'] as num?)?.toInt() ?? 0,
        isScratched: j['isScratched'] == true,
      );
}

// Admin, broadcast, audit & settlements

enum BroadcastAudience {
  allUsers('All App Users'),
  customersOnly('Customers Only'),
  workshopsOnly('Workshops Only');

  final String display;
  const BroadcastAudience(this.display);
}

enum BroadcastCategory {
  specialOffer('Special Offer / Discount'),
  systemUpdate('Platform Update'),
  newsFeed('Automotive News & Tips'),
  criticalAlert('Urgent Broadcast');

  final String display;
  const BroadcastCategory(this.display);
}

class BroadcastNotification {
  final String id;
  final String title;
  final String message;
  final BroadcastAudience targetAudience;
  final BroadcastCategory category;
  final String senderName;
  final String timestamp;
  final String? promoCode;
  final int recipientCount;

  const BroadcastNotification({
    required this.id,
    required this.title,
    required this.message,
    required this.targetAudience,
    required this.category,
    this.senderName = 'NandhiApp Platform Master',
    required this.timestamp,
    this.promoCode,
    this.recipientCount = 1438,
  });

  Map<String, dynamic> toJson() => {
        'id': id,
        'title': title,
        'message': message,
        'targetAudience': targetAudience.name,
        'category': category.name,
        'senderName': senderName,
        'timestamp': timestamp,
        'promoCode': promoCode,
        'recipientCount': recipientCount,
      };

  factory BroadcastNotification.fromJson(Map<String, dynamic> j) => BroadcastNotification(
        id: j['id'] ?? '',
        title: j['title'] ?? '',
        message: j['message'] ?? '',
        targetAudience: BroadcastAudience.values.firstWhere((e) => e.name == j['targetAudience'], orElse: () => BroadcastAudience.allUsers),
        category: BroadcastCategory.values.firstWhere((e) => e.name == j['category'], orElse: () => BroadcastCategory.systemUpdate),
        senderName: j['senderName'] ?? 'NandhiApp Platform Master',
        timestamp: j['timestamp'] ?? '',
        promoCode: j['promoCode'],
        recipientCount: (j['recipientCount'] as num?)?.toInt() ?? 1438,
      );
}

enum AuditActionType {
  workshopCreated('Workshop Created'),
  workshopApproved('Workshop Approved'),
  workshopRejected('Workshop Rejected'),
  workshopProfileUpdated('Profile Edited'),
  serviceAdded('Service Added'),
  serviceModified('Service Modified'),
  serviceDeleted('Service Deleted'),
  payoutRequested('Payout Requested'),
  paymentProcessed('Payment Processed'),
  bookingStatusChanged('Booking Status Changed'),
  broadcastSent('Broadcast Dispatched'),
  bankingDetailsModified('Banking Details Changed'),
  workshopShopToggled('Shop Publishing Toggled'),
  workshopProToggled('PRO Access Toggled');

  final String display;
  const AuditActionType(this.display);
}

class AdminAuditLog {
  final String id;
  final AuditActionType actionType;
  final String actorName;
  final UserRole actorRole;
  final String entityName;
  final String description;
  final String timestamp;
  final String? previousValue;
  final String? newValue;

  const AdminAuditLog({
    required this.id,
    required this.actionType,
    required this.actorName,
    required this.actorRole,
    required this.entityName,
    required this.description,
    required this.timestamp,
    this.previousValue,
    this.newValue,
  });

  Map<String, dynamic> toJson() => {
        'id': id,
        'actionType': actionType.name,
        'actorName': actorName,
        'actorRole': actorRole.name,
        'entityName': entityName,
        'description': description,
        'timestamp': timestamp,
        'previousValue': previousValue,
        'newValue': newValue,
      };

  factory AdminAuditLog.fromJson(Map<String, dynamic> j) => AdminAuditLog(
        id: j['id'] ?? '',
        actionType: AuditActionType.values.firstWhere((e) => e.name == j['actionType'], orElse: () => AuditActionType.bookingStatusChanged),
        actorName: j['actorName'] ?? '',
        actorRole: UserRole.values.firstWhere((e) => e.name == j['actorRole'], orElse: () => UserRole.admin),
        entityName: j['entityName'] ?? '',
        description: j['description'] ?? '',
        timestamp: j['timestamp'] ?? '',
        previousValue: j['previousValue'],
        newValue: j['newValue'],
      );
}

enum SettlementWithdrawalStatus {
  pendingConfirmation('Pending Confirmation'),
  confirmed('Confirmed & Paid'),
  rejected('Rejected');

  final String display;
  const SettlementWithdrawalStatus(this.display);
}

class SettlementWithdrawal {
  final String id;
  final String workshopId;
  final String workshopName;
  final int amount;
  final SettlementWithdrawalStatus status;
  final String bankName;
  final String accountNumberMasked;
  final String ifscCode;
  final String accountHolderName;
  final String? upiId;
  final String requestedBy;
  final String createdAt;
  final String? confirmedAt;
  final String? confirmedBy;
  final String? transactionRef;
  final String? adminNote;

  const SettlementWithdrawal({
    required this.id,
    required this.workshopId,
    required this.workshopName,
    required this.amount,
    this.status = SettlementWithdrawalStatus.pendingConfirmation,
    this.bankName = '',
    this.accountNumberMasked = '',
    this.ifscCode = '',
    this.accountHolderName = '',
    this.upiId,
    this.requestedBy = 'Workshop Owner',
    this.createdAt = '',
    this.confirmedAt,
    this.confirmedBy,
    this.transactionRef,
    this.adminNote,
  });

  SettlementWithdrawal copyWith({
    SettlementWithdrawalStatus? status,
    String? confirmedAt,
    String? confirmedBy,
    String? transactionRef,
    String? adminNote,
  }) =>
      SettlementWithdrawal(
        id: id,
        workshopId: workshopId,
        workshopName: workshopName,
        amount: amount,
        status: status ?? this.status,
        bankName: bankName,
        accountNumberMasked: accountNumberMasked,
        ifscCode: ifscCode,
        accountHolderName: accountHolderName,
        upiId: upiId,
        requestedBy: requestedBy,
        createdAt: createdAt,
        confirmedAt: confirmedAt ?? this.confirmedAt,
        confirmedBy: confirmedBy ?? this.confirmedBy,
        transactionRef: transactionRef ?? this.transactionRef,
        adminNote: adminNote ?? this.adminNote,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'workshopName': workshopName,
        'amount': amount,
        'status': status.name,
        'bankName': bankName,
        'accountNumberMasked': accountNumberMasked,
        'ifscCode': ifscCode,
        'accountHolderName': accountHolderName,
        'upiId': upiId,
        'requestedBy': requestedBy,
        'createdAt': createdAt,
        'confirmedAt': confirmedAt,
        'confirmedBy': confirmedBy,
        'transactionRef': transactionRef,
        'adminNote': adminNote,
      };

  factory SettlementWithdrawal.fromJson(Map<String, dynamic> j) => SettlementWithdrawal(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        workshopName: j['workshopName'] ?? '',
        amount: (j['amount'] as num?)?.toInt() ?? 0,
        status: SettlementWithdrawalStatus.values.firstWhere((e) => e.name == j['status'], orElse: () => SettlementWithdrawalStatus.pendingConfirmation),
        bankName: j['bankName'] ?? '',
        accountNumberMasked: j['accountNumberMasked'] ?? '',
        ifscCode: j['ifscCode'] ?? '',
        accountHolderName: j['accountHolderName'] ?? '',
        upiId: j['upiId'],
        requestedBy: j['requestedBy'] ?? 'Workshop Owner',
        createdAt: j['createdAt'] ?? '',
        confirmedAt: j['confirmedAt'],
        confirmedBy: j['confirmedBy'],
        transactionRef: j['transactionRef'],
        adminNote: j['adminNote'],
      );
}

class WalletTransaction {
  final String id;
  final String type;
  final double amount;
  final String source;
  final String description;
  final int createdAtMs;

  const WalletTransaction({
    required this.id,
    required this.type,
    required this.amount,
    required this.source,
    required this.description,
    required this.createdAtMs,
  });

  Map<String, dynamic> toJson() => {
        'id': id,
        'type': type,
        'amount': amount,
        'source': source,
        'description': description,
        'createdAtMs': createdAtMs,
      };

  factory WalletTransaction.fromJson(Map<String, dynamic> j) => WalletTransaction(
        id: j['id'] ?? '',
        type: j['type'] ?? 'CREDIT',
        amount: (j['amount'] as num?)?.toDouble() ?? 0.0,
        source: j['source'] ?? 'TOPUP',
        description: j['description'] ?? '',
        createdAtMs: (j['createdAtMs'] as num?)?.toInt() ?? 0,
      );
}

class Wallet {
  final double balance;
  final List<WalletTransaction> transactions;

  const Wallet({this.balance = 0.0, this.transactions = const []});

  Wallet copyWith({double? balance, List<WalletTransaction>? transactions}) =>
      Wallet(balance: balance ?? this.balance, transactions: transactions ?? this.transactions);

  Map<String, dynamic> toJson() => {
        'balance': balance,
        'transactions': transactions.map((t) => t.toJson()).toList(),
      };

  factory Wallet.fromJson(Map<String, dynamic> j) => Wallet(
        balance: (j['balance'] as num?)?.toDouble() ?? 0.0,
        transactions: (j['transactions'] as List? ?? const []).map((e) => WalletTransaction.fromJson(Map<String, dynamic>.from(e))).toList(),
      );
}

// Workshop CRM, ERP & HRMS models

enum LoyaltyTier {
  silver('Silver Club'),
  gold('Gold Priority'),
  platinum('Platinum VIP');

  final String displayName;
  const LoyaltyTier(this.displayName);
}

enum CustomerType {
  individual('Individual'),
  fleet('Fleet');

  final String displayName;
  const CustomerType(this.displayName);
}

class WorkshopCustomer {
  final String id;
  final String workshopId;
  final String name;
  final String phone;
  final String email;
  final String address;
  final List<String> vehicles;
  final int totalVisits;
  final int totalSpend;
  final LoyaltyTier loyaltyTier;
  final String lastVisitDate;
  final String nextDueService;
  final String notes;
  final CustomerType customerType;
  final String leadSource;

  const WorkshopCustomer({
    required this.id,
    required this.workshopId,
    required this.name,
    required this.phone,
    required this.email,
    required this.address,
    required this.vehicles,
    required this.totalVisits,
    required this.totalSpend,
    required this.loyaltyTier,
    required this.lastVisitDate,
    required this.nextDueService,
    this.notes = '',
    this.customerType = CustomerType.individual,
    this.leadSource = 'Walk-in',
  });

  WorkshopCustomer copyWith({
    String? name,
    String? phone,
    String? email,
    String? address,
    List<String>? vehicles,
    int? totalVisits,
    int? totalSpend,
    LoyaltyTier? loyaltyTier,
    String? lastVisitDate,
    String? nextDueService,
    String? notes,
    CustomerType? customerType,
    String? leadSource,
  }) =>
      WorkshopCustomer(
        id: id,
        workshopId: workshopId,
        name: name ?? this.name,
        phone: phone ?? this.phone,
        email: email ?? this.email,
        address: address ?? this.address,
        vehicles: vehicles ?? this.vehicles,
        totalVisits: totalVisits ?? this.totalVisits,
        totalSpend: totalSpend ?? this.totalSpend,
        loyaltyTier: loyaltyTier ?? this.loyaltyTier,
        lastVisitDate: lastVisitDate ?? this.lastVisitDate,
        nextDueService: nextDueService ?? this.nextDueService,
        notes: notes ?? this.notes,
        customerType: customerType ?? this.customerType,
        leadSource: leadSource ?? this.leadSource,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'name': name,
        'phone': phone,
        'email': email,
        'address': address,
        'vehicles': vehicles,
        'totalVisits': totalVisits,
        'totalSpend': totalSpend,
        'loyaltyTier': loyaltyTier.name,
        'lastVisitDate': lastVisitDate,
        'nextDueService': nextDueService,
        'notes': notes,
        'customerType': customerType.name,
        'leadSource': leadSource,
      };

  factory WorkshopCustomer.fromJson(Map<String, dynamic> j) => WorkshopCustomer(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        name: j['name'] ?? '',
        phone: j['phone'] ?? '',
        email: j['email'] ?? '',
        address: j['address'] ?? '',
        vehicles: List<String>.from(j['vehicles'] ?? const []),
        totalVisits: (j['totalVisits'] as num?)?.toInt() ?? 1,
        totalSpend: (j['totalSpend'] as num?)?.toInt() ?? 0,
        loyaltyTier: LoyaltyTier.values.firstWhere((e) => e.name == j['loyaltyTier'], orElse: () => LoyaltyTier.silver),
        lastVisitDate: j['lastVisitDate'] ?? '',
        nextDueService: j['nextDueService'] ?? '',
        notes: j['notes'] ?? '',
        customerType: CustomerType.values.firstWhere((e) => e.name == j['customerType'], orElse: () => CustomerType.individual),
        leadSource: j['leadSource'] ?? 'Walk-in',
      );
}

enum ReminderLeadStatus {
  due('Due'),
  dueSoon('Due in 7 Days'),
  overdue('Overdue'),
  contacted('Contacted'),
  booked('Booked'),
  dismissed('Dismissed');

  final String displayName;
  const ReminderLeadStatus(this.displayName);
}

class ServiceReminderLead {
  final String id;
  final String workshopId;
  final String customerName;
  final String customerPhone;
  final String vehicleName;
  final String serviceType;
  final String dueDate;
  final ReminderLeadStatus status;
  final String? followUpNotes;

  const ServiceReminderLead({
    required this.id,
    required this.workshopId,
    required this.customerName,
    required this.customerPhone,
    required this.vehicleName,
    required this.serviceType,
    required this.dueDate,
    required this.status,
    this.followUpNotes,
  });

  ServiceReminderLead copyWith({
    String? customerName,
    String? customerPhone,
    String? vehicleName,
    String? serviceType,
    String? dueDate,
    ReminderLeadStatus? status,
    String? followUpNotes,
  }) =>
      ServiceReminderLead(
        id: id,
        workshopId: workshopId,
        customerName: customerName ?? this.customerName,
        customerPhone: customerPhone ?? this.customerPhone,
        vehicleName: vehicleName ?? this.vehicleName,
        serviceType: serviceType ?? this.serviceType,
        dueDate: dueDate ?? this.dueDate,
        status: status ?? this.status,
        followUpNotes: followUpNotes ?? this.followUpNotes,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'customerName': customerName,
        'customerPhone': customerPhone,
        'vehicleName': vehicleName,
        'serviceType': serviceType,
        'dueDate': dueDate,
        'status': status.name,
        'followUpNotes': followUpNotes,
      };

  factory ServiceReminderLead.fromJson(Map<String, dynamic> j) => ServiceReminderLead(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        customerName: j['customerName'] ?? '',
        customerPhone: j['customerPhone'] ?? '',
        vehicleName: j['vehicleName'] ?? '',
        serviceType: j['serviceType'] ?? '',
        dueDate: j['dueDate'] ?? '',
        status: ReminderLeadStatus.values.firstWhere((e) => e.name == j['status'], orElse: () => ReminderLeadStatus.due),
        followUpNotes: j['followUpNotes'],
      );
}

enum LeadStage {
  newInquiry('New'),
  contacted('Contacted'),
  qualified('Qualified'),
  quotationSent('Quotation Sent'),
  followUp('Follow Up Needed'),
  converted('Converted'),
  lost('Lost');

  final String displayName;
  const LeadStage(this.displayName);
}

class CustomerInquiryLead {
  final String id;
  final String workshopId;
  final String customerName;
  final String customerPhone;
  final String vehicleDescription;
  final String serviceRequested;
  final int estimatedQuote;
  final String leadSource;
  final LeadStage stage;
  final String createdAt;
  final String notes;

  const CustomerInquiryLead({
    required this.id,
    required this.workshopId,
    required this.customerName,
    required this.customerPhone,
    required this.vehicleDescription,
    required this.serviceRequested,
    required this.estimatedQuote,
    required this.leadSource,
    required this.stage,
    required this.createdAt,
    this.notes = '',
  });

  CustomerInquiryLead copyWith({
    String? customerName,
    String? customerPhone,
    String? vehicleDescription,
    String? serviceRequested,
    int? estimatedQuote,
    String? leadSource,
    LeadStage? stage,
    String? notes,
  }) =>
      CustomerInquiryLead(
        id: id,
        workshopId: workshopId,
        customerName: customerName ?? this.customerName,
        customerPhone: customerPhone ?? this.customerPhone,
        vehicleDescription: vehicleDescription ?? this.vehicleDescription,
        serviceRequested: serviceRequested ?? this.serviceRequested,
        estimatedQuote: estimatedQuote ?? this.estimatedQuote,
        leadSource: leadSource ?? this.leadSource,
        stage: stage ?? this.stage,
        createdAt: createdAt,
        notes: notes ?? this.notes,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'customerName': customerName,
        'customerPhone': customerPhone,
        'vehicleDescription': vehicleDescription,
        'serviceRequested': serviceRequested,
        'estimatedQuote': estimatedQuote,
        'leadSource': leadSource,
        'stage': stage.name,
        'createdAt': createdAt,
        'notes': notes,
      };

  factory CustomerInquiryLead.fromJson(Map<String, dynamic> j) => CustomerInquiryLead(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        customerName: j['customerName'] ?? '',
        customerPhone: j['customerPhone'] ?? '',
        vehicleDescription: j['vehicleDescription'] ?? '',
        serviceRequested: j['serviceRequested'] ?? '',
        estimatedQuote: (j['estimatedQuote'] as num?)?.toInt() ?? 0,
        leadSource: j['leadSource'] ?? 'App Call',
        stage: LeadStage.values.firstWhere((e) => e.name == j['stage'], orElse: () => LeadStage.newInquiry),
        createdAt: j['createdAt'] ?? '',
        notes: j['notes'] ?? '',
      );
}

class CustomerFeedbackRecord {
  final String id;
  final String workshopId;
  final String customerName;
  final int rating;
  final String serviceTaken;
  final String feedbackText;
  final String status;
  final String date;
  final String ownerReply;

  const CustomerFeedbackRecord({
    required this.id,
    required this.workshopId,
    required this.customerName,
    required this.rating,
    required this.serviceTaken,
    required this.feedbackText,
    required this.status,
    required this.date,
    this.ownerReply = '',
  });

  CustomerFeedbackRecord copyWith({String? ownerReply, String? status}) => CustomerFeedbackRecord(
        id: id,
        workshopId: workshopId,
        customerName: customerName,
        rating: rating,
        serviceTaken: serviceTaken,
        feedbackText: feedbackText,
        status: status ?? this.status,
        date: date,
        ownerReply: ownerReply ?? this.ownerReply,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'customerName': customerName,
        'rating': rating,
        'serviceTaken': serviceTaken,
        'feedbackText': feedbackText,
        'status': status,
        'date': date,
        'ownerReply': ownerReply,
      };

  factory CustomerFeedbackRecord.fromJson(Map<String, dynamic> j) => CustomerFeedbackRecord(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        customerName: j['customerName'] ?? '',
        rating: (j['rating'] as num?)?.toInt() ?? 5,
        serviceTaken: j['serviceTaken'] ?? '',
        feedbackText: j['feedbackText'] ?? '',
        status: j['status'] ?? 'Pending',
        date: j['date'] ?? '',
        ownerReply: j['ownerReply'] ?? '',
      );
}

class SparePartInventoryItem {
  final String id;
  final String workshopId;
  final String partNumber;
  final String name;
  final String category;
  final int stockQuantity;
  final int minReorderThreshold;
  final int costPrice;
  final int sellingPrice;
  final String supplierName;
  final String shelfLocation;
  final String brand;
  final double gstRate;

  const SparePartInventoryItem({
    required this.id,
    required this.workshopId,
    required this.partNumber,
    required this.name,
    required this.category,
    required this.stockQuantity,
    this.minReorderThreshold = 5,
    this.costPrice = 0,
    this.sellingPrice = 0,
    this.supplierName = '',
    this.shelfLocation = '',
    this.brand = 'OEM',
    this.gstRate = 18.0,
  });

  bool get isLowStock => stockQuantity <= minReorderThreshold;

  SparePartInventoryItem copyWith({int? stockQuantity, int? sellingPrice}) => SparePartInventoryItem(
        id: id,
        workshopId: workshopId,
        partNumber: partNumber,
        name: name,
        category: category,
        stockQuantity: stockQuantity ?? this.stockQuantity,
        minReorderThreshold: minReorderThreshold,
        costPrice: costPrice,
        sellingPrice: sellingPrice ?? this.sellingPrice,
        supplierName: supplierName,
        shelfLocation: shelfLocation,
        brand: brand,
        gstRate: gstRate,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'partNumber': partNumber,
        'name': name,
        'category': category,
        'stockQuantity': stockQuantity,
        'minReorderThreshold': minReorderThreshold,
        'costPrice': costPrice,
        'sellingPrice': sellingPrice,
        'supplierName': supplierName,
        'shelfLocation': shelfLocation,
        'brand': brand,
        'gstRate': gstRate,
      };

  factory SparePartInventoryItem.fromJson(Map<String, dynamic> j) => SparePartInventoryItem(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        partNumber: j['partNumber'] ?? '',
        name: j['name'] ?? '',
        category: j['category'] ?? '',
        stockQuantity: (j['stockQuantity'] as num?)?.toInt() ?? 0,
        minReorderThreshold: (j['minReorderThreshold'] as num?)?.toInt() ?? 5,
        costPrice: (j['costPrice'] as num?)?.toInt() ?? 0,
        sellingPrice: (j['sellingPrice'] as num?)?.toInt() ?? 0,
        supplierName: j['supplierName'] ?? '',
        shelfLocation: j['shelfLocation'] ?? '',
        brand: j['brand'] ?? 'OEM',
        gstRate: (j['gstRate'] as num?)?.toDouble() ?? 18.0,
      );
}

enum JobCardStage {
  draft('Draft', 0),
  checkIn('Checked In', 1),
  inspection('Inspection', 2),
  estimatePrepared('Estimate Prepared', 3),
  awaitingCustomerApproval('Awaiting Customer Approval', 4),
  approved('Customer Approved', 5),
  inProgress('In Progress', 6),
  qualityCheck('Quality Check', 7),
  readyForDelivery('Ready for Delivery', 8),
  delivered('Delivered', 9),
  closed('Closed', 10),
  cancelled('Cancelled', 99),
  rejected('Rejected', 99);

  final String displayName;
  final int stepOrder;
  const JobCardStage(this.displayName, this.stepOrder);

  bool get isActiveFloorStage =>
      this != JobCardStage.delivered &&
      this != JobCardStage.closed &&
      this != JobCardStage.cancelled &&
      this != JobCardStage.rejected;
}

class JobCardPartItem {
  final String partId;
  final String partName;
  final int quantity;
  final int unitPrice;
  final int gstRate;

  const JobCardPartItem({
    required this.partId,
    required this.partName,
    required this.quantity,
    required this.unitPrice,
    this.gstRate = 18,
  });

  int get totalPrice => quantity * unitPrice;

  Map<String, dynamic> toJson() => {
        'partId': partId,
        'partName': partName,
        'quantity': quantity,
        'unitPrice': unitPrice,
        'gstRate': gstRate,
      };

  factory JobCardPartItem.fromJson(Map<String, dynamic> j) => JobCardPartItem(
        partId: j['partId'] ?? '',
        partName: j['partName'] ?? '',
        quantity: (j['quantity'] as num?)?.toInt() ?? 1,
        unitPrice: (j['unitPrice'] as num?)?.toInt() ?? 0,
        gstRate: (j['gstRate'] as num?)?.toInt() ?? 18,
      );
}

class JobCardLaborItem {
  final String description;
  final double hours;
  final int charge;

  const JobCardLaborItem({
    required this.description,
    required this.hours,
    required this.charge,
  });

  Map<String, dynamic> toJson() => {
        'description': description,
        'hours': hours,
        'charge': charge,
      };

  factory JobCardLaborItem.fromJson(Map<String, dynamic> j) => JobCardLaborItem(
        description: j['description'] ?? '',
        hours: (j['hours'] as num?)?.toDouble() ?? 1.0,
        charge: (j['charge'] as num?)?.toInt() ?? 0,
      );
}

class JobCard {
  final String id;
  final String jobCardNumber;
  final String workshopId;
  final String customerName;
  final String customerPhone;
  final String vehicleRegNumber;
  final String vehicleMakeModel;
  final int odometerKm;
  final String fuelLevel;
  final String assignedBay;
  final String assignedTechnician;
  final JobCardStage stage;
  final List<JobCardPartItem> partsUsed;
  final List<JobCardLaborItem> laborItems;
  final String customerComplaints;
  final String estimatedDeliveryTime;
  final String createdAt;
  final int totalEstimatedCost;
  final String serviceAdvisorName;
  final String vinNumber;
  final String engineNumber;
  final String fuelLevelGauge;
  final bool spareWheelPresent;
  final bool toolkitPresent;
  final bool floorMatsPresent;
  final bool musicSystemPresent;
  final String scratchesReport;
  final String? bookingId;
  final String bayId;
  final String technicianId;
  final String serviceAdvisorId;
  final String customerId;

  const JobCard({
    required this.id,
    required this.jobCardNumber,
    required this.workshopId,
    required this.customerName,
    required this.customerPhone,
    required this.vehicleRegNumber,
    required this.vehicleMakeModel,
    required this.odometerKm,
    required this.fuelLevel,
    required this.assignedBay,
    required this.assignedTechnician,
    required this.stage,
    this.partsUsed = const [],
    this.laborItems = const [],
    required this.customerComplaints,
    required this.estimatedDeliveryTime,
    required this.createdAt,
    required this.totalEstimatedCost,
    this.serviceAdvisorName = 'Santhosh Raj',
    this.vinNumber = 'MALC381CLNM092817',
    this.engineNumber = 'G4FLN782190',
    this.fuelLevelGauge = '1/2',
    this.spareWheelPresent = true,
    this.toolkitPresent = true,
    this.floorMatsPresent = true,
    this.musicSystemPresent = true,
    this.scratchesReport = 'Minor scratches on rear bumper',
    this.bookingId,
    this.bayId = '',
    this.technicianId = '',
    this.serviceAdvisorId = '',
    this.customerId = '',
  });

  int get calculatedTotalCost {
    final sum = partsUsed.fold<int>(0, (a, p) => a + p.totalPrice) +
        laborItems.fold<int>(0, (a, l) => a + l.charge);
    return sum > 0 ? sum : totalEstimatedCost;
  }

  String generateWhatsAppShareText(String workshopName, String workshopPhone) {
    final partsSummary = partsUsed.isEmpty
        ? '• General Inspection & Standard Consumables'
        : partsUsed.map((p) => '• ${p.partName} (x${p.quantity}) - ₹${p.totalPrice}').join('\n');
    final laborSummary = laborItems.isEmpty
        ? '• Service Labor - ₹${(calculatedTotalCost * 0.35).round()}'
        : laborItems.map((l) => '• ${l.description} - ₹${l.charge}').join('\n');

    return '''
🚗 *${workshopName.toUpperCase()}*
📋 *OFFICIAL VEHICLE JOB CARD*
=================================
*Job Card #:* $jobCardNumber
*Customer:* $customerName
*Vehicle:* $vehicleMakeModel
*Reg Number:* $vehicleRegNumber
*Odometer:* $odometerKm KM | *Fuel:* $fuelLevel

*Status:* ${stage.displayName}
*Assigned Technician:* $assignedTechnician
*Service Advisor:* $serviceAdvisorName
*Assigned Bay:* $assignedBay

*Customer Complaints / Scope:*
$customerComplaints

*Inventory Check:*
Spare Wheel: ${spareWheelPresent ? "✓ Yes" : "✗ No"} | Toolkit: ${toolkitPresent ? "✓ Yes" : "✗ No"} | Mats: ${floorMatsPresent ? "✓ Yes" : "✗ No"}

*Spares & Parts:*
$partsSummary

*Labor Operations:*
$laborSummary

=================================
*Total Estimate / Bill:* ₹$calculatedTotalCost
*Promised Delivery:* $estimatedDeliveryTime
=================================

_Thank you for choosing $workshopName! Contact: $workshopPhone | Track live on NandhiApp._''';
  }

  JobCard copyWith({
    String? customerName,
    String? customerPhone,
    String? vehicleRegNumber,
    String? vehicleMakeModel,
    int? odometerKm,
    String? fuelLevel,
    String? assignedBay,
    String? bayId,
    String? assignedTechnician,
    String? technicianId,
    String? serviceAdvisorName,
    String? serviceAdvisorId,
    JobCardStage? stage,
    List<JobCardPartItem>? partsUsed,
    List<JobCardLaborItem>? laborItems,
    String? customerComplaints,
    int? totalEstimatedCost,
    String? vinNumber,
    String? engineNumber,
    String? fuelLevelGauge,
    bool? spareWheelPresent,
    bool? toolkitPresent,
    bool? floorMatsPresent,
    bool? musicSystemPresent,
    String? scratchesReport,
    String? estimatedDeliveryTime,
  }) =>
      JobCard(
        id: id,
        jobCardNumber: jobCardNumber,
        workshopId: workshopId,
        customerName: customerName ?? this.customerName,
        customerPhone: customerPhone ?? this.customerPhone,
        vehicleRegNumber: vehicleRegNumber ?? this.vehicleRegNumber,
        vehicleMakeModel: vehicleMakeModel ?? this.vehicleMakeModel,
        odometerKm: odometerKm ?? this.odometerKm,
        fuelLevel: fuelLevel ?? this.fuelLevel,
        assignedBay: assignedBay ?? this.assignedBay,
        assignedTechnician: assignedTechnician ?? this.assignedTechnician,
        stage: stage ?? this.stage,
        partsUsed: partsUsed ?? this.partsUsed,
        laborItems: laborItems ?? this.laborItems,
        customerComplaints: customerComplaints ?? this.customerComplaints,
        estimatedDeliveryTime: estimatedDeliveryTime ?? this.estimatedDeliveryTime,
        createdAt: createdAt,
        totalEstimatedCost: totalEstimatedCost ?? this.totalEstimatedCost,
        serviceAdvisorName: serviceAdvisorName ?? this.serviceAdvisorName,
        vinNumber: vinNumber ?? this.vinNumber,
        engineNumber: engineNumber ?? this.engineNumber,
        fuelLevelGauge: fuelLevelGauge ?? this.fuelLevelGauge,
        spareWheelPresent: spareWheelPresent ?? this.spareWheelPresent,
        toolkitPresent: toolkitPresent ?? this.toolkitPresent,
        floorMatsPresent: floorMatsPresent ?? this.floorMatsPresent,
        musicSystemPresent: musicSystemPresent ?? this.musicSystemPresent,
        scratchesReport: scratchesReport ?? this.scratchesReport,
        bookingId: bookingId,
        bayId: bayId ?? this.bayId,
        technicianId: technicianId ?? this.technicianId,
        serviceAdvisorId: serviceAdvisorId ?? this.serviceAdvisorId,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'jobCardNumber': jobCardNumber,
        'workshopId': workshopId,
        'customerName': customerName,
        'customerPhone': customerPhone,
        'vehicleRegNumber': vehicleRegNumber,
        'vehicleMakeModel': vehicleMakeModel,
        'odometerKm': odometerKm,
        'fuelLevel': fuelLevel,
        'assignedBay': assignedBay,
        'assignedTechnician': assignedTechnician,
        'stage': stage.name,
        'partsUsed': partsUsed.map((e) => e.toJson()).toList(),
        'laborItems': laborItems.map((e) => e.toJson()).toList(),
        'customerComplaints': customerComplaints,
        'estimatedDeliveryTime': estimatedDeliveryTime,
        'createdAt': createdAt,
        'totalEstimatedCost': totalEstimatedCost,
        'serviceAdvisorName': serviceAdvisorName,
        'vinNumber': vinNumber,
        'engineNumber': engineNumber,
        'fuelLevelGauge': fuelLevelGauge,
        'spareWheelPresent': spareWheelPresent,
        'toolkitPresent': toolkitPresent,
        'floorMatsPresent': floorMatsPresent,
        'musicSystemPresent': musicSystemPresent,
        'scratchesReport': scratchesReport,
        'bookingId': bookingId,
        'bayId': bayId,
        'technicianId': technicianId,
        'serviceAdvisorId': serviceAdvisorId,
        'customerId': customerId,
      };

  factory JobCard.fromJson(Map<String, dynamic> j) => JobCard(
        id: j['id'] ?? '',
        jobCardNumber: j['jobCardNumber'] ?? '',
        workshopId: j['workshopId'] ?? '',
        customerName: j['customerName'] ?? '',
        customerPhone: j['customerPhone'] ?? '',
        vehicleRegNumber: j['vehicleRegNumber'] ?? '',
        vehicleMakeModel: j['vehicleMakeModel'] ?? '',
        odometerKm: (j['odometerKm'] as num?)?.toInt() ?? 0,
        fuelLevel: j['fuelLevel'] ?? '1/2',
        assignedBay: j['assignedBay'] ?? '',
        assignedTechnician: j['assignedTechnician'] ?? '',
        stage: JobCardStage.values.firstWhere((e) => e.name == j['stage'], orElse: () => JobCardStage.checkIn),
        partsUsed: (j['partsUsed'] as List? ?? const []).map((e) => JobCardPartItem.fromJson(Map<String, dynamic>.from(e))).toList(),
        laborItems: (j['laborItems'] as List? ?? const []).map((e) => JobCardLaborItem.fromJson(Map<String, dynamic>.from(e))).toList(),
        customerComplaints: j['customerComplaints'] ?? '',
        estimatedDeliveryTime: j['estimatedDeliveryTime'] ?? '06:00 PM Today',
        createdAt: j['createdAt'] ?? '',
        totalEstimatedCost: (j['totalEstimatedCost'] as num?)?.toInt() ?? 0,
        serviceAdvisorName: j['serviceAdvisorName'] ?? 'Santhosh Raj',
        vinNumber: j['vinNumber'] ?? '',
        engineNumber: j['engineNumber'] ?? '',
        fuelLevelGauge: j['fuelLevelGauge'] ?? '1/2',
        spareWheelPresent: j['spareWheelPresent'] ?? true,
        toolkitPresent: j['toolkitPresent'] ?? true,
        floorMatsPresent: j['floorMatsPresent'] ?? true,
        musicSystemPresent: j['musicSystemPresent'] ?? true,
        scratchesReport: j['scratchesReport'] ?? '',
        bookingId: j['bookingId'],
        bayId: j['bayId'] ?? '',
        technicianId: j['technicianId'] ?? '',
        serviceAdvisorId: j['serviceAdvisorId'] ?? '',
        customerId: (j['customerId'] ?? '').toString(),
      );
}

class WorkshopBay {
  final String id;
  final String workshopId;
  final int bayNumber;
  final String name;
  final bool isOccupied;
  final String? currentJobCardNumber;
  final String? currentVehicleReg;
  final String? assignedTechnicianName;
  final String statusNote;

  const WorkshopBay({
    required this.id,
    required this.workshopId,
    required this.bayNumber,
    required this.name,
    required this.isOccupied,
    this.currentJobCardNumber,
    this.currentVehicleReg,
    this.assignedTechnicianName,
    this.statusNote = 'Ready for allocation',
  });

  bool matchesJobCard(JobCard jc) {
    if (jc.workshopId != workshopId) return false;
    if (jc.bayId.isNotEmpty && jc.bayId == id) return true;
    if (bayNumber > 0 && jc.assignedBay.toLowerCase().contains('bay $bayNumber')) return true;
    if (jc.assignedBay.isNotEmpty && jc.assignedBay.toLowerCase() == name.toLowerCase()) return true;
    return currentJobCardNumber != null && currentJobCardNumber!.isNotEmpty && currentJobCardNumber == jc.jobCardNumber;
  }

  bool isEffectivelyOccupied(List<JobCard> jobCards) =>
      isOccupied || jobCards.any((jc) => jc.stage.isActiveFloorStage && matchesJobCard(jc));

  WorkshopBay copyWith({
    int? bayNumber,
    String? name,
    bool? isOccupied,
    String? currentJobCardNumber,
    String? currentVehicleReg,
    String? assignedTechnicianName,
    String? statusNote,
    bool clearCurrent = false,
  }) =>
      WorkshopBay(
        id: id,
        workshopId: workshopId,
        bayNumber: bayNumber ?? this.bayNumber,
        name: name ?? this.name,
        isOccupied: isOccupied ?? this.isOccupied,
        currentJobCardNumber: clearCurrent ? null : (currentJobCardNumber ?? this.currentJobCardNumber),
        currentVehicleReg: clearCurrent ? null : (currentVehicleReg ?? this.currentVehicleReg),
        assignedTechnicianName: clearCurrent ? null : (assignedTechnicianName ?? this.assignedTechnicianName),
        statusNote: statusNote ?? this.statusNote,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'bayNumber': bayNumber,
        'name': name,
        'isOccupied': isOccupied,
        'currentJobCardNumber': currentJobCardNumber,
        'currentVehicleReg': currentVehicleReg,
        'assignedTechnicianName': assignedTechnicianName,
        'statusNote': statusNote,
      };

  factory WorkshopBay.fromJson(Map<String, dynamic> j) => WorkshopBay(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        bayNumber: (j['bayNumber'] as num?)?.toInt() ?? 1,
        name: j['name'] ?? '',
        isOccupied: j['isOccupied'] ?? false,
        currentJobCardNumber: j['currentJobCardNumber'],
        currentVehicleReg: j['currentVehicleReg'],
        assignedTechnicianName: j['assignedTechnicianName'],
        statusNote: j['statusNote'] ?? 'Ready for allocation',
      );
}

class WorkshopExpense {
  final String id;
  final String workshopId;
  final String title;
  final String category;
  final int amount;
  final String date;
  final String paidBy;
  final String paymentMethod;

  const WorkshopExpense({
    required this.id,
    required this.workshopId,
    required this.title,
    required this.category,
    required this.amount,
    required this.date,
    required this.paidBy,
    this.paymentMethod = 'Cash',
  });

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'title': title,
        'category': category,
        'amount': amount,
        'date': date,
        'paidBy': paidBy,
        'paymentMethod': paymentMethod,
      };

  factory WorkshopExpense.fromJson(Map<String, dynamic> j) => WorkshopExpense(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        title: j['title'] ?? '',
        category: j['category'] ?? 'Consumables',
        amount: (j['amount'] as num?)?.toInt() ?? 0,
        date: j['date'] ?? '',
        paidBy: j['paidBy'] ?? '',
        paymentMethod: j['paymentMethod'] ?? 'Cash',
      );
}

class StockMovement {
  final String id;
  final String workshopId;
  final String partId;
  final String partName;
  final int delta;
  final String reason;
  final String date;

  const StockMovement({
    required this.id,
    required this.workshopId,
    required this.partId,
    required this.partName,
    required this.delta,
    required this.reason,
    required this.date,
  });

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'partId': partId,
        'partName': partName,
        'delta': delta,
        'reason': reason,
        'date': date,
      };

  factory StockMovement.fromJson(Map<String, dynamic> j) => StockMovement(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        partId: j['partId'] ?? '',
        partName: j['partName'] ?? '',
        delta: (j['delta'] as num?)?.toInt() ?? 0,
        reason: j['reason'] ?? '',
        date: j['date'] ?? '',
      );
}

class Supplier {
  final String id;
  final String workshopId;
  final String name;
  final String phone;
  final String city;
  final String gstNumber;
  final String category;

  const Supplier({
    required this.id,
    required this.workshopId,
    required this.name,
    required this.phone,
    required this.city,
    this.gstNumber = '',
    this.category = 'OEM Spares',
  });

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'name': name,
        'phone': phone,
        'city': city,
        'gstNumber': gstNumber,
        'category': category,
      };

  factory Supplier.fromJson(Map<String, dynamic> j) => Supplier(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        name: j['name'] ?? '',
        phone: j['phone'] ?? '',
        city: j['city'] ?? '',
        gstNumber: j['gstNumber'] ?? '',
        category: j['category'] ?? 'OEM Spares',
      );
}

class PurchaseOrder {
  final String id;
  final String poNumber;
  final String workshopId;
  final String supplierId;
  final String supplierName;
  final String itemsSummary;
  final int totalAmount;
  final String status; // Ordered, Received, Cancelled
  final String createdAt;

  const PurchaseOrder({
    required this.id,
    required this.poNumber,
    required this.workshopId,
    required this.supplierId,
    required this.supplierName,
    required this.itemsSummary,
    required this.totalAmount,
    this.status = 'Ordered',
    required this.createdAt,
  });

  PurchaseOrder copyWith({String? status}) => PurchaseOrder(
        id: id,
        poNumber: poNumber,
        workshopId: workshopId,
        supplierId: supplierId,
        supplierName: supplierName,
        itemsSummary: itemsSummary,
        totalAmount: totalAmount,
        status: status ?? this.status,
        createdAt: createdAt,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'poNumber': poNumber,
        'workshopId': workshopId,
        'supplierId': supplierId,
        'supplierName': supplierName,
        'itemsSummary': itemsSummary,
        'totalAmount': totalAmount,
        'status': status,
        'createdAt': createdAt,
      };

  factory PurchaseOrder.fromJson(Map<String, dynamic> j) => PurchaseOrder(
        id: j['id'] ?? '',
        poNumber: j['poNumber'] ?? '',
        workshopId: j['workshopId'] ?? '',
        supplierId: j['supplierId'] ?? '',
        supplierName: j['supplierName'] ?? '',
        itemsSummary: j['itemsSummary'] ?? '',
        totalAmount: (j['totalAmount'] as num?)?.toInt() ?? 0,
        status: j['status'] ?? 'Ordered',
        createdAt: j['createdAt'] ?? '',
      );
}

class AttendanceRecord {
  final String id;
  final String workshopId;
  final String employeeId;
  final String employeeName;
  final String date;
  final String checkInTime;
  final String? checkOutTime;

  const AttendanceRecord({
    required this.id,
    this.workshopId = 'ws_1',
    required this.employeeId,
    required this.employeeName,
    required this.date,
    required this.checkInTime,
    this.checkOutTime,
  });

  AttendanceRecord copyWith({String? checkOutTime, String? workshopId}) => AttendanceRecord(
        id: id,
        workshopId: workshopId ?? this.workshopId,
        employeeId: employeeId,
        employeeName: employeeName,
        date: date,
        checkInTime: checkInTime,
        checkOutTime: checkOutTime ?? this.checkOutTime,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'employeeId': employeeId,
        'employeeName': employeeName,
        'date': date,
        'checkInTime': checkInTime,
        'checkOutTime': checkOutTime,
      };

  factory AttendanceRecord.fromJson(Map<String, dynamic> j) => AttendanceRecord(
        id: j['id'] ?? '',
        workshopId: (j['workshopId'] ?? 'ws_1').toString(),
        employeeId: j['employeeId'] ?? '',
        employeeName: j['employeeName'] ?? '',
        date: j['date'] ?? '',
        checkInTime: j['checkInTime'] ?? '',
        checkOutTime: j['checkOutTime'],
      );
}

enum EmployeeRole {
  owner('Owner'),
  manager('Manager'),
  serviceAdvisor('Service Advisor'),
  technician('Technician'),
  inventoryManager('Inventory Manager'),
  accountant('Accountant'),
  helper('Helper');

  final String displayName;
  const EmployeeRole(this.displayName);
}

enum EmployeeWorkStatus {
  onDuty('On Duty'),
  inBay('In Service Bay'),
  onLeave('On Leave'),
  offDuty('Off Duty');

  final String displayName;
  const EmployeeWorkStatus(this.displayName);
}

class WorkshopEmployee {
  final String id;
  final String workshopId;
  final String name;
  final EmployeeRole role;
  final String phone;
  final String email;
  final int monthlySalary;
  final double commissionPercent;
  final EmployeeWorkStatus status;
  final String? currentBay;
  final int jobsCompletedThisMonth;
  final int efficiencyScore;
  final List<String> skills;
  final String joinedDate;
  final String employeeId;
  final bool isActive;
  final String shift;
  final int leaveBalance;

  const WorkshopEmployee({
    required this.id,
    required this.workshopId,
    required this.name,
    required this.role,
    required this.phone,
    required this.email,
    required this.monthlySalary,
    required this.commissionPercent,
    required this.status,
    this.currentBay,
    this.jobsCompletedThisMonth = 0,
    this.efficiencyScore = 95,
    this.skills = const [],
    this.joinedDate = '01 Jan 2025',
    this.employeeId = 'EMP-001',
    this.isActive = true,
    this.shift = 'General (9 AM - 6 PM)',
    this.leaveBalance = 18,
  });

  WorkshopEmployee copyWith({
    EmployeeWorkStatus? status,
    String? currentBay,
    bool clearBay = false,
    int? jobsCompletedThisMonth,
    bool? isActive,
  }) =>
      WorkshopEmployee(
        id: id,
        workshopId: workshopId,
        name: name,
        role: role,
        phone: phone,
        email: email,
        monthlySalary: monthlySalary,
        commissionPercent: commissionPercent,
        status: status ?? this.status,
        currentBay: clearBay ? null : (currentBay ?? this.currentBay),
        jobsCompletedThisMonth: jobsCompletedThisMonth ?? this.jobsCompletedThisMonth,
        efficiencyScore: efficiencyScore,
        skills: skills,
        joinedDate: joinedDate,
        employeeId: employeeId,
        isActive: isActive ?? this.isActive,
        shift: shift,
        leaveBalance: leaveBalance,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'name': name,
        'role': role.name,
        'phone': phone,
        'email': email,
        'monthlySalary': monthlySalary,
        'commissionPercent': commissionPercent,
        'status': status.name,
        'currentBay': currentBay,
        'jobsCompletedThisMonth': jobsCompletedThisMonth,
        'efficiencyScore': efficiencyScore,
        'skills': skills,
        'joinedDate': joinedDate,
        'employeeId': employeeId,
        'isActive': isActive,
        'shift': shift,
        'leaveBalance': leaveBalance,
      };

  factory WorkshopEmployee.fromJson(Map<String, dynamic> j) => WorkshopEmployee(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        name: j['name'] ?? '',
        role: EmployeeRole.values.firstWhere((e) => e.name == j['role'], orElse: () => EmployeeRole.technician),
        phone: j['phone'] ?? '',
        email: j['email'] ?? '',
        monthlySalary: (j['monthlySalary'] as num?)?.toInt() ?? 20000,
        commissionPercent: (j['commissionPercent'] as num?)?.toDouble() ?? 5.0,
        status: EmployeeWorkStatus.values.firstWhere((e) => e.name == j['status'], orElse: () => EmployeeWorkStatus.onDuty),
        currentBay: j['currentBay'],
        jobsCompletedThisMonth: (j['jobsCompletedThisMonth'] as num?)?.toInt() ?? 0,
        efficiencyScore: (j['efficiencyScore'] as num?)?.toInt() ?? 95,
        skills: List<String>.from(j['skills'] ?? const []),
        joinedDate: j['joinedDate'] ?? '01 Jan 2025',
        employeeId: j['employeeId'] ?? 'EMP-001',
        isActive: j['isActive'] ?? true,
        shift: j['shift'] ?? 'General (9 AM - 6 PM)',
        leaveBalance: (j['leaveBalance'] as num?)?.toInt() ?? 18,
      );
}

class LeaveApplication {
  final String id;
  final String workshopId;
  final String employeeId;
  final String employeeName;
  final String leaveType;
  final String startDate;
  final String endDate;
  final String reason;
  final ApprovalStatus status;
  final int leaveBalanceRemaining;
  final String appliedAt;
  final String? reviewedBy;

  const LeaveApplication({
    required this.id,
    required this.workshopId,
    required this.employeeId,
    required this.employeeName,
    required this.leaveType,
    required this.startDate,
    required this.endDate,
    required this.reason,
    this.status = ApprovalStatus.pending,
    this.leaveBalanceRemaining = 16,
    this.appliedAt = 'Today',
    this.reviewedBy,
  });

  LeaveApplication copyWith({ApprovalStatus? status, String? reviewedBy}) => LeaveApplication(
        id: id,
        workshopId: workshopId,
        employeeId: employeeId,
        employeeName: employeeName,
        leaveType: leaveType,
        startDate: startDate,
        endDate: endDate,
        reason: reason,
        status: status ?? this.status,
        leaveBalanceRemaining: leaveBalanceRemaining,
        appliedAt: appliedAt,
        reviewedBy: reviewedBy ?? this.reviewedBy,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'workshopId': workshopId,
        'employeeId': employeeId,
        'employeeName': employeeName,
        'leaveType': leaveType,
        'startDate': startDate,
        'endDate': endDate,
        'reason': reason,
        'status': status.name,
        'leaveBalanceRemaining': leaveBalanceRemaining,
        'appliedAt': appliedAt,
        'reviewedBy': reviewedBy,
      };

  factory LeaveApplication.fromJson(Map<String, dynamic> j) => LeaveApplication(
        id: j['id'] ?? '',
        workshopId: j['workshopId'] ?? '',
        employeeId: j['employeeId'] ?? '',
        employeeName: j['employeeName'] ?? '',
        leaveType: j['leaveType'] ?? 'Casual Leave',
        startDate: j['startDate'] ?? '',
        endDate: j['endDate'] ?? '',
        reason: j['reason'] ?? '',
        status: ApprovalStatus.values.firstWhere((e) => e.name == j['status'], orElse: () => ApprovalStatus.pending),
        leaveBalanceRemaining: (j['leaveBalanceRemaining'] as num?)?.toInt() ?? 16,
        appliedAt: j['appliedAt'] ?? 'Today',
        reviewedBy: j['reviewedBy'],
      );
}

// E-commerce shop models

enum ProductStatus {
  draft('draft', 'Draft'),
  active('active', 'Active'),
  inactive('inactive', 'Inactive'),
  archived('archived', 'Archived');

  final String wireValue;
  final String display;
  const ProductStatus(this.wireValue, this.display);
}

enum BannerActionType {
  category('Open Category'),
  product('Open Product'),
  search('Search Query'),
  none('No Action');

  final String display;
  const BannerActionType(this.display);
}

enum ShopDeliveryMethod {
  standard('STANDARD', 'Standard Delivery'),
  express('EXPRESS', 'Express Delivery');

  final String wireValue;
  final String title;
  const ShopDeliveryMethod(this.wireValue, this.title);
}

enum ShopOrderStatus {
  pendingPayment('PENDING_PAYMENT', 'Payment Pending'),
  placed('PLACED', 'Placed'),
  confirmed('CONFIRMED', 'Confirmed'),
  packed('PACKED', 'Packed'),
  shipped('SHIPPED', 'Shipped'),
  delivered('DELIVERED', 'Delivered'),
  cancelled('CANCELLED', 'Cancelled'),
  returned('RETURNED', 'Returned');

  final String wireValue;
  final String display;
  const ShopOrderStatus(this.wireValue, this.display);

  bool get canCancel =>
      this == ShopOrderStatus.pendingPayment ||
      this == ShopOrderStatus.placed ||
      this == ShopOrderStatus.confirmed ||
      this == ShopOrderStatus.packed;
}

enum ShopPaymentStatus {
  pending('PENDING', 'Pending'),
  paid('PAID', 'Paid'),
  failed('FAILED', 'Failed'),
  refunded('REFUNDED', 'Refunded');

  final String wireValue;
  final String display;
  const ShopPaymentStatus(this.wireValue, this.display);
}

enum ShopSortOption {
  relevance('Relevance'),
  priceLowToHigh('Price: Low to High'),
  priceHighToLow('Price: High to Low'),
  newest('Newest'),
  bestSellers('Best Sellers');

  final String label;
  const ShopSortOption(this.label);
}

class ProductSpecification {
  final String key;
  final String value;

  const ProductSpecification({required this.key, required this.value});

  Map<String, dynamic> toJson() => {'key': key, 'value': value};
  factory ProductSpecification.fromJson(Map<String, dynamic> j) =>
      ProductSpecification(key: j['key'] ?? '', value: j['value'] ?? '');
}

class CompatibleVehicle {
  final String make;
  final String model;
  final String fuelType;
  final int? yearFrom;
  final int? yearTo;

  const CompatibleVehicle({
    required this.make,
    required this.model,
    this.fuelType = '',
    this.yearFrom,
    this.yearTo,
  });

  String formatted() {
    final yrs = (yearFrom != null && yearTo != null)
        ? ' ($yearFrom–$yearTo)'
        : (yearFrom != null ? ' ($yearFrom+)' : '');
    final fuel = fuelType.isNotEmpty ? ' • $fuelType' : '';
    return '$make $model$yrs$fuel'.trim();
  }

  Map<String, dynamic> toJson() => {
        'make': make,
        'model': model,
        'fuelType': fuelType,
        'yearFrom': yearFrom,
        'yearTo': yearTo,
      };

  factory CompatibleVehicle.fromJson(Map<String, dynamic> j) => CompatibleVehicle(
        make: j['make'] ?? '',
        model: j['model'] ?? '',
        fuelType: j['fuelType'] ?? '',
        yearFrom: (j['yearFrom'] as num?)?.toInt(),
        yearTo: (j['yearTo'] as num?)?.toInt(),
      );
}

class Product {
  final String id;
  final String productCode;
  final String name;
  final String slug;
  final String brand;
  final String categoryId;
  final String categoryName;
  final String shortDescription;
  final String description;
  final double price;
  final double mrp;
  final double gstRate;
  final bool priceIncludesGst;
  final String hsnCode;
  final int stockQty;
  final int lowStockThreshold;
  final int maxOrderQuantity;
  final ProductStatus status;
  final bool isFeatured;
  final bool isDeal;
  final bool isBestSeller;
  final bool isNewArrival;
  final List<String> imageUrls;
  final String thumbnailUrl;
  final List<ProductSpecification> specifications;
  final List<CompatibleVehicle> compatibleVehicles;
  final List<String> variants;
  final List<String> tags;
  final String warrantyText;
  final String returnPolicyText;
  final String deliveryEstimateText;
  final double ratingAvg;
  final int reviewCount;
  final int createdAtMs;
  final int updatedAtMs;
  final String sellerType;
  final String workshopId;
  final String workshopName;

  const Product({
    required this.id,
    this.productCode = '',
    this.name = '',
    this.slug = '',
    this.brand = '',
    this.categoryId = '',
    this.categoryName = '',
    this.shortDescription = '',
    this.description = '',
    this.price = 0.0,
    this.mrp = 0.0,
    this.gstRate = 18.0,
    this.priceIncludesGst = true,
    this.hsnCode = '8708',
    this.stockQty = 0,
    this.lowStockThreshold = 5,
    this.maxOrderQuantity = 10,
    this.status = ProductStatus.draft,
    this.isFeatured = false,
    this.isDeal = false,
    this.isBestSeller = false,
    this.isNewArrival = false,
    this.imageUrls = const [],
    this.thumbnailUrl = '',
    this.specifications = const [],
    this.compatibleVehicles = const [],
    this.variants = const [],
    this.tags = const [],
    this.warrantyText = '',
    this.returnPolicyText = '',
    this.deliveryEstimateText = '',
    this.ratingAvg = 0.0,
    this.reviewCount = 0,
    this.createdAtMs = 0,
    this.updatedAtMs = 0,
    this.sellerType = 'ADMIN',
    this.workshopId = '',
    this.workshopName = '',
  });

  bool get isWorkshopProduct => sellerType.toUpperCase() == 'WORKSHOP' && workshopId.isNotEmpty;
  String get sellerDisplayName => isWorkshopProduct
      ? (workshopName.isNotEmpty ? workshopName : 'Workshop Partner')
      : 'NandhiApp Direct';

  int get discountPercent =>
      (mrp > price && mrp > 0.0) ? (((mrp - price) / mrp) * 100.0).round() : 0;

  String get primaryImageUrl =>
      imageUrls.isNotEmpty && imageUrls.first.isNotEmpty ? imageUrls.first : thumbnailUrl;

  String get gstNote {
    final rateStr = gstRate % 1.0 == 0.0 ? gstRate.toInt().toString() : gstRate.toString();
    return priceIncludesGst ? 'Inclusive of $rateStr% GST' : '+ $rateStr% GST extra at checkout';
  }

  String get stockLabel {
    if (stockQty <= 0) return 'Out of stock';
    if (stockQty <= lowStockThreshold) return 'Only $stockQty left';
    return 'In stock';
  }

  bool get isInStock => stockQty > 0;
  bool get isLowStock => stockQty > 0 && stockQty <= lowStockThreshold;

  Product copyWith({
    String? productCode,
    String? name,
    String? brand,
    String? categoryId,
    String? categoryName,
    String? shortDescription,
    String? description,
    double? price,
    double? mrp,
    double? gstRate,
    bool? priceIncludesGst,
    String? hsnCode,
    int? stockQty,
    int? lowStockThreshold,
    int? maxOrderQuantity,
    ProductStatus? status,
    bool? isFeatured,
    bool? isDeal,
    bool? isBestSeller,
    bool? isNewArrival,
    List<String>? imageUrls,
    String? thumbnailUrl,
    List<ProductSpecification>? specifications,
    List<CompatibleVehicle>? compatibleVehicles,
    List<String>? variants,
    List<String>? tags,
    String? warrantyText,
    String? returnPolicyText,
    String? deliveryEstimateText,
    double? ratingAvg,
    int? reviewCount,
    int? updatedAtMs,
    String? sellerType,
    String? workshopId,
    String? workshopName,
  }) =>
      Product(
        id: id,
        productCode: productCode ?? this.productCode,
        name: name ?? this.name,
        slug: slug,
        brand: brand ?? this.brand,
        categoryId: categoryId ?? this.categoryId,
        categoryName: categoryName ?? this.categoryName,
        shortDescription: shortDescription ?? this.shortDescription,
        description: description ?? this.description,
        price: price ?? this.price,
        mrp: mrp ?? this.mrp,
        gstRate: gstRate ?? this.gstRate,
        priceIncludesGst: priceIncludesGst ?? this.priceIncludesGst,
        hsnCode: hsnCode ?? this.hsnCode,
        stockQty: stockQty ?? this.stockQty,
        lowStockThreshold: lowStockThreshold ?? this.lowStockThreshold,
        maxOrderQuantity: maxOrderQuantity ?? this.maxOrderQuantity,
        status: status ?? this.status,
        isFeatured: isFeatured ?? this.isFeatured,
        isDeal: isDeal ?? this.isDeal,
        isBestSeller: isBestSeller ?? this.isBestSeller,
        isNewArrival: isNewArrival ?? this.isNewArrival,
        imageUrls: imageUrls ?? this.imageUrls,
        thumbnailUrl: thumbnailUrl ?? this.thumbnailUrl,
        specifications: specifications ?? this.specifications,
        compatibleVehicles: compatibleVehicles ?? this.compatibleVehicles,
        variants: variants ?? this.variants,
        tags: tags ?? this.tags,
        warrantyText: warrantyText ?? this.warrantyText,
        returnPolicyText: returnPolicyText ?? this.returnPolicyText,
        deliveryEstimateText: deliveryEstimateText ?? this.deliveryEstimateText,
        ratingAvg: ratingAvg ?? this.ratingAvg,
        reviewCount: reviewCount ?? this.reviewCount,
        createdAtMs: createdAtMs,
        updatedAtMs: updatedAtMs ?? this.updatedAtMs,
        sellerType: sellerType ?? this.sellerType,
        workshopId: workshopId ?? this.workshopId,
        workshopName: workshopName ?? this.workshopName,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'productCode': productCode,
        'name': name,
        'slug': slug,
        'brand': brand,
        'categoryId': categoryId,
        'categoryName': categoryName,
        'shortDescription': shortDescription,
        'description': description,
        'price': price,
        'mrp': mrp,
        'gstRate': gstRate,
        'priceIncludesGst': priceIncludesGst,
        'hsnCode': hsnCode,
        'stockQty': stockQty,
        'lowStockThreshold': lowStockThreshold,
        'maxOrderQuantity': maxOrderQuantity,
        'status': status.name,
        'isFeatured': isFeatured,
        'isDeal': isDeal,
        'isBestSeller': isBestSeller,
        'isNewArrival': isNewArrival,
        'imageUrls': imageUrls,
        'thumbnailUrl': thumbnailUrl,
        'specifications': specifications.map((s) => s.toJson()).toList(),
        'compatibleVehicles': compatibleVehicles.map((c) => c.toJson()).toList(),
        'variants': variants,
        'tags': tags,
        'warrantyText': warrantyText,
        'returnPolicyText': returnPolicyText,
        'deliveryEstimateText': deliveryEstimateText,
        'ratingAvg': ratingAvg,
        'reviewCount': reviewCount,
        'createdAtMs': createdAtMs,
        'updatedAtMs': updatedAtMs,
        'sellerType': sellerType,
        'workshopId': workshopId,
        'workshopName': workshopName,
      };

  factory Product.fromJson(Map<String, dynamic> j) => Product(
        id: j['id'] ?? '',
        productCode: j['productCode'] ?? '',
        name: j['name'] ?? '',
        slug: j['slug'] ?? '',
        brand: j['brand'] ?? '',
        categoryId: j['categoryId'] ?? '',
        categoryName: j['categoryName'] ?? '',
        shortDescription: j['shortDescription'] ?? '',
        description: j['description'] ?? '',
        price: (j['price'] as num?)?.toDouble() ?? 0.0,
        mrp: (j['mrp'] as num?)?.toDouble() ?? 0.0,
        gstRate: (j['gstRate'] as num?)?.toDouble() ?? 18.0,
        priceIncludesGst: j['priceIncludesGst'] ?? true,
        hsnCode: j['hsnCode'] ?? '8708',
        stockQty: (j['stockQty'] as num?)?.toInt() ?? 0,
        lowStockThreshold: (j['lowStockThreshold'] as num?)?.toInt() ?? 5,
        maxOrderQuantity: (j['maxOrderQuantity'] as num?)?.toInt() ?? 10,
        status: ProductStatus.values.firstWhere(
          (e) {
            final raw = (j['status'] ?? '').toString().trim().toLowerCase();
            return e.wireValue.toLowerCase() == raw || e.name.toLowerCase() == raw;
          },
          orElse: () => ProductStatus.active,
        ),
        isFeatured: j['isFeatured'] ?? false,
        isDeal: j['isDeal'] ?? false,
        isBestSeller: j['isBestSeller'] ?? false,
        isNewArrival: j['isNewArrival'] ?? false,
        imageUrls: List<String>.from(j['imageUrls'] ?? const []),
        thumbnailUrl: j['thumbnailUrl'] ?? '',
        specifications: (j['specifications'] as List? ?? const []).map((e) => ProductSpecification.fromJson(Map<String, dynamic>.from(e))).toList(),
        compatibleVehicles: (j['compatibleVehicles'] as List? ?? const []).map((e) => CompatibleVehicle.fromJson(Map<String, dynamic>.from(e))).toList(),
        variants: List<String>.from(j['variants'] ?? const []),
        tags: List<String>.from(j['tags'] ?? const []),
        warrantyText: j['warrantyText'] ?? '',
        returnPolicyText: j['returnPolicyText'] ?? '',
        deliveryEstimateText: j['deliveryEstimateText'] ?? '',
        ratingAvg: (j['ratingAvg'] as num?)?.toDouble() ?? 0.0,
        reviewCount: (j['reviewCount'] as num?)?.toInt() ?? 0,
        createdAtMs: _parseTimestampMs(j['createdAtMs'] ?? j['createdAt']),
        updatedAtMs: _parseTimestampMs(j['updatedAtMs'] ?? j['updatedAt']),
        sellerType: j['sellerType'] ?? 'ADMIN',
        workshopId: j['workshopId'] ?? '',
        workshopName: j['workshopName'] ?? '',
      );
}

int _parseTimestampMs(dynamic raw) {
  if (raw is int) return raw;
  if (raw is num) return raw.toInt();
  if (raw is String && raw.trim().isNotEmpty) {
    final parsedInt = int.tryParse(raw.trim());
    if (parsedInt != null) return parsedInt;
    final dt = DateTime.tryParse(raw.trim());
    if (dt != null) return dt.millisecondsSinceEpoch;
  }
  return 0;
}

class ProductReview {
  final String id;
  final String productId;
  final String userName;
  final int rating;
  final String comment;
  final String date;

  const ProductReview({
    required this.id,
    required this.productId,
    required this.userName,
    required this.rating,
    required this.comment,
    required this.date,
  });

  Map<String, dynamic> toJson() => {
        'id': id,
        'productId': productId,
        'userName': userName,
        'rating': rating,
        'comment': comment,
        'date': date,
      };

  factory ProductReview.fromJson(Map<String, dynamic> j) => ProductReview(
        id: j['id'] ?? '',
        productId: j['productId'] ?? '',
        userName: j['userName'] ?? 'Verified Buyer',
        rating: (j['rating'] as num?)?.toInt() ?? 5,
        comment: j['comment'] ?? '',
        date: j['date'] ?? '',
      );
}

class ProductCategory {
  final String id;
  final String name;
  final String slug;
  final String iconName;
  final int sortOrder;
  final bool isActive;

  const ProductCategory({
    required this.id,
    required this.name,
    this.slug = '',
    this.iconName = 'category',
    this.sortOrder = 0,
    this.isActive = true,
  });

  ProductCategory copyWith({String? name, String? slug, String? iconName, int? sortOrder, bool? isActive}) =>
      ProductCategory(
        id: id,
        name: name ?? this.name,
        slug: slug ?? this.slug,
        iconName: iconName ?? this.iconName,
        sortOrder: sortOrder ?? this.sortOrder,
        isActive: isActive ?? this.isActive,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'name': name,
        'slug': slug,
        'iconName': iconName,
        'sortOrder': sortOrder,
        'isActive': isActive,
      };

  factory ProductCategory.fromJson(Map<String, dynamic> j) => ProductCategory(
        id: j['id'] ?? '',
        name: j['name'] ?? '',
        slug: j['slug'] ?? '',
        iconName: j['iconName'] ?? 'category',
        sortOrder: (j['sortOrder'] as num?)?.toInt() ?? 0,
        isActive: j['isActive'] ?? true,
      );
}

class ShopBanner {
  final String id;
  final String title;
  final String subtitle;
  final String imageUrl;
  final BannerActionType actionType;
  final String actionTarget;
  final String badgeText;
  final int sortOrder;
  final bool active;

  const ShopBanner({
    required this.id,
    required this.title,
    this.subtitle = '',
    this.imageUrl = '',
    this.actionType = BannerActionType.none,
    this.actionTarget = '',
    this.badgeText = '',
    this.sortOrder = 0,
    this.active = true,
  });

  ShopBanner copyWith({
    String? title,
    String? subtitle,
    String? imageUrl,
    BannerActionType? actionType,
    String? actionTarget,
    String? badgeText,
    int? sortOrder,
    bool? active,
  }) =>
      ShopBanner(
        id: id,
        title: title ?? this.title,
        subtitle: subtitle ?? this.subtitle,
        imageUrl: imageUrl ?? this.imageUrl,
        actionType: actionType ?? this.actionType,
        actionTarget: actionTarget ?? this.actionTarget,
        badgeText: badgeText ?? this.badgeText,
        sortOrder: sortOrder ?? this.sortOrder,
        active: active ?? this.active,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'title': title,
        'subtitle': subtitle,
        'imageUrl': imageUrl,
        'actionType': actionType.name,
        'actionTarget': actionTarget,
        'badgeText': badgeText,
        'sortOrder': sortOrder,
        'active': active,
      };

  factory ShopBanner.fromJson(Map<String, dynamic> j) => ShopBanner(
        id: j['id'] ?? '',
        title: j['title'] ?? '',
        subtitle: j['subtitle'] ?? '',
        imageUrl: j['imageUrl'] ?? '',
        actionType: BannerActionType.values.firstWhere((e) => e.name == j['actionType'], orElse: () => BannerActionType.none),
        actionTarget: j['actionTarget'] ?? '',
        badgeText: j['badgeText'] ?? '',
        sortOrder: (j['sortOrder'] as num?)?.toInt() ?? 0,
        active: j['active'] ?? true,
      );
}

class CartItem {
  final String productId;
  final String variant;
  final int quantity;
  final int addedAtMs;
  final double? addedPriceSnapshot;
  final bool savedForLater;

  const CartItem({
    required this.productId,
    this.variant = '',
    this.quantity = 1,
    this.addedAtMs = 0,
    this.addedPriceSnapshot,
    this.savedForLater = false,
  });

  CartItem copyWith({
    int? quantity,
    double? addedPriceSnapshot,
    bool? savedForLater,
  }) =>
      CartItem(
        productId: productId,
        variant: variant,
        quantity: quantity ?? this.quantity,
        addedAtMs: addedAtMs,
        addedPriceSnapshot: addedPriceSnapshot ?? this.addedPriceSnapshot,
        savedForLater: savedForLater ?? this.savedForLater,
      );

  Map<String, dynamic> toJson() => {
        'productId': productId,
        'variant': variant,
        'quantity': quantity,
        'addedAtMs': addedAtMs,
        'addedPriceSnapshot': addedPriceSnapshot,
        'savedForLater': savedForLater,
      };

  factory CartItem.fromJson(Map<String, dynamic> j) => CartItem(
        productId: j['productId'] ?? '',
        variant: j['variant'] ?? '',
        quantity: (j['quantity'] as num?)?.toInt() ?? 1,
        addedAtMs: (j['addedAtMs'] as num?)?.toInt() ?? 0,
        addedPriceSnapshot: (j['addedPriceSnapshot'] as num?)?.toDouble(),
        savedForLater: j['savedForLater'] ?? false,
      );
}

class Cart {
  final String uid;
  final List<CartItem> items;
  final String? couponCode;
  final int updatedAtMs;

  const Cart({
    this.uid = '',
    this.items = const [],
    this.couponCode,
    this.updatedAtMs = 0,
  });

  int get totalQuantity => items
      .where((i) => !i.savedForLater)
      .fold<int>(0, (sum, i) => sum + (i.quantity > 0 ? i.quantity : 0));

  List<CartItem> get activeItems => items.where((i) => !i.savedForLater).toList();
  List<CartItem> get savedItems => items.where((i) => i.savedForLater).toList();
  bool get isEmpty => items.isEmpty;

  Cart copyWith({
    String? uid,
    List<CartItem>? items,
    String? couponCode,
    bool clearCoupon = false,
    int? updatedAtMs,
  }) =>
      Cart(
        uid: uid ?? this.uid,
        items: items ?? this.items,
        couponCode: clearCoupon ? null : (couponCode ?? this.couponCode),
        updatedAtMs: updatedAtMs ?? this.updatedAtMs,
      );

  Map<String, dynamic> toJson() => {
        'uid': uid,
        'items': items.map((e) => e.toJson()).toList(),
        'couponCode': couponCode,
        'updatedAtMs': updatedAtMs,
      };

  /// Strict allowlisted payload matching `/carts/{uid}` in `firestore.rules`
  /// (`keys().hasOnly(['uid', 'items', 'couponCode', 'updatedAt'])`).
  /// `updatedAt` is attached via Firestore REST `REQUEST_TIME` transform.
  Map<String, dynamic> toFirestoreMap({String? overrideUid}) => {
        'uid': (overrideUid != null && overrideUid.trim().isNotEmpty) ? overrideUid.trim() : uid,
        'items': items.map((e) => e.toJson()).toList(),
        'couponCode': (couponCode != null && couponCode!.trim().isNotEmpty)
            ? couponCode!.trim().toUpperCase()
            : null,
      };

  factory Cart.fromJson(Map<String, dynamic> j) => Cart(
        uid: j['uid'] ?? '',
        items: (j['items'] as List? ?? const []).map((e) => CartItem.fromJson(Map<String, dynamic>.from(e))).toList(),
        couponCode: j['couponCode'],
        updatedAtMs: _parseTimestampMs(j['updatedAtMs'] ?? j['updatedAt']),
      );
}

class DeliveryAddress {
  final String id;
  final String uid;
  final String label;
  final String recipientName;
  final String phone;
  final String line1;
  final String line2;
  final String landmark;
  final String city;
  final String state;
  final String pincode;
  final bool isDefault;

  const DeliveryAddress({
    required this.id,
    this.uid = '',
    this.label = 'Home',
    required this.recipientName,
    required this.phone,
    required this.line1,
    this.line2 = '',
    this.landmark = '',
    required this.city,
    this.state = 'Tamil Nadu',
    required this.pincode,
    this.isDefault = false,
  });

  String formattedFull() =>
      [line1, line2, landmark, '$city, $state - $pincode']
          .where((e) => e.trim().isNotEmpty)
          .join(', ');

  Map<String, dynamic> toJson() => {
        'id': id,
        'uid': uid,
        'label': label,
        'recipientName': recipientName,
        'phone': phone,
        'line1': line1,
        'line2': line2,
        'landmark': landmark,
        'city': city,
        'state': state,
        'pincode': pincode,
        'isDefault': isDefault,
      };

  factory DeliveryAddress.fromJson(Map<String, dynamic> j) => DeliveryAddress(
        id: j['id'] ?? '',
        uid: j['uid'] ?? '',
        label: j['label'] ?? 'Home',
        recipientName: j['recipientName'] ?? '',
        phone: j['phone'] ?? '',
        line1: j['line1'] ?? '',
        line2: j['line2'] ?? '',
        landmark: j['landmark'] ?? '',
        city: j['city'] ?? '',
        state: j['state'] ?? 'Tamil Nadu',
        pincode: j['pincode'] ?? '',
        isDefault: j['isDefault'] ?? false,
      );
}

class ShopOrderItem {
  final String productId;
  final String productCode;
  final String name;
  final String brand;
  final String imageUrl;
  final String variant;
  final int quantity;
  final double unitPrice;
  final double mrp;
  final double gstRate;
  final bool priceIncludesGst;
  final String hsnCode;
  final double lineSubtotal;
  final double lineTaxableAmount;
  final double lineGstAmount;
  final double cgstAmount;
  final double sgstAmount;
  final double lineTotal;
  final String sellerType;
  final String workshopId;
  final String workshopName;

  const ShopOrderItem({
    required this.productId,
    required this.productCode,
    required this.name,
    required this.brand,
    this.imageUrl = '',
    this.variant = '',
    required this.quantity,
    required this.unitPrice,
    this.mrp = 0,
    this.gstRate = 18.0,
    this.priceIncludesGst = true,
    this.hsnCode = '8708',
    required this.lineSubtotal,
    this.lineTaxableAmount = 0.0,
    required this.lineGstAmount,
    this.cgstAmount = 0.0,
    this.sgstAmount = 0.0,
    required this.lineTotal,
    this.sellerType = 'ADMIN',
    this.workshopId = '',
    this.workshopName = '',
  });

  bool get isWorkshopProduct => sellerType.toUpperCase() == 'WORKSHOP' && workshopId.isNotEmpty;

  Map<String, dynamic> toJson() => {
        'productId': productId,
        'productCode': productCode,
        'name': name,
        'brand': brand,
        'imageUrl': imageUrl,
        'variant': variant,
        'quantity': quantity,
        'unitPrice': unitPrice,
        'mrp': mrp,
        'gstRate': gstRate,
        'priceIncludesGst': priceIncludesGst,
        'hsnCode': hsnCode,
        'lineSubtotal': lineSubtotal,
        'lineTaxableAmount': lineTaxableAmount,
        'lineGstAmount': lineGstAmount,
        'cgstAmount': cgstAmount,
        'sgstAmount': sgstAmount,
        'lineTotal': lineTotal,
        'sellerType': sellerType,
        'workshopId': workshopId,
        'workshopName': workshopName,
      };

  factory ShopOrderItem.fromJson(Map<String, dynamic> j) => ShopOrderItem(
        productId: j['productId'] ?? '',
        productCode: j['productCode'] ?? '',
        name: j['name'] ?? '',
        brand: j['brand'] ?? '',
        imageUrl: j['imageUrl'] ?? '',
        variant: j['variant'] ?? '',
        quantity: (j['quantity'] as num?)?.toInt() ?? 1,
        unitPrice: (j['unitPrice'] as num?)?.toDouble() ?? 0.0,
        mrp: (j['mrp'] as num?)?.toDouble() ?? 0.0,
        gstRate: (j['gstRate'] as num?)?.toDouble() ?? 18.0,
        priceIncludesGst: j['priceIncludesGst'] ?? true,
        hsnCode: j['hsnCode'] ?? '8708',
        lineSubtotal: (j['lineSubtotal'] as num?)?.toDouble() ?? 0.0,
        lineTaxableAmount: (j['lineTaxableAmount'] as num?)?.toDouble() ?? 0.0,
        lineGstAmount: (j['lineGstAmount'] as num?)?.toDouble() ?? 0.0,
        cgstAmount: (j['cgstAmount'] as num?)?.toDouble() ?? 0.0,
        sgstAmount: (j['sgstAmount'] as num?)?.toDouble() ?? 0.0,
        lineTotal: (j['lineTotal'] as num?)?.toDouble() ?? 0.0,
        sellerType: j['sellerType'] ?? 'ADMIN',
        workshopId: j['workshopId'] ?? '',
        workshopName: j['workshopName'] ?? '',
      );
}

class ShopOrderTimelineEntry {
  final String status;
  final String title;
  final String note;
  final String at;

  const ShopOrderTimelineEntry({
    required this.status,
    required this.title,
    required this.note,
    required this.at,
  });

  Map<String, dynamic> toJson() => {'status': status, 'title': title, 'note': note, 'at': at};
  factory ShopOrderTimelineEntry.fromJson(Map<String, dynamic> j) => ShopOrderTimelineEntry(
        status: j['status'] ?? '',
        title: j['title'] ?? '',
        note: j['note'] ?? '',
        at: j['at'] ?? '',
      );
}

class ShopOrder {
  final String id;
  final String orderNumber;
  final String customerId;
  final String customerName;
  final String customerPhone;
  final String customerEmail;
  final List<ShopOrderItem> items;
  final double subtotal;
  final double taxableAmount;
  final double discountAmount;
  final String? couponCode;
  final double gstAmount;
  final double cgstAmount;
  final double sgstAmount;
  final double deliveryCharge;
  final double totalAmount;
  final ShopDeliveryMethod deliveryMethod;
  final String deliveryEstimateText;
  final DeliveryAddress? deliveryAddress;
  final ShopOrderStatus status;
  final ShopPaymentStatus paymentStatus;
  final String razorpayOrderId;
  final String razorpayPaymentId;
  final String invoiceNumber;
  final String cancellationReason;
  final List<ShopOrderTimelineEntry> timeline;
  final int createdAtMs;
  final int updatedAtMs;

  const ShopOrder({
    required this.id,
    required this.orderNumber,
    required this.customerId,
    required this.customerName,
    required this.customerPhone,
    this.customerEmail = '',
    required this.items,
    required this.subtotal,
    this.taxableAmount = 0.0,
    this.discountAmount = 0.0,
    this.couponCode,
    required this.gstAmount,
    this.cgstAmount = 0.0,
    this.sgstAmount = 0.0,
    required this.deliveryCharge,
    required this.totalAmount,
    this.deliveryMethod = ShopDeliveryMethod.standard,
    this.deliveryEstimateText = '2-4 business days',
    this.deliveryAddress,
    this.status = ShopOrderStatus.placed,
    this.paymentStatus = ShopPaymentStatus.paid,
    this.razorpayOrderId = '',
    this.razorpayPaymentId = '',
    this.invoiceNumber = '',
    this.cancellationReason = '',
    this.timeline = const [],
    this.createdAtMs = 0,
    this.updatedAtMs = 0,
  });

  ShopOrder copyWith({
    ShopOrderStatus? status,
    ShopPaymentStatus? paymentStatus,
    String? cancellationReason,
    List<ShopOrderTimelineEntry>? timeline,
    int? updatedAtMs,
  }) =>
      ShopOrder(
        id: id,
        orderNumber: orderNumber,
        customerId: customerId,
        customerName: customerName,
        customerPhone: customerPhone,
        customerEmail: customerEmail,
        items: items,
        subtotal: subtotal,
        taxableAmount: taxableAmount,
        discountAmount: discountAmount,
        couponCode: couponCode,
        gstAmount: gstAmount,
        cgstAmount: cgstAmount,
        sgstAmount: sgstAmount,
        deliveryCharge: deliveryCharge,
        totalAmount: totalAmount,
        deliveryMethod: deliveryMethod,
        deliveryEstimateText: deliveryEstimateText,
        deliveryAddress: deliveryAddress,
        status: status ?? this.status,
        paymentStatus: paymentStatus ?? this.paymentStatus,
        razorpayOrderId: razorpayOrderId,
        razorpayPaymentId: razorpayPaymentId,
        invoiceNumber: invoiceNumber,
        cancellationReason: cancellationReason ?? this.cancellationReason,
        timeline: timeline ?? this.timeline,
        createdAtMs: createdAtMs,
        updatedAtMs: updatedAtMs ?? this.updatedAtMs,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'orderNumber': orderNumber,
        'customerId': customerId,
        'customerName': customerName,
        'customerPhone': customerPhone,
        'customerEmail': customerEmail,
        'items': items.map((e) => e.toJson()).toList(),
        'subtotal': subtotal,
        'taxableAmount': taxableAmount,
        'discountAmount': discountAmount,
        'couponCode': couponCode,
        'gstAmount': gstAmount,
        'cgstAmount': cgstAmount,
        'sgstAmount': sgstAmount,
        'deliveryCharge': deliveryCharge,
        'totalAmount': totalAmount,
        'deliveryMethod': deliveryMethod.wireValue,
        'deliveryEstimateText': deliveryEstimateText,
        'deliveryAddress': deliveryAddress?.toJson(),
        'status': status.wireValue,
        'paymentStatus': paymentStatus.wireValue,
        'razorpayOrderId': razorpayOrderId,
        'razorpayPaymentId': razorpayPaymentId,
        'invoiceNumber': invoiceNumber,
        'cancellationReason': cancellationReason,
        'timeline': timeline.map((e) => e.toJson()).toList(),
        'createdAtMs': createdAtMs,
        'updatedAtMs': updatedAtMs,
      };

  /// Serializes the order for `/shopOrders/{orderId}`. Server timestamps `createdAt`/`updatedAt`
  /// are attached via Firestore REST `REQUEST_TIME` transforms.
  Map<String, dynamic> toFirestoreMap() => {
        'id': id,
        'orderNumber': orderNumber,
        'customerId': customerId,
        'customerName': customerName,
        'customerPhone': customerPhone,
        'customerEmail': customerEmail,
        'items': items.map((e) => e.toJson()).toList(),
        'subtotal': subtotal,
        'taxableAmount': taxableAmount,
        'discountAmount': discountAmount,
        'couponCode': couponCode,
        'gstAmount': gstAmount,
        'cgstAmount': cgstAmount,
        'sgstAmount': sgstAmount,
        'deliveryCharge': deliveryCharge,
        'totalAmount': totalAmount,
        'deliveryMethod': deliveryMethod.wireValue,
        'deliveryEstimateText': deliveryEstimateText,
        'deliveryAddress': deliveryAddress?.toJson(),
        'status': status.wireValue,
        'paymentStatus': paymentStatus.wireValue,
        'razorpayOrderId': razorpayOrderId,
        'razorpayPaymentId': razorpayPaymentId,
        'invoiceNumber': invoiceNumber,
        'cancellationReason': cancellationReason,
        'timeline': timeline.map((e) => e.toJson()).toList(),
      };

  factory ShopOrder.fromJson(Map<String, dynamic> j) => ShopOrder(
        id: j['id'] ?? '',
        orderNumber: j['orderNumber'] ?? '',
        customerId: j['customerId'] ?? '',
        customerName: j['customerName'] ?? '',
        customerPhone: j['customerPhone'] ?? '',
        customerEmail: j['customerEmail'] ?? '',
        items: (j['items'] as List? ?? const []).map((e) => ShopOrderItem.fromJson(Map<String, dynamic>.from(e))).toList(),
        subtotal: (j['subtotal'] as num?)?.toDouble() ?? 0.0,
        taxableAmount: (j['taxableAmount'] as num?)?.toDouble() ?? 0.0,
        discountAmount: (j['discountAmount'] as num?)?.toDouble() ?? 0.0,
        couponCode: j['couponCode'],
        gstAmount: (j['gstAmount'] as num?)?.toDouble() ?? 0.0,
        cgstAmount: (j['cgstAmount'] as num?)?.toDouble() ?? ((j['gstAmount'] as num?)?.toDouble() ?? 0.0) / 2.0,
        sgstAmount: (j['sgstAmount'] as num?)?.toDouble() ?? ((j['gstAmount'] as num?)?.toDouble() ?? 0.0) / 2.0,
        deliveryCharge: (j['deliveryCharge'] as num?)?.toDouble() ?? 0.0,
        totalAmount: (j['totalAmount'] as num?)?.toDouble() ?? 0.0,
        deliveryMethod: ShopDeliveryMethod.values.firstWhere(
          (e) {
            final raw = (j['deliveryMethod'] ?? '').toString().trim().toUpperCase();
            return e.wireValue.toUpperCase() == raw || e.name.toUpperCase() == raw;
          },
          orElse: () => ShopDeliveryMethod.standard,
        ),
        deliveryEstimateText: j['deliveryEstimateText'] ?? '2-4 business days',
        deliveryAddress: j['deliveryAddress'] != null ? DeliveryAddress.fromJson(Map<String, dynamic>.from(j['deliveryAddress'])) : null,
        status: ShopOrderStatus.values.firstWhere(
          (e) {
            final raw = (j['status'] ?? '').toString().trim().toUpperCase();
            return e.wireValue.toUpperCase() == raw || e.name.toUpperCase() == raw;
          },
          orElse: () => ShopOrderStatus.placed,
        ),
        paymentStatus: ShopPaymentStatus.values.firstWhere(
          (e) {
            final raw = (j['paymentStatus'] ?? '').toString().trim().toUpperCase();
            return e.wireValue.toUpperCase() == raw || e.name.toUpperCase() == raw;
          },
          orElse: () => ShopPaymentStatus.paid,
        ),
        razorpayOrderId: j['razorpayOrderId'] ?? '',
        razorpayPaymentId: j['razorpayPaymentId'] ?? '',
        invoiceNumber: j['invoiceNumber'] ?? '',
        cancellationReason: j['cancellationReason'] ?? '',
        timeline: (j['timeline'] as List? ?? const []).map((e) => ShopOrderTimelineEntry.fromJson(Map<String, dynamic>.from(e))).toList(),
        createdAtMs: _parseTimestampMs(j['createdAtMs'] ?? j['createdAt']),
        updatedAtMs: _parseTimestampMs(j['updatedAtMs'] ?? j['updatedAt']),
      );
}

class ShopConfig {
  final double freeDeliveryThreshold;
  final double standardDeliveryCharge;
  final double expressDeliveryCharge;
  final String standardDeliveryEta;
  final String expressDeliveryEta;
  final String defaultReturnPolicyText;
  final String defaultWarrantyText;
  final String sellerLegalName;
  final String sellerGstin;
  final String sellerAddress;

  const ShopConfig({
    this.freeDeliveryThreshold = 999.0,
    this.standardDeliveryCharge = 49.0,
    this.expressDeliveryCharge = 129.0,
    this.standardDeliveryEta = '2-4 business days',
    this.expressDeliveryEta = 'Next business day',
    this.defaultReturnPolicyText = '7-day replacement for unused parts in original packaging.',
    this.defaultWarrantyText = 'Manufacturer warranty applies as per brand policy.',
    this.sellerLegalName = 'NandhiApp Automotive Commerce Pvt. Ltd.',
    this.sellerGstin = '33AABCN1234F1Z5',
    this.sellerAddress = 'Avinashi Road, Peelamedu, Coimbatore, Tamil Nadu 641004',
  });

  ShopConfig copyWith({
    double? freeDeliveryThreshold,
    double? standardDeliveryCharge,
    double? expressDeliveryCharge,
    String? standardDeliveryEta,
    String? expressDeliveryEta,
    String? defaultReturnPolicyText,
    String? defaultWarrantyText,
    String? sellerLegalName,
    String? sellerGstin,
    String? sellerAddress,
  }) =>
      ShopConfig(
        freeDeliveryThreshold: freeDeliveryThreshold ?? this.freeDeliveryThreshold,
        standardDeliveryCharge: standardDeliveryCharge ?? this.standardDeliveryCharge,
        expressDeliveryCharge: expressDeliveryCharge ?? this.expressDeliveryCharge,
        standardDeliveryEta: standardDeliveryEta ?? this.standardDeliveryEta,
        expressDeliveryEta: expressDeliveryEta ?? this.expressDeliveryEta,
        defaultReturnPolicyText: defaultReturnPolicyText ?? this.defaultReturnPolicyText,
        defaultWarrantyText: defaultWarrantyText ?? this.defaultWarrantyText,
        sellerLegalName: sellerLegalName ?? this.sellerLegalName,
        sellerGstin: sellerGstin ?? this.sellerGstin,
        sellerAddress: sellerAddress ?? this.sellerAddress,
      );

  Map<String, dynamic> toJson() => {
        'freeDeliveryThreshold': freeDeliveryThreshold,
        'standardDeliveryCharge': standardDeliveryCharge,
        'expressDeliveryCharge': expressDeliveryCharge,
        'standardDeliveryEta': standardDeliveryEta,
        'expressDeliveryEta': expressDeliveryEta,
        'defaultReturnPolicyText': defaultReturnPolicyText,
        'defaultWarrantyText': defaultWarrantyText,
        'sellerLegalName': sellerLegalName,
        'sellerGstin': sellerGstin,
        'sellerAddress': sellerAddress,
      };

  factory ShopConfig.fromJson(Map<String, dynamic> j) => ShopConfig(
        freeDeliveryThreshold: (j['freeDeliveryThreshold'] as num?)?.toDouble() ?? 999.0,
        standardDeliveryCharge: (j['standardDeliveryCharge'] as num?)?.toDouble() ?? 49.0,
        expressDeliveryCharge: (j['expressDeliveryCharge'] as num?)?.toDouble() ?? 129.0,
        standardDeliveryEta: j['standardDeliveryEta'] ?? '2-4 business days',
        expressDeliveryEta: j['expressDeliveryEta'] ?? 'Next business day',
        defaultReturnPolicyText: j['defaultReturnPolicyText'] ?? '7-day replacement for unused parts in original packaging.',
        defaultWarrantyText: j['defaultWarrantyText'] ?? 'Manufacturer warranty applies as per brand policy.',
        sellerLegalName: j['sellerLegalName'] ?? 'NandhiApp Automotive Commerce Pvt. Ltd.',
        sellerGstin: j['sellerGstin'] ?? '33AABCN1234F1Z5',
        sellerAddress: j['sellerAddress'] ?? 'Avinashi Road, Peelamedu, Coimbatore, Tamil Nadu 641004',
      );
}

class ShopPricingPreview {
  final double subtotal;
  final double discountAmount;
  final String? couponCode;
  final double gstAmount;
  final double cgstAmount;
  final double sgstAmount;
  final double deliveryCharge;
  final double totalAmount;
  final String deliveryEstimateText;

  const ShopPricingPreview({
    this.subtotal = 0.0,
    this.discountAmount = 0.0,
    this.couponCode,
    this.gstAmount = 0.0,
    this.cgstAmount = 0.0,
    this.sgstAmount = 0.0,
    this.deliveryCharge = 0.0,
    this.totalAmount = 0.0,
    this.deliveryEstimateText = '2-4 business days',
  });
}

enum SellerFilterMode {
  all('All Sellers'),
  nandhiDirect('NandhiApp Direct'),
  workshopPartners('Workshop Stores');

  final String label;
  const SellerFilterMode(this.label);
}

class ShopFilterState {
  final String? categoryId;
  final Set<String> selectedBrands;
  final double? minPrice;
  final double? maxPrice;
  final double? minRating;
  final bool inStockOnly;
  final int? minDiscountPercent;
  final SellerFilterMode sellerFilter;

  const ShopFilterState({
    this.categoryId,
    this.selectedBrands = const {},
    this.minPrice,
    this.maxPrice,
    this.minRating,
    this.inStockOnly = false,
    this.minDiscountPercent,
    this.sellerFilter = SellerFilterMode.all,
  });

  int get activeCount {
    var count = 0;
    if (categoryId != null && categoryId!.isNotEmpty) count++;
    if (selectedBrands.isNotEmpty) count++;
    if (minPrice != null || maxPrice != null) count++;
    if (minRating != null) count++;
    if (inStockOnly) count++;
    if (minDiscountPercent != null) count++;
    if (sellerFilter != SellerFilterMode.all) count++;
    return count;
  }

  ShopFilterState copyWith({
    String? categoryId,
    bool clearCategory = false,
    Set<String>? selectedBrands,
    double? minPrice,
    double? maxPrice,
    bool clearPrice = false,
    double? minRating,
    bool clearRating = false,
    bool? inStockOnly,
    int? minDiscountPercent,
    bool clearDiscount = false,
    SellerFilterMode? sellerFilter,
  }) =>
      ShopFilterState(
        categoryId: clearCategory ? null : (categoryId ?? this.categoryId),
        selectedBrands: selectedBrands ?? this.selectedBrands,
        minPrice: clearPrice ? null : (minPrice ?? this.minPrice),
        maxPrice: clearPrice ? null : (maxPrice ?? this.maxPrice),
        minRating: clearRating ? null : (minRating ?? this.minRating),
        inStockOnly: inStockOnly ?? this.inStockOnly,
        minDiscountPercent: clearDiscount ? null : (minDiscountPercent ?? this.minDiscountPercent),
        sellerFilter: sellerFilter ?? this.sellerFilter,
      );
}

// Diagnostics models

class DiagnosticReport {
  final String symptomSummary;
  final String possibleCause;
  final String urgencyLevel; // LOW, MEDIUM, CRITICAL
  final String recommendedCategoryId;
  final String recommendedCategoryName;
  final int estimatedCostMin;
  final int estimatedCostMax;
  final String safetyTip;

  const DiagnosticReport({
    required this.symptomSummary,
    required this.possibleCause,
    required this.urgencyLevel,
    required this.recommendedCategoryId,
    required this.recommendedCategoryName,
    required this.estimatedCostMin,
    required this.estimatedCostMax,
    required this.safetyTip,
  });
}

class DiagnosticChatMessage {
  final String id;
  final bool isUser;
  final String text;
  final DiagnosticReport? report;

  const DiagnosticChatMessage({
    required this.id,
    required this.isUser,
    required this.text,
    this.report,
  });
}

// Currency formatting helper

String formatInr(num amount) {
  final val = amount.toDouble();
  final neg = val < 0;
  final absVal = val.abs();
  final fixed = (absVal % 1.0 == 0.0) ? absVal.round().toString() : absVal.toStringAsFixed(2);
  final parts = fixed.split('.');
  final intPart = parts[0];
  String formattedInt;
  if (intPart.length <= 3) {
    formattedInt = intPart;
  } else {
    final lastThree = intPart.substring(intPart.length - 3);
    final rest = intPart.substring(0, intPart.length - 3);
    final buf = StringBuffer();
    for (var i = 0; i < rest.length; i++) {
      if (i > 0 && (rest.length - i) % 2 == 0) buf.write(',');
      buf.write(rest[i]);
    }
    formattedInt = '${buf.toString()},$lastThree';
  }
  final out = parts.length > 1 ? '₹$formattedInt.${parts[1]}' : '₹$formattedInt';
  return neg ? '-$out' : out;
}

String encodeJsonList(List<Map<String, dynamic>> list) => jsonEncode(list);
