package com.kula.dubbing;

import android.app.Application;
import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;

/** Initializes Firebase App Check before any protected cloud request is made. */
public final class KulaDubbingApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        try {
            FirebaseApp firebaseApp = FirebaseApp.initializeApp(this);
            if (firebaseApp != null) {
                FirebaseAppCheck.getInstance(firebaseApp)
                        .installAppCheckProviderFactory(
                                PlayIntegrityAppCheckProviderFactory.getInstance());
            }
        } catch (RuntimeException ignored) {
            // A missing google-services.json must not prevent offline features
            // or the app from opening. Cloud calls report configuration clearly.
        }
    }
}
