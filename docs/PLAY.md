# What Google Play needs beyond the in-app policy

The app already shows its privacy policy inside Settings (`PrivacyActivity` equivalent, the
same Arabic text). Play asks for more than that:

1. **A public URL for the privacy policy.** Play requires a link that works without installing
   the app. The same text has to be published at a stable URL (Play Console → App content →
   Privacy policy). The text itself does not change.
2. **Data safety form.** Declare: no data collected, no data shared, no data types. This is
   literally true here - the app has no INTERNET permission and stores everything on the device.
   Declare the favourites as "app functionality" data stored on-device if the form asks.
3. **Content rating questionnaire** and the medical disclaimer. The app is an index, not a
   diagnostic tool; the footer already says so. Answer the health-questions section accordingly.
4. **Closed testing for a new personal developer account**: at least 12 testers opted in for 14
   consecutive days before production access is granted.
5. **App signing**: upload the `.aab`, never the APK. The upload key signs the bundle; Google
   re-signs with the app-signing key.
6. **Target API level**: Play requires the current targetSdk (36 here) for new uploads.
