import { Capacitor } from "@capacitor/core";
import { PushNotifications } from "@capacitor/push-notifications";
import { useEffect, useRef } from "react";
import { request } from "./api.js";

const PLATFORM = Capacitor.getPlatform();
// Android crashes when it registers without Firebase's settings file, so vite.config.js checks that the file is there.
// iPhones and iPads get their notifications straight from Apple and need no file.
const AVAILABLE = PLATFORM === "ios" || (PLATFORM === "android" && import.meta.env.VITE_PUSH_AVAILABLE === "true");

let deviceToken = null;

async function register() {
  let { receive } = await PushNotifications.checkPermissions();
  if (receive.startsWith("prompt")) ({ receive } = await PushNotifications.requestPermissions());
  if (receive !== "granted") return;
  if (PLATFORM === "android") {
    // The server sends to this channel. Its name is what people see in the phone's settings.
    await PushNotifications.createChannel({ id: "ticket-updates", name: "Ticket updates", importance: 4 });
  }
  await PushNotifications.register();
}

/**
 * Registers this phone for the signed-in person's ticket updates, asking for permission the first time.
 * onReceived runs when one arrives while the app is open, and onOpened when someone taps one.
 */
export function usePushNotifications(signedIn, { onReceived, onOpened }) {
  const handlers = useRef({});
  handlers.current = { onReceived, onOpened };
  useEffect(() => {
    if (!AVAILABLE || !signedIn) return undefined;
    const listeners = [
      PushNotifications.addListener("registration", ({ value }) => {
        deviceToken = value;
        request("/api/push-devices", { method: "POST", body: { token: value, platform: PLATFORM } })
          .catch((error) => console.warn("This phone could not be registered for notifications.", error.message));
      }),
      PushNotifications.addListener("registrationError", ({ error }) => console.warn("Notifications are unavailable.", error)),
      PushNotifications.addListener("pushNotificationReceived", () => handlers.current.onReceived()),
      PushNotifications.addListener("pushNotificationActionPerformed", ({ notification }) => {
        handlers.current.onOpened(notification.data?.ticketId);
      }),
    ];
    register().catch((error) => console.warn("Notifications are unavailable.", error.message));
    return () => listeners.forEach((listener) => listener.then((handle) => handle.remove()));
  }, [signedIn]);
}

/** Call before signing out, while the server still knows who is asking. A failure must not stop the sign-out. */
export async function removePhone() {
  // The token is kept until the sign-out succeeds, so that trying again after being offline removes it too.
  if (deviceToken) await request("/api/push-devices/remove", { method: "POST", body: { token: deviceToken } }).catch(() => {});
}

/** Call after signing out. Ends the token itself, so nothing arrives here even if the server could not remove it. */
export async function stopNotifications() {
  if (!deviceToken) return;
  deviceToken = null;
  await PushNotifications.unregister().catch(() => {});
}
