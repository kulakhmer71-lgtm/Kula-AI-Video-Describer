package com.kula.dubbing;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;

/** Production attestation provider. Never replace this with the debug provider. */
final class AppCheckProviderInstaller {
    private AppCheckProviderInstaller() {}
    static void install(FirebaseAppCheck appCheck) {
        appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance());
    }
}
