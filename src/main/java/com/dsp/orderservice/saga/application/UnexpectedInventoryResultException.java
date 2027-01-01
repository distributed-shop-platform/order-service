package com.dsp.orderservice.saga.application;

/** A message from Inventory that cannot be applied: invalid, unknown type, or unexpected saga state. */
public class UnexpectedInventoryResultException extends RuntimeException {

    public UnexpectedInventoryResultException(String message) {
        super(message);
    }

    public UnexpectedInventoryResultException(String message, Throwable cause) {
        super(message, cause);
    }
}
