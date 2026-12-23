package com.example

import com.example.data.model.PaymentMethodType
import com.example.data.model.SavedPaymentMethod
import com.example.data.sync.SyncPaymentMethodDto
import com.example.data.sync.SyncSnapshot
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun savedPaymentMethod_formatsLabelsClearly() {
        val card = SavedPaymentMethod(
            type = PaymentMethodType.CARD,
            institutionName = "ING",
            accountLabel = "Visa",
            last4 = "123456"
        )
        assertEquals("ING Visa ••3456", card.formattedLabel)

        val iban = SavedPaymentMethod(
            type = PaymentMethodType.IBAN_SEPA,
            institutionName = "DKB",
            last4 = "9876"
        )
        assertEquals("DKB IBAN ••9876", iban.formattedLabel)

        val wallet = SavedPaymentMethod(
            type = PaymentMethodType.DIGITAL_WALLET,
            institutionName = "PayPal",
            accountLabel = "ING Visa"
        )
        assertEquals("PayPal (ING Visa)", wallet.formattedLabel)

        val bnpl = SavedPaymentMethod(
            type = PaymentMethodType.BNPL_INVOICE,
            institutionName = "Klarna"
        )
        assertEquals("Klarna", bnpl.formattedLabel)

        val cash = SavedPaymentMethod(type = PaymentMethodType.CASH)
        assertEquals("Cash", cash.formattedLabel)

        val deposit = SavedPaymentMethod(
            type = PaymentMethodType.DEPOSIT_ACCOUNT,
            institutionName = "N26",
            accountLabel = "Checking",
            last4 = "4321"
        )
        assertEquals("N26 Checking ••4321", deposit.formattedLabel)

        val brokerage = SavedPaymentMethod(
            type = PaymentMethodType.BROKERAGE,
            institutionName = "Trade Republic",
            accountLabel = "ETF Depot"
        )
        assertEquals("Trade Republic ETF Depot", brokerage.formattedLabel)
    }

    @Test
    fun paymentMethodType_filtersByFlow() {
        assertTrue(PaymentMethodType.CARD.matchesFlow(isIncome = false))
        assertFalse(PaymentMethodType.CARD.matchesFlow(isIncome = true))

        assertTrue(PaymentMethodType.DEPOSIT_ACCOUNT.matchesFlow(isIncome = true))
        assertFalse(PaymentMethodType.DEPOSIT_ACCOUNT.matchesFlow(isIncome = false))

        assertTrue(PaymentMethodType.BROKERAGE.matchesFlow(isIncome = true))
        assertFalse(PaymentMethodType.BROKERAGE.matchesFlow(isIncome = false))

        assertTrue(PaymentMethodType.IBAN_SEPA.matchesFlow(isIncome = false))
        assertTrue(PaymentMethodType.IBAN_SEPA.matchesFlow(isIncome = true))
    }

    @Test
    fun syncSnapshot_remainsBackwardCompatibleWithoutPaymentMethodsField() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(SyncSnapshot::class.java)

        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAtEpochMs": 1700000000000,
              "entries": [
                {
                  "syncId": "abc-1",
                  "flowType": "EXPENSE",
                  "entrySubtype": "SUBSCRIPTION",
                  "name": "YouTube Premium",
                  "category": "MEDIA_CONTENT",
                  "amountCents": 1399,
                  "currencyCode": "USD",
                  "billingCycle": "MONTHLY",
                  "customCycleDays": 30,
                  "nextBillingDateEpochDay": 20450,
                  "reminderDaysBefore": 3,
                  "remindersEnabled": true,
                  "status": "ACTIVE",
                  "paymentMethodLabel": "IBAN",
                  "colorHex": 4294901760,
                  "notes": "",
                  "updatedAtEpochMs": 1700000000000,
                  "isDeleted": false
                }
              ]
            }
        """.trimIndent()

        val parsedLegacy = adapter.fromJson(legacyJson)
        assertNotNull(parsedLegacy)
        assertNull(parsedLegacy!!.paymentMethods)
        assertEquals(1, parsedLegacy.entries.size)
        assertEquals("IBAN", parsedLegacy.entries.first().paymentMethodLabel)

        val withMethods = parsedLegacy.copy(
            paymentMethods = listOf(
                SyncPaymentMethodDto(
                    id = "pm-1",
                    type = "CARD",
                    institutionName = "ING",
                    accountLabel = "Visa",
                    last4 = "4242",
                    updatedAtEpochMs = 1700000000100L,
                    isDeleted = false
                )
            )
        )
        val roundTrip = adapter.fromJson(adapter.toJson(withMethods))
        assertNotNull(roundTrip)
        assertEquals(1, roundTrip!!.paymentMethods?.size)
        assertEquals("4242", roundTrip.paymentMethods?.first()?.last4)
    }
}
