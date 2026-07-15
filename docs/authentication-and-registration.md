# Authentication and email registration

## What is actually enforced

The backend is stateless (`SessionCreationPolicy.STATELESS`). A successful login or registration returns a signed HMAC JWT. Every protected REST request is authenticated by parsing the `Authorization: Bearer <token>` header, verifying the signature and expiry, and loading the current enabled user from MySQL.

The default token lifetime is 7,200 seconds. Keeping a token in browser storage does not create a server session and does not prove that it is still valid. On application startup the frontend should parse the JWT `exp` as a fast local check and then call `GET /api/auth/me`. Any `401` response must clear the local token and redirect to `/login`.

JWTs are not currently refreshable or revocable before expiry. Password changes and account disablement are enforced on the next request because the JWT filter reloads the user from MySQL.

## REST contract

### Request a registration code

`POST /api/auth/register/code`

```json
{ "email": "person@example.com" }
```

Successful response: HTTP 202.

```json
{
  "accepted": true,
  "expiresIn": 600,
  "retryAfter": 60,
  "delivery": "SMTP"
}
```

The response is deliberately identical when the email already belongs to an account. Codes are six digits, generated with `SecureRandom`, stored only as an HMAC-SHA-256 hash in Redis, expire after ten minutes, and are rate-limited to one send per email per minute. A code is invalidated after five failed verification attempts and consumed after successful registration.

### Confirm registration

`POST /api/auth/register`

```json
{
  "username": "operator_01",
  "email": "person@example.com",
  "password": "Warehouse2026",
  "verificationCode": "123456"
}
```

Successful response: HTTP 201. Registration signs the user in immediately.

```json
{
  "accessToken": "<jwt>",
  "tokenType": "Bearer",
  "expiresIn": 7200,
  "username": "operator_01",
  "email": "person@example.com",
  "roles": ["ROLE_ADMIN"]
}
```

### Login and current user

- `POST /api/auth/login` accepts `username` and `password` and returns the same authentication response.
- `GET /api/auth/me` requires a Bearer token and returns `username`, `email`, `roles`, and the token's exact `expiresAt` timestamp.

## Email delivery configuration

No real email address, SMTP username, or app password is committed to the repository.

For the `demo`, `dev`, or `test` profile, explicitly setting `REGISTRATION_MAIL_MODE=log` prints a masked recipient and the development verification code to the backend log. This is only for a local classroom demonstration. The backend rejects log delivery outside those profiles.

For real delivery set `REGISTRATION_MAIL_MODE=smtp` and provide all of:

- `SMTP_HOST`, `SMTP_PORT`
- `SMTP_USERNAME`, `SMTP_PASSWORD` (prefer a provider-issued app password)
- `SMTP_FROM`
- `SMTP_STARTTLS` / `SMTP_SSL` according to the provider
- an independent `REGISTRATION_CODE_PEPPER`

Production defaults to registration disabled and mail delivery disabled. Missing SMTP configuration returns HTTP 503 with code `REGISTRATION_MAIL_NOT_CONFIGURED`; it never silently pretends an email was sent.

