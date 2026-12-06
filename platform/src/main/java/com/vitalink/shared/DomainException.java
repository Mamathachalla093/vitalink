package com.vitalink.shared;

/** Thrown when an aggregate invariant would be violated. Mapped to a GraphQL BAD_REQUEST error. */
public class DomainException extends RuntimeException {
    public DomainException(String message) { super(message); }
}
