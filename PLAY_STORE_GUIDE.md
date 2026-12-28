# Publishing Money Manager

## Before publishing

Google Play requires developers to be at least 18 to create a developer account. If you are under 18, a parent or guardian who meets the requirements can own and manage the account.

The current app includes a local display name and photo, and guest access. It does not include account registration or password login. The same local ledger is used in guest and named modes.

## Publish

1. Open [Google Play Console](https://play.google.com/console/) and complete developer account setup.
2. Choose Create app and enter the app name, language, app type and pricing.
3. In Android Studio, use Build > Generate Signed Bundle / APK and choose Android App Bundle. Follow the studio prompts to create a release bundle.
4. In Play Console, complete the store listing with a description, icon and screenshots. Complete the required app content, privacy and data safety forms using the app's actual behavior.
5. Create a testing release and upload the .aab file. Review the release and roll it out to the selected testers.
6. When eligible, create a production release, upload the bundle and submit it for review.

New personal developer accounts created after November 13, 2023 require a closed test with at least 12 testers opted in continuously for 14 days before applying for production access.

Official references

- https://support.google.com/googleplay/android-developer/answer/6112435
- https://support.google.com/googleplay/android-developer/answer/9859152
- https://support.google.com/googleplay/android-developer/answer/9859348
- https://support.google.com/googleplay/android-developer/answer/14151465
