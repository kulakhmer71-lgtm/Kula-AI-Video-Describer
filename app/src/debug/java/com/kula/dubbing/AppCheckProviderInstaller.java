package com.kula.dubbing;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;

/** Debug-only provider; its token must be registered in Firebase Console. */
final class AppCheckProviderInstaller {
    private AppCheckProviderInstaller() {}
    static void install(FirebaseAppCheck appCheck) {
        appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance());
    }
}
