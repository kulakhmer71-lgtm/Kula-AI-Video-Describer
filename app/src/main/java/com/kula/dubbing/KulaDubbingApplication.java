package com.kula.dubbing;

import android.app.Application;
import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;

/** Initializes Firebase App Check before any protected cloud request is made. */
public final class KulaDubbingApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        try {
            FirebaseApp firebaseApp = FirebaseApp.initializeApp(this);
            if (firebaseApp != null) {
                AppCheckProviderInstaller.install(FirebaseAppCheck.getInstance(firebaseApp));
            }
        } catch (RuntimeException ignored) {
            // A missing google-services.json must not prevent offline features
            // or the app from opening. Cloud calls report configuration clearly.
        }
    }
}
