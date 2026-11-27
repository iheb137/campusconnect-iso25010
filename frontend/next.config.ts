import type { NextConfig } from "next";

// Les appels /api/... sont relayés vers le backend par src/app/api/[...path]/route.ts,
// qui ajoute le jeton de connexion (cookie httpOnly). L'adresse du backend vient de BACKEND_URL.

// La politique de sécurité du contenu (CSP) des pages est posée par src/proxy.ts, avec un nonce neuf
// à chaque requête (voir src/lib/csp.ts). Les réponses de l'API (JSON) reçoivent une politique fermée.
const securityHeaders = [
  { key: "X-Frame-Options", value: "DENY" },
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=(), payment=()" },
  { key: "Cross-Origin-Opener-Policy", value: "same-origin" },
];

const nextConfig: NextConfig = {
  // Image Docker légère (voir frontend/Dockerfile) ; « next start » reste utilisé en local.
  output: process.env.NEXT_OUTPUT === "standalone" ? "standalone" : undefined,
  poweredByHeader: false,
  async headers() {
    return [
      { source: "/:path*", headers: securityHeaders },
      { source: "/api/:path*", headers: [{ key: "Content-Security-Policy", value: "default-src 'none'; frame-ancestors 'none'" }] },
    ];
  },
};

export default nextConfig;
