---
name: julang-map-engineering
description: Implement safe native maps, provider adapters, routes, weather and canonical place links.
---

# julang-map-engineering

Use only for the relevant task. Approved master requirements, actual source and package ownership override this skill.

- Verify provider versions, terms, cache rules and attribution. Use fixtures for negative tests; avoid disallowed public geocoding autocomplete/bulk traffic.
- Use shared PlaceRef/RouteRef/WeatherSnapshot, typed stale/offline/error states. Preserve mandatory attribution while replacing customizable UI assets.
- Test real supported route profiles, denied/stale GPS, sensor lifecycle, timezone/weather codes, routing error and 2D/3D distinction. Never invent speed or inventory.
- Inspect bottom-first one-hand UI and active navigation safety; no obstructive mascot or decorative driver distraction.
