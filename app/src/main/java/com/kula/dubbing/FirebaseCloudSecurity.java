package com.kula.dubbing;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Supplies short-lived Firebase identity and App Check tokens for protected
 * callable requests. Anonymous sign-in is automatic: no email, password,
 * phone number, or account-registration screen is presented to the user.
 */
public final class FirebaseCloudSecurity {
    private FirebaseCloudSecurity() {}

    public static Map<String, String> authorizationHeaders() throws Exception {
        final FirebaseApp app;
        try {
            app = FirebaseApp.getInstance();
        } catch (IllegalStateException missingConfiguration) {
            throw new Exception("FIREBASE_NOT_CONFIGURED: add this Android app to the Kula Firebase project and include google-services.json.", missingConfiguration);
        }

        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            user = Tasks.await(auth.signInAnonymously(), 30, TimeUnit.SECONDS).getUser();
        }
        if (user == null) throw new Exception("FIREBASE_ANONYMOUS_SIGN_IN_FAILED");

        String idToken = Tasks.await(user.getIdToken(false), 30, TimeUnit.SECONDS).getToken();
        if (idToken == null || idToken.isEmpty()) throw new Exception("FIREBASE_ID_TOKEN_MISSING");

        String appCheckToken = Tasks.await(
                FirebaseAppCheck.getInstance(app).getAppCheckToken(false),
                45, TimeUnit.SECONDS).getToken();
        if (appCheckToken == null || appCheckToken.isEmpty()) {
            throw new Exception("FIREBASE_APP_CHECK_TOKEN_MISSING");
        }

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + idToken);
        headers.put("X-Firebase-AppCheck", appCheckToken);
        return headers;
    }
}
