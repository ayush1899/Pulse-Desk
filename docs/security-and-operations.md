# Security & Operations

## 1. Threat model (v1)

PulseDesk is intended as a **trusted local operator tool**.

| Asset | Risk if exposed |
|-------|-----------------|
| Live metrics | Host activity fingerprinting |
| Process list | Usernames, app inventory |
| Kill endpoint | Denial of service / user disruption |

**Assumption:** Only the machine owner (or trusted local users) can reach `127.0.0.1:8000`.

## 2. Built-in safeguards

- Default bind address is **localhost**.
- Process termination requires explicit UI confirmations.
- OS ACLs still apply (`AccessDenied` for protected PIDs).
- No credentials are stored by the application.
- No remote cloud telemetry in v1.

## 3. Hardening checklist

If you must bind beyond localhost:

1. Place a reverse proxy with authentication (e.g. Basic Auth / SSO) in front.
2. Terminate TLS at the proxy.
3. Restrict firewall to known admin IPs.
4. Disable or protect `POST /api/processes/kill` for remote roles.
5. Run the service under a least-privilege account (note: kill capabilities will shrink).
6. Do not commit secrets—none are required today; keep it that way.

## 4. Privileges

| Task | Privilege |
|------|-----------|
| Read most metrics | Standard user |
| End own processes | Standard user |
| End elevated/system processes | Administrator (Windows) |
| Read some process usernames | May be limited without elevation |

## 5. Operational monitoring

| Signal | How |
|--------|-----|
| API up | `GET /api/health` |
| Metrics freshness | Dashboard Live pill / snapshot `timestamp` |
| Disk pressure | Insights + Storage panel |
| Backend crash | Launcher reopen / check Python process |

## 6. Logging

Uvicorn access logs print to the console by default (HTTP + WebSocket accept lines).

For persistent logs:

```powershell
python -m uvicorn app.main:app --host 127.0.0.1 --port 8000 *> pulsedesk.log
```

## 7. Backup / recovery

PulseDesk is largely stateless. History exists only in memory.

- Rebuild UI anytime with `npm run build`.
- Reinstall Python deps with `pip install -r requirements.txt`.
- Keep a copy of the project folder / release zip.

## 8. Compliance notes

- Do not use as the sole audit log for regulated environments.
- Process kill actions are not durably audited in v1—add logging if required by policy.

Next: [Troubleshooting](troubleshooting.md)
