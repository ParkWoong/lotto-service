import type { NextConfig } from "next";
import { backendUrl } from "./src/backend-url";
import { chatPath } from "./src/settings";

const nextConfig: NextConfig = {
  output: "standalone",
  cacheComponents: true,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  async rewrites() {
    return [
      { source: "/api/:path*", destination: `${backendUrl()}/api/:path*` },
      { source: chatPath, destination: `${backendUrl()}${chatPath}` },
    ];
  },
};

export default nextConfig;
