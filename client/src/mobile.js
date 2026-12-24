import { App as NativeApp } from "@capacitor/app";
import { Capacitor } from "@capacitor/core";
import { useEffect, useRef } from "react";

const openDialogs = [];

/** Lets the Android back button and the Escape key close a dialog. */
export function useDialogDismiss(onClose) {
  const latestOnClose = useRef(onClose);
  latestOnClose.current = onClose;
  useEffect(() => {
    const close = () => latestOnClose.current();
    const onKeyDown = (event) => {
      if (event.key === "Escape" && openDialogs.at(-1) === close) close();
    };
    openDialogs.push(close);
    window.addEventListener("keydown", onKeyDown);
    return () => {
      openDialogs.splice(openDialogs.indexOf(close), 1);
      window.removeEventListener("keydown", onKeyDown);
    };
  }, []);
}

/** Android back button: close the open dialog, else go back, else leave the app running in the background. */
export function setUpBackButton() {
  if (Capacitor.getPlatform() !== "android") return;
  NativeApp.addListener("backButton", ({ canGoBack }) => {
    if (openDialogs.length) {
      openDialogs.at(-1)();
    } else if (canGoBack) {
      window.history.back();
    } else {
      NativeApp.minimizeApp();
    }
  });
}
