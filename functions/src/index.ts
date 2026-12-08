import * as admin from "firebase-admin";

admin.initializeApp();

export * from "./auth";
export * from "./notifications";
export * from "./payments";
export * from "./admin";
export * from "./shop";
export * from "./accountDeletion";
