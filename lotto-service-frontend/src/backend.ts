import { backendUrl } from "./backend-url";

export async function readBackend<T>(path: string): Promise<T | null> {
  const response = await fetch(`${backendUrl()}${path}`, { cache: "no-store" });
  if (response.status === 404) {
    return null;
  }
  if (!response.ok) {
    throw new Error(`Backend responded with HTTP ${response.status}`);
  }
  return response.json();
}
