package com.example.payments.initiation.application;

import com.example.payments.initiation.domain.RejectionReason;

public class PaymentRejectedException extends RuntimeException {

    private final RejectionReason reason;

    public PaymentRejectedException(RejectionReason reason) {
        super("Pagamento recusado: " + reason);
        this.reason = reason;
    }

    public RejectionReason getReason() {
        return reason;
    }
}
