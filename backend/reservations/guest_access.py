"""One-time, secure credentials for guests without an account.

A guest receives a short public reference (``RG-XXXXXX``) and a random secret
token. Only the SHA-256 hash of the token is stored; the plaintext is returned
once at creation and must be kept by the client. Possession of both values is
required to read or cancel a guest reservation.
"""
import hashlib
import hmac
import secrets
import string

ALPHABET = string.ascii_uppercase + string.digits
REFERENCE_PREFIX = "RG-"
REFERENCE_LENGTH = 6
TOKEN_BYTES = 24


def generate_reference():
    """Return a new short reference; uniqueness is enforced by the caller."""
    return REFERENCE_PREFIX + "".join(
        secrets.choice(ALPHABET) for _ in range(REFERENCE_LENGTH)
    )


def generate_token():
    """Return a fresh, unguessable URL-safe secret."""
    return secrets.token_urlsafe(TOKEN_BYTES)


def hash_token(token):
    return hashlib.sha256(token.encode("utf-8")).hexdigest()


def tokens_match(token, stored_hash):
    """Constant-time comparison; empty credentials never match."""
    if not token or not stored_hash:
        return False
    return hmac.compare_digest(hash_token(token), stored_hash)
