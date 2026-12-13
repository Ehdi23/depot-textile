package com.depottextile.shared;

public record RequestRefused(int status, String method, String path, String reasonKey, String callerName) {
}
