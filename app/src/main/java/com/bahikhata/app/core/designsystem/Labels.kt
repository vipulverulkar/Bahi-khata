package com.bahikhata.app.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bahikhata.app.R
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.TransactionType

/** Localized labels for domain enums (never show raw enum names). */

fun RelationshipType.labelRes(): Int = when (this) {
    RelationshipType.CUSTOMER_RECEIVABLE -> R.string.rel_customer
    RelationshipType.SUPPLIER_PAYABLE -> R.string.rel_supplier
    RelationshipType.PERSONAL_LENT -> R.string.rel_lent
    RelationshipType.PERSONAL_BORROWED -> R.string.rel_borrowed
}

fun TransactionType.labelRes(): Int = when (this) {
    TransactionType.RECEIVED -> R.string.txn_received
    TransactionType.PAID -> R.string.txn_paid
    TransactionType.OPENING_BALANCE -> R.string.txn_opening
    TransactionType.ADJUSTMENT -> R.string.txn_adjustment
    TransactionType.REVERSAL -> R.string.txn_reversal
    TransactionType.CREDIT_NOTE -> R.string.txn_credit_note
}

fun PaymentMode.labelRes(): Int = when (this) {
    PaymentMode.CASH -> R.string.mode_cash
    PaymentMode.UPI -> R.string.mode_upi
    PaymentMode.BANK -> R.string.mode_bank
    PaymentMode.CHEQUE -> R.string.mode_cheque
    PaymentMode.OTHER -> R.string.mode_other
}

@Composable
fun RelationshipType.label(): String = stringResource(labelRes())

@Composable
fun TransactionType.label(): String = stringResource(labelRes())

@Composable
fun PaymentMode.label(): String = stringResource(labelRes())

/** Display name for a stored author ([com.bahikhata.app.domain.model.ActorLabel]); null when unknown. */
@Composable
fun actorName(stored: String?): String? = when (stored) {
    null -> null
    com.bahikhata.app.domain.model.ActorLabel.OWNER -> stringResource(R.string.actor_owner)
    com.bahikhata.app.domain.model.ActorLabel.SYSTEM -> stringResource(R.string.actor_system)
    else -> stored
}

/** "12 Nov 2026 · By Ramesh" style suffix for entry rows. */
@Composable
fun byLine(stored: String?): String =
    actorName(stored)?.let { " · " + stringResource(R.string.recorded_by, it) }.orEmpty()
