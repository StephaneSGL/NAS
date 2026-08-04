# NAS Secure Gateway

Small Java 17 / Spring Boot 3.5 gateway for storing files behind a NAS and issuing temporary download links. It listens on loopback by default and exposes no web interface.

<!-- graphy-map:start -->
## Graphy codebase view

[![Graphy codebase view of NAS showing its historical tracked structure.](AI-slop/graphy/overview.svg)](AI-slop/graphy/Graphy.md)

*Tracked repository structure: files, folders, dominant extensions and a readable directory preview.*

[Open full size](AI-slop/graphy/overview.svg) · [Open the quarantined Graphy report](AI-slop/graphy/Graphy.md)
<!-- graphy-map:end -->

## Features

- Multipart uploads streamed directly to disk.
- Server-generated UUID identifiers and atomic `.part` to `.bin` promotion without overwriting existing files.
- Bounded HMAC-SHA-256 links that contain an identifier and expiration, never an absolute storage path.
- Constant-time comparisons for the administrative token and link signatures.
- Safe attachment names, private cache revalidation, stable `ETag`, conditional requests, and HTTP byte ranges.
- Automated HTTP tests for authorization, traversal-resistant storage, tampering, expiration, ETag, and ranges.

## Requirements

- Java 17 JDK.
- Maven 3.6.3 or newer.
- Git.
- A dedicated writable inbox directory with least-privilege access.

## Configuration and secrets

Secrets are mandatory. Set these environment variables before starting the service:

- `ADMIN_TOKEN`: token protecting administrative endpoints.
- `SECRET_B64`: Base64-encoded HMAC secret.
- `BASE_DIR`: storage root; defaults to `C:/tmp/nas-data` only as a development convenience.
- `MAX_UPLOAD_SIZE`: Spring size value; defaults to `100MB`.
- `MAX_LINK_TTL_SECONDS`: maximum accepted link lifetime; defaults to `3600` and cannot exceed `86400`.

`ADMIN_TOKEN` and the decoded `SECRET_B64` must each contain at least 32 bytes. The application fails at startup when either value is missing, malformed, or too short. Never commit real secrets or expose the administrative token to a client-side bundle.

Example development configuration:

```powershell
$env:ADMIN_TOKEN = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:SECRET_B64 = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:BASE_DIR = 'C:\tmp\nas-data'
mvn --file nas-mw/pom.xml spring-boot:run
```

## API flow

1. `POST /api/upload` as multipart field `file`, with header `X-ADMIN-TOKEN`. The JSON response contains the generated `id` and byte `size`.
2. `POST /api/link?id=<id>&ttl=300`, with the same header. The JSON response contains a relative signed `url` and `expiresAt` timestamp.
3. `GET` the returned URL. Downloads support `Range` and `If-None-Match`.

Files are intentionally downloaded as `<id>.bin`; untrusted client filenames are not used on disk or in response headers.

## Verification

```powershell
mvn --file nas-mw/pom.xml test
mvn --file nas-mw/pom.xml package
```

The default address is `127.0.0.1:18080`. Keep it on a trusted interface and place it behind TLS, authentication, rate limiting, and an upload-aware reverse proxy before any non-local deployment.

## Security status

This repository is a development project, not a finished security product. Review authentication, deployment, secret rotation, rate limiting, upload limits, and storage permissions before production use.
