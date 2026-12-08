import Combine
import Shared
import FBAudienceNetwork
import FirebaseCore
import FirebaseFirestore
import FirebaseMessaging
import GoogleSignIn
import SwiftUI
import WidgetKit

// For full explanation
// https://firebase.google.com/docs/ios/learn-more?hl=en#swiftui
class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate, MessagingDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        FirebaseApp.configure()

        // Configure Google Sign-In from the active GoogleService-Info.plist rather than the
        // static GIDClientID in Info.plist, so the correct OAuth client is used per environment
        // (production vs. stage, which point at different Firebase projects).
        if let clientID = FirebaseApp.app()?.options.clientID {
            GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)
        }

        #if UI_TEST
            UiTestEnvironment.shared.configure(emulatorHost: "127.0.0.1")
        #endif
        Messaging.messaging().delegate = self

        UNUserNotificationCenter.current().delegate = self

        let authOptions: UNAuthorizationOptions = [.alert, .badge, .sound]
        UNUserNotificationCenter.current().requestAuthorization(
            options: authOptions,
            completionHandler: { _, _ in }
        )

        application.registerForRemoteNotifications()

        // Meta Audience Network's advertiser tracking flag must reflect the real ATT
        // authorization result, and must be set before AdMob starts. The Kotlin ads
        // layer owns the ATT flow, so we register a configurator that it invokes with
        // the actual result right before initializing AdMob.
        MetaAdvertiserTracking.shared.configurator = { enabled in
            FBAdSettings.setAdvertiserTrackingEnabled(enabled as! Bool)
        }

        // The Meta SDK isn't exposed to the KMP cinterop either. Must be registered before the
        // app start actions run, MetaAppEventsImpl is one of them.
        MetaAppEventsBridge.shared.setDelegate(delegate: MetaAppEventsHandler())

        // Foundation Models is Swift only as well. Must be registered before the app start
        // actions run, SpeakToRecordSettings checks the support when it's created.
        LocalLlmBridge.shared.setDelegate(delegate: LocalLlmHandler())

        #if !DEBUG
        // Kotlin objects are exposed through `shared`. Calling `CrashlyticsInitializer.initialize()`
        // on the type resolves to NSObject's `+initialize` instead, which silently does nothing.
        CrashlyticsInitializer.shared.initialize()
        #endif

        // WidgetKit is Swift only, let Kotlin reload the record widgets when their data changes.
        RecordWidgetBridge.shared.setTimelineReloader {
            WidgetCenter.shared.reloadAllTimelines()
        }

        BudgetPlusIosAppGraphHolder.shared.graph.appStartActions.forEach { action in
            (action as? CommonAppStartAction)?.onAppStart()
        }

        return true
    }

    func application(
        _ application: UIApplication,
        didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data
    ) {
        Messaging.messaging().apnsToken = deviceToken
    }

    func application(
        _ application: UIApplication,
        continue userActivity: NSUserActivity,
        restorationHandler: @escaping ([UIUserActivityRestoring]?) -> Void
    ) -> Bool {
        guard userActivity.activityType == NSUserActivityTypeBrowsingWeb,
            let incomingURL = userActivity.webpageURL
        else {
            return false
        }

        BudgetPlusIosAppGraphHolder.shared.onNewDeeplink(deeplink: incomingURL.absoluteString)
        return true
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .list, .sound])
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let userInfo = response.notification.request.content.userInfo
        if let deeplink = userInfo["deeplink"] as? String {
            print("Received deeplink from notification: \(deeplink)")
            BudgetPlusIosAppGraphHolder.shared.onNewDeeplink(deeplink: deeplink)
        }
        completionHandler()
    }

    func messaging(_ messaging: Messaging, didReceiveRegistrationToken fcmToken: String?) {
        if let fcmToken = fcmToken {
            BudgetPlusIosAppGraphHolder.shared.graph.authManager.updateFcmToken(newToken: fcmToken)
        }
    }
}

@main
struct iOSApp: App {

    @UIApplicationDelegateAdaptor(AppDelegate.self) var delegate
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            ContentView()
                .onOpenURL { url in
                    BudgetPlusIosAppGraphHolder.shared.onNewDeeplink(deeplink: url.absoluteString)
                }
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                reportRecordWidgetCount()
            }
        }
    }

    /// iOS doesn't notify the app when a widget is added, so report the number of record widgets
    /// whenever the app becomes active to detect the newly added ones.
    private func reportRecordWidgetCount() {
        WidgetCenter.shared.getCurrentConfigurations { result in
            guard case .success(let widgets) = result else { return }
            let count = widgets.filter { $0.kind == "RecordWidget" }.count
            DispatchQueue.main.async {
                RecordWidgetBridge.shared.onWidgetCountChanged(count: Int32(count))
            }
        }
    }
}
