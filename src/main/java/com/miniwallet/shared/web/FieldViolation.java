package com.miniwallet.shared.web;

/** One invalid input field and why it was rejected. */
public record FieldViolation(String field, String message) {
}
