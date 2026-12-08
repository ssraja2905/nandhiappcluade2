import UIKit
import Flutter
import CoreLocation
import PhotosUI
import UniformTypeIdentifiers
import UserNotifications
import WebKit

@main
@objc class AppDelegate: FlutterAppDelegate,
  UIDocumentPickerDelegate,
  UIImagePickerControllerDelegate,
  UINavigationControllerDelegate,
  PHPickerViewControllerDelegate,
  CLLocationManagerDelegate,
  WKScriptMessageHandler {

  private var pendingDocumentResult: FlutterResult?
  private var pendingImageResult: FlutterResult?
  private var pendingLocationResult: FlutterResult?
  private var pendingRecaptchaResult: FlutterResult?
  private weak var recaptchaViewController: UIViewController?
  private lazy var locationManager: CLLocationManager = {
    let mgr = CLLocationManager()
    mgr.delegate = self
    mgr.desiredAccuracy = kCLLocationAccuracyBest
    return mgr
  }()

  private static let allowedUrlSchemes: Set<String> = [
    "https", "tel", "mailto", "maps", "comgooglemaps",
    "whatsapp", "whatsapp-smb", "upi", "tez", "phonepe",
    "paytmmp", "gpay", "bhim", "credpay"
  ]

  override func application(
    _ application: UIApplication,
    didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
  ) -> Bool {
    GeneratedPluginRegistrant.register(with: self)

    // Enable foreground banner, sound, and badge delivery for Push & Live Tracking alerts
    UNUserNotificationCenter.current().delegate = self

    if let controller = window?.rootViewController as? FlutterViewController {
      let handler: FlutterMethodCallHandler = { [weak self] call, result in
        guard let self = self else { return }
        switch call.method {
        case "shareFile":
          self.handleShareFile(call: call, controller: controller, result: result)
        case "shareText":
          self.handleShareText(call: call, controller: controller, result: result)
        case "openUrl":
          self.handleOpenUrl(call: call, result: result)
        case "canOpenUrl":
          self.handleCanOpenUrl(call: call, result: result)
        case "pickDocument":
          self.handlePickDocument(controller: controller, result: result)
        case "pickImageBase64":
          self.handlePickImage(controller: controller, result: result)
        case "getCurrentLocation":
          self.handleGetCurrentLocation(result: result)
        case "requestNotificationPermission":
          self.handleRequestNotificationPermission(result: result)
        case "showPushNotification":
          self.handleShowPushNotification(call: call, result: result)
        case "startOrUpdateLiveTracking":
          self.handleStartOrUpdateLiveTracking(call: call, result: result)
        case "stopLiveTracking":
          self.handleStopLiveTracking(call: call, result: result)
        case "copyToClipboard":
          if let args = call.arguments as? [String: Any],
             let text = args["text"] as? String {
            UIPasteboard.general.string = text
            result(true)
          } else {
            result(false)
          }
        case "getFirebaseConfig":
          self.handleGetFirebaseConfig(result: result)
        case "verifyPhoneRecaptcha":
          self.handleVerifyPhoneRecaptcha(call: call, controller: controller, result: result)
        default:
          result(FlutterMethodNotImplemented)
        }
      }

      let primaryChannel = FlutterMethodChannel(
        name: "com.nandhiapp/native_bridge",
        binaryMessenger: controller.binaryMessenger
      )
      primaryChannel.setMethodCallHandler(handler)

      let legacyChannel = FlutterMethodChannel(
        name: "com.nandhiapp/ios_native",
        binaryMessenger: controller.binaryMessenger
      )
      legacyChannel.setMethodCallHandler(handler)
    }

    return super.application(application, didFinishLaunchingWithOptions: launchOptions)
  }

  private func handleGetFirebaseConfig(result: @escaping FlutterResult) {
    var config: [String: String] = [:]
    if let path = Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist"),
       let dict = NSDictionary(contentsOfFile: path) as? [String: Any] {
      if let projectId = dict["PROJECT_ID"] as? String, !projectId.isEmpty {
        config["projectId"] = projectId
      }
      if let dbId = dict["FIRESTORE_DATABASE_ID"] as? String, !dbId.isEmpty {
        config["databaseId"] = dbId
      }
      if let apiKey = dict["API_KEY"] as? String, !apiKey.isEmpty {
        config["apiKey"] = apiKey
      }
      if let bucket = dict["STORAGE_BUCKET"] as? String, !bucket.isEmpty {
        config["storageBucket"] = bucket
      }
      if let siteKey = dict["RECAPTCHA_SITE_KEY"] as? String, !siteKey.isEmpty {
        config["recaptchaSiteKey"] = siteKey
      }
      if let mapsKey = dict["MAPS_API_KEY"] as? String, !mapsKey.isEmpty {
        config["mapsApiKey"] = mapsKey
      }
    }
    result(config)
  }

  // MARK: - APNs & UNUserNotificationCenterDelegate

  override func userNotificationCenter(
    _ center: UNUserNotificationCenter,
    willPresent notification: UNNotification,
    withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
  ) {
    if #available(iOS 14.0, *) {
      completionHandler([.banner, .list, .sound, .badge])
    } else {
      completionHandler([.alert, .sound, .badge])
    }
  }

  override func application(
    _ application: UIApplication,
    didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data
  ) {
    let tokenHex = deviceToken.map { String(format: "%02.2hhx", $0) }.joined()
    UserDefaults.standard.set(tokenHex, forKey: "nandhi_apns_token")
    super.application(application, didRegisterForRemoteNotificationsWithDeviceToken: deviceToken)
  }

  private func handleRequestNotificationPermission(result: @escaping FlutterResult) {
    let center = UNUserNotificationCenter.current()
    center.requestAuthorization(options: [.alert, .badge, .sound]) { granted, _ in
      DispatchQueue.main.async {
        if granted {
          UIApplication.shared.registerForRemoteNotifications()
        }
        result(granted)
      }
    }
  }

  private func handleShowPushNotification(call: FlutterMethodCall, result: @escaping FlutterResult) {
    guard let args = call.arguments as? [String: Any],
          let title = args["title"] as? String,
          let body = args["body"] as? String else {
      result(false)
      return
    }
    let channel = (args["channel"] as? String) ?? "booking_status"
    let notifId = (args["id"] as? String) ?? "nandhi_\(Int(Date().timeIntervalSince1970 * 1000))"

    let content = UNMutableNotificationContent()
    content.title = title
    content.body = body
    content.sound = .default
    content.categoryIdentifier = channel.uppercased()
    content.threadIdentifier = channel
    if #available(iOS 15.0, *) {
      if channel == "booking_status" || channel == "workshop_received" {
        content.interruptionLevel = .timeSensitive
      } else {
        content.interruptionLevel = .active
      }
    }

    let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 0.25, repeats: false)
    let request = UNNotificationRequest(identifier: notifId, content: content, trigger: trigger)
    UNUserNotificationCenter.current().add(request) { error in
      DispatchQueue.main.async {
        result(error == nil)
      }
    }
  }

  private func handleStartOrUpdateLiveTracking(call: FlutterMethodCall, result: @escaping FlutterResult) {
    guard let args = call.arguments as? [String: Any] else {
      result(false)
      return
    }
    let bookingId = (args["bookingId"] as? String) ?? "active"
    let bookingNumber = (args["bookingNumber"] as? String) ?? ""
    let workshopName = (args["workshopName"] as? String) ?? "NandhiApp Workshop"
    let vehicle = (args["vehicle"] as? String) ?? ""
    let statusLabel = (args["statusLabel"] as? String) ?? "In Progress"
    let stepIndex = max(1, (args["stepIndex"] as? Int) ?? 1)
    let totalSteps = max(1, (args["totalSteps"] as? Int) ?? 7)
    let technician = (args["technician"] as? String) ?? ""
    let eta = (args["eta"] as? String) ?? "In Progress"
    let isCompleted = (args["isCompleted"] as? Bool) ?? false

    let liveId = "nandhi_live_tracking_\(bookingId)"
    let center = UNUserNotificationCenter.current()

    // Persist live snapshot for iOS Live Activities / WidgetKit sync
    let snapshot: [String: Any] = [
      "active": !isCompleted,
      "bookingId": bookingId,
      "bookingNumber": bookingNumber,
      "workshopName": workshopName,
      "vehicle": vehicle,
      "statusLabel": statusLabel,
      "stepIndex": stepIndex,
      "totalSteps": totalSteps,
      "technician": technician,
      "eta": eta,
      "updatedAt": Date().timeIntervalSince1970
    ]
    UserDefaults.standard.set(snapshot, forKey: "nandhi_live_tracking_state")

    if isCompleted {
      center.removeDeliveredNotifications(withIdentifiers: [liveId])
      center.removePendingNotificationRequests(withIdentifiers: [liveId])
      result(true)
      return
    }

    let filledCount = min(totalSteps, max(1, stepIndex))
    let bar = String(repeating: "●", count: filledCount) + String(repeating: "○", count: max(0, totalSteps - filledCount))
    let techText = technician.isEmpty ? "" : " • Tech: \(technician)"

    let content = UNMutableNotificationContent()
    content.title = "LIVE • #\(bookingNumber) \(statusLabel)"
    content.subtitle = "\(bar)  Step \(filledCount)/\(totalSteps) • \(eta)"
    content.body = "\(workshopName) • \(vehicle)\(techText)"
    content.categoryIdentifier = "LIVE_TRACKING"
    content.threadIdentifier = "nandhi_live_tracking"
    content.sound = nil
    if #available(iOS 15.0, *) {
      content.interruptionLevel = .active
    }

    // Replace existing notification with same identifier for seamless live progress update
    let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 0.2, repeats: false)
    let request = UNNotificationRequest(identifier: liveId, content: content, trigger: trigger)
    center.add(request) { error in
      DispatchQueue.main.async {
        result(error == nil)
      }
    }
  }

  private func handleStopLiveTracking(call: FlutterMethodCall, result: @escaping FlutterResult) {
    let args = call.arguments as? [String: Any]
    let bookingId = (args?["bookingId"] as? String) ?? "active"
    let liveId = "nandhi_live_tracking_\(bookingId)"
    UserDefaults.standard.removeObject(forKey: "nandhi_live_tracking_state")
    let center = UNUserNotificationCenter.current()
    center.removeDeliveredNotifications(withIdentifiers: [liveId])
    center.removePendingNotificationRequests(withIdentifiers: [liveId])
    result(true)
  }

  // MARK: - Secure File Sharing & URL Handling

  private func handleShareFile(call: FlutterMethodCall, controller: FlutterViewController, result: @escaping FlutterResult) {
    guard let args = call.arguments as? [String: Any],
          let rawFilename = args["filename"] as? String,
          let typedData = args["bytes"] as? FlutterStandardTypedData else {
      result(FlutterError(code: "INVALID_ARGS", message: "Missing file bytes or filename", details: nil))
      return
    }
    // Prevent path traversal attacks by stripping directory components
    let safeFilename = (rawFilename as NSString).lastPathComponent
    let finalName = safeFilename.isEmpty ? "nandhi_export.pdf" : safeFilename
    let text = args["text"] as? String
    let tempUrl = FileManager.default.temporaryDirectory.appendingPathComponent(finalName)
    do {
      try typedData.data.write(to: tempUrl, options: [.atomic, .completeFileProtection])
      var items: [Any] = [tempUrl]
      if let t = text, !t.isEmpty {
        items.append(t)
      }
      let activityVC = UIActivityViewController(activityItems: items, applicationActivities: nil)
      if let popover = activityVC.popoverPresentationController {
        popover.sourceView = controller.view
        popover.sourceRect = CGRect(x: controller.view.bounds.midX, y: controller.view.bounds.midY, width: 1, height: 1)
      }
      controller.present(activityVC, animated: true) {
        result(true)
      }
    } catch {
      result(FlutterError(code: "WRITE_ERROR", message: error.localizedDescription, details: nil))
    }
  }

  private func handleShareText(call: FlutterMethodCall, controller: FlutterViewController, result: @escaping FlutterResult) {
    guard let args = call.arguments as? [String: Any],
          let text = args["text"] as? String, !text.isEmpty else {
      result(false)
      return
    }
    let activityVC = UIActivityViewController(activityItems: [text], applicationActivities: nil)
    if let popover = activityVC.popoverPresentationController {
      popover.sourceView = controller.view
      popover.sourceRect = CGRect(x: controller.view.bounds.midX, y: controller.view.bounds.midY, width: 1, height: 1)
    }
    controller.present(activityVC, animated: true) {
      result(true)
    }
  }

  private func isAllowedUrl(_ url: URL) -> Bool {
    guard let scheme = url.scheme?.lowercased() else { return false }
    return Self.allowedUrlSchemes.contains(scheme)
  }

  private func handleCanOpenUrl(call: FlutterMethodCall, result: @escaping FlutterResult) {
    guard let args = call.arguments as? [String: Any],
          let urlStr = args["url"] as? String,
          let url = URL(string: urlStr),
          isAllowedUrl(url) else {
      result(false)
      return
    }
    result(UIApplication.shared.canOpenURL(url))
  }

  private func handleOpenUrl(call: FlutterMethodCall, result: @escaping FlutterResult) {
    guard let args = call.arguments as? [String: Any],
          let urlStr = args["url"] as? String,
          let url = URL(string: urlStr),
          isAllowedUrl(url) else {
      result(false)
      return
    }
    DispatchQueue.main.async {
      if UIApplication.shared.canOpenURL(url) {
        UIApplication.shared.open(url, options: [:]) { success in
          result(success)
        }
      } else {
        result(false)
      }
    }
  }

  // MARK: - Location

  private func handleGetCurrentLocation(result: @escaping FlutterResult) {
    guard CLLocationManager.locationServicesEnabled() else {
      result(["error": "GPS_DISABLED"])
      return
    }
    let status: CLAuthorizationStatus
    if #available(iOS 14.0, *) {
      status = locationManager.authorizationStatus
    } else {
      status = CLLocationManager.authorizationStatus()
    }

    switch status {
    case .notDetermined:
      pendingLocationResult = result
      locationManager.requestWhenInUseAuthorization()
    case .restricted, .denied:
      result(["error": "PERMISSION_DENIED"])
    case .authorizedWhenInUse, .authorizedAlways:
      if let loc = locationManager.location {
        result([
          "latitude": loc.coordinate.latitude,
          "longitude": loc.coordinate.longitude,
          "accuracy": loc.horizontalAccuracy
        ])
      } else {
        pendingLocationResult = result
        locationManager.requestLocation()
      }
    @unknown default:
      result(["error": "LOCATION_UNAVAILABLE"])
    }
  }

  func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
    guard let pending = pendingLocationResult else { return }
    let status: CLAuthorizationStatus
    if #available(iOS 14.0, *) {
      status = manager.authorizationStatus
    } else {
      status = CLLocationManager.authorizationStatus()
    }
    if status == .authorizedWhenInUse || status == .authorizedAlways {
      manager.requestLocation()
    } else if status == .denied || status == .restricted {
      pendingLocationResult = nil
      pending(["error": "PERMISSION_DENIED"])
    }
  }

  func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
    guard let pending = pendingLocationResult else { return }
    pendingLocationResult = nil
    if let loc = locations.last {
      pending([
        "latitude": loc.coordinate.latitude,
        "longitude": loc.coordinate.longitude,
        "accuracy": loc.horizontalAccuracy
      ])
    } else {
      pending(["error": "LOCATION_UNAVAILABLE"])
    }
  }

  func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
    guard let pending = pendingLocationResult else { return }
    pendingLocationResult = nil
    pending(["error": error.localizedDescription])
  }

  // MARK: - Privacy-Preserving Document & Photo Pickers

  private func handlePickDocument(controller: FlutterViewController, result: @escaping FlutterResult) {
    pendingDocumentResult = result
    let picker: UIDocumentPickerViewController
    if #available(iOS 14.0, *) {
      var types: [UTType] = [.commaSeparatedText, .plainText, .data]
      if let xlsx = UTType(filenameExtension: "xlsx") {
        types.insert(xlsx, at: 0)
      }
      picker = UIDocumentPickerViewController(forOpeningContentTypes: types, asCopy: true)
    } else {
      picker = UIDocumentPickerViewController(documentTypes: ["public.data", "public.comma-separated-values-text"], in: .import)
    }
    picker.delegate = self
    picker.allowsMultipleSelection = false
    controller.present(picker, animated: true)
  }

  private func handlePickImage(controller: FlutterViewController, result: @escaping FlutterResult) {
    pendingImageResult = result
    if #available(iOS 14.0, *) {
      var config = PHPickerConfiguration()
      config.selectionLimit = 1
      config.filter = .images
      let picker = PHPickerViewController(configuration: config)
      picker.delegate = self
      controller.present(picker, animated: true)
    } else {
      let picker = UIImagePickerController()
      picker.delegate = self
      picker.sourceType = .photoLibrary
      controller.present(picker, animated: true)
    }
  }

  @available(iOS 14.0, *)
  func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
    picker.dismiss(animated: true)
    guard let provider = results.first?.itemProvider,
          provider.canLoadObject(ofClass: UIImage.self) else {
      pendingImageResult?(nil)
      pendingImageResult = nil
      return
    }
    provider.loadObject(ofClass: UIImage.self) { [weak self] object, _ in
      DispatchQueue.main.async {
        if let img = object as? UIImage,
           let jpeg = img.jpegData(compressionQuality: 0.72) {
          self?.pendingImageResult?(jpeg.base64EncodedString())
        } else {
          self?.pendingImageResult?(nil)
        }
        self?.pendingImageResult = nil
      }
    }
  }

  func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
    guard let url = urls.first else {
      pendingDocumentResult?(nil)
      pendingDocumentResult = nil
      return
    }
    let accessed = url.startAccessingSecurityScopedResource()
    defer {
      if accessed { url.stopAccessingSecurityScopedResource() }
    }
    do {
      let data = try Data(contentsOf: url)
      pendingDocumentResult?(FlutterStandardTypedData(bytes: data))
    } catch {
      pendingDocumentResult?(FlutterError(code: "READ_ERR", message: error.localizedDescription, details: nil))
    }
    pendingDocumentResult = nil
  }

  func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
    pendingDocumentResult?(nil)
    pendingDocumentResult = nil
  }

  func imagePickerController(_ picker: UIImagePickerController, didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
    picker.dismiss(animated: true)
    if let img = info[.originalImage] as? UIImage,
       let jpeg = img.jpegData(compressionQuality: 0.72) {
      pendingImageResult?(jpeg.base64EncodedString())
    } else {
      pendingImageResult?(nil)
    }
    pendingImageResult = nil
  }

  func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
    picker.dismiss(animated: true)
    pendingImageResult?(nil)
    pendingImageResult = nil
  }

  private func handleVerifyPhoneRecaptcha(
    call: FlutterMethodCall,
    controller: FlutterViewController,
    result: @escaping FlutterResult
  ) {
    guard let args = call.arguments as? [String: Any],
          let siteKey = (args["siteKey"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
          !siteKey.isEmpty else {
      result(nil)
      return
    }
    let authDomain = ((args["authDomain"] as? String) ?? "kenvira-nandhiapp.firebaseapp.com")
      .trimmingCharacters(in: .whitespacesAndNewlines)

    pendingRecaptchaResult?(nil)
    pendingRecaptchaResult = result

    DispatchQueue.main.async {
      let config = WKWebViewConfiguration()
      config.userContentController.add(self, name: "nandhiRecaptcha")
      let webView = WKWebView(frame: .zero, configuration: config)
      webView.translatesAutoresizingMaskIntoConstraints = false

      let vc = UIViewController()
      vc.title = "Verify Phone Request"
      vc.view.backgroundColor = .systemBackground
      vc.navigationItem.rightBarButtonItem = UIBarButtonItem(
        barButtonSystemItem: .cancel,
        target: self,
        action: #selector(self.cancelRecaptchaVerification)
      )
      vc.view.addSubview(webView)
      NSLayoutConstraint.activate([
        webView.topAnchor.constraint(equalTo: vc.view.safeAreaLayoutGuide.topAnchor),
        webView.leadingAnchor.constraint(equalTo: vc.view.leadingAnchor),
        webView.trailingAnchor.constraint(equalTo: vc.view.trailingAnchor),
        webView.bottomAnchor.constraint(equalTo: vc.view.bottomAnchor)
      ])

      let safeKey = siteKey.replacingOccurrences(of: "'", with: "")
      let html = """
      <!DOCTYPE html>
      <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0">
          <style>
            body { font-family: -apple-system, sans-serif; display: flex; flex-direction: column; align-items: center; justify-content: center; min-height: 85vh; margin: 0; background: #f8fafc; color: #0f172a; }
            .card { background: #fff; padding: 24px; border-radius: 16px; box-shadow: 0 4px 18px rgba(15,23,42,0.08); text-align: center; }
            h3 { margin: 0 0 8px 0; font-size: 18px; }
            p { margin: 0 0 18px 0; font-size: 13px; color: #475569; }
          </style>
          <script>
            function onRecaptchaLoad() {
              grecaptcha.render('rc', {
                'sitekey': '\(safeKey)',
                'callback': function(token) { window.webkit.messageHandlers.nandhiRecaptcha.postMessage(token); },
                'expired-callback': function() { window.webkit.messageHandlers.nandhiRecaptcha.postMessage(''); },
                'error-callback': function() { window.webkit.messageHandlers.nandhiRecaptcha.postMessage(''); }
              });
            }
          </script>
          <script src="https://www.google.com/recaptcha/api.js?onload=onRecaptchaLoad&render=explicit" async defer></script>
        </head>
        <body>
          <div class="card">
            <h3>Google SMS Security Check</h3>
            <p>Complete verification to receive your SMS OTP.</p>
            <div id="rc"></div>
          </div>
        </body>
      </html>
      """

      let nav = UINavigationController(rootViewController: vc)
      self.recaptchaViewController = nav
      controller.present(nav, animated: true)
      webView.loadHTMLString(html, baseURL: URL(string: "https://\(authDomain)/"))
    }
  }

  @objc private func cancelRecaptchaVerification() {
    recaptchaViewController?.dismiss(animated: true)
    recaptchaViewController = nil
    pendingRecaptchaResult?(nil)
    pendingRecaptchaResult = nil
  }

  func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
    guard message.name == "nandhiRecaptcha" else { return }
    let token = (message.body as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
    recaptchaViewController?.dismiss(animated: true)
    recaptchaViewController = nil
    pendingRecaptchaResult?(token?.isEmpty == false ? token : nil)
    pendingRecaptchaResult = nil
  }
}
