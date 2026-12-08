# Fedora `firewalld` & SELinux Reference Notes (Reviewed Template Only)

> **Policy (`[SV019]`)**: Do NOT apply firewall, SELinux, or port-forwarding changes during W03 development. Keep these commands strictly as reviewed reference steps for future owner-approved deployment.

## 1. Principle of Least Privilege (`[SV009]`, `[SV012]`)
- `julang-backend` binds **only** to `127.0.0.1:8080` inside a rootless Podman Quadlet (`NoNewPrivileges=true`, `DropCapability=ALL`, `ReadOnly=true`).
- Database, backup files, and internal metrics stay on localhost/unix sockets and are never published to `0.0.0.0`.
- Only the TLS reverse proxy (`443/tcp`) is exposed on the intended zone (`tailscale0` for private dev, or public DMZ zone if approved later).

## 2. `firewalld` Template (Owner-Executed)
```bash
# Private developer tailnet interface only (recommended initial phase [SV010])
sudo firewall-cmd --zone=trusted --add-interface=tailscale0 --permanent
# Never open 8080/tcp or database ports on public/FedoraWorkstation zones
sudo firewall-cmd --zone=FedoraWorkstation --remove-port=8080/tcp --permanent || true
sudo firewall-cmd --reload
```

## 3. SELinux Context & Rootless Podman Notes
- Volume mounts in `julang-backend.container` use `:Z` so Podman relabels `~/.local/share/julang/data` cleanly with a private `container_file_t` MCS label.
- Rootless Podman avoids needing `container_manage_cgroup` or root privileges.
- Allow user lingering only when the host acts as a dedicated server:
  ```bash
  loginctl enable-linger "$USER"
  ```
- Inspect SELinux denials before changing booleans:
  ```bash
  ausearch -m avc -ts recent
  ```
