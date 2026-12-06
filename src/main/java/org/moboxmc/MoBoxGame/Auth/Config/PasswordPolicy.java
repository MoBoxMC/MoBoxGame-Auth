package org.moboxmc.MoBoxGame.Auth.Config;

/**
 * 密码强度与二次确认规则。
 */
public final class PasswordPolicy {
    public enum ValidationResult {
        OK,
        TOO_SHORT,
        TOO_LONG,
        HAS_SPACE,
        WEAK,
        SAME_AS_USERNAME,
        CONFIRM_MISMATCH
    }

    private final int minLength;
    private final int maxLength;
    private final boolean requireLetterAndDigit;
    private final boolean denySameAsUsername;

    public PasswordPolicy(int minLength, int maxLength, boolean requireLetterAndDigit, boolean denySameAsUsername) {
        this.minLength = minLength;
        this.maxLength = maxLength;
        this.requireLetterAndDigit = requireLetterAndDigit;
        this.denySameAsUsername = denySameAsUsername;
    }

    public ValidationResult validate(String password, String username, String confirmation, boolean requireConfirmation) {
        if (password == null) {
            return ValidationResult.TOO_SHORT;
        }
        if (password.length() < minLength) {
            return ValidationResult.TOO_SHORT;
        }
        if (password.length() > maxLength) {
            return ValidationResult.TOO_LONG;
        }
        for (int i = 0; i < password.length(); i++) {
            if (Character.isWhitespace(password.charAt(i))) {
                return ValidationResult.HAS_SPACE;
            }
        }
        if (requireConfirmation && !password.equals(confirmation)) {
            return ValidationResult.CONFIRM_MISMATCH;
        }
        if (requireLetterAndDigit && !containsLetterAndDigit(password)) {
            return ValidationResult.WEAK;
        }
        if (denySameAsUsername
                && username != null
                && password.equalsIgnoreCase(username)) {
            return ValidationResult.SAME_AS_USERNAME;
        }
        return ValidationResult.OK;
    }

    private boolean containsLetterAndDigit(String password) {
        boolean letter = false;
        boolean digit = false;
        for (int i = 0; i < password.length(); i++) {
            char current = password.charAt(i);
            if (Character.isLetter(current)) {
                letter = true;
            } else if (Character.isDigit(current)) {
                digit = true;
            }
        }
        return letter && digit;
    }

    public int getMinLength() {
        return minLength;
    }

    public int getMaxLength() {
        return maxLength;
    }
}