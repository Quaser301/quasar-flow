package com.example.campbnb

import com.example.campbnb.ui.screens.priceText
import org.junit.Assert.assertEquals
import org.junit.Test

class CampsiteDetailsFormatTest {
    @Test
    fun aWholeDollarPrice_showsTwoDecimalsAndPerNight() {
        assertEquals("\$65.00 / night", priceText(65.0))
    }

    @Test
    fun aPriceWithCents_keepsTheCents() {
        assertEquals("\$42.50 / night", priceText(42.5))
    }

    @Test
    fun aPriceOfZero_saysItIsNotListed() {
        assertEquals("Price not listed", priceText(0.0))
    }

    @Test
    fun aNegativePrice_saysItIsNotListed() {
        assertEquals("Price not listed", priceText(-5.0))
    }
}