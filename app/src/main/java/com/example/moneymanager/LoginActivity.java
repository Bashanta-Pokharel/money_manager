package com.example.moneymanager;

import android.content.Intent;
import android.os.Bundle;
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
import com.google.firebase.auth.FirebaseUser;

public class LoginActivity extends BaseActivity {
    public static final String EXTRA_FROM_SPLASH = "from_splash";
    public static final String EXTRA_FROM_LOGOUT = "from_logout";

    private MoneyDatabase db;
    private TextInputLayout emailLayout, passwordLayout;
    private TextInputEditText emailInput, passwordInput;
    private MaterialCheckBox rememberMe, enableBiometricCheck;
    private TextView errorView, biometricSubtitle, legacyBanner;
    private View biometricLoginBox;
    private MaterialButton loginButton, biometricLoginButton;
    private LinearProgressIndicator progress;

    private User biometricQuickUser;
    private boolean bindingBioCheck = false;
    private boolean biometricCheckTouched = false;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (SessionManager.hasActiveSession(this)) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }
        db = new MoneyDatabase(this);
        setContentView(R.layout.activity_login);
        fitSystemBars();

        emailLayout = findViewById(R.id.login_email_layout);
        passwordLayout = findViewById(R.id.login_password_layout);
        emailInput = findViewById(R.id.login_email);
        passwordInput = findViewById(R.id.login_password);
        rememberMe = findViewById(R.id.remember_me);
        enableBiometricCheck = findViewById(R.id.login_enable_biometric);
        errorView = findViewById(R.id.login_error);
        legacyBanner = findViewById(R.id.login_legacy_banner);
        progress = findViewById(R.id.login_progress);
        loginButton = findViewById(R.id.login_button);
        biometricLoginBox = findViewById(R.id.biometric_login_box);
        biometricLoginButton = findViewById(R.id.biometric_login_button);
        biometricSubtitle = findViewById(R.id.biometric_login_subtitle);

        String remembered = SessionManager.getRememberedEmail(this);
        if (!remembered.isEmpty()) {
            emailInput.setText(remembered);
            rememberMe.setChecked(true);
        }

        boolean deviceAuthReady = AppLockManager.isDeviceAuthAvailable(this);
        if (deviceAuthReady) {
            enableBiometricCheck.setVisibility(View.VISIBLE);
            User rememberedUser = remembered.isEmpty() ? null : db.findUserByEmail(remembered);
            boolean checked = rememberedUser == null
                    || !UserPreferences.hasConfiguredAppLockForUser(this, rememberedUser.uid)
                    || UserPreferences.isAppLockEnabledForUser(this, rememberedUser.uid);
            bindingBioCheck = true;
            enableBiometricCheck.setChecked(checked);
            bindingBioCheck = false;
            enableBiometricCheck.setOnCheckedChangeListener((b, isChecked) -> {
                if (!bindingBioCheck) biometricCheckTouched = true;
            });
        } else {
            enableBiometricCheck.setVisibility(View.GONE);
        }

        biometricQuickUser = resolveBiometricQuickUser(remembered);
        if (biometricQuickUser != null) {
            biometricLoginBox.setVisibility(View.VISIBLE);
            biometricSubtitle.setText("Continue as " + biometricQuickUser.fullName + " (" + biometricQuickUser.email + ")");
            biometricLoginButton.setOnClickListener(v -> attemptBiometricLogin());
        } else {
            biometricLoginBox.setVisibility(View.GONE);
        }

        TextView badge = findViewById(R.id.auth_mode_badge);
        badge.setText(FirebaseBridge.isConfigured(this)
                ? "Cloud sync & encrypted local storage active"
                : "Encrypted offline vault · Connect Firebase anytime for cloud sync");

        loginButton.setOnClickListener(v -> attemptLogin());
        findViewById(R.id.continue_as_guest).setOnClickListener(v -> enterGuestMode());
        findViewById(R.id.forgot_password).setOnClickListener(v -> openForgotPassword());
        findViewById(R.id.go_to_signup).setOnClickListener(v ->
                startActivity(new Intent(this, SignupActivity.class)));

        boolean fromSplash = getIntent().getBooleanExtra(EXTRA_FROM_SPLASH, false);
        boolean fromLogout = getIntent().getBooleanExtra(EXTRA_FROM_LOGOUT, false);
        if (biometricQuickUser != null && fromSplash && !fromLogout && state == null) {
            biometricLoginButton.post(this::attemptBiometricLogin);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (db == null || legacyBanner == null) return;
        int legacyCount = db.legacyRecordCount();
        if (legacyCount > 0) {
            int txCount = db.legacyTransactionCount();
            legacyBanner.setText("Previous ledger preserved: " + txCount + " transaction(s) ("
                    + legacyCount + " total record(s)) stored safely on this device. Sign up, log in, or continue as guest to import them.");
            legacyBanner.setVisibility(View.VISIBLE);
        } else {
            legacyBanner.setVisibility(View.GONE);
        }
    }

    private User resolveBiometricQuickUser(String rememberedEmail) {
        if (!AppLockManager.isDeviceAuthAvailable(this)) return null;
        String bioUid = SessionManager.getBiometricUserUid(this);
        User user = bioUid.isEmpty() ? null : db.findUserByUid(bioUid);
        if (user == null && rememberedEmail != null && !rememberedEmail.isEmpty()) {
            User candidate = db.findUserByEmail(rememberedEmail);
            if (candidate != null && UserPreferences.isAppLockEnabledForUser(this, candidate.uid)) {
                user = candidate;
                SessionManager.setBiometricUser(this, candidate);
            }
        }
        if (user != null && UserPreferences.isAppLockEnabledForUser(this, user.uid)) {
            return user;
        }
        return null;
    }

    private void attemptBiometricLogin() {
        User target = biometricQuickUser;
        String typedEmail = AuthValidator.normalizeEmail(textOf(emailInput));
        if (!typedEmail.isEmpty() && (target == null || !typedEmail.equals(target.email))) {
            User typedUser = db.findUserByEmail(typedEmail);
            if (typedUser != null && UserPreferences.isAppLockEnabledForUser(this, typedUser.uid)) {
                target = typedUser;
            } else {
                Toast.makeText(this, "Biometric sign-in is not enabled for " + typedEmail + ". Sign in with password first.", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        if (target == null) {
            Toast.makeText(this, "Sign in with password once to enable biometric quick login.", Toast.LENGTH_SHORT).show();
            return;
        }
        final User resolvedTarget = target;
        AppLockManager.authenticate(
                this,
                "Unlock Money Manager",
                "Sign in as " + resolvedTarget.fullName,
                new AppLockManager.Callback() {
                    @Override
                    public void onSuccess() {
                        SessionManager.setBiometricUser(LoginActivity.this, resolvedTarget);
                        SessionManager.startSession(LoginActivity.this, resolvedTarget, rememberMe.isChecked());
                        checkLegacyImportAndOpen(resolvedTarget);
                    }

                    @Override
                    public void onFailure(String message) {
                        Toast.makeText(LoginActivity.this, message, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void enterGuestMode() {
        SessionManager.startGuestSession(this);
        int legacyCount = db.legacyRecordCount();
        if (legacyCount > 0) {
            int txCount = db.legacyTransactionCount();
            new AlertDialog.Builder(this)
                    .setTitle("Previous device ledger found")
                    .setMessage("Found " + txCount + " transaction(s) (" + legacyCount + " total record(s)) from an earlier app version. Import them into your Guest ledger?")
                    .setCancelable(false)
                    .setPositiveButton("Import to Guest", (d, w) -> {
                        db.claimLegacyDataForUser(SessionManager.GUEST_UID);
                        Toast.makeText(this, "Guest ledger ready with existing data", Toast.LENGTH_SHORT).show();
                        goToMain();
                    })
                    .setNegativeButton("Keep separate for now", (d, w) -> goToMain())
                    .show();
        } else {
            Toast.makeText(this, "Continuing as Guest", Toast.LENGTH_SHORT).show();
            goToMain();
        }
    }

    private void attemptLogin() {
        emailLayout.setError(null);
        passwordLayout.setError(null);
        errorView.setVisibility(View.GONE);

        String email = textOf(emailInput);
        String password = passwordInput.getText() == null ? "" : passwordInput.getText().toString();

        String emailErr = AuthValidator.validateEmail(email);
        if (emailErr != null) {
            emailLayout.setError(emailErr);
            return;
        }
        if (password.isEmpty()) {
            passwordLayout.setError("Please enter your password.");
            return;
        }

        setLoading(true);
        boolean keepSignedIn = rememberMe.isChecked();

        if (FirebaseBridge.isConfigured(this)) {
            FirebaseAuth auth = FirebaseBridge.auth(this);
            if (auth != null) {
                auth.signInWithEmailAndPassword(AuthValidator.normalizeEmail(email), password)
                        .addOnSuccessListener(result -> {
                            FirebaseUser fbUser = result.getUser();
                            if (fbUser == null) {
                                setLoading(false);
                                showError("Unable to complete sign in.");
                                return;
                            }
                            String name = fbUser.getDisplayName() == null ? "" : fbUser.getDisplayName();
                            User local = db.upsertFirebaseUser(fbUser.getUid(), name, fbUser.getEmail(), password);
                            completeLogin(local, keepSignedIn);
                        })
                        .addOnFailureListener(e -> {
                            try {
                                User local = db.authenticateUser(email, password);
                                completeLogin(local, keepSignedIn);
                            } catch (IllegalArgumentException ignored) {
                                setLoading(false);
                                showError("Invalid email or password. Please check your credentials.");
                            }
                        });
                return;
            }
        }

        try {
            User user = db.authenticateUser(email, password);
            completeLogin(user, keepSignedIn);
        } catch (IllegalArgumentException e) {
            setLoading(false);
            showError(e.getMessage());
        }
    }

    private void completeLogin(User user, boolean keepSignedIn) {
        if (AppLockManager.isDeviceAuthAvailable(this)) {
            boolean enableBio;
            if (!UserPreferences.hasConfiguredAppLockForUser(this, user.uid) || biometricCheckTouched) {
                enableBio = enableBiometricCheck.isChecked();
            } else {
                enableBio = UserPreferences.isAppLockEnabledForUser(this, user.uid);
            }
            UserPreferences.setAppLockEnabledForUser(this, user.uid, enableBio);
            if (enableBio) {
                SessionManager.setBiometricUser(this, user);
            } else {
                SessionManager.clearBiometricUserIfMatches(this, user.uid);
            }
        }
        SessionManager.startSession(this, user, keepSignedIn);
        setLoading(false);
        checkLegacyImportAndOpen(user);
    }

    private void checkLegacyImportAndOpen(User user) {
        int legacyCount = db.legacyRecordCount();
        if (legacyCount > 0) {
            int txCount = db.legacyTransactionCount();
            new AlertDialog.Builder(this)
                    .setTitle("Previous device ledger found")
                    .setMessage("Found " + txCount + " transaction(s) (" + legacyCount + " total record(s)) from an earlier app version. Move them into " + user.fullName + "'s private ledger?")
                    .setCancelable(false)
                    .setPositiveButton("Import to my account", (d, w) -> {
                        db.claimLegacyDataForUser(user.uid);
                        Toast.makeText(this, "Previous records imported safely", Toast.LENGTH_SHORT).show();
                        goToMain();
                    })
                    .setNegativeButton("Keep separate for now", (d, w) -> goToMain())
                    .show();
        } else {
            goToMain();
        }
    }

    private void goToMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void openForgotPassword() {
        View view = getLayoutInflater().inflate(R.layout.dialog_forgot_password, null);
        TextInputLayout rEmailLayout = view.findViewById(R.id.reset_email_layout);
        TextInputEditText rEmail = view.findViewById(R.id.reset_email);
        View identitySection = view.findViewById(R.id.reset_identity_section);
        TextInputLayout rDobLayout = view.findViewById(R.id.reset_dob_layout);
        TextInputEditText rDob = view.findViewById(R.id.reset_dob);
        TextInputLayout rAddressLayout = view.findViewById(R.id.reset_address_layout);
        TextInputEditText rAddress = view.findViewById(R.id.reset_address);
        TextInputLayout rNidLayout = view.findViewById(R.id.reset_nid_layout);
        TextInputEditText rNid = view.findViewById(R.id.reset_nid);
        TextView resetError = view.findViewById(R.id.reset_error);
        View localSection = view.findViewById(R.id.reset_local_section);
        TextView codeBanner = view.findViewById(R.id.reset_code_banner);
        TextInputLayout rCodeLayout = view.findViewById(R.id.reset_code_layout);
        TextInputEditText rCode = view.findViewById(R.id.reset_code);
        TextInputLayout rNewPassLayout = view.findViewById(R.id.reset_new_password_layout);
        TextInputEditText rNewPass = view.findViewById(R.id.reset_new_password);
        TextInputLayout rConfirmLayout = view.findViewById(R.id.reset_confirm_password_layout);
        TextInputEditText rConfirm = view.findViewById(R.id.reset_confirm_password);
        TextView info = view.findViewById(R.id.reset_info);

        DateInputHelper.attachDobPicker(this, rDobLayout, rDob);

        String prefill = textOf(emailInput);
        if (!prefill.isEmpty()) rEmail.setText(prefill);

        boolean cloud = FirebaseBridge.isConfigured(this);
        identitySection.setVisibility(cloud ? View.GONE : View.VISIBLE);
        info.setText(cloud
                ? "Enter your email address to receive a password reset email."
                : "Verify your email, date of birth, address, and NID number to reset your password instantly.");

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Reset password")
                .setView(view)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(cloud ? "Send reset email" : "Verify & continue", null)
                .create();

        final boolean[] stepTwo = {false};
        final boolean[] usingIdentityMode = {true};
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            rEmailLayout.setError(null);
            rDobLayout.setError(null);
            rAddressLayout.setError(null);
            rNidLayout.setError(null);
            rCodeLayout.setError(null);
            rNewPassLayout.setError(null);
            rConfirmLayout.setError(null);
            resetError.setVisibility(View.GONE);

            String email = textOf(rEmail);
            String emailErr = AuthValidator.validateEmail(email);
            if (emailErr != null) {
                rEmailLayout.setError(emailErr);
                return;
            }

            if (cloud) {
                FirebaseAuth auth = FirebaseBridge.auth(this);
                if (auth != null) {
                    auth.sendPasswordResetEmail(AuthValidator.normalizeEmail(email))
                            .addOnSuccessListener(unused -> {
                                dialog.dismiss();
                                Toast.makeText(this, "Password reset email sent. Check your inbox.", Toast.LENGTH_LONG).show();
                            })
                            .addOnFailureListener(err -> rEmailLayout.setError("Could not send reset email. Verify the email address."));
                    return;
                }
            }

            if (!stepTwo[0]) {
                User target = db.findUserByEmail(email);
                if (target == null) {
                    rEmailLayout.setError("No account found with that email address.");
                    return;
                }
                if (target.hasIdentityDetails()) {
                    String dob = textOf(rDob);
                    String addr = textOf(rAddress);
                    String nid = textOf(rNid);
                    String dobErr = AuthValidator.validateDob(dob);
                    if (dobErr != null) { rDobLayout.setError(dobErr); return; }
                    String addrErr = AuthValidator.validateAddress(addr);
                    if (addrErr != null) { rAddressLayout.setError(addrErr); return; }
                    String nidErr = AuthValidator.validateNidNumber(nid);
                    if (nidErr != null) { rNidLayout.setError(nidErr); return; }

                    try {
                        User verified = db.verifyIdentityForPasswordReset(email, dob, addr, nid);
                        stepTwo[0] = true;
                        usingIdentityMode[0] = true;
                        rEmail.setEnabled(false);
                        rDob.setEnabled(false);
                        rAddress.setEnabled(false);
                        rNid.setEnabled(false);
                        rDobLayout.setEndIconVisible(false);
                        localSection.setVisibility(View.VISIBLE);
                        rCodeLayout.setVisibility(View.GONE);
                        codeBanner.setBackgroundResource(R.drawable.pill_credit_bg);
                        codeBanner.setTextColor(getColor(R.color.credit));
                        codeBanner.setText("Identity verified for " + verified.fullName + ". Enter your new password below.");
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Update password");
                    } catch (IllegalArgumentException e) {
                        resetError.setText(e.getMessage());
                        resetError.setVisibility(View.VISIBLE);
                    }
                } else {
                    try {
                        String code = db.createPasswordResetCode(email);
                        stepTwo[0] = true;
                        usingIdentityMode[0] = false;
                        rEmail.setEnabled(false);
                        identitySection.setVisibility(View.GONE);
                        localSection.setVisibility(View.VISIBLE);
                        rCodeLayout.setVisibility(View.VISIBLE);
                        codeBanner.setBackgroundResource(R.drawable.pill_brand_bg);
                        codeBanner.setTextColor(getColor(R.color.brand));
                        codeBanner.setText("Legacy account recovery code (valid 10 min): " + code);
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Update password");
                    } catch (IllegalArgumentException e) {
                        rEmailLayout.setError(e.getMessage());
                    }
                }
            } else {
                String newPass = rNewPass.getText() == null ? "" : rNewPass.getText().toString();
                String confirm = rConfirm.getText() == null ? "" : rConfirm.getText().toString();
                String pErr = AuthValidator.validatePassword(newPass);
                if (pErr != null) {
                    rNewPassLayout.setError(pErr);
                    return;
                }
                String cErr = AuthValidator.validateConfirmPassword(newPass, confirm);
                if (cErr != null) {
                    rConfirmLayout.setError(cErr);
                    return;
                }
                try {
                    if (usingIdentityMode[0]) {
                        db.resetPasswordWithIdentity(email, textOf(rDob), textOf(rAddress), textOf(rNid), newPass);
                    } else {
                        db.resetPasswordWithCode(email, textOf(rCode), newPass);
                    }
                    dialog.dismiss();
                    emailInput.setText(AuthValidator.normalizeEmail(email));
                    passwordInput.setText("");
                    Toast.makeText(this, "Password updated. You can log in now.", Toast.LENGTH_LONG).show();
                } catch (IllegalArgumentException e) {
                    if (usingIdentityMode[0]) {
                        resetError.setText(e.getMessage());
                        resetError.setVisibility(View.VISIBLE);
                    } else {
                        rCodeLayout.setError(e.getMessage());
                    }
                }
            }
        }));
        dialog.show();
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        loginButton.setEnabled(!loading);
        loginButton.setText(loading ? "Signing in..." : "Log in");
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
