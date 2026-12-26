package com.kula.dubbing;

import android.app.Application;
import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;

/** Initializes Firebase App Check before any protected cloud request is made. */
public final class KulaDubbingApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        try {
            FirebaseApp firebaseApp = FirebaseApp.initializeApp(this);
            if (firebaseApp != null) {
                FirebaseAppCheck appCheck = FirebaseAppCheck.getInstance(firebaseApp);
                if (BuildConfig.DEBUG) {
                    appCheck.installAppCheckProviderFactory(
                            DebugAppCheckProviderFactory.getInstance());
                } else {
                    appCheck.installAppCheckProviderFactory(
                            PlayIntegrityAppCheckProviderFactory.getInstance());
                }
            }
        } catch (RuntimeException ignored) {
            // Missing Firebase config must not prevent the offline app from opening.
        }
    }
}
