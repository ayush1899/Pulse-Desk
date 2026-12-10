# Publish PulseDesk on Google Play

Publisher: Jarvis Web Technologies  
Founder: Ayush Ranjan Srivastava  
App: PulseDesk, package `com.pulsedesk.monitor`, version 1.4.0  
Upload file: `PulseDesk.aab` in this repository  
Privacy policy: `https://github.com/ayush1899/Pulse-Desk/blob/main/docs/privacy-policy.md`

Keep `android/pulsedesk-upload.jks` and `android/keystore.properties` on this PC. Google Play updates must use that same upload key. Those files are not on GitHub.

PulseDesk is a phone tools app. In Play Console, choose the Tools category. It is not a medical app.

## 1. Create the developer account

1. Open [Google Play Console](https://play.google.com/console) with the Google account that should own the firm’s apps.
2. Pay the one-time registration fee (about US$25).
3. Choose the account type:
   - **Organization** if Jarvis Web Technologies is a registered business. Google asks for a free D-U-N-S number from Dun & Bradstreet, the legal business name, address, phone, and website. This is the right account for a firm, and it does not have the 12-tester wait described below.
   - **Personal** if the firm does not have a D-U-N-S number yet. Set the public developer name to **Jarvis Web Technologies**. Your legal name on the payments profile should be **Ayush Ranjan Srivastava**. A new personal account must run a closed test with 12 testers for 14 days before production.
4. Verify the email address and phone number Google sends codes to. Keep that email working.

## 2. Create the app

1. In Play Console, click **Create app**.
2. App name: **PulseDesk**
3. Default language: English (India) or English (United States).
4. App or game: **App**.
5. Free or paid: **Free**, unless you intend to charge.
6. Accept the declarations. You are not a news app, and this build does not contain ads.

## 3. Upload the Android App Bundle

1. Open **Test and release**, then **Internal testing** (or **Closed testing** if you are on a personal account and ready for the 14-day test).
2. Create a release and upload `PulseDesk.aab`.
3. Release name: `1.4.0`.
4. If Play asks you to use Play App Signing, accept it. Google then signs the app users install. You still need the upload key for every future update.
5. Uninstall any sideloaded PulseDesk from your phone before installing the Play build. The signing key changed in 1.3.0.

## 4. Store listing

Fill **Grow users > Store presence > Main store listing**:

- App name: PulseDesk
- Short description: Phone health dashboard for CPU, memory, storage, battery, network, and recent apps.
- Full description: PulseDesk shows the health of the phone it is installed on. CPU, memory, storage, network, battery, and recent apps stay on the device. Published by Jarvis Web Technologies. Founded by Ayush Ranjan Srivastava.
- App icon: 512×512 PNG
- Feature graphic: 1024×500 PNG
- Phone screenshots: at least two, from the phone itself (Home, CPU, and Apps)
- Category: Tools
- Contact email: a real address you check. Play shows this to users.
- Privacy policy URL: `https://github.com/ayush1899/Pulse-Desk/blob/main/docs/privacy-policy.md`

## 5. Policy forms

- **App content > Privacy policy**: paste the same URL.
- **Data safety**: data is not collected or shared. The app does not use advertising ID. Fonts may load from Google Fonts. Health stats are not uploaded.
- **Ads**: No.
- **Content rating**: complete the questionnaire. This is a utility with no violence, no user chat, and no unrestricted web browsing.
- **Target audience**: 18 and over.
- **News, government, financial features, health**: declare that this is not a medical or government app.
- **Permissions**: if Play asks about Usage access (`PACKAGE_USAGE_STATS`), say it lists recent apps and lets the user stop background work. It is not used to sell data. Users grant it in Android settings.
- **App access**: all features work without a login. Mention that the app list needs the user to allow Usage access.

## 6. Release to testers, then production

On an organization account, you can promote a reviewed release to production after the store listing and policy forms are complete.

On a personal account created after 13 November 2023:

1. Finish app setup, then start a **closed test**.
2. Add at least 12 testers by email.
3. Each tester opens the opt-in link, installs PulseDesk, and stays opted in for 14 days in a row.
4. On the dashboard, apply for production access and describe what you tested.
5. After Google allows production, create a production release with the same `PulseDesk.aab` or a newer one.

Review often takes a few days. Play will email the account if something must be fixed.
