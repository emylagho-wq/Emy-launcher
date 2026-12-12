package com.aku.launcher

import android.service.notification.NotificationListenerService

// Servis kosong. Android hanya benarkan app baca lagu yang sedang dimainkan
// (tajuk, artis, gambar album) jika app ada "akses notifikasi".
// Bila pengguna beri akses kepada servis ini, Papan boleh guna MediaSessionManager.
class PendengarMedia : NotificationListenerService()
