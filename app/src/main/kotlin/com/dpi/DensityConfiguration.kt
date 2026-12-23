/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.dpi

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.util.Log
import timber.log.Timber
import kotlin.math.roundToInt

/**
 * Configuration class for adjusting screen density dynamically.
 * Applies density scaling to the entire application and maintains it across activity lifecycle events.
 */
internal class DensityConfiguration(
    private var densityScale: Float
) : ActivityLifecycleManager() {

    // Stays false at 100% until the user changes the scale, so the system density is left alone.
    private var isActive = densityScale != 1.0f

    /**
     * Applies the density scaling to the application context.
     * This method should be called once during initialization.
     */
    @SuppressLint("LogNotTimber")
    fun applyDensityScaling(context: Context) {
        try {
            onCreate()
            applyTo(context.resources)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply configuration", e)
        }
    }

    fun setScale(context: Context, scale: Float) {
        densityScale = scale
        isActive = true
        try {
            applyTo(context.resources)
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to change density")
        }
    }

    /**
     * Updates the density DPI in the configuration and applies it to resources.
     * The base value is read from the system, which is not affected by our override.
     */
    private fun applyTo(resources: Resources) {
        if (!isActive) return
        val newDensityDpi = (Resources.getSystem().displayMetrics.densityDpi * densityScale).roundToInt()
        val config = Configuration(resources.configuration)
        config.densityDpi = newDensityDpi
        Timber.tag(TAG).i("Updated densityDpi to: $newDensityDpi")
        @Suppress("DEPRECATION")
        resources.updateConfiguration(config, resources.displayMetrics)
    }

    /**
     * Reapply density scaling when an activity is created.
     */
    override fun onActivityCreated(activity: Activity) {
        applyDensityToActivity(activity)
    }

    /**
     * Reapply density scaling when an activity is resumed.
     */
    override fun onActivityResumed(activity: Activity) {
        applyDensityToActivity(activity)
    }

    /**
     * Reapply density scaling when an activity is started.
     */
    override fun onActivityStarted(activity: Activity) {
        applyDensityToActivity(activity)
    }

    /**
     * Applies the density configuration to a specific activity's resources.
     */
    private fun applyDensityToActivity(activity: Activity) {
        try {
            applyTo(activity.resources)
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to update density for activity")
        }
    }

    companion object {
        private val TAG = DensityConfiguration::class.java.simpleName
    }
}
