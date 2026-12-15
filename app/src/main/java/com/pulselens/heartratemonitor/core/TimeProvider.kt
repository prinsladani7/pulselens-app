package com.pulselens.heartratemonitor.core

import android.os.SystemClock
import javax.inject.Inject
import javax.inject.Singleton

interface TimeProvider {
    fun nowEpochMillis(): Long
    fun elapsedRealtimeNanos(): Long
}

@Singleton
class SystemTimeProvider @Inject constructor() : TimeProvider {
    override fun nowEpochMillis(): Long = System.currentTimeMillis()
    override fun elapsedRealtimeNanos(): Long = SystemClock.elapsedRealtimeNanos()
}
