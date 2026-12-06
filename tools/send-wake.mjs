#!/usr/bin/env node
// Manual FCM smoke-test sender; no credentials or tokens are stored in the repo.
import { createHmac, randomBytes } from "node:crypto";

const required = ["DEVICE_TOKEN","FCM_TOKEN","FIREBASE_PROJECT_ID","GOOGLE_ACCESS_TOKEN"];
const missing = required.filter(k => !process.env[k]);
if (missing.length) { process.stderr.write("Missing environment variables: " + missing.join(", ") + "\n"); process.exit(2); }

const project = process.env.FIREBASE_PROJECT_ID;
if (!/^[a-z0-9][a-z0-9.-]{3,120}$/.test(project)) throw Error("Invalid Firebase project ID");
const timestamp = String(Date.now());
const nonce = randomBytes(16).toString("hex");
const signature = createHmac("sha256",process.env.DEVICE_TOKEN)
  .update("wake_v1:" + timestamp + ":" + nonce).digest("hex");
const body = {
  message: {
    token: process.env.FCM_TOKEN,
    android: { priority: "HIGH", ttl: "120s" },
    data: {command:"wake_v1",timestamp,nonce,signature}
  }
};
const response = await fetch("https://fcm.googleapis.com/v1/projects/" + encodeURIComponent(project) + "/messages:send",{
  method:"POST",
  headers:{Authorization:"Bearer " + process.env.GOOGLE_ACCESS_TOKEN,"Content-Type":"application/json"},
  body:JSON.stringify(body)
});
if (!response.ok) {
  process.stderr.write("FCM HTTP " + response.status + " (check OAuth permissions, token and project)\n");
  process.exit(1);
}
process.stdout.write("FCM wake request accepted by Google; Android delivery is not guaranteed.\n");
