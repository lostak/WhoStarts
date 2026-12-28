package com.example.pooltracker

import com.google.android.play.agesignals.model.AgeSignalsStatus
import com.google.android.play.agesignals.model.ApplicableAgeFeature
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgeSignalsTest {

    @Test
    fun asksOnlyWhereSharingIsMandatory() {
        assertTrue(ageSharingRequired(listOf(ApplicableAgeFeature.MANDATORY_SHARING)))
        assertFalse(ageSharingRequired(emptyList()))
        assertFalse(ageSharingRequired(null))
    }

    @Test
    fun readsTheAgeRangeOnlyWhenShared() {
        assertTrue(ageSignalsShared(AgeSignalsStatus.SHARED))
        assertFalse(ageSignalsShared(AgeSignalsStatus.NOT_SHARED))
        assertFalse(ageSignalsShared(AgeSignalsStatus.VERIFICATION_REQUIRED))
        assertFalse(ageSignalsShared(AgeSignalsStatus.UNSPECIFIED))
        assertFalse(ageSignalsShared(null))
    }
}
