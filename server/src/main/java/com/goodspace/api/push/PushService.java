package com.goodspace.api.push;

/** The service that delivers to a phone. The names are stored in push_devices.service. */
public enum PushService {
    /** Firebase Cloud Messaging, for Android. */
    FIREBASE,
    /** Apple Push Notification service, for iPhone and iPad apps from the App Store or TestFlight. */
    APNS,
    /** Apple's development server, for builds installed from Xcode. */
    APNS_SANDBOX
}
