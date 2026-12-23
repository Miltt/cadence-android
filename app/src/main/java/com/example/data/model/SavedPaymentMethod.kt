package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class PaymentMethodType(
    val displayName: String,
    val shortName: String,
    val supportsExpenses: Boolean,
    val supportsIncome: Boolean
) {
    CARD(
        displayName = "Card",
        shortName = "Card",
        supportsExpenses = true,
        supportsIncome = false
    ),
    IBAN_SEPA(
        displayName = "IBAN / SEPA",
        shortName = "IBAN",
        supportsExpenses = true,
        supportsIncome = true
    ),
    DIGITAL_WALLET(
        displayName = "Digital Wallet",
        shortName = "Wallet",
        supportsExpenses = true,
        supportsIncome = true
    ),
    BNPL_INVOICE(
        displayName = "Invoice / BNPL",
        shortName = "Invoice",
        supportsExpenses = true,
        supportsIncome = false
    ),
    CASH(
        displayName = "Cash",
        shortName = "Cash",
        supportsExpenses = true,
        supportsIncome = true
    ),
    DEPOSIT_ACCOUNT(
        displayName = "Deposit Account",
        shortName = "Deposit",
        supportsExpenses = false,
        supportsIncome = true
    ),
    BROKERAGE(
        displayName = "Brokerage Account",
        shortName = "Brokerage",
        supportsExpenses = false,
        supportsIncome = true
    ),
    OTHER(
        displayName = "Other",
        shortName = "Other",
        supportsExpenses = true,
        supportsIncome = true
    );

    fun matchesFlow(isIncome: Boolean): Boolean = if (isIncome) supportsIncome else supportsExpenses

    companion object {
        fun fromStoredName(raw: String?): PaymentMethodType =
            raw?.let { name -> entries.firstOrNull { it.name.equals(name, ignoreCase = true) } }
                ?: OTHER

        val walletPresets: List<String> = listOf("PayPal", "Apple Pay", "Google Pay", "Amazon Pay")
        val bnplPresets: List<String> = listOf("Klarna", "Kauf auf Rechnung", "PayPal Pay in 3")
        val cardNetworkPresets: List<String> = listOf("Visa", "Mastercard", "girocard", "Amex")
    }
}

data class SavedPaymentMethod(
    val id: String = UUID.randomUUID().toString(),
    val type: PaymentMethodType = PaymentMethodType.CARD,
    val institutionName: String = "",
    val accountLabel: String = "",
    val last4: String = "",
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false
) {
    /**
     * Concise, human-readable label stored into RecurringEntry.paymentMethodLabel
     * so existing local DB schema and legacy Google Drive backups remain 100% compatible.
     */
    val formattedLabel: String
        get() {
            val inst = institutionName.trim()
            val label = accountLabel.trim()
            val digits = normalizedLast4(last4)
            val tail = if (digits.isNotEmpty()) "••$digits" else ""

            return when (type) {
                PaymentMethodType.CARD -> listOf(inst, label, tail)
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                    .ifEmpty { "Card" }

                PaymentMethodType.IBAN_SEPA -> listOf(
                    inst,
                    label.ifEmpty { "IBAN" },
                    tail
                )
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")

                PaymentMethodType.DIGITAL_WALLET -> {
                    val base = inst.ifEmpty { label.ifEmpty { "Digital Wallet" } }
                    when {
                        inst.isNotEmpty() && label.isNotEmpty() && !label.equals(inst, ignoreCase = true) ->
                            "$base ($label)"
                        tail.isNotEmpty() -> "$base $tail"
                        else -> base
                    }
                }

                PaymentMethodType.BNPL_INVOICE -> listOf(
                    inst.ifEmpty { label.ifEmpty { "Invoice" } },
                    if (inst.isNotEmpty() && label.isNotEmpty() && !label.equals(inst, ignoreCase = true)) label else "",
                    tail
                )
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")

                PaymentMethodType.CASH -> label.ifEmpty { inst }.ifEmpty { "Cash" }

                PaymentMethodType.DEPOSIT_ACCOUNT -> listOf(inst, label.ifEmpty { "Deposit" }, tail)
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")

                PaymentMethodType.BROKERAGE -> listOf(
                    inst.ifEmpty { "Brokerage" },
                    label,
                    tail
                )
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")

                PaymentMethodType.OTHER -> listOf(inst, label, tail)
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                    .ifEmpty { "Custom" }
            }
        }

    val detailSubtitle: String
        get() {
            val inst = institutionName.trim()
            val label = accountLabel.trim()
            val digits = normalizedLast4(last4)
            return buildList {
                add(type.displayName)
                when (type) {
                    PaymentMethodType.DIGITAL_WALLET -> {
                        if (label.isNotEmpty() && !label.equals(inst, ignoreCase = true)) {
                            add("Linked: $label")
                        }
                    }
                    PaymentMethodType.CARD -> {
                        if (inst.isNotEmpty() && label.isNotEmpty()) add("$inst · $label")
                        else if (inst.isNotEmpty()) add(inst)
                        else if (label.isNotEmpty()) add(label)
                    }
                    PaymentMethodType.CASH -> {
                        if (inst.isNotEmpty() && label.isNotEmpty()) add(inst)
                    }
                    else -> {
                        if (inst.isNotEmpty()) add(inst)
                    }
                }
                if (digits.isNotEmpty()) add("ending in $digits")
            }.joinToString(" • ")
        }

    fun sanitized(): SavedPaymentMethod = copy(
        id = id.ifBlank { UUID.randomUUID().toString() },
        institutionName = institutionName.trim(),
        accountLabel = accountLabel.trim(),
        last4 = normalizedLast4(last4)
    )

    companion object {
        fun normalizedLast4(raw: String): String =
            raw.filter { it.isDigit() }.takeLast(4)

        fun toJsonArrayString(methods: List<SavedPaymentMethod>): String {
            val arr = JSONArray()
            methods.forEach { method ->
                val clean = method.sanitized()
                val obj = JSONObject().apply {
                    put("id", clean.id)
                    put("type", clean.type.name)
                    put("institutionName", clean.institutionName)
                    put("accountLabel", clean.accountLabel)
                    put("last4", clean.last4)
                    put("updatedAtEpochMs", clean.updatedAtEpochMs)
                    put("isDeleted", clean.isDeleted)
                }
                arr.put(obj)
            }
            return arr.toString()
        }

        fun fromJsonArrayString(raw: String?): List<SavedPaymentMethod> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                val list = ArrayList<SavedPaymentMethod>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    list.add(
                        SavedPaymentMethod(
                            id = id,
                            type = PaymentMethodType.fromStoredName(obj.optString("type")),
                            institutionName = obj.optString("institutionName", ""),
                            accountLabel = obj.optString("accountLabel", ""),
                            last4 = normalizedLast4(obj.optString("last4", "")),
                            updatedAtEpochMs = obj.optLong("updatedAtEpochMs", 0L),
                            isDeleted = obj.optBoolean("isDeleted", false)
                        )
                    )
                }
                list
            }.getOrDefault(emptyList())
        }
    }
}
