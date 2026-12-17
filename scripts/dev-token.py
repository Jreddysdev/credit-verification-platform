#!/usr/bin/env python3
"""Issue a short-lived local demo token; never deploy this script as an identity service."""
import base64
import hashlib
import hmac
import json
import os
import sys
import time

def b64(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()

def encode(obj):
    return b64(json.dumps(obj, separators=(",", ":")).encode())

role = sys.argv[1] if len(sys.argv) == 2 else ""
if role not in {"READER", "WRITER", "MONITOR"}:
    sys.exit("Usage: python3 scripts/dev-token.py READER|WRITER|MONITOR")
key = os.environ["JWT_SECRET"].encode()
if len(key) < 32:
    sys.exit("JWT_SECRET must contain at least 32 bytes")
now = int(time.time())
message = encode({"alg": "HS256", "typ": "JWT"}) + "." + encode({
    "iss": "verification-lab", "aud": ["verification-api"], "sub": "local-demo",
    "iat": now, "exp": now + 900, "roles": [role]
})
print(message + "." + b64(hmac.new(key, message.encode(), hashlib.sha256).digest()))
