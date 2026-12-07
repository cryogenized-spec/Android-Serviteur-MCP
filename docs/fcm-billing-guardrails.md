# Firebase billing guardrails for Android Serviteur

As of December 2026, this project uses **Firebase Cloud Messaging (FCM) only**. Firebase Cloud Messaging is listed as a **no-cost** Firebase service: https://firebase.google.com/pricing.

**Not used / do not provision just for this project:** Cloud Storage for Firebase, Cloud Firestore, Cloud Functions, Cloud Run, Firebase Hosting, Google Cloud Storage, or a paid Blaze billing plan. `google-services.json` is Android client configuration, not a storage bucket. Local phone files and sensor histories stay on the handset; gateway registration metadata is stored in an existing Cloudflare Durable Object (Cloudflare billing, if any, is separate from Google).

Current Google Cloud project ID: `android-serviteur-mcp`. Required messaging API: `fcm.googleapis.com`. The service account `serviteur-fcm` is allowed to send FCM messages; its key is a Cloudflare encrypted secret, never part of the APK or repository.

Provisioning the Firebase project and enabling the Messaging API does not itself demonstrate the actual **Google Cloud billing account link status**, which must be checked in the owner's Google Cloud console. To inspect it using their already-authenticated local CLI, without enabling or changing anything:

```bash
gcloud beta billing projects describe android-serviteur-mcp
```

If the project reports `billingEnabled: false`, no Google Cloud billing is linked/enabled for this project at that moment. If `billingEnabled: true`, inspect linked billing/services before use; do not assume that all project activity is free. Billing budgets and alerts **do not necessarily enforce a hard cap**: https://docs.cloud.google.com/billing/docs/how-to/budgets.

Do **not** enable project billing, upgrade to Blaze, add paid products, or enable additional paid APIs as part of installation or testing without separate explicit authorization. The automated CI and Cloudflare deployment workflows should not mutate Google Cloud billing or add Google services.

Required operational verification: confirm FCM API enabled, live Google OAuth exchange succeeds, FCM accepts one signed wake, and Android honours the receiver's explicit opt-in; these are distinct from creating chargeable storage products.
