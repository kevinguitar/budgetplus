import FBSDKCoreKit
import Shared
import UIKit

/// The FBSDKCoreKit side of `MetaAppEventsBridge`. The Kotlin `MetaAppEventsImpl` decides when
/// the user can be tracked, this only forwards to the SDK.
///
/// The SDK is only initialized in `enable`, so it stays idle for the users who are never enabled.
/// Its automatic logging is off in Info.plist, every event is logged from here.
final class MetaAppEventsHandler: NSObject, MetaAppEventsDelegate {

    private var didBecomeActiveObserver: NSObjectProtocol?

    func enable(isAdvertiserTrackingEnabled: Bool) {
        ApplicationDelegate.shared.initializeSDK()
        // The SDK reads the ATT status itself on iOS 17+, the flag is only used on iOS 16.
        // Its setter is deprecated for that reason, the warning is expected.
        if #unavailable(iOS 17) {
            Settings.shared.isAdvertiserTrackingEnabled = isAdvertiserTrackingEnabled
        }
        Settings.shared.isAdvertiserIDCollectionEnabled = true

        // Log the app launches, they're what Meta uses to attribute the install. The app is
        // already active when it's enabled, so log this launch right away.
        AppEvents.shared.activateApp()
        guard didBecomeActiveObserver == nil else { return }
        didBecomeActiveObserver = NotificationCenter.default.addObserver(
            forName: UIApplication.didBecomeActiveNotification,
            object: nil,
            queue: .main
        ) { _ in
            AppEvents.shared.activateApp()
        }
    }

    func disable() {
        // Nothing to reset, the SDK isn't initialized unless it's enabled in this session.
    }

    func logEvent(name: String, parameters: [String: String]) {
        AppEvents.shared.logEvent(AppEvents.Name(rawValue: name), parameters: eventParameters(parameters))
    }

    func logPurchase(amount: Double, currency: String, parameters: [String: String]) {
        AppEvents.shared.logPurchase(amount: amount, currency: currency, parameters: eventParameters(parameters))
    }

    private func eventParameters(_ parameters: [String: String]) -> [AppEvents.ParameterName: Any] {
        Dictionary(uniqueKeysWithValues: parameters.map { (AppEvents.ParameterName(rawValue: $0.key), $0.value) })
    }
}
