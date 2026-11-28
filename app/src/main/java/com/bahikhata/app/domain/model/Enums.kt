package com.bahikhata.app.domain.model

/** Direction-aware account relationship, per the blueprint accounting model. */
enum class RelationshipType {
    CUSTOMER_RECEIVABLE,
    SUPPLIER_PAYABLE,
    PERSONAL_LENT,
    PERSONAL_BORROWED;

    val isReceivable: Boolean
        get() = this == CUSTOMER_RECEIVABLE || this == PERSONAL_LENT

    companion object {
        fun fromName(name: String): RelationshipType =
            values().firstOrNull { it.name == name } ?: CUSTOMER_RECEIVABLE
    }
}

enum class TransactionType {
    RECEIVED,
    PAID,
    OPENING_BALANCE,
    ADJUSTMENT,
    REVERSAL,
    /** Posted by a credit note: lowers what the customer owes. */
    CREDIT_NOTE;

    companion object {
        fun fromName(name: String): TransactionType =
            values().firstOrNull { it.name == name } ?: RECEIVED
    }
}

enum class PaymentMode {
    CASH,
    UPI,
    BANK,
    CHEQUE,
    OTHER;

    companion object {
        fun fromName(name: String): PaymentMode =
            values().firstOrNull { it.name == name } ?: CASH
    }
}

enum class BusinessMode {
    BUSINESS,
    PERSONAL;

    companion object {
        fun fromName(name: String): BusinessMode =
            values().firstOrNull { it.name == name } ?: BUSINESS
    }
}
