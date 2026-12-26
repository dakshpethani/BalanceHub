const button = globalThis.document.querySelector("button");
const statusLine = globalThis.document.querySelector("[role=status]");
async function retry() {
  if (button.disabled) return;
  button.disabled = true;
  statusLine.textContent = "Checking connection…";
  try {
    // A network interface can be up even when the app cannot be reached.
    // HEAD bypasses the worker's GET-only cache.
    const response = await globalThis.fetch("/", {
      method: "HEAD",
      credentials: "omit",
      cache: "no-store",
      redirect: "error",
      signal: globalThis.AbortSignal.timeout(5000),
    });
    if (!response.ok) throw new Error("Unavailable");
  } catch {
    button.disabled = false;
    statusLine.textContent = "Still offline. Check your connection.";
    return;
  }
  if (globalThis.location.pathname === "/offline.html")
    globalThis.location.replace("/");
  else globalThis.location.reload();
}
button.addEventListener("click", retry);
globalThis.addEventListener("online", retry);
