# Security policy / Política de seguridad

## Supported versions

| Version | Security updates |
| --- | --- |
| 1.4.x (TLS) | Supported |
| 1.3.x and older | Unsupported; LAN transport was unencrypted |

## Report vulnerabilities privately

Use GitHub's **Security → Report a vulnerability** if private reporting is enabled: https://github.com/Jcmr5720/mel/security/advisories/new. Do not post credentials, private photos, keys, personal IP addresses or exploitable details in a public issue. If private reporting is unavailable, contact the maintainer through an agreed private channel without disclosing the vulnerability publicly.

Include version, affected component, a minimal reproduction with synthetic data, impact and suggested mitigation. The maintainer will triage reports as availability permits; no guaranteed response time.

## Security model

- The camera generates a non-exportable EC identity in AndroidKeyStore. TLS 1.2/1.3 is mandatory. The controller validates a 128-bit SHA-256 certificate fingerprint displayed on the camera before sending any credentials.
- A six-digit PIN authorizes initial pairing. Subsequent connections use fresh random 256-bit pairing tokens, hashed on the camera and encrypted on the controller with a device-local AES-GCM key.
- Old plaintext pairings are revoked on upgrade. Both phones must run 1.4.0 or later. Re-pair after reinstalling or resetting the camera's identity.
- Single authorized controller, bounded protocol headers and pending connections, and local pairing revocation. Photos are not transmitted through a cloud service.
- Do not expose the service with port forwarding. Local denial of service, compromised/rooted devices, physical observation of the PIN and coercion are outside this model. The mDNS device name is visible on the local network. AndroidKeystore/TLS integration requires device testing.
- Download signed APKs only from official [Releases](https://github.com/Jcmr5720/mel/releases). Validate SHA-256 and signing certificate. Debug/unsigned CI artifacts are for development, not distribution.

## Maintainer checklist

Never commit signing files, private keys, tokens or secret-bearing logs. Store production signing secrets only in a trusted private environment or GitHub Actions secrets, rotate compromised credentials immediately, and revoke pairings if a device is lost. Protect the default branch and review workflow changes before merging. See [FIRMA.md](FIRMA.md).
