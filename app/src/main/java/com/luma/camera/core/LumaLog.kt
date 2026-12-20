package com.luma.camera.core

import android.util.Log

object LumaLog {
    private const val TAG = "Luma"
    fun d(msg: String) { Log.d(TAG, msg) }
    fun w(msg: String, t: Throwable? = null) { Log.w(TAG, msg, t) }
    fun e(msg: String, t: Throwable? = null) { Log.e(TAG, msg, t) }
}
