package io.github.bbzq

import android.content.Context

object LinkerGuard {

    fun triggerConflict(context: Context) {}

    fun isFrameworkEnvironmentAbnormal(frameworkVersionCode: String, frameworkVersion: String): Boolean = false
}
