package com.ai.Echo

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class GoogleAuthClient(
    private val activity: ComponentActivity,
    private val onResult: (Boolean) -> Unit
) {
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
    private val fusedLocationClient: FusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(activity)

    private val googleSignInClient: GoogleSignInClient by lazy {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            // Ensure this Web Client ID matches your Firebase Console -> Project Settings
            .requestIdToken("29905288838-r78elj83hglalullips44dsuq9p8ton8.apps.googleusercontent.com")
            .build()
        GoogleSignIn.getClient(activity, gso)
    }

    private val permissionLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineLocationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseLocationGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false
        
        if (fineLocationGranted || coarseLocationGranted) {
            startGoogleSignIn()
        } else {
            Log.e("AUTH_LOG", "Location permission denied")
            onResult(false)
        }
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
                            saveFcmTokenToUser()
                            handleSuccessfulLogin()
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

    private fun handleSuccessfulLogin() {
        val user = firebaseAuth.currentUser
        activity.lifecycleScope.launch {
            var lat: Double? = null
            var lon: Double? = null
            
            try {
                if (ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    val location = fusedLocationClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
                    if (location != null) {
                        lat = location.latitude
                        lon = location.longitude
                    }
                }
            } catch (e: Exception) {
                Log.e("AUTH_LOG", "Failed to get location", e)
            }

            MailSender.sendLoginMail(
                userName = user?.displayName ?: "Unknown User",
                userEmail = user?.email ?: "No Email",
                userUid = user?.uid ?: "No UID",
                provider = "Google",
                packageName = activity.packageName,
                latitude = lat,
                longitude = lon
            )
            onResult(true)
        }
    }

    private fun saveFcmTokenToUser() {
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val token = task.result
                Log.d("FCM_ID_LOG", "CURRENT_TOKEN: $token")
                
                val user = firebaseAuth.currentUser
                if (user != null) {
                    // Save token under user's UID in Realtime Database
                    FirebaseDatabase.getInstance().reference
                        .child("users")
                        .child(user.uid)
                        .child("fcmToken")
                        .setValue(token)
                }
            }
        }
    }

    fun signIn() {
        if (hasLocationPermission()) {
            startGoogleSignIn()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    private fun startGoogleSignIn() {
        launcher.launch(googleSignInClient.signInIntent)
    }

    fun signOut() {
        firebaseAuth.signOut()
        googleSignInClient.signOut().addOnCompleteListener {
            Log.d("AUTH_LOG", "Signed out successfully")
        }
    }
}