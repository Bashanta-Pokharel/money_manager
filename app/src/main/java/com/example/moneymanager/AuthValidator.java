package com.example.moneymanager;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Pattern;

public final class AuthValidator {
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    );
    private static final Pattern DOB_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    private static final Pattern NID_PATTERN = Pattern.compile("^[A-Za-z0-9\\- ]+$");

    private AuthValidator() {}

    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    public static String normalizeAddress(String address) {
        return address == null ? "" : address.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public static String normalizeNid(String nid) {
        return nid == null ? "" : nid.trim().replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT);
    }

    public static String validateName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) return "Please enter your full name.";
        if (trimmed.length() < 2) return "Full name must be at least 2 characters.";
        if (trimmed.length() > 60) return "Full name must be 60 characters or fewer.";
        return null;
    }

    public static String validateEmail(String email) {
        String normalized = normalizeEmail(email);
        if (normalized.isEmpty()) return "Please enter your email address.";
        if (!EMAIL_PATTERN.matcher(normalized).matches()) return "Please enter a valid email address.";
        return null;
    }

    public static String validateDob(String dob) {
        String trimmed = dob == null ? "" : dob.trim();
        if (trimmed.isEmpty()) return "Please select your date of birth.";
        if (!DOB_PATTERN.matcher(trimmed).matches()) {
            return "Use YYYY-MM-DD format for date of birth.";
        }
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        fmt.setLenient(false);
        try {
            Date parsed = fmt.parse(trimmed);
            if (parsed == null) return "Please enter a valid date of birth.";
            Calendar dobCal = Calendar.getInstance();
            dobCal.setTime(parsed);
            if (dobCal.get(Calendar.YEAR) < 1900) {
                return "Date of birth year must be 1900 or later.";
            }
            Calendar today = Calendar.getInstance();
            int dy = dobCal.get(Calendar.YEAR), ty = today.get(Calendar.YEAR);
            int dm = dobCal.get(Calendar.MONTH), tm = today.get(Calendar.MONTH);
            int dd = dobCal.get(Calendar.DAY_OF_MONTH), td = today.get(Calendar.DAY_OF_MONTH);
            if (dy > ty || (dy == ty && (dm > tm || (dm == tm && dd > td)))) {
                return "Date of birth cannot be in the future.";
            }
            return null;
        } catch (ParseException e) {
            return "Please enter a valid calendar date (YYYY-MM-DD).";
        }
    }

    public static String validateAddress(String address) {
        String trimmed = address == null ? "" : address.trim();
        if (trimmed.isEmpty()) return "Please enter your address.";
        if (trimmed.length() < 3) return "Address must be at least 3 characters.";
        if (trimmed.length() > 150) return "Address must be 150 characters or fewer.";
        return null;
    }

    public static String validateNidNumber(String nid) {
        String trimmed = nid == null ? "" : nid.trim();
        if (trimmed.isEmpty()) return "Please enter your NID number.";
        if (!NID_PATTERN.matcher(trimmed).matches()) {
            return "NID number may contain only letters, digits, spaces, or hyphens.";
        }
        String compact = normalizeNid(trimmed);
        if (compact.length() < 5 || compact.length() > 25) {
            return "NID number must be between 5 and 25 characters.";
        }
        return null;
    }

    public static String validatePassword(String password) {
        if (password == null || password.isEmpty()) return "Please enter a password.";
        if (password.length() < 8) return "Password must be at least 8 characters.";
        if (password.length() > 128) return "Password is too long.";
        boolean hasUpper = false, hasLower = false, hasDigit = false;
        for (int i = 0; i < password.length(); i++) {
            char ch = password.charAt(i);
            if (Character.isUpperCase(ch)) hasUpper = true;
            else if (Character.isLowerCase(ch)) hasLower = true;
            else if (Character.isDigit(ch)) hasDigit = true;
        }
        if (!hasUpper || !hasLower || !hasDigit) {
            return "Include uppercase, lowercase letters, and a number.";
        }
        return null;
    }

    public static String validateConfirmPassword(String password, String confirmPassword) {
        if (confirmPassword == null || confirmPassword.isEmpty()) return "Please confirm your password.";
        if (!confirmPassword.equals(password)) return "Passwords do not match.";
        return null;
    }

    public static int passwordStrengthScore(String password) {
        if (password == null || password.isEmpty()) return 0;
        int score = 0;
        if (password.length() >= 8) score++;
        if (password.length() >= 12) score++;
        boolean upper = false, lower = false, digit = false, symbol = false;
        for (int i = 0; i < password.length(); i++) {
            char ch = password.charAt(i);
            if (Character.isUpperCase(ch)) upper = true;
            else if (Character.isLowerCase(ch)) lower = true;
            else if (Character.isDigit(ch)) digit = true;
            else symbol = true;
        }
        if (upper && lower) score++;
        if (digit && (symbol || password.length() >= 10)) score++;
        return Math.min(4, score);
    }
}
