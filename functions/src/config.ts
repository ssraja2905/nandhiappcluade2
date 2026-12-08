import { defineSecret, defineString } from "firebase-functions/params";

// Secrets managed securely via Cloud Secret Manager
export const paymentGatewayKey = defineSecret("PAYMENT_GATEWAY_KEY");
export const paymentGatewaySecret = defineSecret("PAYMENT_GATEWAY_SECRET");
export const paymentWebhookSecret = defineSecret("PAYMENT_WEBHOOK_SECRET");
export const smsGatewayKey = defineSecret("SMS_GATEWAY_KEY");
export const whatsappApiToken = defineSecret("WHATSAPP_API_TOKEN");
export const vahanApiKey = defineSecret("VAHAN_API_KEY");

// Environment parameters
export const appEnv = defineString("APP_ENV", { default: "production" });
export const smsSenderId = defineString("SMS_SENDER_ID", { default: "NANDHI" });

export function isSecretConfigured(value?: string | null): boolean {
  const v = (value || "").trim();
  return v.length > 0 && !v.startsWith("UNCONFIGURED") && !v.startsWith("placeholder");
}
