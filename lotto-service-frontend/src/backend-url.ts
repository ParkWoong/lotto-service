export function backendUrl() {
  return (process.env.BACKEND_URL ?? "http://localhost:8080").replace(/\/+$/, "");
}
