package com.example.tarea31_firebase

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

internal const val EMPLOYEE_CHANNEL = "empleados_notificaciones"

internal fun employeeDatabase(): FirebaseDatabase = FirebaseDatabase.getInstance(
    "https://tarea-3-2-firebase-default-rtdb.firebaseio.com/",
)

internal fun createEmployeeChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            EMPLOYEE_CHANNEL, "Notificaciones de empleados", NotificationManager.IMPORTANCE_HIGH,
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}

internal fun syncFcmToken(uid: String) {
    FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
        if (FirebaseAuth.getInstance().currentUser?.uid == uid) saveFcmToken(uid, token)
    }.addOnFailureListener {
        FirebaseCrashlytics.getInstance().log("No se pudo obtener token FCM")
    }
}

private fun saveFcmToken(uid: String, token: String) {
    if (FirebaseAuth.getInstance().currentUser?.uid != uid) return
    employeeDatabase().getReference("usuarios").child(uid).child("fcmToken").setValue(token)
        .addOnFailureListener {
            FirebaseCrashlytics.getInstance().log("No se pudo guardar token FCM")
        }
}

class EmployeeMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        FirebaseAuth.getInstance().currentUser?.uid?.let { saveFcmToken(it, token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (FirebaseAuth.getInstance().currentUser == null) return
        createEmployeeChannel(this)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, EMPLOYEE_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(message.notification?.title ?: message.data["title"] ?: "Directorio de empleados")
            .setContentText(message.notification?.body ?: message.data["body"] ?: "Nueva notificación")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        NotificationManagerCompat.from(this).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
    }
}
