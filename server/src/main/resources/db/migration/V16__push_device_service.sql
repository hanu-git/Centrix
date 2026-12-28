-- Which service delivers to each phone: FIREBASE for Android, APNS for iPhone and iPad, and APNS_SANDBOX for
-- development builds of the iPhone app installed from Xcode. Phones registered before this are all Android.
ALTER TABLE push_devices ADD COLUMN service VARCHAR(20) NOT NULL DEFAULT 'FIREBASE';
