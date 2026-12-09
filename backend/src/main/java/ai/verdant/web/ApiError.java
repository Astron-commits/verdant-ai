package ai.verdant.web;

import java.util.List;

public record ApiError(String code, String message, List<String> details, boolean retryable, String provider) {
    public static ApiError of(String code, String message, boolean retryable) {
        return new ApiError(code, message, List.of(), retryable, null);
    }
}
