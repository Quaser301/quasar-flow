
package com.example.campbnb.models

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReservationCsvTextTest {

    private fun createReservation(): ReservationModel {
        return ReservationModel(
            lotteryEntryId = "entry-123",
            campsiteId = "campsite-456",
            entrantId = "entrant-1",
            ownerId = "owner-1",
            startDate = "2026-07-10",
            endDate = "2026-07-12"
        )
    }

    @Test
    fun reservationCsvText_containsReservationDetails() {
        // Arrange
        val reservation = createReservation()

        // Act
        val csv = reservationCsvText(reservation, null)

        // Assert
        val expected = listOf(
            "Start,2026-07-10",
            "End,2026-07-12",
            "Campsite Name/Location,campsite-456",
            "Owner,owner-1"
        ).joinToString("\n")

        assertEquals(expected, csv)
    }

    @Test
    fun reservationCsvBytesOf_returnsUtf8Bytes() {
        // Arrange
        val reservation = createReservation()

        // Act
        val actual = reservationCsvBytesOf(reservation, null)

        // Assert
        val expected = reservationCsvText(reservation, null)
            .toByteArray(Charsets.UTF_8)

        assertArrayEquals(expected, actual)
    }

    @Test
    fun reservationCsvFileName_usesLotteryEntryId() {
        // Arrange
        val reservation = createReservation()

        // Act
        val fileName = reservationCsvFileName(reservation)

        // Assert
        assertEquals("entry-123.csv", fileName)
    }

    @Test
    fun cancellationCsvBytesOf_containsCancelledStatus() {
        // Arrange
        val reservation = createReservation()

        // Act
        val csv = String(
            cancellationCsvBytesOf(reservation, null),
            Charsets.UTF_8
        )

        // Assert
        val expected = reservationCsvText(reservation, null) +
                "\nStatus,Cancelled"

        assertEquals(expected, csv)
        assertTrue(csv.endsWith("Status,Cancelled"))
    }

    @Test
    fun cancellationCsvBytesOf_preservesOriginalReservationDetails() {
        // Arrange
        val reservation = createReservation()

        // Act
        val cancellationCsv = String(
            cancellationCsvBytesOf(reservation, null),
            Charsets.UTF_8
        )

        // Assert
        assertTrue(cancellationCsv.contains("Start,2026-07-10"))
        assertTrue(cancellationCsv.contains("End,2026-07-12"))
        assertTrue(cancellationCsv.contains("Campsite Name/Location,campsite-456"))
        assertTrue(cancellationCsv.contains("Owner,owner-1"))
    }

    @Test
    fun cancellationCsvFileName_addsCancelledSuffix() {
        // Arrange
        val reservation = createReservation()

        // Act
        val fileName = cancellationCsvFileName(reservation)

        // Assert
        assertEquals("entry-123-cancelled.csv", fileName)
    }

    @Test
    fun cancellationCsvFileName_doesNotOverwriteConfirmationFile() {
        // Arrange
        val reservation = createReservation()

        // Act
        val confirmationFileName = reservationCsvFileName(reservation)
        val cancellationFileName = cancellationCsvFileName(reservation)

        // Assert
        assertEquals("entry-123.csv", confirmationFileName)
        assertEquals("entry-123-cancelled.csv", cancellationFileName)
    }

    @Test
    fun reservationCsvText_escapesCommasAndQuotationMarks() {
        // Arrange
        val reservation = createReservation().copy(
            startDate = "July 10, 2026",
            endDate = "July \"Long\" Weekend"
        )

        // Act
        val csv = reservationCsvText(reservation, null)

        // Assert
        assertTrue(csv.contains("Start,\"July 10, 2026\""))
        assertTrue(csv.contains("End,\"July \"\"Long\"\" Weekend\""))
    }

    @Test
    fun cancellationCsvBytesOf_usesUtf8Encoding() {
        // Arrange
        val reservation = createReservation().copy(
            campsiteId = "campsite-é"
        )

        // Act
        val actual = cancellationCsvBytesOf(reservation, null)

        // Assert
        val expected = (
                reservationCsvText(reservation, null) +
                        "\nStatus,Cancelled"
                ).toByteArray(Charsets.UTF_8)

        assertArrayEquals(expected, actual)
    }
}
