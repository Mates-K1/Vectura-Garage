package com.fearmikey.garage.ui.vehicle

import com.fearmikey.garage.data.local.entity.VehicleRegistrationInsurance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Persona round 2 (A10/A15/E9): the Documents form says "Add" and offers no Delete until something
 * is saved, knows when typed changes would be lost, and the vehicle screen reopens the last tab.
 */
class DocumentsFormStateTest {

    private fun openedWith(record: VehicleRegistrationInsurance?) =
        EditRegistrationInsuranceUiState(record = record, isSheetOpen = true).withFormFrom(record)

    @Test
    fun `nothing stored yet - Add title, no section delete, typing makes it dirty`() {
        val form = openedWith(null)
        assertTrue(form.isNew)
        assertFalse(form.hasUnsavedChanges)

        val typed = form.copy(licensePlate = "ABC")
        // The typed plate counts as registration data, but nothing is saved: no Delete button.
        assertTrue(typed.hasRegistrationData)
        assertFalse(typed.saved.hasRegistrationData)
        assertTrue(typed.hasUnsavedChanges)
    }

    @Test
    fun `stored documents - Edit title, delete offered, untouched form is clean`() {
        val record = VehicleRegistrationInsurance(vehicleId = 1, licensePlate = "XYZ 123", registrationFee = 85.5, insuranceProvider = "Acme")
        val form = openedWith(record)
        assertFalse(form.isNew)
        assertTrue(form.saved.hasRegistrationData)
        assertTrue(form.saved.hasInsuranceData)
        assertFalse(form.saved.hasPurchaseData)
        assertFalse(form.hasUnsavedChanges)

        assertTrue(form.copy(insuranceNotes = "Renew in May").hasUnsavedChanges)
        // Typing the same value back is not a change.
        assertFalse(form.copy(licensePlate = "XYZ 1234").copy(licensePlate = "XYZ 123").hasUnsavedChanges)
    }

    @Test
    fun `still loading is never dirty`() {
        val loading = EditRegistrationInsuranceUiState(isSheetOpen = true, isLoading = true, licensePlate = "ABC")
        assertFalse(loading.hasUnsavedChanges)
    }

    @Test
    fun `start tab - explicit deep link wins, plain open returns to the remembered tab`() {
        val last = com.fearmikey.garage.ui.navigation.Destinations.VEHICLE_DETAIL_LAST_TAB
        assertEquals(VehicleTab.FUEL.ordinal, VehicleLastTabStore.resolveStartTab(VehicleTab.FUEL.ordinal, VehicleTab.DOCUMENTS.ordinal))
        assertEquals(VehicleTab.DOCUMENTS.ordinal, VehicleLastTabStore.resolveStartTab(last, VehicleTab.DOCUMENTS.ordinal))
        assertEquals(VehicleTab.TIMELINE.ordinal, VehicleLastTabStore.resolveStartTab(last, null))
        // A remembered tab that no longer exists falls back to Timeline.
        assertEquals(VehicleTab.TIMELINE.ordinal, VehicleLastTabStore.resolveStartTab(last, 99))
    }
}
