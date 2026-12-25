package com.example.admin

import android.app.Application
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

/**
 * Ensures the standalone Salati Management APK connects to the exact same Firebase project
 * (Auth, Firestore, Storage, Functions) even before com.salati.management is added as a
 * separate Android client inside Firebase Console's google-services.json.
 */
class ManagementApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            val options = FirebaseOptions.Builder()
                .setApplicationId(getString(R.string.google_app_id))
                .setApiKey(getString(R.string.google_api_key))
                .setProjectId(getString(R.string.project_id))
                .setStorageBucket(getString(R.string.google_storage_bucket))
                .setGcmSenderId(getString(R.string.gcm_defaultSenderId))
                .build()
            FirebaseApp.initializeApp(this, options)
        }
    }
}
