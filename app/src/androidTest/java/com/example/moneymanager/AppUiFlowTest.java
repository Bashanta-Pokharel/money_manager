package com.example.moneymanager;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.Espresso;
import androidx.test.espresso.action.ViewActions;
import androidx.test.espresso.assertion.ViewAssertions;
import androidx.test.espresso.matcher.ViewMatchers;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.hamcrest.Matchers.containsString;

@RunWith(AndroidJUnit4.class)
public class AppUiFlowTest {
    @Before
    public void resetAppState() {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SessionManager.logout(ctx);
        SessionManager.clearBiometricUser(ctx);
        ctx.getSharedPreferences("app_session", Context.MODE_PRIVATE).edit().clear().commit();
        ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit();
        ctx.deleteDatabase("money_manager.db");
    }

    @Test
    public void signupDashboardTransactionNavigationAndLogoutFlow() {
        try (ActivityScenario<SignupActivity> scenario = ActivityScenario.launch(SignupActivity.class)) {
            Espresso.onView(ViewMatchers.withId(R.id.signup_name))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("Bashanta Tester"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_email))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("bashanta@example.com"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_dob))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("2001-05-15"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_address))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("Pokhara-8, Kaski"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_nid))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("312-456-7890"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_password))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("StrongPass1"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_confirm))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("StrongPass1"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_button))
                    .perform(ViewActions.scrollTo(), ViewActions.click());

            // Verify Dashboard loaded with NPR 0.00 balance
            Espresso.onView(ViewMatchers.withId(R.id.balance))
                    .check(ViewAssertions.matches(ViewMatchers.withText(containsString("NPR 0.00"))));

            // Add Income via Quick Action button
            Espresso.onView(ViewMatchers.withId(R.id.add_money)).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.amount_input))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("10000"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.description_input))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("Monthly Salary"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.save_entry))
                    .perform(ViewActions.scrollTo(), ViewActions.click());

            // Verify Dashboard updated automatically
            Espresso.onView(ViewMatchers.withId(R.id.balance))
                    .check(ViewAssertions.matches(ViewMatchers.withText(containsString("NPR 10,000.00"))));

            // Attempt overspend > balance and verify rejection
            Espresso.onView(ViewMatchers.withId(R.id.spend_money)).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.amount_input))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("25000"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.save_entry))
                    .perform(ViewActions.scrollTo(), ViewActions.click());
            Espresso.onView(ViewMatchers.withText("Unable to save"))
                    .check(ViewAssertions.matches(ViewMatchers.isDisplayed()));
            Espresso.onView(ViewMatchers.withText("OK")).perform(ViewActions.click());

            // Save valid expense (1,500)
            Espresso.onView(ViewMatchers.withId(R.id.amount_input))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("1500"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.description_input))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("Groceries"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.save_entry))
                    .perform(ViewActions.scrollTo(), ViewActions.click());

            // Verify Dashboard reflects 10,000 - 1,500 = 8,500
            Espresso.onView(ViewMatchers.withId(R.id.balance))
                    .check(ViewAssertions.matches(ViewMatchers.withText(containsString("NPR 8,500.00"))));

            // Switch through all 5 bottom navigation sections
            Espresso.onView(ViewMatchers.withId(R.id.nav_history)).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.page_title))
                    .check(ViewAssertions.matches(ViewMatchers.withText("Transactions")));

            Espresso.onView(ViewMatchers.withId(R.id.nav_budget)).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.page_title))
                    .check(ViewAssertions.matches(ViewMatchers.withText("Budget & Goals")));

            Espresso.onView(ViewMatchers.withId(R.id.nav_reports)).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.page_title))
                    .check(ViewAssertions.matches(ViewMatchers.withText("Analytics")));

            Espresso.onView(ViewMatchers.withId(R.id.nav_settings)).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.page_title))
                    .check(ViewAssertions.matches(ViewMatchers.withText("Profile")));

            // Logout with confirmation
            Espresso.onView(ViewMatchers.withId(R.id.logout_btn))
                    .perform(ViewActions.scrollTo(), ViewActions.click());
            Espresso.onView(ViewMatchers.withText("Log out"))
                    .perform(ViewActions.click());

            // Verify returned to Login screen and log back in
            Espresso.onView(ViewMatchers.withId(R.id.login_button))
                    .check(ViewAssertions.matches(ViewMatchers.isDisplayed()));
            Espresso.onView(ViewMatchers.withId(R.id.login_email))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("bashanta@example.com"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.login_password))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("StrongPass1"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.login_button))
                    .perform(ViewActions.scrollTo(), ViewActions.click());

            Espresso.onView(ViewMatchers.withId(R.id.balance))
                    .check(ViewAssertions.matches(ViewMatchers.withText(containsString("NPR 8,500.00"))));
        }
    }

    @Test
    public void continueAsGuestWorksWithoutLoginAndPersistsGuestLedger() {
        try (ActivityScenario<LoginActivity> scenario = ActivityScenario.launch(LoginActivity.class)) {
            Espresso.onView(ViewMatchers.withId(R.id.continue_as_guest))
                    .perform(ViewActions.scrollTo(), ViewActions.click());

            Espresso.onView(ViewMatchers.withId(R.id.profile_greeting))
                    .check(ViewAssertions.matches(ViewMatchers.withText("Guest Ledger")));

            // Add income as Guest
            Espresso.onView(ViewMatchers.withId(R.id.add_money)).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.amount_input))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("5000"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.description_input))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("Pocket Money"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.save_entry))
                    .perform(ViewActions.scrollTo(), ViewActions.click());

            Espresso.onView(ViewMatchers.withId(R.id.balance))
                    .check(ViewAssertions.matches(ViewMatchers.withText(containsString("NPR 5,000.00"))));

            // Open Profile and verify Guest UI + Exit Guest Mode
            Espresso.onView(ViewMatchers.withId(R.id.nav_settings)).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.guest_upgrade_box))
                    .check(ViewAssertions.matches(ViewMatchers.isDisplayed()));
            Espresso.onView(ViewMatchers.withId(R.id.logout_btn))
                    .perform(ViewActions.scrollTo(), ViewActions.click());
            Espresso.onView(ViewMatchers.withText("Exit guest")).perform(ViewActions.click());

            // Return to Login screen, then Continue as Guest again and confirm balance preserved
            Espresso.onView(ViewMatchers.withId(R.id.continue_as_guest))
                    .perform(ViewActions.scrollTo(), ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.balance))
                    .check(ViewAssertions.matches(ViewMatchers.withText(containsString("NPR 5,000.00"))));
        }
    }

    @Test
    public void profileFullFormAndIdentityForgotPasswordFlow() {
        try (ActivityScenario<SignupActivity> scenario = ActivityScenario.launch(SignupActivity.class)) {
            Espresso.onView(ViewMatchers.withId(R.id.signup_name))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("Aarav Thapa"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_email))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("aarav@example.com"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_dob))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("2000-08-20"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_address))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("Kathmandu"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_nid))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("901-223-4455"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_password))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("InitialPass1"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_confirm))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("InitialPass1"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_button))
                    .perform(ViewActions.scrollTo(), ViewActions.click());

            // Open Profile and update address + NID
            Espresso.onView(ViewMatchers.withId(R.id.nav_settings)).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.profile_dob))
                    .check(ViewAssertions.matches(ViewMatchers.withText("2000-08-20")));
            Espresso.onView(ViewMatchers.withId(R.id.profile_address))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("Biratnagar-4"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.profile_nid))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("778-990-1122"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.save_username))
                    .perform(ViewActions.scrollTo(), ViewActions.click());

            // Log out
            Espresso.onView(ViewMatchers.withId(R.id.logout_btn))
                    .perform(ViewActions.scrollTo(), ViewActions.click());
            Espresso.onView(ViewMatchers.withText("Log out")).perform(ViewActions.click());

            // Open Forgot Password and verify using DOB, updated Address, and updated NID
            Espresso.onView(ViewMatchers.withId(R.id.forgot_password))
                    .perform(ViewActions.scrollTo(), ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.reset_email))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("aarav@example.com"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.reset_dob))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("2000-08-20"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.reset_address))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("Biratnagar-4"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.reset_nid))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("7789901122"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withText("Verify & continue")).perform(ViewActions.click());

            Espresso.onView(ViewMatchers.withId(R.id.reset_new_password))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("ResetPass2"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.reset_confirm_password))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("ResetPass2"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withText("Update password")).perform(ViewActions.click());

            // Log in with new password
            Espresso.onView(ViewMatchers.withId(R.id.login_password))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("ResetPass2"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.login_button))
                    .perform(ViewActions.scrollTo(), ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.balance))
                    .check(ViewAssertions.matches(ViewMatchers.withText(containsString("NPR 0.00"))));
        }
    }

    @Test
    public void v1DatabaseUpdatePreservesTransactionsAcrossSignupAndDeferredProfileImport() {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SQLiteDatabase raw = ctx.openOrCreateDatabase("money_manager.db", Context.MODE_PRIVATE, null);
        raw.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, amount INTEGER NOT NULL, category TEXT NOT NULL, description TEXT NOT NULL, transaction_date TEXT NOT NULL, created_at INTEGER NOT NULL)");
        raw.execSQL("INSERT INTO transactions (type, amount, category, description, transaction_date, created_at) VALUES ('CREDIT', 750000, 'Salary', 'Old Salary', '2026-11-15', 1000)");
        raw.execSQL("INSERT INTO transactions (type, amount, category, description, transaction_date, created_at) VALUES ('DEBIT', 125000, 'Food', 'Old Groceries', '2026-11-16', 2000)");
        raw.setVersion(1);
        raw.close();

        try (ActivityScenario<LoginActivity> scenario = ActivityScenario.launch(LoginActivity.class)) {
            Espresso.onView(ViewMatchers.withId(R.id.login_legacy_banner))
                    .check(ViewAssertions.matches(ViewMatchers.withText(containsString("2 transaction(s)"))));

            Espresso.onView(ViewMatchers.withId(R.id.go_to_signup))
                    .perform(ViewActions.scrollTo(), ViewActions.click());

            Espresso.onView(ViewMatchers.withId(R.id.signup_legacy_banner))
                    .check(ViewAssertions.matches(ViewMatchers.withText(containsString("2 transaction(s)"))));

            Espresso.onView(ViewMatchers.withId(R.id.signup_name))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("Upgraded User"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_email))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("upgraded@example.com"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_dob))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("1998-03-10"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_address))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("Lalitpur-3"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_nid))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("112-334-5566"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_password))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("UpgradePass1"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_confirm))
                    .perform(ViewActions.scrollTo(), ViewActions.replaceText("UpgradePass1"), ViewActions.closeSoftKeyboard());
            Espresso.onView(ViewMatchers.withId(R.id.signup_button))
                    .perform(ViewActions.scrollTo(), ViewActions.click());

            // Keep separate first to verify recovery remains available inside Profile
            Espresso.onView(ViewMatchers.withText("Keep separate for now")).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.balance))
                    .check(ViewAssertions.matches(ViewMatchers.withText(containsString("NPR 0.00"))));

            Espresso.onView(ViewMatchers.withId(R.id.nav_settings)).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.legacy_import_box))
                    .check(ViewAssertions.matches(ViewMatchers.isDisplayed()));
            Espresso.onView(ViewMatchers.withId(R.id.import_legacy_btn))
                    .perform(ViewActions.scrollTo(), ViewActions.click());

            Espresso.onView(ViewMatchers.withId(R.id.nav_home)).perform(ViewActions.click());
            Espresso.onView(ViewMatchers.withId(R.id.balance))
                    .check(ViewAssertions.matches(ViewMatchers.withText(containsString("NPR 6,250.00"))));
        }
    }
}
