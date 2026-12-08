# Future Fedora Server Deployment Plan (`[SV001]`–`[SV020]`)

Status: **Reviewed Readiness Plan (NOT deployed; local tests only per `[SV019]`)**
Target Host: Future private Fedora laptop/workstation server

## 1. Architecture Summary (`[SV002]`, `[SV005]`)
- **Single Modular Monolith Process**: `julang-backend` (Node 22 + Express 5 + TypeScript) hosting `auth`, `users`, `places` (W05), `community` (W06), `ai` (W07), and `assets` (W08) under `/api/v1/*`.
- **Container Runtime**: Rootless Podman managed via systemd Quadlet (`infra/fedora/julang-backend.container`) with read-only rootfs, `NoNewPrivileges=true`, `DropCapability=ALL`, and `512M` memory limit.
- **Reverse Proxy & TLS**: Caddy terminating TLS (`443/tcp`) and forwarding to `127.0.0.1:8080` (`infra/fedora/Caddyfile.example`).
- **Asset/Model Hosting (`[SV016]`)**: Future static/range-capable asset packs served with SHA-256 manifests and `Accept-Ranges: bytes` behind Caddy/object store, isolated from auth endpoints.

## 2. Tailscale vs Public API Policy (`[SV010]`, `[SV011]`)
- **Private Dev Phase (`[SV010]`)**: Tailscale provides authenticated WireGuard access between the developer phone/emulator and the Fedora laptop (`https://<host>.<tailnet>.ts.net`) without opening home router ports or UPnP.
- **Public Pilot / Play Release (`[SV011]`)**: Public Google Play users MUST NEVER be required to join a personal tailnet. Before public release, the owner must approve a public TLS ingress strategy (e.g., dedicated VPS/tunnel reverse proxy with DDoS/rate-limit protection and separate threat model).
- **Authz Invariant (`[SV012]`)**: Even over private Tailscale, every protected endpoint enforces JWT + per-account authorization; admin/scanner/DB endpoints remain localhost-only.

## 3. Secrets & Configuration (`[SV013]`)
- Stored in `~/.config/julang/backend.env` (`chmod 600`, never committed to Git).
- `loadConfig()` fails closed on startup if `JWT_SECRET` (<32 bytes or placeholder), `JWT_ISSUER`, `JWT_AUDIENCE`, or `CORS_ALLOWED_ORIGINS` are missing.
- Rotate `JWT_SECRET` on suspected compromise (re-sign new tokens; existing sessions require re-login).

## 4. Backup, Retention & Restore Drill (`[SV015]`)
- **Pilot RPO / RTO**: Daily local snapshot (`RPO <= 24h`, `RTO <= 30m`) using `infra/fedora/backup-restore.sh` with SHA-256 verification.
- **Deletion Propagation**: Deleted user accounts purge credentials and revoke all active tokens immediately; backups rotate out within 30 days.

## 5. Hardware, Power & Thermal Prerequisites (`[SV018]`)
To be filled once dedicated laptop specs are finalized:
- Minimum recommended pilot baseline: 2+ CPU cores, 4+ GB RAM (512 MB reserved for backend + DB), >= 20 GB free SSD for logs/packs/backups, wired Ethernet or stable Wi-Fi, AC power with battery charge-threshold enabled (`tlp`/`upower`), and laptop lid-close `HandleLidSwitch=ignore` configured deliberately to prevent thermal throttling inside closed bags.

## 6. Cost Register (`[SV020]`)
- **Current Pilot Cost**: \$0/month (open-source Podman, Caddy, Node.js, SQLite/PostgreSQL, free Tailscale personal tier, free Google Cloud OAuth tier).
- **Optional Future Paid Thresholds**: Public domain (~$10–15/yr) or small VPS relay (~$5/mo) only with explicit owner approval before public launch.
