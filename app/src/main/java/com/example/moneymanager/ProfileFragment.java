package com.example.moneymanager;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ProfileFragment extends Fragment implements RefreshablePage {
    private HostNavigator host;
    private View rootView;
    private TextInputLayout usernameLayout, dobLayout, addressLayout, nidLayout;
    private TextInputEditText usernameInput, dobInput, addressInput, nidInput;
    private TextView recoveryHint;
    private MaterialButton saveProfileBtn;
    private MaterialSwitch appLockSwitch;
    private boolean bindingSwitch = false;
    private String loadedProfileUid = null;

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof HostNavigator) host = (HostNavigator) context;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        rootView = inflater.inflate(R.layout.page_profile, container, false);
        usernameLayout = rootView.findViewById(R.id.username_layout);
        dobLayout = rootView.findViewById(R.id.profile_dob_layout);
        addressLayout = rootView.findViewById(R.id.profile_address_layout);
        nidLayout = rootView.findViewById(R.id.profile_nid_layout);
        usernameInput = rootView.findViewById(R.id.username_input);
        dobInput = rootView.findViewById(R.id.profile_dob);
        addressInput = rootView.findViewById(R.id.profile_address);
        nidInput = rootView.findViewById(R.id.profile_nid);
        recoveryHint = rootView.findViewById(R.id.profile_recovery_hint);
        saveProfileBtn = rootView.findViewById(R.id.save_username);
        appLockSwitch = rootView.findViewById(R.id.app_lock_switch);

        DateInputHelper.attachDobPicker(requireContext(), dobLayout, dobInput);

        rootView.findViewById(R.id.choose_photo).setOnClickListener(v -> {
            if (host != null) host.launchPhotoPicker();
        });
        rootView.findViewById(R.id.remove_photo).setOnClickListener(v -> {
            ProfilePhoto.remove(requireContext());
            if (host != null) host.refreshAllPages();
            Toast.makeText(requireContext(), "Profile photo removed", Toast.LENGTH_SHORT).show();
        });

        saveProfileBtn.setOnClickListener(v -> saveUserProfile());

        rootView.findViewById(R.id.change_password_btn).setOnClickListener(v -> openChangePasswordDialog());
        rootView.findViewById(R.id.import_legacy_btn).setOnClickListener(v -> importLegacyLedger());
        rootView.findViewById(R.id.guest_create_account_btn).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SignupActivity.class).putExtra("migrate_guest", true)));
        rootView.findViewById(R.id.guest_login_btn).setOnClickListener(v -> confirmLogout());

        rootView.findViewById(R.id.theme_choice).setOnClickListener(v -> new AlertDialog.Builder(requireContext())
                .setTitle("Appearance")
                .setItems(new String[]{"System default", "Light mode", "Dark mode"}, (d, i) -> {
                    int mode = i == 1 ? AppCompatDelegate.MODE_NIGHT_NO
                            : (i == 2 ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                    UserPreferences.setThemeMode(requireContext(), mode);
                    AppCompatDelegate.setDefaultNightMode(mode);
                })
                .show());

        rootView.findViewById(R.id.currency_choice).setOnClickListener(v -> {
            String[] currencies = {"NPR", "INR", "USD", "EUR", "GBP", "AUD", "JPY"};
            new AlertDialog.Builder(requireContext())
                    .setTitle("Default currency")
                    .setItems(currencies, (d, i) -> {
                        UserPreferences.setCurrency(requireContext(), currencies[i]);
                        if (host != null) host.refreshAllPages();
                        Toast.makeText(requireContext(), "Currency set to " + currencies[i], Toast.LENGTH_SHORT).show();
                    })
                    .show();
        });

        appLockSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            if (bindingSwitch) return;
            Context ctx = requireContext();
            if (!isChecked) {
                UserPreferences.setAppLockEnabled(ctx, false);
                SessionManager.clearBiometricUserIfMatches(ctx, SessionManager.getCurrentUserId(ctx));
                Toast.makeText(ctx, "Biometric lock disabled", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!AppLockManager.isDeviceAuthAvailable(ctx)) {
                bindingSwitch = true;
                appLockSwitch.setChecked(false);
                bindingSwitch = false;
                new AlertDialog.Builder(ctx)
                        .setTitle("Device lock unavailable")
                        .setMessage("Please configure a fingerprint, face unlock, or screen lock PIN in Android Settings first.")
                        .setPositiveButton("OK", null)
                        .show();
                return;
            }
            AppLockManager.authenticate(
                    requireActivity(),
                    "Enable Biometric Lock",
                    "Confirm your identity to protect Money Manager",
                    new AppLockManager.Callback() {
                        @Override
                        public void onSuccess() {
                            UserPreferences.setAppLockEnabled(ctx, true);
                            SessionManager.markUnlocked();
                            if (!SessionManager.isGuest(ctx) && host != null) {
                                User u = host.db().findUserByUid(SessionManager.getCurrentUserId(ctx));
                                if (u != null) SessionManager.setBiometricUser(ctx, u);
                            }
                            Toast.makeText(ctx, "Biometric lock & quick sign-in enabled", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onFailure(String message) {
                            bindingSwitch = true;
                            appLockSwitch.setChecked(false);
                            bindingSwitch = false;
                            Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show();
                        }
                    });
        });

        rootView.findViewById(R.id.sync_cloud_btn).setOnClickListener(v -> handleCloudSync());
        rootView.findViewById(R.id.backup_export_btn).setOnClickListener(v -> {
            if (host != null) host.launchBackupExport();
        });
        rootView.findViewById(R.id.backup_restore_btn).setOnClickListener(v -> {
            if (host != null) host.launchBackupRestore();
        });
        rootView.findViewById(R.id.recurring_manage_btn).setOnClickListener(v -> {
            if (host != null) host.openRecurringManager();
        });

        rootView.findViewById(R.id.logout_btn).setOnClickListener(v -> confirmLogout());

        refreshData();
        return rootView;
    }

    private void importLegacyLedger() {
        if (host == null) return;
        Context ctx = requireContext();
        String uid = SessionManager.getCurrentUserId(ctx);
        int count = host.db().legacyRecordCount();
        if (count <= 0 || uid == null || uid.isEmpty()) {
            refreshData();
            return;
        }
        host.db().claimLegacyDataForUser(uid);
        Toast.makeText(ctx, "Imported " + count + " previous record(s) into your ledger", Toast.LENGTH_LONG).show();
        host.refreshAllPages();
    }

    private void saveUserProfile() {
        usernameLayout.setError(null);
        dobLayout.setError(null);
        addressLayout.setError(null);
        nidLayout.setError(null);

        String newName = textOf(usernameInput);
        String nameErr = AuthValidator.validateName(newName);
        if (nameErr != null) {
            usernameLayout.setError(nameErr);
            return;
        }

        Context ctx = requireContext();
        if (SessionManager.isGuest(ctx)) {
            SessionManager.updateCachedName(ctx, newName);
            if (host != null) host.refreshAllPages();
            Toast.makeText(ctx, "Guest name updated", Toast.LENGTH_SHORT).show();
            return;
        }

        String dob = textOf(dobInput);
        String address = textOf(addressInput);
        String nid = textOf(nidInput);

        String dobErr = AuthValidator.validateDob(dob);
        if (dobErr != null) {
            dobLayout.setError(dobErr);
            return;
        }
        String addrErr = AuthValidator.validateAddress(address);
        if (addrErr != null) {
            addressLayout.setError(addrErr);
            return;
        }
        String nidErr = AuthValidator.validateNidNumber(nid);
        if (nidErr != null) {
            nidLayout.setError(nidErr);
            return;
        }

        String uid = SessionManager.getCurrentUserId(ctx);
        try {
            host.db().updateUserProfile(uid, newName, dob, address, nid);
            FirebaseAuth auth = FirebaseBridge.auth(ctx);
            if (auth != null && auth.getCurrentUser() != null) {
                auth.getCurrentUser().updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(newName).build());
            }
            SessionManager.updateCachedName(ctx, newName);
            recoveryHint.setVisibility(View.GONE);
            if (host != null) host.refreshAllPages();
            Toast.makeText(ctx, "Profile updated", Toast.LENGTH_SHORT).show();
        } catch (IllegalArgumentException e) {
            Toast.makeText(ctx, e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void handleCloudSync() {
        Context ctx = requireContext();
        if (SessionManager.isGuest(ctx)) {
            new AlertDialog.Builder(ctx)
                    .setTitle("Account required for Cloud Sync")
                    .setMessage("Guest mode keeps all records locally on this device. Create an account or sign in to enable Cloud Sync, or use JSON Backup below.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Create account", (d, w) ->
                            startActivity(new Intent(ctx, SignupActivity.class).putExtra("migrate_guest", true)))
                    .show();
            return;
        }
        if (!FirebaseBridge.isConfigured(ctx)) {
            new AlertDialog.Builder(ctx)
                    .setTitle("Cloud Sync Ready")
                    .setMessage("Money Manager includes Firebase Auth, Cloud Firestore sync, and firestore.rules.\n\n"
                            + "Add your Firebase project's google-services.json inside app/ and rebuild to sync across devices automatically.\n\n"
                            + "Meanwhile, use Backup JSON / Restore JSON below for full portable backups.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        MaterialButton btn = rootView.findViewById(R.id.sync_cloud_btn);
        btn.setEnabled(false);
        btn.setText("Syncing...");
        CloudSyncManager.syncNow(ctx, host.db(), (success, message) -> {
            if (!isAdded()) return;
            btn.setEnabled(true);
            btn.setText("Sync with Cloud");
            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
            if (host != null) host.refreshAllPages();
        });
    }

    private void openChangePasswordDialog() {
        Context ctx = requireContext();
        LinearLayout layout = new LinearLayout(ctx);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 24, 48, 12);

        EditText currentInput = new EditText(ctx);
        currentInput.setHint("Current password");
        currentInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        EditText nextInput = new EditText(ctx);
        nextInput.setHint("New password (8+ chars, upper, lower, number)");
        nextInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        EditText confirmInput = new EditText(ctx);
        confirmInput.setHint("Confirm new password");
        confirmInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        layout.addView(currentInput);
        layout.addView(nextInput);
        layout.addView(confirmInput);

        AlertDialog dialog = new AlertDialog.Builder(ctx)
                .setTitle("Change password")
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Update", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String cur = currentInput.getText().toString();
            String next = nextInput.getText().toString();
            String conf = confirmInput.getText().toString();
            String err = AuthValidator.validatePassword(next);
            if (err != null) {
                nextInput.setError(err);
                return;
            }
            String confErr = AuthValidator.validateConfirmPassword(next, conf);
            if (confErr != null) {
                confirmInput.setError(confErr);
                return;
            }
            try {
                String uid = SessionManager.getCurrentUserId(ctx);
                host.db().changePassword(uid, cur, next);
                FirebaseAuth auth = FirebaseBridge.auth(ctx);
                if (auth != null && auth.getCurrentUser() != null) {
                    FirebaseUser fbUser = auth.getCurrentUser();
                    fbUser.updatePassword(next);
                }
                dialog.dismiss();
                Toast.makeText(ctx, "Password changed successfully", Toast.LENGTH_SHORT).show();
            } catch (IllegalArgumentException e) {
                currentInput.setError(e.getMessage());
            }
        }));
        dialog.show();
    }

    private void confirmLogout() {
        boolean isGuest = SessionManager.isGuest(requireContext());
        new AlertDialog.Builder(requireContext())
                .setTitle(isGuest ? "Exit guest mode?" : "Log out?")
                .setMessage(isGuest
                        ? "Return to the login screen? Your Guest transactions, budgets, and goals remain saved on this device."
                        : "Are you sure you want to log out? Your transactions, budgets, and savings goals remain safely stored in your account.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton(isGuest ? "Exit guest" : "Log out", (d, w) -> {
                    SessionManager.logout(requireContext());
                    Intent intent = new Intent(requireContext(), LoginActivity.class);
                    intent.putExtra(LoginActivity.EXTRA_FROM_LOGOUT, true);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    requireActivity().finish();
                })
                .show();
    }

    private String textOf(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    @Override
    public void refreshData() {
        if (rootView == null || host == null || !isAdded()) return;
        Context ctx = requireContext();

        ImageView avatar = rootView.findViewById(R.id.settings_avatar);
        ProfilePhoto.show(ctx, avatar);

        boolean isGuest = SessionManager.isGuest(ctx);
        boolean cloud = FirebaseBridge.isConfigured(ctx);
        String uid = SessionManager.getCurrentUserId(ctx);

        int legacyCount = host.db().legacyRecordCount();
        View legacyBox = rootView.findViewById(R.id.legacy_import_box);
        if (legacyCount > 0) {
            int txCount = host.db().legacyTransactionCount();
            ((TextView) rootView.findViewById(R.id.legacy_import_summary)).setText(
                    "Found " + txCount + " transaction(s) (" + legacyCount + " total record(s)) from your earlier app version. Tap below to move them into this account.");
            legacyBox.setVisibility(View.VISIBLE);
        } else {
            legacyBox.setVisibility(View.GONE);
        }

        ((TextView) rootView.findViewById(R.id.profile_email)).setText(
                isGuest ? "Guest session (No login)" : SessionManager.getCurrentUserEmail(ctx));
        ((TextView) rootView.findViewById(R.id.profile_mode_badge)).setText(
                isGuest ? "Local Guest Ledger · Stored on device"
                        : (cloud ? "Cloud Sync Enabled" : "Encrypted Local Vault"));

        int accountFieldVis = isGuest ? View.GONE : View.VISIBLE;
        dobLayout.setVisibility(accountFieldVis);
        addressLayout.setVisibility(accountFieldVis);
        nidLayout.setVisibility(accountFieldVis);
        rootView.findViewById(R.id.change_password_btn).setVisibility(accountFieldVis);
        rootView.findViewById(R.id.guest_upgrade_box).setVisibility(isGuest ? View.VISIBLE : View.GONE);
        usernameLayout.setHint(isGuest ? "Guest display name" : "Full name");
        saveProfileBtn.setText(isGuest ? "Save name" : "Save profile");
        ((MaterialButton) rootView.findViewById(R.id.logout_btn)).setText(isGuest ? "Exit guest mode" : "Log out");

        if (isGuest) {
            recoveryHint.setVisibility(View.GONE);
            if (!SessionManager.GUEST_UID.equals(loadedProfileUid)) {
                usernameInput.setText(SessionManager.getCurrentUserName(ctx));
                loadedProfileUid = SessionManager.GUEST_UID;
            }
        } else {
            User user = host.db().findUserByUid(uid);
            if (uid != null && !uid.equals(loadedProfileUid)) {
                usernameInput.setText(user != null ? user.fullName : SessionManager.getCurrentUserName(ctx));
                dobInput.setText(user != null ? user.dob : "");
                addressInput.setText(user != null ? user.address : "");
                nidInput.setText(user != null ? user.nidNumber : "");
                loadedProfileUid = uid;
            }
            boolean incomplete = user == null || !user.hasIdentityDetails();
            recoveryHint.setVisibility(incomplete ? View.VISIBLE : View.GONE);
        }

        int theme = UserPreferences.themeMode(ctx);
        String themeLabel = theme == AppCompatDelegate.MODE_NIGHT_NO ? "Light mode"
                : (theme == AppCompatDelegate.MODE_NIGHT_YES ? "Dark mode" : "System default");
        ((MaterialButton) rootView.findViewById(R.id.theme_choice)).setText("Appearance: " + themeLabel);
        ((MaterialButton) rootView.findViewById(R.id.currency_choice)).setText("Currency: " + Money.currencyCode(ctx));

        bindingSwitch = true;
        appLockSwitch.setChecked(UserPreferences.isAppLockEnabled(ctx));
        bindingSwitch = false;

        long syncTs = UserPreferences.lastCloudSyncAt(ctx);
        TextView syncText = rootView.findViewById(R.id.sync_status_text);
        if (isGuest) {
            syncText.setText("Guest mode stores data locally · Create an account for cloud sync or export JSON");
        } else if (cloud && syncTs > 0) {
            String formatted = new SimpleDateFormat("MMM d, h:mm a", Locale.US).format(new Date(syncTs));
            syncText.setText("Last synced: " + formatted);
        } else if (cloud) {
            syncText.setText("Firebase connected · Tap Sync to back up to cloud");
        } else {
            syncText.setText("Offline encrypted SQLite · Use JSON backup or connect Firebase");
        }
    }
}
