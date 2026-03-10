package com.ai.Echo

import android.app.Activity
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.messaging.FirebaseMessaging

class GoogleAuthClient(
    private val activity: ComponentActivity,
    private val onResult: (Boolean) -> Unit
) {
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()

    private val googleSignInClient: GoogleSignInClient by lazy {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            // Ensure this Web Client ID matches your Firebase Console -> Project Settings
            .requestIdToken("29905288838-r78elj83hglalullips44dsuq9p8ton8.apps.googleusercontent.com")
            .build()
        GoogleSignIn.getClient(activity, gso)
    }

    private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)!!
                val credential = GoogleAuthProvider.getCredential(account.idToken, null)

                // 🔥 FIX: Actually sign into Firebase
                firebaseAuth.signInWithCredential(credential)
                    .addOnCompleteListener { authTask ->
                        if (authTask.isSuccessful) {
                            fetchAndLogFcmToken()
                            onResult(true)
                        } else {
                            Log.e("AUTH_LOG", "Firebase Auth failed", authTask.exception)
                            onResult(false)
                        }
                    }
            } catch (e: Exception) {
                Log.e("AUTH_LOG", "Google Sign-In failed", e)
                onResult(false)
            }
        } else {
            onResult(false)
        }
    }

    private fun fetchAndLogFcmToken() {
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                Log.w("FCM_ID_LOG", "Fetching FCM registration token failed", task.exception)
                return@addOnCompleteListener
            }
            val token = task.result
            Log.d("FCM_ID_LOG", "CURRENT_TOKEN: $token")
            // TODO: Send this token to your backend server here
        }
    }

    fun signIn() {
        launcher.launch(googleSignInClient.signInIntent)
    }

    fun signOut() {
        firebaseAuth.signOut()
        googleSignInClient.signOut().addOnCompleteListener {
            Log.d("AUTH_LOG", "Signed out successfully")
        }
    }
}