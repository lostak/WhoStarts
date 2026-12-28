package com.example.pooltracker

import android.app.Activity
import com.google.android.play.agesignals.AgeSignalsAccessRequest
import com.google.android.play.agesignals.AgeSignalsManager
import com.google.android.play.agesignals.AgeSignalsManagerFactory
import com.google.android.play.agesignals.AgeSignalsRequest
import com.google.android.play.agesignals.ApplicableAgeFeaturesRequest
import com.google.android.play.agesignals.model.AgeSignalsStatus
import com.google.android.play.agesignals.model.ApplicableAgeFeature

/*
 * Google Play's age signals. From January 2027, laws in some places (California's
 * AB 1043, Brazil's Digital ECA) have apps ask the app store for the user's age
 * range when they open the app. WhoStarts asks once per launch, and only where Play
 * says sharing is mandatory for that user, so nobody else sees a Play prompt.
 * The app shows the same all-ages content to everyone, so the answer changes nothing:
 * it isn't stored, shown or sent anywhere. Play does the work over IPC with the Play
 * Store app; the app still has no internet permission (PermissionsTest checks).
 */

/** Whether Play says age sharing is mandatory for this user ([features] from getApplicableAgeFeatures). */
fun ageSharingRequired(features: Collection<Int>?): Boolean =
    features?.contains(ApplicableAgeFeature.MANDATORY_SHARING) == true

/** Whether Play will hand over the age range after an access request that ended with [status]. */
fun ageSignalsShared(status: Int?): Boolean = status == AgeSignalsStatus.SHARED

object AgeSignalsCheck {
    /** Once per launch: turning the phone recreates the activity but isn't a new launch. */
    private var askedThisLaunch = false

    fun run(activity: Activity) {
        if (askedThisLaunch) return
        askedThisLaunch = true
        val manager = runCatching { AgeSignalsManagerFactory.create(activity.applicationContext) }
            .getOrNull() ?: return
        runCatching {
            manager.getApplicableAgeFeatures(ApplicableAgeFeaturesRequest.builder().build())
                .addOnSuccessListener(activity) { result ->
                    if (ageSharingRequired(result.features())) requestAccess(manager, activity)
                }
                .addOnFailureListener(activity) { /* Not from Play, or Play is unavailable: nothing to do. */ }
        }
    }

    private fun requestAccess(manager: AgeSignalsManager, activity: Activity) {
        runCatching {
            val request = AgeSignalsAccessRequest.builder().setActivity(activity).build()
            manager.requestAgeSignalsAccess(request)
                .addOnSuccessListener(activity) { access ->
                    if (ageSignalsShared(access.ageSignalsStatus())) {
                        // The age range itself is read and dropped: every screen is for all ages.
                        manager.checkAgeSignals(AgeSignalsRequest.builder().build())
                            .addOnFailureListener(activity) { }
                    }
                }
                .addOnFailureListener(activity) { }
        }
    }
}
