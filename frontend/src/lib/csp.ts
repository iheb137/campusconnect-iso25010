// Politique de sécurité du contenu (OWASP) avec nonce : chaque page reçoit un nonce aléatoire,
// que Next.js applique à ses propres scripts et styles. Aucun script en ligne n'est autorisé sans ce nonce.

/** Nonce aléatoire (128 bits, base64) généré pour chaque requête de page. */
export function createNonce(): string {
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  return btoa(String.fromCharCode(...bytes));
}

export function contentSecurityPolicy(nonce: string, isDev = process.env.NODE_ENV !== "production"): string {
  return [
    "default-src 'self'",
    // 'strict-dynamic' : les scripts chargés par un script autorisé (bundles Next.js) héritent de la confiance.
    `script-src 'self' 'nonce-${nonce}' 'strict-dynamic'${isDev ? " 'unsafe-eval'" : ""}`,
    `style-src 'self' 'nonce-${nonce}'`,
    // Attributs style="" (mise en forme React) : ils ne peuvent pas exécuter de code.
    "style-src-attr 'unsafe-inline'",
    "img-src 'self' data: blob:",
    "font-src 'self' data:",
    `connect-src 'self'${isDev ? " ws:" : ""}`,
    "object-src 'none'",
    "base-uri 'self'",
    "form-action 'self'",
    "frame-ancestors 'none'",
  ].join("; ");
}
