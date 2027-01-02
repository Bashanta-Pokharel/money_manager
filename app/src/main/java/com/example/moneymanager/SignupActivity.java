package com.example.moneymanager;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;

public class SignupActivity extends BaseActivity {
    private MoneyDatabase db;
    private TextInputLayout nameLayout, emailLayout, dobLayout, addressLayout, nidLayout, passwordLayout, confirmLayout;
    private TextInputEditText nameInput, emailInput, dobInput, addressInput, nidInput, passwordInput, confirmInput;
    private MaterialCheckBox biometricCheck;
    private LinearProgressIndicator strengthBar, progress;
    private TextView strengthLabel, errorView, legacyBanner;
    private MaterialButton signupButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        db = new MoneyDatabase(this);
        setContentView(R.layout.activity_signup);
        fitSystemBars();

        nameLayout = findViewById(R.id.signup_name_layout);
        emailLayout = findViewById(R.id.signup_email_layout);
        dobLayout = findViewById(R.id.signup_dob_layout);
        addressLayout = findViewById(R.id.signup_address_layout);
        nidLayout = findViewById(R.id.signup_nid_layout);
        passwordLayout = findViewById(R.id.signup_password_layout);
        confirmLayout = findViewById(R.id.signup_confirm_layout);
        nameInput = findViewById(R.id.signup_name);
        emailInput = findViewById(R.id.signup_email);
        dobInput = findViewById(R.id.signup_dob);
        addressInput = findViewById(R.id.signup_address);
        nidInput = findViewById(R.id.signup_nid);
        passwordInput = findViewById(R.id.signup_password);
        confirmInput = findViewById(R.id.signup_confirm);
        biometricCheck = findViewById(R.id.signup_enable_biometric);
        strengthBar = findViewById(R.id.password_strength_bar);
        strengthLabel = findViewById(R.id.password_strength_label);
        errorView = findViewById(R.id.signup_error);
        legacyBanner = findViewById(R.id.signup_legacy_banner);
        progress = findViewById(R.id.signup_progress);
        signupButton = findViewById(R.id.signup_button);

        DateInputHelper.attachDobPicker(this, dobLayout, dobInput);

        boolean deviceAuthReady = AppLockManager.isDeviceAuthAvailable(this);
        biometricCheck.setVisibility(deviceAuthReady ? View.VISIBLE : View.GONE);
        biometricCheck.setChecked(deviceAuthReady);

        passwordInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updatePasswordStrength(s == null ? "" : s.toString());
            }
            public void afterTextChanged(Editable s) {}
        });

        signupButton.setOnClickListener(v -> attemptSignup());
        findViewById(R.id.signup_continue_guest).setOnClickListener(v -> enterGuestMode());
        findViewById(R.id.go_to_login).setOnClickListener(v -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (db == null || legacyBanner == null) return;
        int legacyCount = db.legacyRecordCount();
        if (legacyCount > 0) {
            int txCount = db.legacyTransactionCount();
            legacyBanner.setText("Previous ledger preserved: " + txCount + " transaction(s) ("
                    + legacyCount + " total record(s)) stored safely on this device. You can import them right after creating your account.");
            legacyBanner.setVisibility(View.VISIBLE);
        } else {
            legacyBanner.setVisibility(View.GONE);
        }
    }

    private void enterGuestMode() {
        SessionManager.startGuestSession(this);
        int legacyCount = db.legacyRecordCount();
        if (legacyCount > 0) {
            int txCount = db.legacyTransactionCount();
            new AlertDialog.Builder(this)
                    .setTitle("Previous device ledger found")
                    .setMessage("Found " + txCount + " transaction(s) (" + legacyCount + " total record(s)) on this device. Import them into your Guest ledger?")
                    .setCancelable(false)
                    .setPositiveButton("Import to Guest", (d, w) -> {
                        db.claimLegacyDataForUser(SessionManager.GUEST_UID);
                        goToMain();
                    })
                    .setNegativeButton("Keep separate for now", (d, w) -> goToMain())
                    .show();
        } else {
            Toast.makeText(this, "Continuing as Guest", Toast.LENGTH_SHORT).show();
            goToMain();
        }
    }

    private void updatePasswordStrength(String password) {
        int score = AuthValidator.passwordStrengthScore(password);
        strengthBar.setProgress(score);
        String text;
        int color;
        switch (score) {
            case 4:
                text = "Password strength: Strong";
                color = getColor(R.color.credit);
                break;
            case 3:
                text = "Password strength: Good";
                color = getColor(R.color.accent);
                break;
            case 2:
                text = "Password strength: Fair";
                color = getColor(R.color.warning);
                break;
            case 1:
                text = "Password strength: Weak";
                color = getColor(R.color.debit);
                break;
            default:
                text = "Password strength: —";
                color = getColor(R.color.muted);
                break;
        }
        strengthBar.setIndicatorColor(color);
        strengthLabel.setText(text);
        strengthLabel.setTextColor(color);
    }

    private void attemptSignup() {
        nameLayout.setError(null);
        emailLayout.setError(null);
        dobLayout.setError(null);
        addressLayout.setError(null);
        nidLayout.setError(null);
        passwordLayout.setError(null);
        confirmLayout.setError(null);
        errorView.setVisibility(View.GONE);

        String name = textOf(nameInput);
        String email = textOf(emailInput);
        String dob = textOf(dobInput);
        String address = textOf(addressInput);
        String nid = textOf(nidInput);
        String password = passwordInput.getText() == null ? "" : passwordInput.getText().toString();
        String confirm = confirmInput.getText() == null ? "" : confirmInput.getText().toString();

        String nameErr = AuthValidator.validateName(name);
        if (nameErr != null) { nameLayout.setError(nameErr); return; }

        String emailErr = AuthValidator.validateEmail(email);
        if (emailErr != null) { emailLayout.setError(emailErr); return; }

        String dobErr = AuthValidator.validateDob(dob);
        if (dobErr != null) { dobLayout.setError(dobErr); return; }

        String addrErr = AuthValidator.validateAddress(address);
        if (addrErr != null) { addressLayout.setError(addrErr); return; }

        String nidErr = AuthValidator.validateNidNumber(nid);
        if (nidErr != null) { nidLayout.setError(nidErr); return; }

        String passErr = AuthValidator.validatePassword(password);
        if (passErr != null) { passwordLayout.setError(passErr); return; }

        String confirmErr = AuthValidator.validateConfirmPassword(password, confirm);
        if (confirmErr != null) { confirmLayout.setError(confirmErr); return; }

        if (db.findUserByEmail(email) != null) {
            emailLayout.setError("An account with this email already exists.");
            return;
        }

        setLoading(true);
        String normalizedEmail = AuthValidator.normalizeEmail(email);

        if (FirebaseBridge.isConfigured(this)) {
            FirebaseAuth auth = FirebaseBridge.auth(this);
            if (auth != null) {
                auth.createUserWithEmailAndPassword(normalizedEmail, password)
                        .addOnSuccessListener(result -> {
                            FirebaseUser fbUser = result.getUser();
                            if (fbUser == null) {
                                setLoading(false);
                                showError("Account creation failed. Please try again.");
                                return;
                            }
                            fbUser.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(name).build());
                            User user = db.upsertFirebaseUser(fbUser.getUid(), name, normalizedEmail, password, dob, address, nid);
                            finishSignup(user);
                        })
                        .addOnFailureListener(e -> {
                            setLoading(false);
                            if (e instanceof FirebaseAuthUserCollisionException) {
                                emailLayout.setError("An account with this email already exists. Please log in.");
                            } else {
                                showError("Unable to create cloud account. Check your internet connection.");
                            }
                        });
                return;
            }
        }

        try {
            User user = db.registerUser(null, name, normalizedEmail, password, dob, address, nid);
            finishSignup(user);
        } catch (IllegalArgumentException e) {
            setLoading(false);
            showError(e.getMessage());
        }
    }

    private void finishSignup(User user) {
        boolean migrateGuest = getIntent().getBooleanExtra("migrate_guest", false);
        SessionManager.startSession(this, user, true);
        UserPreferences.setCurrency(this, "NPR");
        boolean enableBio = AppLockManager.isDeviceAuthAvailable(this) && biometricCheck.isChecked();
        UserPreferences.setAppLockEnabledForUser(this, user.uid, enableBio);
        if (enableBio) {
            SessionManager.setBiometricUser(this, user);
        }
        setLoading(false);

        int guestCount = migrateGuest ? db.recordCountForUser(SessionManager.GUEST_UID) : 0;
        if (guestCount > 0) {
            new AlertDialog.Builder(this)
                    .setTitle("Move Guest ledger to account?")
                    .setMessage("Move your " + guestCount + " Guest record(s) into " + user.fullName + "'s private account?")
                    .setCancelable(false)
                    .setPositiveButton("Move data", (d, w) -> {
                        db.migrateGuestDataToUser(user.uid);
                        Toast.makeText(this, "Account created and Guest data moved!", Toast.LENGTH_SHORT).show();
                        goToMain();
                    })
                    .setNegativeButton("Keep separate", (d, w) -> goToMain())
                    .show();
            return;
        }

        int legacyCount = db.legacyRecordCount();
        if (legacyCount > 0) {
            int txCount = db.legacyTransactionCount();
            new AlertDialog.Builder(this)
                    .setTitle("Import existing ledger?")
                    .setMessage("We found " + txCount + " transaction(s) (" + legacyCount + " total record(s)) on this device from your previous app version. Move them into your new account?")
                    .setCancelable(false)
                    .setPositiveButton("Import data", (d, w) -> {
                        db.claimLegacyDataForUser(user.uid);
                        Toast.makeText(this, "Account created and data imported!", Toast.LENGTH_SHORT).show();
                        goToMain();
                    })
                    .setNegativeButton("Keep separate for now", (d, w) -> goToMain())
                    .show();
        } else {
            Toast.makeText(this, "Welcome, " + user.fullName + "!", Toast.LENGTH_SHORT).show();
            goToMain();
        }
    }

    private void goToMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        signupButton.setEnabled(!loading);
        signupButton.setText(loading ? "Creating account..." : "Create account");
    }

    private void showError(String message) {
        errorView.setText(message);
        errorView.setVisibility(View.VISIBLE);
    }

    private String textOf(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    @Override
    protected void onDestroy() {
        if (db != null) db.close();
        super.onDestroy();
    }
}
