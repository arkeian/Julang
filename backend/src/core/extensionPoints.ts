import type { Express, Router } from "express";

export type AllowedMountPrefix =
  | "/api/v1/places"
  | "/api/v1/community"
  | "/api/v1/ai"
  | "/api/v1/assets";

const ALLOWED_PREFIXES: ReadonlySet<string> = new Set<AllowedMountPrefix>([
  "/api/v1/places",
  "/api/v1/community",
  "/api/v1/ai",
  "/api/v1/assets",
]);

export interface ExpressRouterRegistry {
  mount(prefix: AllowedMountPrefix, router: Router): void;
  mountedPrefixes(): readonly AllowedMountPrefix[];
}

export interface JulangModuleRegistrar {
  mountPrefix: AllowedMountPrefix;
  register(app: ExpressRouterRegistry): void;
}

export function createRouterRegistry(expressApp: Express): ExpressRouterRegistry {
  const mounted = new Set<AllowedMountPrefix>();

  return {
    mount(prefix: AllowedMountPrefix, router: Router): void {
      if (!ALLOWED_PREFIXES.has(prefix)) {
        throw new Error(`Disallowed module mountPrefix: ${prefix}`);
      }
      if (mounted.has(prefix)) {
        throw new Error(`Duplicate module mountPrefix registration: ${prefix}`);
      }
      mounted.add(prefix);
      expressApp.use(prefix, router);
    },
    mountedPrefixes(): readonly AllowedMountPrefix[] {
      return Array.from(mounted);
    },
  };
}

export function registerDomainModules(
  expressApp: Express,
  registrars: readonly JulangModuleRegistrar[]
): ExpressRouterRegistry {
  const registry = createRouterRegistry(expressApp);
  for (const registrar of registrars) {
    if (!ALLOWED_PREFIXES.has(registrar.mountPrefix)) {
      throw new Error(`Invalid JulangModuleRegistrar prefix: ${registrar.mountPrefix}`);
    }
    registrar.register(registry);
  }
  return registry;
}
