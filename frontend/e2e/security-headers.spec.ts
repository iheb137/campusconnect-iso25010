import { expect, test } from "@playwright/test";

test.describe("Sécurité — en-têtes HTTP du frontend", () => {
  test("SEC-UI-03 : en-têtes de sécurité présents et en-tête X-Powered-By absent", async ({ request }) => {
    const response = await request.get("/login");
    expect(response.status()).toBe(200);
    const headers = response.headers();
    expect(headers["content-security-policy"]).toContain("frame-ancestors 'none'");
    expect(headers["content-security-policy"]).toContain("object-src 'none'");
    expect(headers["x-frame-options"]).toBe("DENY");
    expect(headers["x-content-type-options"]).toBe("nosniff");
    expect(headers["referrer-policy"]).toBe("strict-origin-when-cross-origin");
    expect(headers["permissions-policy"]).toContain("camera=()");
    expect(headers["x-powered-by"]).toBeUndefined();
  });

  test("SEC-UI-04 : CSP sans 'unsafe-inline' pour les scripts, nonce différent à chaque requête", async ({ request }) => {
    const first = (await request.get("/login")).headers()["content-security-policy"];
    const second = (await request.get("/login")).headers()["content-security-policy"];
    const scriptSrc = (policy: string) => policy.split(";").find((directive) => directive.trim().startsWith("script-src ")) ?? "";
    const nonce = (policy: string) => /'nonce-([^']+)'/.exec(policy)?.[1];

    expect(scriptSrc(first)).not.toContain("unsafe-inline");
    expect(first).toMatch(/style-src 'self' 'nonce-[^']+';/);
    expect(nonce(first)).toBeTruthy();
    expect(nonce(first)).not.toBe(nonce(second));
  });
});
