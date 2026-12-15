package com.pulselens.heartratemonitor.core

import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton

interface AppLogger {
    fun d(tag: String, message: String)
    fun w(tag: String, message: String, throwable: Throwable? = null)
    fun e(tag: String, message: String, throwable: Throwable? = null)
}

@Singleton
class AndroidAppLogger @Inject constructor() : AppLogger {
    override fun d(tag: String, message: String) {
        Log.d("PulseLens-$tag", message)
    }

    override fun w(tag: String, message: String, throwable: Throwable?) {
        Log.w("PulseLens-$tag", message, throwable)
    }

    override fun e(tag: String, message: String, throwable: Throwable?) {
        Log.e("PulseLens-$tag", message, throwable)
    }
}
