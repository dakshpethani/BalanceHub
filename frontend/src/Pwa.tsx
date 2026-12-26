import { useState, useSyncExternalStore } from "react";
import { Download } from "lucide-react";

type InstallEvent = Event & { prompt(): Promise<unknown> };
let prompt: InstallEvent | null = null;
const listeners = new Set<() => void>();

function updatePrompt(next: InstallEvent | null) {
  prompt = next;
  listeners.forEach((listener) => listener());
}
function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

if ("serviceWorker" in navigator && window.isSecureContext) {
  window.addEventListener("beforeinstallprompt", (event) => {
    event.preventDefault();
    updatePrompt(event as InstallEvent);
  });
  window.addEventListener("appinstalled", () => updatePrompt(null));
  navigator.serviceWorker
    .register("/sw.js", { updateViaCache: "none" })
    .catch(() => {
      console.warn("BalanceHub offline screen unavailable.");
    });
}

export function InstallButton() {
  const available = useSyncExternalStore(subscribe, () => prompt);
  const [failed, setFailed] = useState(false);
  if (!available)
    return failed ? (
      <small role="status">Use the browser menu to install.</small>
    ) : null;
  return (
    <button
      type="button"
      className="install"
      onClick={async () => {
        updatePrompt(null);
        try {
          await available.prompt();
        } catch {
          setFailed(true);
        }
      }}
    >
      <Download size={17} aria-hidden="true" />
      Install app
    </button>
  );
}

export function InstallHelp() {
  const available = useSyncExternalStore(subscribe, () => prompt);
  if (
    !window.isSecureContext ||
    !("serviceWorker" in navigator) ||
    window.matchMedia("(display-mode: standalone)").matches
  )
    return null;
  if (available)
    return (
      <p>
        Choose Install app in the header to open BalanceHub in its own window.
      </p>
    );
  const appleMobile =
    /iPhone|iPad|iPod/.test(navigator.userAgent) ||
    (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
  return appleMobile ? (
    <p>In Safari, open Share and choose Add to Home Screen if available.</p>
  ) : null;
}

function listen(listener: () => void) {
  window.addEventListener("online", listener);
  window.addEventListener("offline", listener);
  return () => {
    window.removeEventListener("online", listener);
    window.removeEventListener("offline", listener);
  };
}
export function useOnline() {
  return useSyncExternalStore(listen, () => navigator.onLine);
}
