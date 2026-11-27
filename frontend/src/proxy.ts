// Protection des pages selon la connexion et le rôle (contrôle de navigation).
// Les opérations restent protégées par le backend, qui vérifie le jeton et les droits à chaque appel.

import { NextResponse, type NextRequest } from "next/server";

import { contentSecurityPolicy, createNonce } from "@/lib/csp";
import { TOKEN_COOKIE, homeFor, readClaims } from "@/lib/session";

const PUBLIC_PATHS = ["/", "/login", "/register"];
const GUEST_ONLY = ["/login", "/register"];
/** Pages réservées aux étudiants. */
const STUDENT_ONLY = [/^\/dashboard$/, /^\/requests\/new$/, /^\/requests\/[^/]+\/edit$/];
/** Administration : statistiques, comptes, matières, audit (administrateur seulement). */
const ADMIN_ONLY = /^\/admin\/(stats|users|subjects|audit)(\/|$)/;
/** Modération des signalements : modérateur et administrateur. */
const MODERATION = /^\/admin\/?$/;

/**
 * Laisse passer la requête en ajoutant la politique de sécurité du contenu avec un nonce neuf :
 * Next.js lit le nonce dans l'en-tête de la requête et l'applique à ses scripts au rendu.
 */
function next(request: NextRequest): NextResponse {
  const policy = contentSecurityPolicy(createNonce());
  const headers = new Headers(request.headers);
  headers.set("Content-Security-Policy", policy);
  const response = NextResponse.next({ request: { headers } });
  response.headers.set("Content-Security-Policy", policy);
  return response;
}

export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  const token = request.cookies.get(TOKEN_COOKIE)?.value;
  const claims = readClaims(token);

  if (!claims) {
    if (PUBLIC_PATHS.includes(pathname)) {
      const response = next(request);
      if (token) response.cookies.delete(TOKEN_COOKIE);
      return response;
    }
    const login = new URL("/login", request.url);
    login.searchParams.set("next", pathname + search);
    const response = NextResponse.redirect(login);
    if (token) response.cookies.delete(TOKEN_COOKIE);
    return response;
  }

  const home = new URL(homeFor(claims.role), request.url);
  if (GUEST_ONLY.includes(pathname)) return NextResponse.redirect(home);
  if (ADMIN_ONLY.test(pathname) && claims.role !== "ADMIN") return NextResponse.redirect(home);
  if (MODERATION.test(pathname) && claims.role === "STUDENT") return NextResponse.redirect(home);
  if (claims.role !== "STUDENT" && STUDENT_ONLY.some((pattern) => pattern.test(pathname))) {
    return NextResponse.redirect(home);
  }
  return next(request);
}

export const config = {
  // Toutes les pages, sauf l'API, les fichiers Next et les fichiers statiques.
  matcher: ["/((?!api|_next/static|_next/image|favicon.ico|.*\\.(?:svg|png|jpg|jpeg|gif|webp|ico)$).*)"],
};
