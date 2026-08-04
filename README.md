# NAS Secure Gateway (Spring Boot)

Java 17 / Spring Boot middleware that acts as a gateway in front of a NAS such as TrueNAS. It streams uploads into a configurable inbox, creates temporary HMAC-signed download links, verifies downloads on the server, and provides a minimal web UI.

<!-- graphy-map:start -->
## Graphy codebase view

[![Graphy codebase view of NAS showing 15 tracked files, 8 folders, dominant file types and the main areas nas-mw.](docs/graphy/overview.svg)](docs/graphy/Graphy.md)

*Tracked repository structure: files, folders, dominant extensions and a readable directory preview.*

[Open full size](docs/graphy/overview.svg) · [Open the accessible Graphy report](docs/graphy/Graphy.md)
<!-- graphy-map:end -->

## Features

- Multipart uploads streamed directly to disk.
- Server-generated file identifiers and atomic `.part` to `.bin` promotion.
- Temporary links with HMAC-SHA-256 signatures, expiration, optional IP binding, and key identifiers for rotation.
- Server-side token verification with constant-time comparison.
- Stable `ETag`, sanitized `Content-Disposition`, and HTTP range support.
- Storage abstraction prepared for future SMB/NFS adapters.

## Requirements

- Java 17 JDK.
- Maven 3.8 or newer.
- Git.
- A dedicated writable inbox directory with least-privilege access.

## Configuration and secrets

Secrets are mandatory. Set these environment variables before starting the service:

- `ADMIN_TOKEN`: token protecting administrative endpoints.
- `SECRET_B64`: Base64-encoded HMAC secret.
- `SECRET_PREVIOUS`: optional previous secret during rotation, if supported by the active configuration.
- `BASE_DIR`: storage root; defaults to `C:/tmp/nas-data` only as a development convenience.

The application fails at startup when required authentication secrets are missing. Never commit real secrets or expose the administrative token to a client-side bundle.

Example development configuration:

```powershell
$env:ADMIN_TOKEN = '<long-random-admin-token>'
$env:SECRET_B64 = '<base64-encoded-random-secret>'
$env:BASE_DIR = 'C:\tmp\nas-data'
mvn spring-boot:run
```

The service default port is configured in the application properties. Bind it to a trusted interface and place it behind an authenticated reverse proxy before any non-local deployment.

## Security status

This repository is a development project, not a finished security product. Review authentication, deployment, secret rotation, rate limiting, upload limits, and storage permissions before production use.
