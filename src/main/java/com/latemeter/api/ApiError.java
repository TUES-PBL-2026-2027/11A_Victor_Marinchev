package com.latemeter.api;

/**
 * The body of every error answer, e.g. {"code":"INVALID_PARAMETER","parameter":"from"}.
 *
 * @param parameter the wrong query parameter; null for the other codes
 */
public record ApiError(ErrorCode code, String parameter) {
}
