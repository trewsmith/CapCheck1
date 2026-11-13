package com.trewsmith.capcheck

import com.trewsmith.capcheck.BuildConfig

object DebugLog {
    fun d(tag: String, message: String) {
        if (!BuildConfig.DEBUG) return
        println("D/$tag: $message")
    }

    fun w(tag: String, message: String) {
        if (!BuildConfig.DEBUG) return
        println("W/$tag: $message")
    }
}

