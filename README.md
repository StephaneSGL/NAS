# NAS Secure Gateway (Spring Boot)

Middleware Java 17 / Spring Boot agissant comme une passerelle sécurisée vers un NAS (ex. TrueNAS). Il fournit l’upload de fichiers en streaming vers une « inbox », la génération de liens temporaires signés (HMAC + TTL), un endpoint de téléchargement vérifié, et une UI minimaliste pour opérer le tout. L’architecture met l’accent sur la sécurité (comparaison en temps constant, rotation de secrets), la robustesse (renommage atomique, ETag, Range), et la future intégration SMB/NFS via une interface de stockage.

## Fonctionnalités principales

Upload multipart vers un répertoire d’inbox configurable, génération de liens temporaires signés via HMAC-SHA256 avec expiration, téléchargement sécurisé via vérification serveur, UI simple à la racine pour téléverser, générer et lister, et configuration par variables d’environnement sans jamais exposer les secrets côté client.

## Prérequis

Java 17 (JDK), Maven 3.8+, Git. Pour l’usage local, un répertoire de travail accessible, par défaut `C:\tmp\nas-data\inbox` sous Windows (recommandé : rendre ce chemin configurable et non hardcodé).
# NAS Secure Gateway (Spring Boot)

This project is a Java 17 / Spring Boot middleware that acts as a secure gateway in front of a NAS such as TrueNAS. It provides streaming file uploads into a configurable inbox directory, generation of temporary HMAC-signed links with an explicit time-to-live, a server-verified download endpoint, and a minimal web UI to operate everything. The design emphasizes security through constant-time signature verification and key rotation, robustness through atomic renames, ETag and Range support, and a storage abstraction that will let you plug in SMB/NFS later without redesigning your API.

## What this service does

The upload endpoint receives multipart form data and streams it directly to disk without loading the entire file into memory. Each uploaded file receives a server-generated identifier and is stored with an atomic `.part` then promoted to a stable `.bin` file. The original filename is preserved in a JSON sidecar for download presentation, while the path on disk never uses user-provided names. The link generation endpoint produces compact tokens that include the file identifier, an expiration timestamp, a nonce, and an optional IP binding. The token is signed using HMAC-SHA-256 with a key identified by a `kid` so that you can rotate secrets. The download endpoint verifies the token in constant time, checks expiration, resolves the file, and serves it with a stable `ETag`, `Content-Disposition: attachment` using the sanitized original filename, and proper `Accept-Ranges` support for partial requests.

## Configuration and secrets

Configuration lives in `application.yml` and environment variables. Secrets must never be committed to the repository. The minimum set of environment variables is `ADMIN_TOKEN` for protecting administrative endpoints, `SECRET_ACTIVE` for the current Base64-encoded HMAC key, and `SECRET_PREVIOUS` for the prior key that remains valid to verify older links during a rotation window. You may also set `SPRING_PROFILES_ACTIVE` to `local`, `staging`, or `prod` to switch configurations. The inbox directory path should be configurable and validated at startup, and you should ensure the process account has only the least privileges required on that directory.

A minimal example of `application.yml` follows. Adjust it per environment and never store real secrets here in production.

```yaml
server:
  port: 18080
spring:
  servlet:
    multipart:
      max-file-size: 256MB
      max-request-size: 256MB
storage:
  inbox: "C:/tmp/nas-data/inbox"
upload:
  max-size: 256MB
